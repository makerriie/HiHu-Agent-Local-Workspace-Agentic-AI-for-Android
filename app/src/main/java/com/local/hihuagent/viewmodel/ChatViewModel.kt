package com.local.hihuagent.viewmodel

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.local.hihuagent.R
import com.local.hihuagent.data.local.AppSettings
import com.local.hihuagent.data.local.ChatDao
import com.local.hihuagent.data.local.ChatDatabase
import com.local.hihuagent.data.local.ChatSessionEntity
import com.local.hihuagent.data.local.DEFAULT_USERNAME
import com.local.hihuagent.data.local.MessageEntity
import com.local.hihuagent.data.local.SettingsPrefs
import com.local.hihuagent.data.local.normalizeBaseUrl
import com.local.hihuagent.data.model.AgentActivity
import com.local.hihuagent.data.model.AgentStatus
import com.local.hihuagent.data.model.AttachmentKind
import com.local.hihuagent.data.model.AttachmentRef
import com.local.hihuagent.data.model.ChatUiState
import com.local.hihuagent.data.model.ComboModel
import com.local.hihuagent.data.model.ConnectionStatus
import com.local.hihuagent.data.model.ConnectionTestResult
import com.local.hihuagent.data.model.MessageRole
import com.local.hihuagent.data.model.PendingAttachment
import com.local.hihuagent.data.model.SessionSummary
import com.local.hihuagent.data.model.StepStatus
import com.local.hihuagent.data.model.ToolStep
import com.local.hihuagent.data.model.UiMessage
import com.local.hihuagent.data.model.UsageStats
import com.local.hihuagent.data.model.describeToolCall
import com.local.hihuagent.data.model.chatEndpoint
import com.local.hihuagent.data.remote.AGENT_MAX_TURNS
import com.local.hihuagent.data.remote.HermesSseClient
import com.local.hihuagent.data.remote.RouterApiService
import com.local.hihuagent.data.remote.RouterUsageSnapshot
import com.local.hihuagent.data.remote.SseSession
import com.local.hihuagent.data.remote.buildTextMessage
import com.local.hihuagent.data.remote.buildUserMessage
import com.local.hihuagent.data.remote.sharedJson
import com.local.hihuagent.data.local.SessionHistoryManager
import com.local.hihuagent.data.remote.HIHU_SYSTEM_PROMPT
import com.local.hihuagent.data.remote.LocalApiClient
import com.local.hihuagent.data.remote.ToolCallRequest
import com.local.hihuagent.data.remote.buildAssistantToolCallMessage
import com.local.hihuagent.data.remote.buildToolResultMessage
import com.local.hihuagent.data.remote.isToolRejection
import com.local.hihuagent.domain.LocalAgentTools
import com.local.hihuagent.domain.AttachmentLimits
import com.local.hihuagent.domain.FileAttachmentParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.buildJsonArray

/**
 * ViewModel tunggal (MVVM + StateFlow) untuk HiHu Agent.
 *
 * Tanggung jawab:
 *  - memuat daftar combo dari 9Router (localhost:20128) dan menyimpan pilihan aktif
 *    tanpa mereset riwayat chat;
 *  - membangun payload OpenAI-compatible (teks + multimodal image_url) dan
 *    melakukan streaming SSE ke Hermes Agent (localhost:8642) dengan
 *    stream_options.include_usage supaya token usage ikut terkirim;
 *  - mencatat statistik token lokal (DataStore) sebagai fallback bila endpoint
 *    statistik 9Router tidak tersedia;
 *  - menyajikan state monitor proses yang SELALU tampil di drawer;
 *  - menyimpan preferensi tema gelap/terang.
 */
