package com.local.hihuagent.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.local.hihuagent.R
import com.local.hihuagent.data.model.AgentActivity
import com.local.hihuagent.data.model.isBusy
import com.local.hihuagent.ui.theme.HiHuTheme
import com.local.hihuagent.ui.theme.MenuLabelTextStyle
import com.local.hihuagent.ui.theme.MenuTextStyle

/**
 * Kartu ACTIVE PROCESS MONITOR versi ringkas/padat: dua baris teks + progress
 * tipis, tanpa ruang kosong besar. Diletakkan tetap di bagian bawah Navigation
 * Drawer, tepat di atas tombol Stop / Abort.
 */
@Composable
fun ProcessMonitorPanel(
    activity: AgentActivity,
    runCount: Int,
    gatewayLabel: String,
    modifier: Modifier = Modifier,
) {
    val colors = HiHuTheme.colors
    val busy = activity.status.isBusy

    val transition = rememberInfiniteTransition(label = "process-pulse")
    val pulse: Float by transition.animateFloat(
        initialValue = 1f,
        targetValue = 0.25f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "process-pulse-alpha",
    )

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = colors.background,
        contentColor = colors.textPrimary,
        border = BorderStroke(1.dp, colors.border),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.drawer_process_title).uppercase(),
                    style = MenuLabelTextStyle,
                    color = colors.textSecondary,
                    maxLines = 1,
                    modifier = Modifier.weight(1f),
                )
                Surface(
                    shape = RoundedCornerShape(5.dp),
                    color = colors.surface,
                    contentColor = colors.textPrimary,
                    border = BorderStroke(1.dp, colors.border),
                ) {
                    Text(
                        text = stringResource(
                            if (busy) {
                                R.string.drawer_process_badge_active
                            } else {
                                R.string.drawer_process_badge_still
                            }
                        ),
                        style = MenuLabelTextStyle,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.height(5.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .alpha(if (busy) pulse else 1f)
                        .clip(CircleShape)
                        .background(if (busy) colors.accentSolid else colors.textSecondary),
                )
                Spacer(modifier = Modifier.width(7.dp))
                Text(
                    text = if (busy) {
                        activity.currentAction.ifBlank {
                            stringResource(R.string.drawer_process_busy)
                        }
                    } else {
                        stringResource(R.string.drawer_process_idle)
                    },
                    style = MenuTextStyle,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = if (busy) {
                    stringResource(
                        R.string.drawer_process_sub_busy,
                        activity.combo.ifBlank { "-" },
                        activity.turn,
                        activity.maxTurns,
                    )
                } else if (runCount > 0) {
                    stringResource(R.string.drawer_process_sub_runs, gatewayLabel, runCount)
                } else {
                    gatewayLabel
                },
                style = MenuLabelTextStyle,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            Spacer(modifier = Modifier.height(6.dp))

            LinearProgressIndicator(
                progress = { activity.turnFraction },
                color = colors.accentSolid,
                trackColor = colors.border,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp)
                    .clip(RoundedCornerShape(2.dp)),
            )
        }
    }
}

/** Fraksi progres turn, selalu 0..1 walau maxTurns belum diketahui. */
private val AgentActivity.turnFraction: Float
    get() = if (maxTurns > 0) (turn.toFloat() / maxTurns.toFloat()).coerceIn(0f, 1f) else 0f