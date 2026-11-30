package com.local.hihuagent.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.local.hihuagent.R
import com.local.hihuagent.data.model.ComboModel
import com.local.hihuagent.ui.formatTokens
import com.local.hihuagent.ui.theme.ComboTextStyle
import com.local.hihuagent.ui.theme.HiHuTheme
import com.local.hihuagent.ui.theme.MenuLabelTextStyle
import com.local.hihuagent.ui.theme.MenuTextStyle

/** Combo utama yang selalu dipin di atas daftar dropdown. */
private val PINNED_COMBOS = listOf("c-daily", "c-ide", "c-deepthink", "c-execute")

/**
 * Top navbar solid (menempel ke tepi atas lewat statusBarsPadding):
 * menu drawer, pill pemilih combo, toggle tema, chip token yang bisa diketuk,
 * dan tombol pengaturan yang selalu tampak.
 */
@Composable
fun HiHuTopBar(
    comboLabel: String,
    combos: List<ComboModel>,
    isLoadingCombos: Boolean,
    isDarkTheme: Boolean,
    sessionTokens: Long,
    onMenuClick: () -> Unit,
    onRefreshCombos: () -> Unit,
    onSelectCombo: (String) -> Unit,
    onToggleTheme: () -> Unit,
    onOpenUsage: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = HiHuTheme.colors

    Surface(
        color = colors.background,
        contentColor = colors.textPrimary,
        modifier = modifier.fillMaxWidth(),
    ) {
        // Padding status bar diterapkan DI DALAM Surface: dengan begitu latar solid
        // ikut menutupi area jam & baterai, dan isi chat tidak pernah menembusnya.
        Column(modifier = Modifier.statusBarsPadding()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 4.dp, end = 8.dp, top = 4.dp, bottom = 6.dp),
            ) {
                IconButton(onClick = onMenuClick) {
                    Icon(
                        imageVector = Icons.Rounded.Menu,
                        contentDescription = stringResource(R.string.top_bar_menu),
                        tint = colors.textPrimary,
                    )
                }

                ComboPill(
                    comboLabel = comboLabel,
                    combos = combos,
                    isLoadingCombos = isLoadingCombos,
                    onRefreshCombos = onRefreshCombos,
                    onSelectCombo = onSelectCombo,
                    onOpenSettings = onOpenSettings,
                    onOpenUsage = onOpenUsage,
                )

                Spacer(modifier = Modifier.weight(1f))

                IconButton(onClick = onToggleTheme) {
                    Icon(
                        imageVector = if (isDarkTheme) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                        contentDescription = stringResource(R.string.top_bar_theme_toggle),
                        tint = colors.textPrimary,
                        modifier = Modifier.size(18.dp),
                    )
                }

                Surface(
                    onClick = onOpenUsage,
                    shape = RoundedCornerShape(percent = 50),
                    color = colors.surface,
                    contentColor = colors.textPrimary,
                    border = BorderStroke(1.dp, colors.border),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.BarChart,
                            contentDescription = null,
                            tint = colors.textSecondary,
                            modifier = Modifier.size(13.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = formatTokens(sessionTokens),
                            style = MenuLabelTextStyle,
                            color = colors.textPrimary,
                            maxLines = 1,
                        )
                    }
                }

                IconButton(onClick = onOpenSettings) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = stringResource(R.string.top_bar_settings),
                        tint = colors.textPrimary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            HorizontalDivider(color = colors.border)
        }
    }
}