class ChatViewModel(
    private val appContext: Context,
    private val dao: ChatDao,
    private val settingsPrefs: SettingsPrefs,
    private val attachmentParser: FileAttachmentParser,
    private val routerApi: RouterApiService = RouterApiService(),
    private val hermesClient: HermesSseClient = HermesSseClient(),
    private val connectivityManager: ConnectivityManager? = null,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ChatUiState())
    val uiState: StateFlow<ChatUiState> = _uiState.asStateFlow()

    /** Jembatan dari thread OkHttp (SSE) ke main thread tanpa memblokir stream. */
    private val streamEvents = MutableSharedFlow<StreamEvent>(
        replay = 0,
        extraBufferCapacity = STREAM_BUFFER,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

    /** Instance EventSource aktif — dipakai tombol Stop / Abort. */
    private var eventSource: SseSession? = null

    private val toolAccumulators = LinkedHashMap<Int, ToolAccumulator>()
    private val streamingText = StringBuilder()
    private var streamingSessionId: Long = 0L
    private var streamingCombo: String = ""
    /** Panjang teks prompt (karakter) untuk estimasi token bila server tak kirim usage. */
    private var streamingPromptChars: Int = 0
    private var runsPollingJob: Job? = null

    /** Alat lokal yang berjalan di dalam APK (baca/tulis berkas, shell bridge). */
    private val localTools = LocalAgentTools(appContext)

    /** Pembungkus payload tools + round lanjutan (agentic loop). */
    private val localApi = LocalApiClient(hermesClient, localTools)

    /** Riwayat sesi JSON dengan retensi 25 sesi. */
    private val historyManager = SessionHistoryManager(appContext)

    /** Log ringkas alat lokal untuk baris "Akses lokal: ..." di bubble jawaban. */
    private val streamingToolLog = StringBuilder()

    /** Data URL gambar pesan terakhir; dipakai ulang pada ronde lanjutan. */
    private var streamingImageDataUrls: List<String> = emptyList()

    /** False setelah server menolak field "tools" -> fallback chat standar. */
    private var toolsSupported: Boolean = true

    private var agenticJob: Job? = null

    init {
        observeSessions()
        observeSettings()
        observeUsage()
        observeStreamEvents()
        viewModelScope.launch { bootstrap() }
        viewModelScope.launch { healthLoop() }
    }

    // -----------------------------------------------------------------------
    // Bootstrap & observer
    // -----------------------------------------------------------------------

    private fun observeSessions() {
        viewModelScope.launch {
            dao.observeSessionSummaries().collect { rows: List<com.local.hihuagent.data.local.SessionRow> ->
                val summaries = rows.map { row ->
                    SessionSummary(
                        id = row.id,
                        title = row.title,
                        updatedAt = row.updatedAt,
                        combo = row.combo.orEmpty(),
                    )
                }
                _uiState.update { it.copy(sessions = summaries) }
            }
        }
    }

    private fun observeSettings() {
        viewModelScope.launch {
            settingsPrefs.settings.collect { settings: AppSettings ->
                localTools.bridgeKey = LocalAgentTools.resolveBridgeKey(settings.bridgeKey)
                _uiState.update { state ->
                    val selected = when {
                        state.selectedCombo.isNotBlank() -> state.selectedCombo
                        settings.selectedCombo.isNotBlank() -> settings.selectedCombo
                        else -> state.combos.firstOrNull()?.displayName.orEmpty()
                    }
                    state.copy(
                        settings = settings,
                        selectedCombo = selected,
                        activity = state.activity.copy(combo = selected),
                        isDarkTheme = !settings.themeMode.equals("light", ignoreCase = true),
                    )
                }
            }
        }
    }

    private fun observeUsage() {
        viewModelScope.launch {
            settingsPrefs.usage.collect { stats: UsageStats ->
                _uiState.update { it.copy(usage = stats) }
            }
        }
    }

    private fun observeStreamEvents() {
        viewModelScope.launch {
            streamEvents.collect { event: StreamEvent -> handleStreamEvent(event) }
        }
    }

    private suspend fun bootstrap() {
        // Pulihkan riwayat dari JSON bila Room kosong (retensi 25 sesi terbaru).
        runCatching { historyManager.restoreIfEmpty(dao) }
        val latest = runCatching { dao.latestSession() }.getOrNull()
        if (latest != null) {
            selectSessionInternal(latest.id, closeDrawer = false)
        }
        refreshCombosInternal(showError = false)
        checkConnection()
    }

    // -----------------------------------------------------------------------
    // Tema
    // -----------------------------------------------------------------------

    /** Tombol matahari/bulan di TopAppBar. */
    fun toggleTheme() {
        val next = if (_uiState.value.isDarkTheme) "light" else "dark"
        _uiState.update { it.copy(isDarkTheme = next == "dark") }
        viewModelScope.launch { settingsPrefs.saveThemeMode(next) }
    }

    /** Pemilih tema di modal Pengaturan. */
    fun setDarkTheme(dark: Boolean) {
        if (_uiState.value.isDarkTheme == dark) return
        _uiState.update { it.copy(isDarkTheme = dark) }
        viewModelScope.launch { settingsPrefs.saveThemeMode(if (dark) "dark" else "light") }
    }

    // -----------------------------------------------------------------------
    // Sesi
    // -----------------------------------------------------------------------

    fun newChat() {
        val previousSessionId = _uiState.value.currentSessionId
        stopStream(aborted = true)
        // Simpan sesi yang sedang aktif tepat sebelum state direset.
        if (previousSessionId != null) {
            viewModelScope.launch {
                runCatching { historyManager.saveCurrentSession(dao, previousSessionId) }
            }
        }
        _uiState.update {
            it.copy(
                currentSessionId = null,
                messages = emptyList(),
                attachments = emptyList(),
                inputText = "",
                activity = AgentActivity(status = AgentStatus.IDLE, combo = it.selectedCombo),
                backgroundRuns = emptyList(),
                isDrawerOpen = false,
            )
        }
        stopRunsPolling()
    }

    fun selectSession(sessionId: Long) {
        if (_uiState.value.isStreaming) stopStream(aborted = true)
        viewModelScope.launch { selectSessionInternal(sessionId, closeDrawer = true) }
    }

    private suspend fun selectSessionInternal(sessionId: Long, closeDrawer: Boolean) {
        val messages = runCatching { dao.loadMessages(sessionId) }.getOrDefault(emptyList())
        _uiState.update {
            it.copy(
                currentSessionId = sessionId,
                messages = messages.map { entity -> entity.toUiMessage() },
                attachments = emptyList(),
                isDrawerOpen = if (closeDrawer) false else it.isDrawerOpen,
            )
        }
        if (closeDrawer) stopRunsPolling()
    }

    fun deleteSession(sessionId: Long) {
        viewModelScope.launch {
            runCatching { dao.deleteSession(sessionId) }
            if (_uiState.value.currentSessionId == sessionId) {
                newChat()
            }
            _uiState.update { it.copy(toast = appContext.getString(R.string.drawer_session_delete)) }
        }
    }

    private suspend fun ensureSession(firstText: String, attachments: List<PendingAttachment>): Long {
        _uiState.value.currentSessionId?.let { existing: Long -> return existing }
        val now = System.currentTimeMillis()
        val title = when {
            firstText.isNotBlank() -> firstText.replace(Regex("\\s+"), " ").trim().take(TITLE_MAX_CHARS)
            attachments.isNotEmpty() -> attachments.first().ref.displayName
            else -> appContext.getString(R.string.drawer_action_new_chat)
        }
        val id = dao.insertSession(
            ChatSessionEntity(title = title, createdAt = now, updatedAt = now)
        )
        _uiState.update { it.copy(currentSessionId = id) }
        return id
    }

    // -----------------------------------------------------------------------
    // Input & lampiran
    // -----------------------------------------------------------------------

    fun setInputText(text: String) {
        _uiState.update { it.copy(inputText = text) }
    }

    fun addAttachments(uris: List<Uri>, mimeHints: List<String> = emptyList()) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val collected = _uiState.value.attachments.toMutableList()
            val messages = mutableListOf<String>()
            uris.forEachIndexed { index: Int, uri: Uri ->
                if (collected.size >= AttachmentLimits.MAX_ATTACHMENTS_PER_MESSAGE) {
                    val limitMessage = appContext.getString(
                        R.string.attachment_limit_reached,
                        AttachmentLimits.MAX_ATTACHMENTS_PER_MESSAGE,
                    )
                    if (messages.none { it == limitMessage }) messages += limitMessage
                    return@forEachIndexed
                }
                when (val outcome = attachmentParser.parse(uri, mimeHints.getOrNull(index))) {
                    is FileAttachmentParser.Outcome.Success -> collected += outcome.attachment
                    is FileAttachmentParser.Outcome.Failure -> messages += outcome.message
                    is FileAttachmentParser.Outcome.Skipped -> messages += outcome.message
                }
            }
            _uiState.update {
                it.copy(
                    attachments = collected,
                    toast = messages.takeIf { list -> list.isNotEmpty() }?.joinToString("\n"),
                )
            }
        }
    }

    fun removeAttachment(attachmentId: String) {
        _uiState.update { state ->
            state.copy(attachments = state.attachments.filterNot { it.ref.id == attachmentId })
        }
    }

    // -----------------------------------------------------------------------
    // Combo 9Router
    // -----------------------------------------------------------------------

    fun refreshCombos() {
        viewModelScope.launch { refreshCombosInternal(showError = true) }
    }

    private suspend fun refreshCombosInternal(showError: Boolean) {
        _uiState.update { it.copy(isLoadingCombos = true) }
        val state = _uiState.value
        routerApi.fetchCombos(state.settings.routerUrl, state.settings.apiKey)
            .onSuccess { combos: List<ComboModel> ->
                _uiState.update { current ->
                    val selected = current.selectedCombo.ifBlank { combos.firstOrNull()?.displayName.orEmpty() }
                    current.copy(
                        combos = combos,
                        isLoadingCombos = false,
                        selectedCombo = selected,
                        activity = current.activity.copy(combo = selected),
                        toast = if (showError && combos.isEmpty()) {
                            appContext.getString(R.string.error_combo_empty)
                        } else {
                            current.toast
                        },
                    )
                }
                val chosen = _uiState.value.selectedCombo
                if (chosen.isNotBlank() && chosen != state.settings.selectedCombo) {
                    settingsPrefs.saveSelectedCombo(chosen)
                }
            }
            .onFailure { error: Throwable ->
                _uiState.update {
                    it.copy(
                        isLoadingCombos = false,
                        toast = if (showError) {
                            appContext.getString(
                                R.string.error_combo_load_failed,
                                error.message.orEmpty(),
                            )
                        } else {
                            it.toast
                        },
                    )
                }
            }
    }

    /** Ganti combo aktif: request berikutnya memakai model baru, riwayat tetap utuh. */
    fun selectCombo(combo: String) {
        if (combo.isBlank()) return
        _uiState.update {
            it.copy(selectedCombo = combo, activity = it.activity.copy(combo = combo))
        }
        viewModelScope.launch { settingsPrefs.saveSelectedCombo(combo) }
    }

    // -----------------------------------------------------------------------
    // Bottom sheet 9Router Usage Monitor
    // -----------------------------------------------------------------------

    fun openUsageSheet() {
        _uiState.update { it.copy(showUsageSheet = true) }
        viewModelScope.launch { refreshRouterUsage() }
    }

    fun closeUsageSheet() {
        _uiState.update { it.copy(showUsageSheet = false) }
    }

    fun refreshUsage() {
        viewModelScope.launch {
            refreshRouterUsage()
            _uiState.update { it.copy(toast = appContext.getString(R.string.usage_refreshed)) }
        }
    }

    /** Endpoint statistik 9Router dicoba; bila 404 hasilnya "tidak tersedia" dan UI
     * memakai pencatatan lokal DataStore. */
    private suspend fun refreshRouterUsage() {
        val state = _uiState.value
        val snapshot: RouterUsageSnapshot = routerApi.fetchUsage(
            baseUrl = state.settings.routerUrl,
            cliToken = state.settings.routerToken,
            password = state.settings.routerPassword,
        )
        _uiState.update { it.copy(routerUsage = snapshot) }
    }

    fun resetUsageStats() {
        viewModelScope.launch {
            settingsPrefs.resetUsage()
            _uiState.update { it.copy(toast = appContext.getString(R.string.usage_reset_done)) }
        }
    }

    /** Kirim ulang prompt singkat dari chip di atas kolom input. */
    fun sendQuickPrompt(prompt: String) {
        _uiState.update { it.copy(inputText = prompt) }
        send()
    }

    // -----------------------------------------------------------------------
    // Kirim pesan + streaming SSE
    // -----------------------------------------------------------------------

    fun send() {
        val state = _uiState.value
        if (state.isStreaming) return

        val text = state.inputText.trim()
        val attachments = state.attachments
        if (text.isBlank() && attachments.isEmpty()) {
            _uiState.update { it.copy(toast = appContext.getString(R.string.error_message_empty)) }
            return
        }
        if (state.activeCombo.isBlank()) {
            _uiState.update { it.copy(toast = appContext.getString(R.string.error_combo_empty)) }
            return
        }

        viewModelScope.launch {
            val sessionId = ensureSession(text, attachments)
            val displayText = text.ifBlank { attachmentDisplayFallback(attachments) }
            val promptText = buildPromptText(text, attachments)
            val refs: List<AttachmentRef> = attachments.map { attachment -> attachment.ref }
            val timestamp = System.currentTimeMillis()

            val userEntity = MessageEntity(
                sessionId = sessionId,
                role = MessageRole.USER.wire,
                content = promptText,
                displayText = displayText,
                attachmentsJson = encodeAttachments(refs),
                timestamp = timestamp,
            )
            val insertedId = runCatching { dao.insertMessage(userEntity) }.getOrDefault(0L)
            runCatching { dao.touchSession(sessionId, timestamp) }
            // Simpan riwayat tiap kali pesan user dikirim.
            runCatching { historyManager.saveCurrentSession(dao, sessionId) }

            _uiState.update {
                it.copy(
                    messages = it.messages + UiMessage(
                        id = insertedId,
                        sessionId = sessionId,
                        role = MessageRole.USER,
                        text = displayText,
                        attachments = refs,
                        timestamp = timestamp,
                    ),
                    inputText = "",
                    attachments = emptyList(),
                )
            }

            val imageDataUrls = attachments.mapNotNull { attachment -> attachment.base64DataUrl }
            startStream(sessionId = sessionId, imageDataUrls = imageDataUrls)
        }
    }

    private fun startStream(sessionId: Long, imageDataUrls: List<String>) {
        streamingSessionId = sessionId
        streamingText.setLength(0)
        toolAccumulators.clear()
        streamingToolLog.setLength(0)
        streamingImageDataUrls = imageDataUrls

        val state = _uiState.value
        val combo = state.activeCombo
        streamingCombo = combo
        val placeholder = UiMessage(
            id = STREAMING_MESSAGE_ID,
            sessionId = sessionId,
            role = MessageRole.ASSISTANT,
            text = "",
            timestamp = System.currentTimeMillis(),
            isStreaming = true,
            combo = combo,
        )
        _uiState.update {
            it.copy(
                messages = it.messages + placeholder,
                isStreaming = true,
                activity = AgentActivity(
                    status = AgentStatus.THINKING,
                    combo = combo,
                    turn = 1,
                    maxTurns = AGENT_MAX_TURNS,
                    currentAction = appContext.getString(R.string.agent_status_thinking),
                ),
            )
        }

        viewModelScope.launch {
            val history = runCatching { dao.loadMessages(sessionId) }.getOrDefault(emptyList())
            val payload = buildHistoryPayload(history, imageDataUrls)
            // Ukuran payload dipakai sebagai dasar estimasi token prompt.
            streamingPromptChars = payload.toString().length
            val session = hermesClient.streamChat(
                baseUrl = state.settings.chatEndpoint,
                apiKey = state.settings.apiKey,
                model = combo,
                messages = payload,
                listener = sseListener(),
                tools = toolsPayload(),
            )
            // Bila sudah dibatalkan/dihentikan sebelum koneksi terbentuk, tutup langsung.
            if (_uiState.value.isStreaming) {
                eventSource = session
            } else {
                session.cancel()
            }
        }
    }

    private fun buildHistoryPayload(
        history: List<MessageEntity>,
        imageDataUrls: List<String>,
    ): JsonArray {
        val trimmed = if (history.size > MAX_HISTORY_MESSAGES) {
            history.takeLast(MAX_HISTORY_MESSAGES)
        } else {
            history
        }
        val lastUserIndex = trimmed.indexOfLast { entity: MessageEntity ->
            MessageRole.fromWire(entity.role) == MessageRole.USER
        }
        return buildJsonArray {
            // System prompt: aturan LaTeX wajib + daftar alat lokal.
            add(buildTextMessage(MessageRole.SYSTEM.wire, HIHU_SYSTEM_PROMPT))
            trimmed.forEachIndexed { index: Int, entity: MessageEntity ->
                val role = MessageRole.fromWire(entity.role)
                val isLastUserWithImages =
                    role == MessageRole.USER && index == lastUserIndex && imageDataUrls.isNotEmpty()
                if (isLastUserWithImages) {
                    add(buildUserMessage(entity.content, imageDataUrls))
                } else {
                    add(buildTextMessage(role.wire, entity.content))
                }
            }
        }
    }

    private fun sseListener(): HermesSseClient.StreamListener =
        object : HermesSseClient.StreamListener {
            override fun onOpen() {
                emitEvent(StreamEvent.Open)
            }

            override fun onDelta(text: String) {
                emitEvent(StreamEvent.Delta(text))
            }

            override fun onToolCall(
                index: Int,
                id: String?,
                name: String?,
                argumentsFragment: String?,
            ) {
                emitEvent(StreamEvent.ToolCall(index, id, name, argumentsFragment))
            }

            override fun onToolCallClosed(index: Int, id: String?, name: String?) {
                emitEvent(StreamEvent.ToolClosed(index, id, name))
            }

            override fun onUsage(promptTokens: Int, completionTokens: Int) {
                emitEvent(StreamEvent.Usage(promptTokens, completionTokens))
            }

            override fun onFinished(reason: String?) {
                emitEvent(StreamEvent.Finished(reason))
            }

            override fun onFailure(error: Throwable) {
                emitEvent(StreamEvent.Failed(error.message ?: "Kesalahan tidak diketahui"))
            }
        }

    private fun emitEvent(event: StreamEvent) {
        streamEvents.tryEmit(event)
    }

    private fun handleStreamEvent(event: StreamEvent) {
        when (event) {
            is StreamEvent.Open -> _uiState.update {
                it.copy(
                    activity = it.activity.copy(
                        status = AgentStatus.STREAMING,
                        currentAction = appContext.getString(R.string.agent_status_streaming),
                    )
                )
            }

            is StreamEvent.Delta -> appendDelta(event.text)
            is StreamEvent.ToolCall -> registerToolCall(event)
            is StreamEvent.ToolClosed -> closeToolCall(event.index)
            is StreamEvent.Usage -> {
                _uiState.update {
                    it.copy(
                        activity = it.activity.copy(
                            promptTokens = event.promptTokens,
                            completionTokens = event.completionTokens,
                        )
                    )
                }
                publishStreamingTokens(event.promptTokens, event.completionTokens)
            }

            is StreamEvent.Finished -> finishTurn()
            is StreamEvent.Failed -> handleStreamFailure(event.message)
        }
    }

    /** Footer bubble ikut terisi begitu blok usage tiba (sebelum stream ditutup). */
    private fun publishStreamingTokens(promptTokens: Int, completionTokens: Int) {
        _uiState.update { state ->
            state.copy(
                messages = state.messages.map { message: UiMessage ->
                    if (message.isStreaming) {
                        message.copy(
                            promptTokens = promptTokens,
                            completionTokens = completionTokens,
                        )
                    } else {
                        message
                    }
                }
            )
        }
    }

    private fun appendDelta(text: String) {
        streamingText.append(text)
        val updated = streamingText.toString()
        _uiState.update { state ->
            state.copy(
                messages = state.messages.map { message: UiMessage ->
                    if (message.isStreaming) message.copy(text = updated) else message
                }
            )
        }
    }

    private fun registerToolCall(event: StreamEvent.ToolCall) {
        val accumulator = toolAccumulators.getOrPut(event.index) {
            ToolAccumulator(
                id = event.id ?: "tool-${event.index}",
                name = event.name.orEmpty(),
            )
        }
        if (!event.id.isNullOrBlank()) accumulator.id = event.id
        if (!event.name.isNullOrBlank()) accumulator.name = event.name
        if (!event.argumentsFragment.isNullOrBlank()) {
            accumulator.arguments.append(event.argumentsFragment)
        }
        publishToolSteps()
    }

    private fun closeToolCall(index: Int) {
        toolAccumulators[index]?.done = true
        publishToolSteps()
    }

    private fun publishToolSteps() {
        val steps = snapshotToolSteps()
        val current = steps.lastOrNull()
        _uiState.update { state ->
            state.copy(
                activity = state.activity.copy(
                    status = AgentStatus.RUNNING_TOOL,
                    turn = steps.size.coerceAtMost(AGENT_MAX_TURNS),
                    currentAction = current?.description
                        ?: appContext.getString(R.string.agent_status_running_tool),
                    steps = steps,
                )
            )
        }
    }

    private fun snapshotToolSteps(): List<ToolStep> {
        val entries = toolAccumulators.values.toList()
        val lastIndex = entries.lastIndex
        return entries.mapIndexed { index: Int, accumulator: ToolAccumulator ->
            val arguments = accumulator.arguments.toString()
            ToolStep(
                id = accumulator.id,
                toolName = accumulator.name,
                description = describeToolCall(accumulator.name, arguments),
                arguments = arguments,
                status = when {
                    accumulator.done -> StepStatus.DONE
                    index == lastIndex -> StepStatus.RUNNING
                    else -> StepStatus.DONE
                },
                timestamp = accumulator.startedAt,
            )
        }
    }

    /** Dipakai tombol Stop / Abort pada monitor proses. */
    fun stop() = stopStream(aborted = true)

    private fun stopStream(aborted: Boolean, error: String? = null) {
        val state = _uiState.value
        if (!state.isStreaming) {
            if (error == null) return
        }

        val session = eventSource
        eventSource = null
        if (aborted) session?.cancel()

        val steps = snapshotToolSteps()
        val buffer = streamingText.toString().trim()
        val sessionId = streamingSessionId
        val combo = streamingCombo
        // Blok usage dari server dipakai bila ada; kalau tidak, Estimasi 4 karakter/token.
        val reportedPrompt = state.activity.promptTokens
        val reportedCompletion = state.activity.completionTokens
        val reportedUsage = reportedPrompt > 0 || reportedCompletion > 0
        val promptTokens = if (reportedUsage) {
            reportedPrompt
        } else if (streamingPromptChars > 0) {
            (streamingPromptChars / CHARS_PER_TOKEN).coerceAtLeast(1)
        } else {
            0
        }
        val completionTokens = if (reportedUsage) {
            reportedCompletion
        } else if (buffer.isNotEmpty()) {
            (buffer.length / CHARS_PER_TOKEN).coerceAtLeast(1)
        } else {
            0
        }
        val tokensEstimated = !reportedUsage && (promptTokens > 0 || completionTokens > 0)
        val hasPlaceholder = state.messages.any { it.isStreaming }
        if (!hasPlaceholder && buffer.isEmpty() && error == null && !aborted) return

        viewModelScope.launch {
            val finalText = when {
                buffer.isNotBlank() -> buffer
                error != null -> appContext.getString(R.string.error_stream_failed, error)
                aborted -> appContext.getString(R.string.agent_status_aborted)
                else -> appContext.getString(R.string.agent_status_done)
            }
            val entity = MessageEntity(
                sessionId = sessionId,
                role = MessageRole.ASSISTANT.wire,
                content = finalText,
                displayText = finalText,
                toolStepsJson = encodeToolSteps(steps),
                isError = error != null,
                timestamp = System.currentTimeMillis(),
                promptTokens = promptTokens,
                completionTokens = completionTokens,
                combo = combo,
                tokensEstimated = tokensEstimated,
                localToolLog = streamingToolLog.toString().trim(),
            )
            val insertedId = runCatching { dao.insertMessage(entity) }.getOrDefault(0L)
            if (sessionId > 0L) {
                runCatching { dao.touchSession(sessionId, System.currentTimeMillis()) }
            }

            _uiState.update { current ->
                val messages = current.messages.map { message: UiMessage ->
                    if (message.isStreaming) {
                        message.copy(
                            id = insertedId,
                            text = finalText,
                            isStreaming = false,
                            isError = error != null,
                            toolSteps = steps,
                            promptTokens = promptTokens,
                            completionTokens = completionTokens,
                            combo = combo,
                            tokensEstimated = tokensEstimated,
                            localToolLog = streamingToolLog.toString().trim(),
                        )
                    } else {
                        message
                    }
                }
                current.copy(
                    messages = messages,
                    isStreaming = false,
                    activity = current.activity.copy(
                        status = when {
                            aborted -> AgentStatus.ABORTED
                            error != null -> AgentStatus.ERROR
                            else -> AgentStatus.DONE
                        },
                        turn = steps.size.coerceAtMost(AGENT_MAX_TURNS),
                        currentAction = when {
                            aborted -> appContext.getString(R.string.agent_status_aborted)
                            error != null -> error
                            else -> appContext.getString(R.string.agent_status_done)
                        },
                        steps = steps,
                        lastError = error,
                    ),
                    toast = if (error != null) {
                        appContext.getString(R.string.error_stream_failed, error)
                    } else {
                        current.toast
                    },
                )
            }

            // Pencatatan lokal: dipakai bottom sheet usage bila endpoint 9Router 404.
            if (error == null || buffer.isNotBlank()) {
                settingsPrefs.recordUsage(
                    combo = combo,
                    promptTokens = promptTokens,
                    completionTokens = completionTokens,
                )
            }

            streamingText.setLength(0)
            toolAccumulators.clear()
            streamingToolLog.setLength(0)
            streamingImageDataUrls = emptyList()
            streamingCombo = ""
            // Simpan riwayat ke JSON (maks 25 sesi) setelah tiap jawaban selesai.
            runCatching { historyManager.saveCurrentSession(dao, sessionId) }
        }
    }

    // -----------------------------------------------------------------------
    // Agentic tool loop (alat lokal, maksimal 8 iterasi)
    // -----------------------------------------------------------------------

    /** Definisi alat yang dikirim ke server; null = server tidak mendukung tools. */
    private fun toolsPayload(): JsonArray? = localApi.toolsPayload(toolsSupported)

    /** Stream utama selesai: lanjut ke loop alat bila model meminta alat lokal. */
    private fun finishTurn() {
        val localCalls: List<ToolCallRequest> = toolAccumulators.values
            .filter { accumulator: ToolAccumulator ->
                localTools.isLocalTool(accumulator.name) && accumulator.arguments.isNotBlank()
            }
            .map { accumulator: ToolAccumulator ->
                ToolCallRequest(
                    id = accumulator.id.ifBlank { "call_${accumulator.name}" },
                    name = accumulator.name,
                    arguments = accumulator.arguments.toString(),
                )
            }
        if (localCalls.isEmpty()) {
            stopStream(aborted = false)
            return
        }
        runAgenticLoop(localCalls)
    }

    /**
     * Eksekusi alat lokal lalu minta lanjutan jawaban ke server, maksimal
     * [MAX_TOOL_ITERATIONS] putaran per giliran.
     */
    private fun runAgenticLoop(initialCalls: List<ToolCallRequest>) {
        val state = _uiState.value
        val baseUrl = state.settings.chatEndpoint
        val apiKey = state.settings.apiKey
        val model = streamingCombo
        val sessionId = streamingSessionId

        agenticJob = viewModelScope.launch {
            var messages: JsonArray = buildJsonArray {
                add(buildTextMessage(MessageRole.SYSTEM.wire, HIHU_SYSTEM_PROMPT))
                val history = runCatching { dao.loadMessages(sessionId) }.getOrDefault(emptyList())
                buildHistoryPayload(history, streamingImageDataUrls).forEach { element ->
                    add(element)
                }
            }

            var pending: List<ToolCallRequest> = initialCalls
            var iteration = 0

            while (pending.isNotEmpty() && iteration < MAX_TOOL_ITERATIONS) {
                if (!_uiState.value.isStreaming) return@launch
                iteration += 1

                messages = JsonArray(
                    messages + buildAssistantToolCallMessage(streamingText.toString(), pending)
                )

                var withResults: JsonArray = messages
                for (call: ToolkitCall in pending.map { call ->
                    ToolkitCall(call)
                }) {
                    if (!_uiState.value.isStreaming) return@launch
                    val request: ToolCallRequest = call.request
                    toolAccumulators.clear()
                    toolAccumulators[0] = ToolAccumulator(id = request.id, name = request.name).apply {
                        arguments.append(request.arguments)
                        done = false
                    }
                    publishToolSteps()
                    _uiState.update { current ->
                        current.copy(
                            activity = current.activity.copy(
                                status = AgentStatus.RUNNING_TOOL,
                                turn = iteration,
                                maxTurns = MAX_TOOL_ITERATIONS,
                                currentAction = "Menjalankan alat: ${request.name}...",
                            )
                        )
                    }
                    appendToolLog(localApi.describe(request.name, request.arguments))
                    val output = localApi.execute(request)
                    toolAccumulators[0]?.done = true
                    publishToolSteps()
                    withResults = JsonArray(
                        withResults + buildToolResultMessage(request.id, request.name, output)
                    )
                }
                messages = withResults

                val round = localApi.round(
                    baseUrl = baseUrl,
                    apiKey = apiKey,
                    model = model,
                    messages = messages,
                    enabled = toolsSupported,
                    cancelled = { !_uiState.value.isStreaming },
                )
                if (round.cancelled) return@launch
                if (round.error != null) {
                    stopStream(aborted = false, error = round.error)
                    return@launch
                }
                if (round.content.isNotBlank()) {
                    val separator = if (streamingText.isEmpty()) "" else "\n\n"
                    appendDelta(separator + round.content)
                }

                pending = round.toolCalls.filter { call: ToolCallRequest ->
                    localTools.isLocalTool(call.name)
                }
                if (pending.isEmpty()) break
            }

            if (pending.isNotEmpty() && iteration >= MAX_TOOL_ITERATIONS) {
                appendDelta("\n\n(Batas $MAX_TOOL_ITERATIONS langkah alat tercapai.)")
            }
            if (_uiState.value.isStreaming) stopStream(aborted = false)
        }
    }

    /** Wrapper kecil agar loop di atas mudah dibaca. */
    private data class ToolkitCall(val request: ToolCallRequest)

    /** Server menolak field tools -> ulangi sekali tanpa alat (chat standar). */
    private fun handleStreamFailure(message: String) {
        if (toolsSupported && isToolRejection(message)) {
            toolsSupported = false
            viewModelScope.launch { restartStreamWithoutTools() }
            return
        }
        stopStream(aborted = false, error = message)
    }

    private suspend fun restartStreamWithoutTools() {
        val state = _uiState.value
        streamingText.setLength(0)
        _uiState.update { current ->
            current.copy(
                messages = current.messages.map { message: UiMessage ->
                    if (message.isStreaming) message.copy(text = "") else message
                }
            )
        }
        val history = runCatching { dao.loadMessages(streamingSessionId) }.getOrDefault(emptyList())
        val payload = buildHistoryPayload(history, streamingImageDataUrls)
        streamingPromptChars = payload.toString().length
        val session = hermesClient.streamChat(
            baseUrl = state.settings.chatEndpoint,
            apiKey = state.settings.apiKey,
            model = streamingCombo,
            messages = payload,
            listener = sseListener(),
            tools = null,
        )
        if (_uiState.value.isStreaming) {
            eventSource = session
        } else {
            session.cancel()
        }
    }

    private fun appendToolLog(entry: String) {
        if (entry.isBlank() || streamingToolLog.contains(entry)) return
        if (streamingToolLog.isNotEmpty()) streamingToolLog.append(", ")
        streamingToolLog.append(entry)
    }

    // -----------------------------------------------------------------------
    // Prompt builder & lampiran
    // -----------------------------------------------------------------------

    private fun buildPromptText(text: String, attachments: List<PendingAttachment>): String {
        val fileBlocks = attachments.mapNotNull { attachment: PendingAttachment ->
            attachment.textContent
        }
        val imageCount = attachments.count { it.ref.kind == AttachmentKind.IMAGE }
        val base = when {
            text.isNotBlank() -> text
            imageCount > 0 && fileBlocks.isEmpty() -> "Tolong analisis gambar yang saya lampirkan."
            fileBlocks.isNotEmpty() -> "Tolong tinjau berkas yang saya lampirkan."
            else -> ""
        }
        val imageNote = if (imageCount > 0) {
            "\n\n[Lampiran: $imageCount gambar dikirim sebagai image_url multimodal]"
        } else {
            ""
        }
        return if (fileBlocks.isEmpty()) {
            base + imageNote
        } else {
            base + imageNote + "\n\n" + fileBlocks.joinToString("\n\n")
        }
    }

    private fun attachmentDisplayFallback(attachments: List<PendingAttachment>): String {
        if (attachments.isEmpty()) return ""
        val images = attachments.count { it.ref.kind == AttachmentKind.IMAGE }
        val files = attachments.size - images
        return buildList {
            if (images > 0) add("$images gambar")
            if (files > 0) add("$files berkas")
        }.joinToString(", ")
    }

    private fun encodeAttachments(list: List<AttachmentRef>): String =
        runCatching {
            sharedJson.encodeToString(ListSerializer(AttachmentRef.serializer()), list)
        }.getOrDefault(MessageEntity.EMPTY_JSON_ARRAY)

    private fun decodeAttachments(json: String): List<AttachmentRef> {
        if (json.isBlank()) return emptyList()
        return runCatching {
            sharedJson.decodeFromString(ListSerializer(AttachmentRef.serializer()), json)
        }.getOrDefault(emptyList())
    }

    private fun encodeToolSteps(list: List<ToolStep>): String =
        runCatching {
            sharedJson.encodeToString(ListSerializer(ToolStep.serializer()), list)
        }.getOrDefault(MessageEntity.EMPTY_JSON_ARRAY)

    private fun decodeToolSteps(json: String): List<ToolStep> {
        if (json.isBlank()) return emptyList()
        return runCatching {
            sharedJson.decodeFromString(ListSerializer(ToolStep.serializer()), json)
        }.getOrDefault(emptyList())
    }

    private fun MessageEntity.toUiMessage(): UiMessage = UiMessage(
        id = id,
        sessionId = sessionId,
        role = MessageRole.fromWire(role),
        text = displayText.ifBlank { content },
        attachments = decodeAttachments(attachmentsJson),
        toolSteps = decodeToolSteps(toolStepsJson),
        timestamp = timestamp,
        isStreaming = false,
        isError = isError,
        promptTokens = promptTokens,
        completionTokens = completionTokens,
        combo = combo,
        tokensEstimated = tokensEstimated,
        localToolLog = localToolLog,
    )

    // -----------------------------------------------------------------------
    // Monitor proses: polling /runs hanya saat drawer terbuka
    // -----------------------------------------------------------------------

    fun setDrawerOpen(open: Boolean) {
        _uiState.update { it.copy(isDrawerOpen = open) }
        if (open) {
            // Muat ulang daftar sesi tersimpan saat drawer dibuka.
            viewModelScope.launch { runCatching { historyManager.restoreIfEmpty(dao) } }
            startRunsPolling()
        } else {
            stopRunsPolling()
        }
    }

    fun toggleDrawer() = setDrawerOpen(!_uiState.value.isDrawerOpen)

    private fun startRunsPolling() {
        if (runsPollingJob?.isActive == true) return
        runsPollingJob = viewModelScope.launch {
            while (isActive && _uiState.value.isDrawerOpen) {
                pollRuns()
                delay(RUNS_POLL_INTERVAL_MS)
            }
        }
    }

    private fun stopRunsPolling() {
        runsPollingJob?.cancel()
        runsPollingJob = null
        _uiState.update { it.copy(backgroundRuns = emptyList()) }
    }

    private suspend fun pollRuns() {
        val state = _uiState.value
        hermesClient.fetchRuns(state.settings.chatEndpoint, state.settings.apiKey)
            .onSuccess { runs ->
                _uiState.update { it.copy(backgroundRuns = runs) }
            }
    }

    // -----------------------------------------------------------------------
    // Settings & status koneksi
    // -----------------------------------------------------------------------

    fun openSettings() {
        _uiState.update {
            it.copy(showSettings = true, testResult = ConnectionTestResult(), isDrawerOpen = false)
        }
        stopRunsPolling()
    }

    fun closeSettings() {
        _uiState.update { it.copy(showSettings = false, testResult = ConnectionTestResult()) }
    }

    fun saveSettings(hermesUrl: String, routerUrl: String, apiKey: String, combo: String, routerToken: String, routerPassword: String, username: String, bridgeKey: String, useCustomAgentUrl: Boolean = false) {
        if (apiKey.isBlank()) {
            // Pengaman kedua; validasi utama ada di layar Pengaturan.
            _uiState.update { it.copy(toast = appContext.getString(R.string.settings_api_key_required)) }
            return
        }
        viewModelScope.launch {
            val routerBase = routerUrl.normalizeBaseUrl()
            val settings = AppSettings(
                // Endpoint AI Agent mengikuti URL 9Router bila sakelar terpisah nonaktif.
                hermesUrl = if (useCustomAgentUrl) {
                    hermesUrl.normalizeBaseUrl()
                } else {
                    routerBase
                },
                routerUrl = routerBase,
                apiKey = apiKey.trim(),
                selectedCombo = combo.trim().ifBlank { _uiState.value.selectedCombo },
                themeMode = if (_uiState.value.isDarkTheme) "dark" else "light",
                routerToken = routerToken.trim(),
                routerPassword = routerPassword.trim(),
                username = username.trim().ifBlank { DEFAULT_USERNAME },
                bridgeKey = bridgeKey.trim().ifBlank { LocalAgentTools.DEFAULT_BRIDGE_KEY },
                useCustomAgentUrl = useCustomAgentUrl,
            )
            settingsPrefs.save(settings)
            _uiState.update {
                it.copy(
                    showSettings = false,
                    selectedCombo = it.selectedCombo.ifBlank { settings.selectedCombo },
                    toast = appContext.getString(R.string.settings_saved),
                )
            }
            refreshCombosInternal(showError = false)
            checkConnection()
        }
    }

    fun resetSettings() {
        viewModelScope.launch {
            val defaults = settingsPrefs.resetToDefaults()
            _uiState.update {
                it.copy(
                    settings = defaults,
                    selectedCombo = "",
                    toast = appContext.getString(R.string.settings_reset_done),
                )
            }
            refreshCombosInternal(showError = false)
            checkConnection()
        }
    }

    /** Test Koneksi: probe kedua port lokal secara paralel, lengkap dengan latensi. */
    fun testConnection(hermesUrl: String, routerUrl: String, apiKey: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(testResult = ConnectionTestResult(running = true)) }
            val hermesLabel = appContext.getString(R.string.test_hermes)
            val routerLabel = appContext.getString(R.string.test_router)
            val (hermesResult, routerResult) = coroutineScope {
                val hermesDeferred = async(Dispatchers.IO) {
                    routerApi.probe(hermesUrl.normalizeBaseUrl(), apiKey, hermesLabel)
                }
                val routerDeferred = async(Dispatchers.IO) {
                    routerApi.probe(routerUrl.normalizeBaseUrl(), apiKey, routerLabel)
                }
                hermesDeferred.await() to routerDeferred.await()
            }
            _uiState.update {
                it.copy(
                    testResult = ConnectionTestResult(
                        running = false,
                        hermes = hermesResult,
                        router = routerResult,
                        finishedAt = System.currentTimeMillis(),
                    )
                )
            }
        }
    }

    private suspend fun checkConnection() {
        if (!hasNetwork()) {
            _uiState.update { it.copy(connection = ConnectionStatus.NO_NETWORK) }
            return
        }
        _uiState.update { it.copy(connection = ConnectionStatus.CHECKING) }
        val state = _uiState.value
        val reachable = routerApi.isPortOpen(state.settings.chatEndpoint)
        _uiState.update {
            it.copy(
                connection = if (reachable) ConnectionStatus.CONNECTED else ConnectionStatus.OFFLINE
            )
        }
    }

    private fun hasNetwork(): Boolean {
        val manager = connectivityManager ?: return true
        val network = manager.activeNetwork ?: return false
        val capabilities = manager.getNetworkCapabilities(network) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private suspend fun healthLoop() {
        while (true) {
            delay(HEALTH_INTERVAL_MS)
            if (_uiState.value.isStreaming) continue
            checkConnection()
        }
    }

    fun dismissToast() {
        _uiState.update { it.copy(toast = null) }
    }

    /** Menampilkan pesan singkat di Snackbar (mis. "kode disalin"). */
    fun showToast(message: String) {
        _uiState.update { it.copy(toast = message) }
    }

    override fun onCleared() {
        stopRunsPolling()
        eventSource?.cancel()
        eventSource = null
        super.onCleared()
    }

    // -----------------------------------------------------------------------
    // Tipe internal
    // -----------------------------------------------------------------------

    private sealed interface StreamEvent {
        data object Open : StreamEvent
        data class Delta(val text: String) : StreamEvent
        data class ToolCall(
            val index: Int,
            val id: String?,
            val name: String?,
            val argumentsFragment: String?,
        ) : StreamEvent

        data class ToolClosed(val index: Int, val id: String?, val name: String?) : StreamEvent
        data class Usage(val promptTokens: Int, val completionTokens: Int) : StreamEvent
        data class Finished(val reason: String?) : StreamEvent
        data class Failed(val message: String) : StreamEvent
    }

    private class ToolAccumulator(var id: String, var name: String) {
        val arguments: StringBuilder = StringBuilder()
        val startedAt: Long = System.currentTimeMillis()
        var done: Boolean = false
    }

    companion object {
        /** id sementara untuk pesan asisten yang sedang streaming. */
        const val STREAMING_MESSAGE_ID: Long = -1L

        private const val STREAM_BUFFER = 512
        private const val RUNS_POLL_INTERVAL_MS = 2_000L
        private const val HEALTH_INTERVAL_MS = 20_000L
        private const val TITLE_MAX_CHARS = 48
        private const val MAX_HISTORY_MESSAGES = 24

        /** Rasio kasar karakter per token untuk estimasi bila server tak kirim usage. */
        private const val CHARS_PER_TOKEN = 4

/** Batas putaran agentic tool loop per giliran. */
private const val MAX_TOOL_ITERATIONS = 8

        /** Factory untuk MainActivity (tanpa DI framework agar APK tetap kecil). */
        fun factory(context: Context): ViewModelProvider.Factory {
            val appContext = context.applicationContext
            return viewModelFactory {
                initializer<ChatViewModel> {
                    ChatViewModel(
                        appContext = appContext,
                        dao = ChatDatabase.get(appContext).chatDao(),
                        settingsPrefs = SettingsPrefs(appContext),
                        attachmentParser = FileAttachmentParser(appContext),
                        connectivityManager = appContext.getSystemService(Context.CONNECTIVITY_SERVICE)
                            as? ConnectivityManager,
                    )
                }
            }
        }
    }
}