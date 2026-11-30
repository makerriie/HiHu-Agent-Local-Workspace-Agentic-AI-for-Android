package com.local.hihuagent.ui.screen

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import java.io.File
import com.local.hihuagent.R
import com.local.hihuagent.data.model.ChatUiState
import com.local.hihuagent.data.model.UiMessage
import com.local.hihuagent.domain.AttachmentLimits
import com.local.hihuagent.ui.components.FloatingPromptBar
import com.local.hihuagent.ui.components.HiHuMark
import com.local.hihuagent.ui.components.HiHuTopBar
import com.local.hihuagent.ui.components.MessageStreamItem
import com.local.hihuagent.ui.components.SessionDrawer
import com.local.hihuagent.ui.theme.BrandChipTextStyle
import com.local.hihuagent.ui.theme.BrandTextStyle
import com.local.hihuagent.ui.theme.HiHuTheme
import com.local.hihuagent.ui.theme.MenuLabelTextStyle
import com.local.hihuagent.viewmodel.ChatViewModel
import kotlinx.coroutines.launch

/** offset besar untuk memastikan scroll jatuh ke dasar item terakhir saat streaming. */
private const val SCROLL_TO_BOTTOM_OFFSET = 100_000

/**
 * Canvas percakapan: top navbar solid, drawer sesi + monitor proses yang selalu
 * tampil, daftar bubble pesan, prompt bar, serta sheet usage dan layar pengaturan.
 */