@Composable
private fun ComboPill(
    comboLabel: String,
    combos: List<ComboModel>,
    isLoadingCombos: Boolean,
    onRefreshCombos: () -> Unit,
    onSelectCombo: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenUsage: () -> Unit,
) {
    val colors = HiHuTheme.colors
    var expanded by remember { mutableStateOf(false) }

    val ordered: List<ComboModel> = remember(combos, comboLabel) {
        orderCombos(combos, comboLabel)
    }

    Box {
        Surface(
            onClick = { expanded = true },
            shape = RoundedCornerShape(percent = 50),
            color = colors.surface,
            contentColor = colors.textPrimary,
            border = BorderStroke(1.dp, colors.border),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(start = 10.dp, end = 8.dp, top = 7.dp, bottom = 7.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(colors.accentSolid),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = comboLabel.ifBlank {
                        if (isLoadingCombos) {
                            stringResource(R.string.top_bar_combo_loading)
                        } else {
                            stringResource(R.string.top_bar_combo_empty)
                        }
                    },
                    style = ComboTextStyle,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 108.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.Rounded.ExpandMore,
                    contentDescription = null,
                    tint = colors.textSecondary,
                    modifier = Modifier.size(14.dp),
                )
            }
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            containerColor = colors.surface,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, colors.border),
        ) {
            Column(modifier = Modifier.width(288.dp).heightIn(max = 320.dp)) {
                // Header terpin: judul + akses pengaturan yang tidak terpotong.
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colors.elevated)
                        .padding(start = 12.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                ) {
                    Text(
                        text = stringResource(R.string.top_bar_combo_list_title).uppercase(),
                        style = MenuLabelTextStyle,
                        color = colors.textSecondary,
                        maxLines = 1,
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    IconButton(
                        onClick = {
                            onRefreshCombos()
                            expanded = false
                        },
                        modifier = Modifier.size(28.dp),
                    ) {
                        if (isLoadingCombos) {
                            CircularProgressIndicator(
                                color = colors.textSecondary,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(14.dp),
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = stringResource(R.string.top_bar_refresh_combos),
                                tint = colors.textSecondary,
                                modifier = Modifier.size(15.dp),
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    Surface(
                        onClick = {
                            onOpenSettings()
                            expanded = false
                        },
                        shape = RoundedCornerShape(9.dp),
                        color = colors.accentSolid,
                        contentColor = colors.accentOnSolid,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Settings,
                                contentDescription = null,
                                tint = colors.accentOnSolid,
                                modifier = Modifier.size(13.dp),
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = stringResource(R.string.top_bar_settings),
                                style = MenuLabelTextStyle,
                                color = colors.accentOnSolid,
                                maxLines = 1,
                            )
                        }
                    }
                }

                HorizontalDivider(color = colors.border)

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 224.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    if (ordered.isEmpty()) {
                        Text(
                            text = stringResource(R.string.error_combo_empty),
                            style = MenuTextStyle,
                            color = colors.textSecondary,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        )
                    } else {
                        ordered.forEach { combo: ComboModel ->
                            ComboRow(
                                combo = combo,
                                selected = combo.displayName == comboLabel,
                                primary = combo.displayName in PINNED_COMBOS,
                                onClick = {
                                    onSelectCombo(combo.displayName)
                                    expanded = false
                                },
                            )
                        }
                    }
                }

                HorizontalDivider(color = colors.border)

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colors.elevated)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    Text(
                        text = stringResource(R.string.combo_pool_footer),
                        style = MenuLabelTextStyle,
                        color = colors.textSecondary,
                        maxLines = 1,
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    Text(
                        text = stringResource(R.string.combo_usage_link),
                        style = MenuLabelTextStyle,
                        color = colors.textPrimary,
                        modifier = Modifier.clickable {
                            expanded = false
                            onOpenUsage()
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun ComboRow(
    combo: ComboModel,
    selected: Boolean,
    primary: Boolean,
    onClick: () -> Unit,
) {
    val colors = HiHuTheme.colors
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .background(if (selected) colors.elevated else colors.surface)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 9.dp),
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(if (primary) colors.accentSolid else colors.textSecondary),
        )
        Spacer(modifier = Modifier.width(9.dp))
        Text(
            text = combo.displayName,
            style = ComboTextStyle,
            color = if (selected) colors.textPrimary else colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (selected) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = null,
                tint = colors.textPrimary,
                modifier = Modifier.size(15.dp),
            )
        }
    }
}

/** Combo utama (c-daily, c-ide, c-deepthink, c-execute) dipin di atas. */
private fun orderCombos(combos: List<ComboModel>, comboLabel: String): List<ComboModel> {
    val deduped = combos.distinctBy { it.displayName }
    val pinned = PINNED_COMBOS.mapNotNull { name -> deduped.firstOrNull { it.displayName == name } }
    val rest = deduped.filterNot { it.displayName in PINNED_COMBOS }
    val extra = if (comboLabel.isNotBlank() && deduped.none { it.displayName == comboLabel }) {
        listOf(ComboModel(id = comboLabel, label = comboLabel))
    } else {
        emptyList()
    }
    return extra + pinned + rest
}