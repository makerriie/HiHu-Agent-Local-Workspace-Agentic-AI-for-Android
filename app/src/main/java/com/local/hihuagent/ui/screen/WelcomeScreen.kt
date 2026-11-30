package com.local.hihuagent.ui.screen

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.School
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.local.hihuagent.R
import com.local.hihuagent.ui.components.HiHuGlyph
import com.local.hihuagent.ui.theme.BrandTitleTextStyle
import com.local.hihuagent.ui.theme.HiHuTheme
import com.local.hihuagent.ui.theme.MenuLabelTextStyle
import com.local.hihuagent.ui.theme.MenuTextStyle

/**
 * Welcome Screen ala Claude: watermark ikon vektor "H" yang sangat samar,
 * sapaan tiga baris dengan nama merek Lora 700 Italic + username pengguna,
 * dan empat tombol shortcut terpusat (2 baris / FlowRow).
 *
 * Ditampilkan hanya saat sesi aktif belum punya pesan; pemanggil membungkusnya
 * dengan AnimatedVisibility agar hilang halus saat pesan pertama dikirim.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WelcomeScreen(
    username: String,
    onQuotaShortcut: () -> Unit,
    onCodeShortcut: () -> Unit,
    onLearnShortcut: () -> Unit,
    onProjectShortcut: () -> Unit,
    modifier: Modifier = Modifier,
    isDarkTheme: Boolean = true,
) {
    val colors = HiHuTheme.colors
    val watermarkAlpha = if (isDarkTheme) 0.05f else 0.06f

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        // Watermark: ikon vektor merek (bukan ikon launcher), sangat samar.
        HiHuGlyph(
            size = 200.dp,
            tint = colors.textPrimary,
            modifier = Modifier.alpha(watermarkAlpha),
        )

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = stringResource(R.string.welcome_line_one),
                style = MenuLabelTextStyle.copy(fontSize = 12.sp),
                color = colors.textSecondary,
                textAlign = TextAlign.Center,
            )

            Spacer(modifier = Modifier.height(6.dp))

            // "HiHu Agent," memakai Lora 700 Italic; username memakai Roboto 400.
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.app_name) + ",",
                    style = BrandTitleTextStyle.copy(fontSize = 22.sp),
                    color = colors.textPrimary,
                    textAlign = TextAlign.Center,
                )
                Spacer(modifier = Modifier.width(7.dp))
                Text(
                    text = username,
                    style = MenuTextStyle.copy(fontSize = 18.sp),
                    color = colors.textPrimary,
                    maxLines = 1,
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = stringResource(R.string.welcome_line_three),
                style = MenuLabelTextStyle.copy(fontSize = 12.sp),
                color = colors.textSecondary,
                textAlign = TextAlign.Center,
            )

            Spacer(modifier = Modifier.height(22.dp))

            FlowRow(
                maxItemsInEachRow = 2,
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                WelcomeShortcut(
                    icon = Icons.Rounded.Analytics,
                    label = stringResource(R.string.welcome_shortcut_quota),
                    onClick = onQuotaShortcut,
                )
                WelcomeShortcut(
                    icon = Icons.Rounded.Code,
                    label = stringResource(R.string.welcome_shortcut_code),
                    onClick = onCodeShortcut,
                )
                WelcomeShortcut(
                    icon = Icons.Rounded.School,
                    label = stringResource(R.string.welcome_shortcut_learn),
                    onClick = onLearnShortcut,
                )
                WelcomeShortcut(
                    icon = Icons.Rounded.FolderOpen,
                    label = stringResource(R.string.welcome_shortcut_project),
                    onClick = onProjectShortcut,
                )
            }
        }
    }
}

@Composable
private fun WelcomeShortcut(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    val colors = HiHuTheme.colors
    Surface(
        onClick = onClick,
        color = colors.surface,
        contentColor = colors.textPrimary,
        shape = RoundedCornerShape(percent = 50),
        border = BorderStroke(1.dp, colors.border),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 9.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = colors.textSecondary,
                modifier = Modifier.size(15.dp),
            )
            Spacer(modifier = Modifier.width(7.dp))
            Text(
                text = label,
                style = MenuLabelTextStyle,
                color = colors.textPrimary,
                maxLines = 1,
            )
        }
    }
}