package com.local.hihuagent.ui.screen

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.local.hihuagent.R
import com.local.hihuagent.data.model.ChatUiState
import com.local.hihuagent.data.model.UsageStats
import com.local.hihuagent.data.remote.AccountStatus
import com.local.hihuagent.data.remote.ModelUsage
import com.local.hihuagent.data.remote.RouterUsageSnapshot
import com.local.hihuagent.ui.formatCompact
import com.local.hihuagent.ui.formatCost
import com.local.hihuagent.ui.formatCount
import com.local.hihuagent.ui.formatPercent
import com.local.hihuagent.ui.theme.ComboSmallTextStyle
import com.local.hihuagent.ui.theme.ComboTextStyle
import com.local.hihuagent.ui.theme.HiHuTheme
import com.local.hihuagent.ui.theme.MenuLabelTextStyle
import com.local.hihuagent.ui.theme.MenuTextStyle
import com.local.hihuagent.ui.theme.MenuTitleTextStyle

/**
 * Bottom sheet 9Router Token & Quota Monitor.
 *
 * Angka harian, biaya, dan status pool diambil dari dashboard 9Router
 * (/api/usage/stats + /api/providers). Kartu "Sesi Aktif Ini" selalu memakai
 * pencatatan lokal sehingga tidak pernah kosong walau dashboard butuh token.
 */
