package com.local.hihuagent.ui.screen

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.delay
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.local.hihuagent.R
import com.local.hihuagent.data.local.AppSettings
import com.local.hihuagent.data.model.ComboModel
import com.local.hihuagent.data.model.ConnectionTestResult
import com.local.hihuagent.data.model.ProbeStatus
import com.local.hihuagent.ui.theme.BrandTitleTextStyle
import com.local.hihuagent.ui.theme.ComboTextStyle
import com.local.hihuagent.ui.theme.HiHuTheme
import com.local.hihuagent.ui.theme.MenuLabelTextStyle
import com.local.hihuagent.ui.theme.MenuTextStyle
import com.local.hihuagent.ui.theme.MenuTitleTextStyle

/**
 * Modal/layar Pengaturan Koneksi (menggantikan dialog lama tanpa menghilangkan
 * fitur aslinya): header branding, URL Hermes & 9Router, API Key dengan toggle
 * mata, pilihan combo, Test Koneksi + Default, panel diagnostik live, pemilih
 * tema, serta tombol Batal & Simpan.
 */
@Composable
fun SettingsScreen(
    settings: AppSettings,
    combos: List<ComboModel>,
    testResult: ConnectionTestResult,
    isDarkTheme: Boolean,
    onDismiss: () -> Unit,
    onSave: (hermesUrl: String, routerUrl: String, apiKey: String, combo: String, routerToken: String, routerPassword: String, username: String, bridgeKey: String, useCustomAgentUrl: Boolean) -> Unit,
    onTest: (hermesUrl: String, routerUrl: String, apiKey: String) -> Unit,
    onResetDefaults: () -> Unit,
    onPickTheme: (Boolean) -> Unit,
) {
    val colors = HiHuTheme.colors
    var hermesUrl by remember(settings) { mutableStateOf(settings.hermesUrl) }
    var routerUrl by remember(settings) { mutableStateOf(settings.routerUrl) }
    var apiKey by remember(settings) { mutableStateOf(settings.apiKey) }
    var combo by remember(settings) { mutableStateOf(settings.selectedCombo) }
    var routerToken by remember(settings) { mutableStateOf(settings.routerToken) }
    var routerPassword by remember(settings) { mutableStateOf(settings.routerPassword) }
    var username by remember(settings) { mutableStateOf(settings.username) }
    var bridgeKey by remember(settings) { mutableStateOf(settings.bridgeKey) }
    var useCustomAgentUrl by remember(settings) { mutableStateOf(settings.useCustomAgentUrl) }
    var apiKeyError by remember { mutableStateOf(false) }

    // Endpoint AI Agent efektif: mengikuti URL 9Router bila sakelar nonaktif.
    val effectiveAgentUrl = if (useCustomAgentUrl) hermesUrl else routerUrl
    val apiKeySatisfied: () -> Boolean = {
        val missing = apiKey.isBlank()
        apiKeyError = missing
        !missing
    }

    // Cek izin "Semua file" tiap 700 ms supaya tombol langsung berubah setelah
    // pengguna kembali dari layar pengaturan Android.
    val settingsContext = LocalContext.current
    var hasAllFiles by remember { mutableStateOf(hasAllFilesAccess(settingsContext)) }
    LaunchedEffect(settingsContext) {
        while (true) {
            hasAllFiles = hasAllFilesAccess(settingsContext)
            delay(700)
        }
    }

    Surface(
        color = colors.background,
        contentColor = colors.textPrimary,
        modifier = Modifier.fillMaxSize(),
    ) {
        Column(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
            // Top bar settings
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 6.dp),
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.settings_back),
                        tint = colors.textPrimary,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Text(
                    text = stringResource(R.string.settings_title),
                    style = MenuTitleTextStyle,
                    color = colors.textPrimary,
                    modifier = Modifier.weight(1f),
                )
            }
            HorizontalDivider(color = colors.border)

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 14.dp),
            ) {
                // Header branding
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp),
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_hihu_logo),
                        contentDescription = null,
                        modifier = Modifier
                            .size(54.dp)
                            .clip(RoundedCornerShape(16.dp)),
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.app_name),
                        style = BrandTitleTextStyle.copy(fontSize = 19.sp),
                        color = colors.textPrimary,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = stringResource(R.string.brand_subtitle),
                        style = MenuLabelTextStyle,
                        color = colors.textSecondary,
                    )
                }
                HorizontalDivider(color = colors.border)
                Spacer(modifier = Modifier.height(14.dp))

                SettingsField(
                    value = username,
                    label = stringResource(R.string.settings_username),
                    onValueChange = { username = it },
                )
                Spacer(modifier = Modifier.height(9.dp))
                SettingsField(
                    value = bridgeKey,
                    label = stringResource(R.string.settings_bridge_key),
                    onValueChange = { bridgeKey = it },
                )
                Spacer(modifier = Modifier.height(12.dp))
                LocalFilesCard(
                    granted = hasAllFiles,
                    onRequest = { openAllFilesSettings(settingsContext) },
                )
                Spacer(modifier = Modifier.height(12.dp))
                EndpointSwitchCard(
                    title = stringResource(R.string.settings_agent_url_toggle),
                    description = stringResource(R.string.settings_agent_url_toggle_desc),
                    checked = useCustomAgentUrl,
                    onCheckedChange = { checked -> useCustomAgentUrl = checked },
                )
                Spacer(modifier = Modifier.height(9.dp))
                SettingsField(
                    value = effectiveAgentUrl,
                    label = stringResource(R.string.settings_hermes_url),
                    enabled = useCustomAgentUrl,
                    onValueChange = { hermesUrl = it },
                )
                Spacer(modifier = Modifier.height(9.dp))
                SettingsField(
                    value = routerUrl,
                    label = stringResource(R.string.settings_router_url),
                    onValueChange = { routerUrl = it },
                )
                Spacer(modifier = Modifier.height(9.dp))

                var keyVisible by remember { mutableStateOf(false) }
                OutlinedTextField(
                    value = apiKey,
                    onValueChange = { value ->
                        apiKey = value
                        if (apiKeyError && value.isNotBlank()) apiKeyError = false
                    },
                    label = {
                        Text(
                            text = stringResource(R.string.settings_api_key),
                            style = MenuLabelTextStyle,
                        )
                    },
                    singleLine = true,
                    isError = apiKeyError,
                    textStyle = MenuTextStyle,
                    supportingText = {
                        if (apiKeyError) {
                            Text(
                                text = stringResource(R.string.settings_api_key_required),
                                style = MenuLabelTextStyle,
                                color = colors.textPrimary,
                            )
                        }
                    },
                    visualTransformation = if (keyVisible) {
                        VisualTransformation.None
                    } else {
                        PasswordVisualTransformation()
                    },
                    trailingIcon = {
                        IconButton(onClick = { keyVisible = !keyVisible }) {
                            Icon(
                                imageVector = if (keyVisible) {
                                    Icons.Rounded.VisibilityOff
                                } else {
                                    Icons.Rounded.Visibility
                                },
                                contentDescription = stringResource(R.string.settings_toggle_key),
                                tint = colors.textSecondary,
                                modifier = Modifier.size(17.dp),
                            )
                        }
                    },
                    colors = fieldColors(),
                    shape = RoundedCornerShape(11.dp),
                    modifier = Modifier.fillMaxWidth(),
                )

                Spacer(modifier = Modifier.height(9.dp))

                Text(
                    text = stringResource(R.string.settings_router_auth_label),
                    style = MenuLabelTextStyle,
                    color = colors.textSecondary,
                )
                Spacer(modifier = Modifier.height(5.dp))
                SecretField(
                    value = routerToken,
                    label = stringResource(R.string.settings_router_token),
                    hint = stringResource(R.string.settings_router_token_hint),
                    onValueChange = { routerToken = it },
                )
                Spacer(modifier = Modifier.height(8.dp))
                SecretField(
                    value = routerPassword,
                    label = stringResource(R.string.settings_router_password),
                    hint = stringResource(R.string.settings_router_password_hint),
                    onValueChange = { routerPassword = it },
                )

                Spacer(modifier = Modifier.height(12.dp))

                // Pemilih combo aktif (tersinkronisasi dengan TopAppBar)
                ComboSelector(
                    combos = combos,
                    selected = combo,
                    onSelect = { combo = it },
                )

                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(9.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    DialogAction(
                        label = if (testResult.running) {
                            stringResource(R.string.settings_testing)
                        } else {
                            stringResource(R.string.settings_test)
                        },
                        icon = Icons.Rounded.Wifi,
                        primary = false,
                        enabled = !testResult.running,
                        loading = testResult.running,
                        onClick = { if (apiKeySatisfied()) onTest(effectiveAgentUrl, routerUrl, apiKey) },
                        modifier = Modifier.weight(1f),
                    )
                    DialogAction(
                        label = stringResource(R.string.settings_reset_defaults),
                        icon = Icons.Rounded.Refresh,
                        primary = false,
                        enabled = true,
                        loading = false,
                        onClick = {
                            onResetDefaults()
                            hermesUrl = com.local.hihuagent.data.local.DEFAULT_HERMES_URL
                            routerUrl = com.local.hihuagent.data.local.DEFAULT_ROUTER_URL
                            useCustomAgentUrl = false
                            apiKeyError = false
                        },
                        modifier = Modifier.weight(1f),
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Panel diagnostik koneksi live
                Surface(
                    color = colors.surface,
                    contentColor = colors.textPrimary,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(11.dp)) {
                        ProbeRow(
                            label = stringResource(R.string.test_hermes),
                            status = testResult.hermes,
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        HorizontalDivider(color = colors.border)
                        Spacer(modifier = Modifier.height(8.dp))
                        ProbeRow(
                            label = stringResource(R.string.test_router),
                            status = testResult.router,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = stringResource(R.string.settings_theme_label),
                    style = MenuLabelTextStyle,
                    color = colors.textSecondary,
                )
                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.surface)
                        .padding(4.dp),
                ) {
                    ThemeChoice(
                        label = stringResource(R.string.settings_theme_dark),
                        icon = Icons.Rounded.DarkMode,
                        active = isDarkTheme,
                        onClick = { onPickTheme(true) },
                        modifier = Modifier.weight(1f),
                    )
                    ThemeChoice(
                        label = stringResource(R.string.settings_theme_light),
                        icon = Icons.Rounded.LightMode,
                        active = !isDarkTheme,
                        onClick = { onPickTheme(false) },
                        modifier = Modifier.weight(1f),
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))
            }

            HorizontalDivider(color = colors.border)

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            ) {
                DialogAction(
                    label = stringResource(R.string.settings_cancel),
                    icon = null,
                    primary = false,
                    enabled = true,
                    loading = false,
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                )
                DialogAction(
                    label = stringResource(R.string.settings_save),
                    icon = Icons.Rounded.Check,
                    primary = true,
                    enabled = true,
                    loading = false,
                    onClick = {
                        if (apiKeySatisfied()) {
                            onSave(
                                effectiveAgentUrl,
                                routerUrl,
                                apiKey,
                                combo,
                                routerToken,
                                routerPassword,
                                username,
                                bridgeKey,
                                useCustomAgentUrl,
                            )
                        }
                    },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = HiHuTheme.colors.textPrimary,
    unfocusedBorderColor = HiHuTheme.colors.border,
    disabledBorderColor = HiHuTheme.colors.border,
    focusedLabelColor = HiHuTheme.colors.textPrimary,
    unfocusedLabelColor = HiHuTheme.colors.textSecondary,
    cursorColor = HiHuTheme.colors.textPrimary,
    focusedTextColor = HiHuTheme.colors.textPrimary,
    unfocusedTextColor = HiHuTheme.colors.textPrimary,
    disabledTextColor = HiHuTheme.colors.textSecondary,
    disabledLabelColor = HiHuTheme.colors.textSecondary,
    focusedContainerColor = HiHuTheme.colors.surface,
    unfocusedContainerColor = HiHuTheme.colors.surface,
    disabledContainerColor = HiHuTheme.colors.surface,
)

@Composable
private fun SettingsField(
    value: String,
    label: String,
    onValueChange: (String) -> Unit,
    enabled: Boolean = true,
) {
    val colors = HiHuTheme.colors
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(text = label, style = MenuLabelTextStyle) },
        singleLine = true,
        enabled = enabled,
        textStyle = MenuTextStyle,
        colors = fieldColors(),
        shape = RoundedCornerShape(11.dp),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun SecretField(
    value: String,
    label: String,
    hint: String,
    onValueChange: (String) -> Unit,
) {
    val colors = HiHuTheme.colors
    var visible by remember { mutableStateOf(false) }
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(text = label, style = MenuLabelTextStyle) },
        singleLine = true,
        textStyle = MenuTextStyle,
        visualTransformation = if (visible) {
            VisualTransformation.None
        } else {
            PasswordVisualTransformation()
        },
        trailingIcon = {
            IconButton(onClick = { visible = !visible }) {
                Icon(
                    imageVector = if (visible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                    contentDescription = stringResource(R.string.settings_toggle_key),
                    tint = colors.textSecondary,
                    modifier = Modifier.size(17.dp),
                )
            }
        },
        supportingText = {
            Text(text = hint, style = MenuLabelTextStyle, color = colors.textSecondary)
        },
        colors = fieldColors(),
        shape = RoundedCornerShape(11.dp),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun ComboSelector(
    combos: List<ComboModel>,
    selected: String,
    onSelect: (String) -> Unit,
) {
    val colors = HiHuTheme.colors
    var expanded by remember { mutableStateOf(false) }
    val options = remember(combos, selected) {
        val names = combos.map { it.displayName }
        if (selected.isNotBlank() && selected !in names) listOf(selected) + names else names
    }

    Column {
        Text(
            text = stringResource(R.string.settings_combo_label),
            style = MenuLabelTextStyle,
            color = colors.textSecondary,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Box {
            Surface(
                onClick = { expanded = true },
                color = colors.surface,
                contentColor = colors.textPrimary,
                shape = RoundedCornerShape(11.dp),
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp),
                ) {
                    Text(
                        text = selected.ifBlank { stringResource(R.string.top_bar_combo_empty) },
                        style = ComboTextStyle,
                        color = if (selected.isBlank()) colors.textSecondary else colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Icon(
                        imageVector = Icons.Rounded.ExpandMore,
                        contentDescription = null,
                        tint = colors.textSecondary,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
                containerColor = colors.elevated,
            ) {
                Column(modifier = Modifier.width(280.dp).height(260.dp).verticalScroll(rememberScrollState())) {
                    if (options.isEmpty()) {
                        Text(
                            text = stringResource(R.string.error_combo_empty),
                            style = MenuTextStyle,
                            color = colors.textSecondary,
                            modifier = Modifier.padding(12.dp),
                        )
                    } else {
                        options.forEach { name: String ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onSelect(name)
                                        expanded = false
                                    }
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                            ) {
                                Text(
                                    text = name,
                                    style = ComboTextStyle,
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                if (name == selected) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = null,
                                        tint = colors.textPrimary,
                                        modifier = Modifier.size(14.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProbeRow(label: String, status: ProbeStatus?) {
    val colors = HiHuTheme.colors
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(
                    when {
                        status == null -> colors.border
                        status.ok -> colors.accentSolid
                        else -> colors.textSecondary
                    }
                ),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = when {
                status == null -> stringResource(R.string.settings_diag_idle, label)
                status.ok -> stringResource(R.string.settings_diag_ok, label)
                else -> stringResource(R.string.settings_diag_fail, label)
            },
            style = MenuTextStyle,
            color = colors.textPrimary,
            maxLines = 1,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = status?.detail ?: stringResource(R.string.settings_diag_hint),
            style = MenuLabelTextStyle,
            color = colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 150.dp),
        )
    }
}

@Composable
private fun DialogAction(
    label: String,
    icon: ImageVector?,
    primary: Boolean,
    enabled: Boolean,
    loading: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = HiHuTheme.colors
    Surface(
        onClick = { if (enabled) onClick() },
        enabled = enabled,
        color = if (primary) colors.accentSolid else colors.surface,
        contentColor = if (primary) colors.accentOnSolid else colors.textPrimary,
        shape = RoundedCornerShape(11.dp),
        border = if (primary) null else BorderStroke(1.dp, colors.border),
        modifier = modifier,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.padding(vertical = 11.dp, horizontal = 8.dp),
        ) {
            when {
                loading -> CircularProgressIndicator(
                    color = colors.textSecondary,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(13.dp),
                )

                icon != null -> Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (primary) colors.accentOnSolid else colors.textSecondary,
                    modifier = Modifier.size(14.dp),
                )

                else -> Unit
            }
            if (loading || icon != null) Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MenuLabelTextStyle,
                color = if (primary) colors.accentOnSolid else colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ThemeChoice(
    label: String,
    icon: ImageVector,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = HiHuTheme.colors
    Surface(
        onClick = onClick,
        color = if (active) colors.accentSolid else colors.surface,
        contentColor = if (active) colors.accentOnSolid else colors.textSecondary,
        shape = RoundedCornerShape(9.dp),
        modifier = modifier,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.padding(vertical = 9.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (active) colors.accentOnSolid else colors.textSecondary,
                modifier = Modifier.size(14.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MenuLabelTextStyle,
                color = if (active) colors.accentOnSolid else colors.textSecondary,
                maxLines = 1,
            )
        }
    }
}



/** True bila aplikasi sudah punya izin penuh penyimpanan (Android 11+). */
private fun hasAllFilesAccess(context: Context): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.R || Environment.isExternalStorageManager()

/** Buka layar izin "Semua file" untuk paket aplikasi ini. */
private fun openAllFilesSettings(context: Context) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
    val direct = Intent(
        android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
        Uri.parse("package:" + context.packageName),
    )
    val launched = runCatching { context.startActivity(direct) }.isSuccess
    if (!launched) {
        runCatching {
            context.startActivity(
                Intent(android.provider.Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
            )
        }
    }
}

/** Kartu izin akses file lokal: status + tombol membuka pengaturan Android. */
@Composable
private fun LocalFilesCard(granted: Boolean, onRequest: () -> Unit) {
    val colors = HiHuTheme.colors
    Surface(
        color = colors.elevated,
        contentColor = colors.textPrimary,
        shape = RoundedCornerShape(11.dp),
        border = BorderStroke(1.dp, colors.border),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (granted) Icons.Rounded.Check else Icons.Rounded.FolderOpen,
                    contentDescription = null,
                    tint = colors.textPrimary,
                    modifier = Modifier.size(15.dp),
                )
                Spacer(modifier = Modifier.width(7.dp))
                Text(
                    text = stringResource(
                        if (granted) {
                            R.string.settings_local_files_granted
                        } else {
                            R.string.settings_local_files
                        }
                    ),
                    style = MenuLabelTextStyle,
                    color = colors.textPrimary,
                )
            }
            Spacer(modifier = Modifier.height(5.dp))
            Text(
                text = stringResource(R.string.settings_local_files_desc),
                style = MenuLabelTextStyle,
                color = colors.textSecondary,
            )
            if (!granted) {
                Spacer(modifier = Modifier.height(9.dp))
                Surface(
                    onClick = onRequest,
                    color = colors.accentSolid,
                    contentColor = colors.accentOnSolid,
                    shape = RoundedCornerShape(9.dp),
                ) {
                    Text(
                        text = stringResource(R.string.settings_local_files_button),
                        style = MenuLabelTextStyle,
                        color = colors.accentOnSolid,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                }
            }
        }
    }
}

/**
 * Sakelar monokrom "Gunakan Endpoint AI Agent Terpisah". Saat nonaktif, kolom
 * URL AI Agent dikunci dan otomatis mengikuti URL 9Router.
 */
@Composable
private fun EndpointSwitchCard(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val colors = HiHuTheme.colors
    Surface(
        color = colors.elevated,
        contentColor = colors.textPrimary,
        shape = RoundedCornerShape(11.dp),
        border = BorderStroke(1.dp, colors.border),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MenuTextStyle,
                    color = colors.textPrimary,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = description,
                    style = MenuLabelTextStyle,
                    color = colors.textSecondary,
                )
            }
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = colors.accentOnSolid,
                    checkedTrackColor = colors.accentSolid,
                    checkedBorderColor = colors.accentSolid,
                    uncheckedThumbColor = colors.textSecondary,
                    uncheckedTrackColor = colors.surface,
                    uncheckedBorderColor = colors.border,
                ),
            )
        }
    }
}
