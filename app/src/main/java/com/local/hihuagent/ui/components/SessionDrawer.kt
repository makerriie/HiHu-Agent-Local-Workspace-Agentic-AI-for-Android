package com.local.hihuagent.ui.components

import android.text.format.DateUtils
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.local.hihuagent.R
import com.local.hihuagent.data.model.ChatUiState
import com.local.hihuagent.data.model.SessionSummary
import com.local.hihuagent.data.model.isBusy
import com.local.hihuagent.ui.theme.BrandTextStyle
import com.local.hihuagent.ui.theme.HiHuTheme
import com.local.hihuagent.ui.theme.MenuLabelTextStyle
import com.local.hihuagent.ui.theme.MenuTextStyle

/**
 * Navigation Drawer tiga bagian:
 *  - atas   : header merek + tombol [X] + tombol "+ Chat Baru";
 *  - tengah : daftar sesi tersimpan (weight(1f), bisa digulir);
 *  - bawah  : kartu ACTIVE PROCESS MONITOR ringkas yang menempel tepat di atas
 *             tombol Stop / Abort, lalu akses Usage Monitor dan Pengaturan.
 */
@Composable
fun SessionDrawer(
    state: ChatUiState,
    onNewChat: () -> Unit,
    onSelectSession: (Long) -> Unit,
    onDeleteSession: (Long) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenUsage: () -> Unit,
    onClose: () -> Unit,
    onStopAgent: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = HiHuTheme.colors

    ModalDrawerSheet(
        modifier = modifier,
        drawerContainerColor = colors.surface,
        drawerContentColor = colors.textPrimary,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp),
        ) {
            Spacer(modifier = Modifier.height(10.dp))

            // ==== ATAS: header merek + tombol tutup ====
            Row(verticalAlignment = Alignment.CenterVertically) {
                HiHuMark(size = 30.dp, corner = 9.dp)
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.app_name),
                        style = BrandTextStyle,
                        color = colors.textPrimary,
                        maxLines = 1,
                    )
                    Text(
                        text = stringResource(R.string.brand_gateway),
                        style = MenuLabelTextStyle,
                        color = colors.textSecondary,
                        maxLines = 1,
                    )
                }
                IconButton(onClick = onClose) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.drawer_close),
                        tint = colors.textSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            HorizontalDivider(color = colors.border)
            Spacer(modifier = Modifier.height(12.dp))

            Surface(
                onClick = onNewChat,
                color = colors.accentSolid,
                contentColor = colors.accentOnSolid,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        tint = colors.accentOnSolid,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(9.dp))
                    Text(
                        text = stringResource(R.string.drawer_action_new_chat),
                        style = MenuTextStyle,
                        color = colors.accentOnSolid,
                        maxLines = 1,
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // ==== TENGAH: daftar sesi tersimpan (mengisi sisa tinggi drawer) ====
            Text(
                text = stringResource(R.string.drawer_sessions_title).uppercase(),
                style = MenuLabelTextStyle,
                color = colors.textSecondary,
                maxLines = 1,
                modifier = Modifier.padding(start = 2.dp, bottom = 6.dp),
            )

            if (state.sessions.isEmpty()) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                ) {
                    Text(
                        text = stringResource(R.string.drawer_sessions_empty),
                        style = MenuLabelTextStyle,
                        color = colors.textSecondary,
                    )
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                ) {
                    items(items = state.sessions, key = { session -> session.id }) { session ->
                        SessionRowItem(
                            session = session,
                            selected = session.id == state.currentSessionId,
                            onClick = { onSelectSession(session.id) },
                            onDelete = { onDeleteSession(session.id) },
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // ==== BAWAH (fixed): monitor proses ringkas + Stop / Abort ====
            ProcessMonitorPanel(
                activity = state.activity,
                runCount = state.backgroundRuns.count { it.isActive },
                gatewayLabel = stringResource(R.string.drawer_process_gateway, state.chatEndpoint),
            )

            Spacer(modifier = Modifier.height(6.dp))

            val busy = state.activity.status.isBusy
            Surface(
                onClick = { if (busy) onStopAgent() },
                enabled = busy,
                shape = RoundedCornerShape(percent = 50),
                color = if (busy) colors.accentSolid else colors.surface,
                contentColor = if (busy) colors.accentOnSolid else colors.textSecondary,
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(vertical = 9.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Stop,
                        contentDescription = null,
                        tint = if (busy) colors.accentOnSolid else colors.textSecondary,
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(modifier = Modifier.width(7.dp))
                    Text(
                        text = stringResource(R.string.drawer_activity_stop),
                        style = MenuLabelTextStyle,
                        color = if (busy) colors.accentOnSolid else colors.textSecondary,
                        maxLines = 1,
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            HorizontalDivider(color = colors.border)

            DrawerAction(
                icon = Icons.Rounded.BarChart,
                title = stringResource(R.string.drawer_usage_monitor),
                trailing = stringResource(R.string.drawer_usage_port),
                onClick = onOpenUsage,
            )
            DrawerAction(
                icon = Icons.Rounded.Settings,
                title = stringResource(R.string.drawer_action_settings),
                trailing = "",
                onClick = onOpenSettings,
            )

            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}

@Composable
private fun DrawerAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    trailing: String,
    onClick: () -> Unit,
) {
    val colors = HiHuTheme.colors
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 9.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = colors.textSecondary,
            modifier = Modifier.size(16.dp),
        )
        Spacer(modifier = Modifier.width(9.dp))
        Text(
            text = title,
            style = MenuTextStyle,
            color = colors.textPrimary,
            maxLines = 1,
            modifier = Modifier.weight(1f),
        )
        if (trailing.isNotBlank()) {
            Text(
                text = trailing,
                style = MenuLabelTextStyle,
                color = colors.textSecondary,
                maxLines = 1,
            )
        }
    }
}

/** Satu baris sesi: judul, combo jawaban terakhir + waktu relatif, tombol hapus. */
@Composable
private fun SessionRowItem(
    session: SessionSummary,
    selected: Boolean,
    onClick: () -> Unit,
    onDelete: () -> Unit,
) {
    val colors = HiHuTheme.colors
    val meta = buildString {
        if (session.combo.isNotBlank()) append(session.combo)
        val time = relativeTime(session.updatedAt)
        if (time.isNotBlank()) {
            if (isNotEmpty()) append(" • ")
            append(time)
        }
    }

    Surface(
        color = if (selected) colors.elevated else colors.surface,
        contentColor = colors.textPrimary,
        shape = RoundedCornerShape(12.dp),
        border = if (selected) BorderStroke(1.dp, colors.border) else null,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .padding(start = 10.dp)
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(if (selected) colors.accentSolid else colors.border),
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
            ) {
                Text(
                    text = session.title,
                    style = MenuTextStyle,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (meta.isNotBlank()) {
                    Spacer(modifier = Modifier.height(1.dp))
                    Text(
                        text = meta,
                        style = MenuLabelTextStyle,
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier.size(32.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = stringResource(R.string.drawer_session_delete),
                    tint = colors.textSecondary,
                    modifier = Modifier.size(15.dp),
                )
            }
        }
    }
}

private fun relativeTime(timestamp: Long): String {
    if (timestamp <= 0L) return ""
    return DateUtils.getRelativeTimeSpanString(timestamp).toString()
}