@Composable
fun UsageSheet(
    state: ChatUiState,
    onDismiss: () -> Unit,
    onRefresh: () -> Unit,
    onReset: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val colors = HiHuTheme.colors
    val usage: UsageStats = state.usage
    val router: RouterUsageSnapshot? = state.routerUsage
    val live = router != null && router.supported && router.authenticated

    // Custom bottom sheet overlay: kartu selalu menempel di tepi bawah layar
    // (Dialog selebar penuh), tinggi 78% supaya puncaknya tidak menabrak status bar.
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.55f))
                .clickable { onDismiss() },
        ) {
            Surface(
                color = colors.surface,
                contentColor = colors.textPrimary,
                shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .fillMaxHeight(USAGE_SHEET_HEIGHT_FRACTION)
                    // Menelan sentuhan di dalam kartu agar sheet tidak menutup sendiri.
                    .clickable(enabled = false) {},
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    // Drag handle dekoratif.
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .padding(top = 8.dp, bottom = 4.dp)
                            .size(width = 40.dp, height = 4.dp)
                            .clip(CircleShape)
                            .background(colors.border),
                    )
            // ==== HEADER STICKY: judul, subjudul endpoint, tombol tutup ====
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
            ) {
                Row(verticalAlignment = Alignment.Top) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.BarChart,
                            contentDescription = null,
                            tint = colors.textPrimary,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(7.dp))
                        Text(
                            text = stringResource(R.string.usage_title),
                            style = MenuTitleTextStyle,
                            color = colors.textPrimary,
                        )
                    }
                    Spacer(modifier = Modifier.height(3.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = stringResource(R.string.usage_endpoint, state.settings.routerUrl),
                            style = MenuLabelTextStyle,
                            color = colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Box(
                            modifier = Modifier
                                .size(5.dp)
                                .clip(CircleShape)
                                .background(if (live) colors.accentSolid else colors.border),
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = when {
                                router == null -> stringResource(R.string.usage_router_loading)
                                live -> stringResource(R.string.usage_router_connected)
                                else -> stringResource(R.string.usage_router_local)
                            },
                            style = MenuLabelTextStyle,
                            color = colors.textSecondary,
                            maxLines = 1,
                        )
                    }
                }
                IconButton(onClick = onDismiss, modifier = Modifier.size(30.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.usage_close),
                        tint = colors.textPrimary,
                        modifier = Modifier.size(16.dp),
                    )
                }
                }
            }

            HorizontalDivider(color = colors.border)

            // ==== KONTEN DIGULIR: kartu sesi, total, model, pool, tombol aksi ====
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp)
                    .padding(top = 12.dp, bottom = 22.dp),
            ) {

            // Kartu ringkasan: sesi aktif (lokal) + total hari ini (9Router / lokal).
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                SummaryCard(
                    title = stringResource(R.string.usage_session_card),
                    value = stringResource(
                        R.string.usage_token_value,
                        formatCompact(usage.sessionTotal),
                    ),
                    caption = stringResource(
                        R.string.usage_session_io,
                        formatCompact(usage.sessionPrompt),
                        formatCompact(usage.sessionCompletion),
                    ),
                    modifier = Modifier.weight(1f),
                )
                SummaryCard(
                    title = stringResource(R.string.usage_daily_card),
                    value = if (live && router != null) {
                        stringResource(R.string.usage_token_value, formatCompact(router.totalTokens))
                    } else {
                        stringResource(R.string.usage_token_value, formatCompact(usage.dailyTotal))
                    },
                    caption = if (live && router != null) {
                        stringResource(
                            R.string.usage_requests_cost,
                            router.totalRequests,
                            formatCost(router.cost),
                        )
                    } else {
                        stringResource(R.string.usage_daily_requests, usage.dailyRequests)
                    },
                    modifier = Modifier.weight(1f),
                )
            }

            // Peringatan + jalan pintas bila dashboard 9Router belum terbuka.
            if (router != null && !live) {
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    color = colors.surface,
                    contentColor = colors.textPrimary,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onOpenSettings),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(11.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = null,
                            tint = colors.textSecondary,
                            modifier = Modifier.size(15.dp),
                        )
                        Spacer(modifier = Modifier.width(9.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.usage_auth_hint),
                                style = MenuLabelTextStyle,
                                color = colors.textPrimary,
                            )
                            if (router.note.isNotBlank()) {
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = router.note,
                                    style = ComboSmallTextStyle,
                                    color = colors.textSecondary,
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.usage_open_settings),
                            style = MenuLabelTextStyle,
                            color = colors.textPrimary,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            val models: List<ModelUsage> = if (live && router != null) router.models.take(5) else emptyList()
            val modelsTotal: Long = models.sumOf { it.tokens }

            Text(
                text = if (models.isNotEmpty()) {
                    stringResource(R.string.usage_model_distribution).uppercase()
                } else {
                    stringResource(R.string.usage_distribution).uppercase()
                },
                style = MenuLabelTextStyle,
                color = colors.textSecondary,
            )
            Spacer(modifier = Modifier.height(8.dp))

            Surface(
                color = colors.elevated,
                contentColor = colors.textPrimary,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(11.dp),
                    modifier = Modifier.padding(12.dp),
                ) {
                    if (models.isNotEmpty()) {
                        models.forEach { model: ModelUsage ->
                            ShareBar(
                                label = model.model,
                                tokens = model.tokens,
                                fraction = if (modelsTotal > 0L) {
                                    model.tokens.toFloat() / modelsTotal.toFloat()
                                } else {
                                    0f
                                },
                                caption = stringResource(
                                    R.string.usage_model_meta,
                                    model.provider,
                                    model.requests,
                                ),
                            )
                        }
                    } else {
                        val orderedCombos = remember(usage.perCombo) { orderedComboShares(usage) }
                        if (orderedCombos.isEmpty()) {
                            Text(
                                text = stringResource(R.string.usage_no_data),
                                style = MenuLabelTextStyle,
                                color = colors.textSecondary,
                            )
                        } else {
                            orderedCombos.forEach { entry: Pair<String, Long> ->
                                ShareBar(
                                    label = entry.first,
                                    tokens = entry.second,
                                    fraction = usage.shareOf(entry.first),
                                    caption = stringResource(R.string.usage_local_estimate),
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = stringResource(R.string.usage_pool_title).uppercase(),
                style = MenuLabelTextStyle,
                color = colors.textSecondary,
            )
            Spacer(modifier = Modifier.height(8.dp))

            Surface(
                color = colors.elevated,
                contentColor = colors.textPrimary,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(9.dp),
                    modifier = Modifier.padding(12.dp),
                ) {
                    val accounts = router?.accounts.orEmpty()
                    if (accounts.isEmpty()) {
                        Text(
                            text = stringResource(R.string.usage_pool_unavailable),
                            style = MenuLabelTextStyle,
                            color = colors.textSecondary,
                        )
                    } else {
                        accounts.forEach { account: AccountStatus ->
                            AccountRow(account = account)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                ActionButton(
                    label = stringResource(R.string.usage_refresh),
                    icon = Icons.Rounded.Refresh,
                    primary = true,
                    onClick = onRefresh,
                    modifier = Modifier.weight(1f),
                )
                ActionButton(
                    label = stringResource(R.string.usage_reset),
                    icon = Icons.Rounded.DeleteOutline,
                    primary = false,
                    onClick = onReset,
                    modifier = Modifier.weight(1f),
                )
            }
                }
            }
        }
    }
    }
}