@Composable
fun ChatScreen(
    state: ChatUiState,
    viewModel: ChatViewModel,
    modifier: Modifier = Modifier,
) {
    val colors = HiHuTheme.colors
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val snackbarHostState = remember { SnackbarHostState() }

    // Polling GET /runs hanya berjalan saat drawer terbuka.
    LaunchedEffect(drawerState.isOpen) {
        viewModel.setDrawerOpen(drawerState.isOpen)
    }

    LaunchedEffect(state.toast) {
        val message = state.toast
        if (message != null) {
            snackbarHostState.showSnackbar(message)
            viewModel.dismissToast()
        }
    }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(
            AttachmentLimits.MAX_ATTACHMENTS_PER_MESSAGE
        )
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) viewModel.addAttachments(uris)
    }

    val documentPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            uris.forEach { uri: Uri ->
                runCatching {
                    context.contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION,
                    )
                }
            }
            viewModel.addAttachments(uris)
        }
    }

    // ==== Kamera langsung: hasil jepretan disimpan sementara di cache ====
    var pendingPhotoUri by remember { mutableStateOf<Uri?>(null) }
    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { saved: Boolean ->
        val uri = pendingPhotoUri
        pendingPhotoUri = null
        if (saved && uri != null) viewModel.addAttachments(listOf(uri))
    }

    val openCamera: () -> Unit = {
        runCatching {
            val uri = createCameraOutputUri(context)
            pendingPhotoUri = uri
            cameraLauncher.launch(uri)
        }.onFailure {
            pendingPhotoUri = null
            viewModel.showToast(context.getString(R.string.prompt_camera_error))
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _: Boolean ->
        // TakePicture tetap berjalan tanpa izin CAMERA (kamera aplikasi lain yang
        // mengambil gambar), jadi intent tetap diluncurkan apa pun hasilnya.
        openCamera()
    }

    val requestCameraOrOpen: () -> Unit = {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA,
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) openCamera() else cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
    }

    // ==== Voice-to-text: SpeechRecognizer bawaan Android, locale id-ID ====
    val listeningState = remember { mutableStateOf(false) }
    val partialTextState = remember { mutableStateOf("") }
    val recognizer = remember {
        runCatching { SpeechRecognizer.createSpeechRecognizer(context) }.getOrNull()
    }
    val speechIntent: Intent = remember {
        Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(
                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM,
            )
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "id-ID")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
        }
    }
    val latestInput = rememberUpdatedState<(String) -> Unit> { text ->
        viewModel.setInputText(text)
    }
    val latestToast = rememberUpdatedState<(String) -> Unit> { message ->
        viewModel.showToast(message)
    }

    DisposableEffect(recognizer, context) {
        recognizer?.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) = Unit
            override fun onBeginningOfSpeech() = Unit
            override fun onRmsChanged(rmsdB: Float) = Unit
            override fun onBufferReceived(buffer: ByteArray?) = Unit
            override fun onEndOfSpeech() = Unit
            override fun onEvent(eventType: Int, params: Bundle?) = Unit

            override fun onPartialResults(partialResults: Bundle?) {
                val text = partialResults
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                if (!text.isNullOrBlank()) {
                    partialTextState.value = text
                    latestInput.value(text)
                }
            }

            override fun onResults(results: Bundle?) {
                val text = results
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                listeningState.value = false
                if (!text.isNullOrBlank()) {
                    latestInput.value(text)
                } else if (partialTextState.value.isBlank()) {
                    latestToast.value(context.getString(R.string.prompt_listen_empty))
                }
                partialTextState.value = ""
            }

            override fun onError(error: Int) {
                listeningState.value = false
                partialTextState.value = ""
                latestToast.value(context.getString(R.string.prompt_listen_error, error))
            }
        })
        onDispose {
            listeningState.value = false
            runCatching {
                recognizer?.stopListening()
                recognizer?.cancel()
                recognizer?.destroy()
            }
        }
    }

    val startListening: () -> Unit = {
        val target = recognizer
        if (target == null) {
            viewModel.showToast(context.getString(R.string.prompt_mic_permission))
        } else {
            runCatching { target.cancel() }
            partialTextState.value = ""
            viewModel.setInputText("")
            listeningState.value = true
            runCatching { target.startListening(speechIntent) }.onFailure {
                listeningState.value = false
                viewModel.showToast(context.getString(R.string.prompt_camera_error))
            }
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted: Boolean ->
        if (granted) {
            startListening()
        } else {
            viewModel.showToast(context.getString(R.string.prompt_mic_permission))
        }
    }

    val onMicClick: () -> Unit = {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            startListening()
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val onCopyText: (String) -> Unit = { text ->
        clipboard.setText(AnnotatedString(text))
        viewModel.showToast(context.getString(R.string.msg_code_copied))
    }

    val onShareText: (String) -> Unit = { text ->
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        runCatching {
            context.startActivity(
                Intent.createChooser(intent, context.getString(R.string.msg_share_chooser))
            )
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        ModalNavigationDrawer(
            drawerState = drawerState,
            scrimColor = colors.scrim,
            drawerContent = {
                SessionDrawer(
                    state = state,
                    onNewChat = {
                        viewModel.newChat()
                        scope.launch { drawerState.close() }
                    },
                    onSelectSession = { sessionId: Long ->
                        viewModel.selectSession(sessionId)
                        scope.launch { drawerState.close() }
                    },
                    onDeleteSession = { sessionId: Long -> viewModel.deleteSession(sessionId) },
                    onOpenSettings = {
                        scope.launch { drawerState.close() }
                        viewModel.openSettings()
                    },
                    onOpenUsage = {
                        scope.launch { drawerState.close() }
                        viewModel.openUsageSheet()
                    },
                    onClose = { scope.launch { drawerState.close() } },
                    onStopAgent = { viewModel.stop() },
                )
            },
        ) {
            Scaffold(
                containerColor = colors.background,
                contentWindowInsets = WindowInsets.safeDrawing,
                modifier = Modifier
                    .fillMaxSize()
                    .imePadding(),
                topBar = {
                    HiHuTopBar(
                        comboLabel = state.activeCombo,
                        combos = state.combos,
                        isLoadingCombos = state.isLoadingCombos,
                        isDarkTheme = state.isDarkTheme,
                        sessionTokens = state.usage.sessionTotal,
                        onMenuClick = { scope.launch { drawerState.open() } },
                        onRefreshCombos = { viewModel.refreshCombos() },
                        onSelectCombo = { combo: String -> viewModel.selectCombo(combo) },
                        onToggleTheme = { viewModel.toggleTheme() },
                        onOpenUsage = { viewModel.openUsageSheet() },
                        onOpenSettings = { viewModel.openSettings() },
                    )
                },
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                bottomBar = {
                    FloatingPromptBar(
                        inputText = state.inputText,
                        attachments = state.attachments,
                        isStreaming = state.isStreaming,
                        isListening = listeningState.value,
                        onInputChange = { text: String -> viewModel.setInputText(text) },
                        onRemoveAttachment = { id: String -> viewModel.removeAttachment(id) },
                        onPickGallery = {
                            imagePicker.launch(
                                PickVisualMediaRequest(
                                    ActivityResultContracts.PickVisualMedia.ImageOnly
                                )
                            )
                        },
                        onPickDocument = {
                            documentPicker.launch(
                                arrayOf(
                                    "text/*",
                                    "application/json",
                                    "application/xml",
                                    "application/javascript",
                                    "application/x-yaml",
                                    "application/octet-stream",
                                )
                            )
                        },
                        onPickCamera = requestCameraOrOpen,
                        onMicClick = onMicClick,
                        onCancelListening = {
                            listeningState.value = false
                            partialTextState.value = ""
                            runCatching { recognizer?.cancel() }
                        },
                        onFinishListening = {
                            runCatching { recognizer?.stopListening() }
                        },
                        onSend = { viewModel.send() },
                        onStop = { viewModel.stop() },
                        modifier = Modifier.navigationBarsPadding(),
                    )
                },
            ) { innerPadding: PaddingValues ->
                MessageCanvas(
                    state = state,
                    contentPadding = innerPadding,
                    onCopyText = onCopyText,
                    onShareText = onShareText,
                    onOpenUsage = { viewModel.openUsageSheet() },
                    username = state.settings.username,
                    onQuotaShortcut = {
                        viewModel.sendQuickPrompt(
                            context.getString(R.string.quick_prompt_quota_full)
                        )
                    },
                    onCodeShortcut = {
                        viewModel.sendQuickPrompt(
                            context.getString(R.string.quick_prompt_code_full)
                        )
                    },
                    onLearnShortcut = {
                        viewModel.sendQuickPrompt(
                            context.getString(R.string.welcome_shortcut_learn_prompt)
                        )
                    },
                    onProjectShortcut = {
                        viewModel.sendQuickPrompt(
                            context.getString(R.string.welcome_shortcut_project_prompt)
                        )
                    },
                )
            }
        }

        if (state.showSettings) {
            SettingsScreen(
                settings = state.settings,
                combos = state.combos,
                testResult = state.testResult,
                isDarkTheme = state.isDarkTheme,
                onDismiss = { viewModel.closeSettings() },
                onSave = { hermesUrl, routerUrl, apiKey, combo, routerToken, routerPassword, username, bridgeKey, useCustomAgentUrl ->
                    viewModel.saveSettings(
                        hermesUrl,
                        routerUrl,
                        apiKey,
                        combo,
                        routerToken,
                        routerPassword,
                        username,
                        bridgeKey,
                        useCustomAgentUrl,
                    )
                },
                onTest = { hermesUrl, routerUrl, apiKey ->
                    viewModel.testConnection(hermesUrl, routerUrl, apiKey)
                },
                onResetDefaults = { viewModel.resetSettings() },
                onPickTheme = { dark: Boolean -> viewModel.setDarkTheme(dark) },
            )
        }
    }

    if (state.showUsageSheet) {
        UsageSheet(
            state = state,
            onDismiss = { viewModel.closeUsageSheet() },
            onRefresh = { viewModel.refreshUsage() },
            onReset = { viewModel.resetUsageStats() },
            onOpenSettings = {
                viewModel.closeUsageSheet()
                viewModel.openSettings()
            },
        )
    }
}

@Composable
private fun MessageCanvas(
    state: ChatUiState,
    contentPadding: PaddingValues,
    onCopyText: (String) -> Unit,
    onShareText: (String) -> Unit,
    onOpenUsage: () -> Unit,
    username: String,
    onQuotaShortcut: () -> Unit,
    onCodeShortcut: () -> Unit,
    onLearnShortcut: () -> Unit,
    onProjectShortcut: () -> Unit,
) {
    val listState = rememberLazyListState()
    val lastIndex = state.messages.lastIndex
    val lastLength = state.messages.lastOrNull()?.text?.length ?: 0

    LaunchedEffect(lastIndex) {
        if (lastIndex >= 0) {
            runCatching { listState.animateScrollToItem(lastIndex + 1) }
        }
    }

    // Auto-scroll halus saat token streaming masuk.
    LaunchedEffect(lastLength) {
        if (lastIndex >= 0) {
            runCatching { listState.scrollToItem(lastIndex + 1, SCROLL_TO_BOTTOM_OFFSET) }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
        state = listState,
        verticalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = PaddingValues(
            start = 12.dp,
            end = 4.dp,
            top = contentPadding.calculateTopPadding() + 10.dp,
            bottom = contentPadding.calculateBottomPadding() + 12.dp,
        ),
        modifier = Modifier.fillMaxSize(),
    ) {
        item { SessionBanner(state = state) }
        items(items = state.messages) { message: UiMessage ->
            MessageStreamItem(
                message = message,
                onCopyText = onCopyText,
                onShareText = onShareText,
                onOpenUsage = onOpenUsage,
            )
        }
        }

        // Welcome Screen ala Claude: menghilang dengan animasi halus begitu pesan
        // pertama dikirim, dan muncul kembali saat pengguna menekan "+ Chat Baru".
        AnimatedVisibility(
            visible = state.messages.isEmpty(),
            enter = fadeIn() + scaleIn(initialScale = 0.95f),
            exit = fadeOut() + scaleOut(targetScale = 0.95f),
            modifier = Modifier.fillMaxSize(),
        ) {
            WelcomeScreen(
                username = username,
                isDarkTheme = state.isDarkTheme,
                onQuotaShortcut = onQuotaShortcut,
                onCodeShortcut = onCodeShortcut,
                onLearnShortcut = onLearnShortcut,
                onProjectShortcut = onProjectShortcut,
                modifier = Modifier.padding(contentPadding),
            )
        }
    }
}

/** Banner kecil di awal percakapan: merek + endpoint gateway lokal. */
@Composable
private fun SessionBanner(state: ChatUiState) {
    val colors = HiHuTheme.colors
    Row(
        horizontalArrangement = Arrangement.Center,
        modifier = Modifier.fillMaxWidth().padding(bottom = 2.dp),
    ) {
        Surface(
            shape = RoundedCornerShape(percent = 50),
            color = colors.surface,
            contentColor = colors.textPrimary,
            border = BorderStroke(1.dp, colors.border),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            ) {
                Text(
                    text = stringResource(R.string.app_name),
                    style = BrandChipTextStyle,
                    color = colors.textPrimary,
                    maxLines = 1,
                )
                Text(
                    text = stringResource(R.string.session_banner_gateway),
                    style = MenuLabelTextStyle,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** URI FileProvider di cacheDir/camera untuk hasil jepretan kamera. */
private fun createCameraOutputUri(context: Context): Uri {
    val directory = File(context.cacheDir, "camera")
    if (!directory.exists()) directory.mkdirs()
    val photo = File(directory, "shot_" + System.currentTimeMillis() + ".jpg")
    return FileProvider.getUriForFile(
        context,
        context.packageName + ".fileprovider",
        photo,
    )
}