/** Satu akun pool: titik status, nama, provider, kode error/cooldown, jumlah request. */
@Composable
private fun AccountRow(account: AccountStatus) {
    val colors = HiHuTheme.colors
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(if (account.healthy) colors.accentSolid else colors.border),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = account.name,
                style = MenuTextStyle,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(1.dp))
            Text(
                text = if (account.requests > 0) {
                    stringResource(
                        R.string.usage_account_meta,
                        account.provider,
                        account.requests,
                    )
                } else {
                    account.provider
                },
                style = ComboSmallTextStyle,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = when {
                !account.enabled -> stringResource(R.string.usage_status_off)
                account.healthy -> stringResource(R.string.usage_status_active)
                account.errorCode.isNotBlank() -> stringResource(
                    R.string.usage_status_error,
                    account.errorCode,
                    account.backoffLevel,
                )
                else -> stringResource(R.string.usage_status_cooling)
            },
            style = MenuLabelTextStyle,
            color = if (account.healthy) colors.textPrimary else colors.textSecondary,
            maxLines = 1,
        )
    }
}

@Composable
private fun SummaryCard(
    title: String,
    value: String,
    caption: String,
    modifier: Modifier = Modifier,
) {
    val colors = HiHuTheme.colors
    Surface(
        color = colors.elevated,
        contentColor = colors.textPrimary,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, colors.border),
        modifier = modifier,
    ) {
        Column(modifier = Modifier.padding(11.dp)) {
            Text(
                text = title.uppercase(),
                style = MenuLabelTextStyle,
                color = colors.textSecondary,
                maxLines = 1,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = value,
                style = ComboTextStyle,
                color = colors.textPrimary,
                maxLines = 1,
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = caption,
                style = MenuLabelTextStyle,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ShareBar(
    label: String,
    tokens: Long,
    fraction: Float,
    caption: String,
) {
    val colors = HiHuTheme.colors
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = label,
                style = ComboTextStyle,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = stringResource(
                    R.string.usage_share_label,
                    formatCount(tokens),
                    formatPercent(fraction),
                ),
                style = MenuLabelTextStyle,
                color = colors.textSecondary,
                maxLines = 1,
            )
        }
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = caption,
            style = ComboSmallTextStyle,
            color = colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(5.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(7.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(colors.background),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction.coerceIn(0f, 1f))
                    .height(7.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(colors.accentSolid),
            )
        }
    }
}

@Composable
private fun ActionButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    primary: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = HiHuTheme.colors
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(11.dp),
        color = if (primary) colors.accentSolid else colors.elevated,
        contentColor = if (primary) colors.accentOnSolid else colors.textPrimary,
        border = if (primary) null else BorderStroke(1.dp, colors.border),
        modifier = modifier,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.padding(vertical = 11.dp, horizontal = 6.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (primary) colors.accentOnSolid else colors.textSecondary,
                modifier = Modifier.size(14.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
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

/** Tinggi maksimal sheet: 78% layar, rata bawah, menyisakan ruang top navbar. */
private const val USAGE_SHEET_HEIGHT_FRACTION: Float = 0.78f

/** Urutkan combo dari porsi terbesar; maksimal 5 baris agar sheet tetap ringkas. */
private fun orderedComboShares(usage: UsageStats): List<Pair<String, Long>> =
    usage.perCombo.entries
        .sortedByDescending { entry -> entry.value }
        .take(5)
        .map { entry -> entry.key to entry.value }