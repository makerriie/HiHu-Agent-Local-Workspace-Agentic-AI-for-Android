package com.local.hihuagent.ui

import java.text.NumberFormat
import java.util.Locale

private val grouping: NumberFormat = NumberFormat.getIntegerInstance(Locale("id", "ID"))

/** Angka dengan pemisah ribuan gaya Indonesia (14.820). */
fun formatCount(value: Long): String = grouping.format(value)

/** Angka token ringkas untuk chip navbar (14.8K tok). */
fun formatTokens(value: Long): String = when {
    value >= 1_000_000L -> String.format(Locale.US, "%.1fM tok", value / 1_000_000.0)
    value >= 1_000L -> String.format(Locale.US, "%.1fK tok", value / 1_000.0)
    else -> "$value tok"
}

/** Persentase bulat untuk progress bar distribusi combo. */
fun formatPercent(fraction: Float): String = "${(fraction * 100f).toInt()}%"

/** Angka besar versi ringkas untuk kartu statistik (65,3 jt / 640 rb). */
fun formatCompact(value: Long): String = when {
    value >= 1_000_000_000L -> String.format(Locale.US, "%.1f M", value / 1_000_000_000.0)
    value >= 1_000_000L -> String.format(Locale.US, "%.1f jt", value / 1_000_000.0)
    value >= 1_000L -> String.format(Locale.US, "%.1f rb", value / 1_000.0)
    else -> value.toString()
}

/** Estimasi biaya dari 9Router (totalCost), dua desimal dolar. */
fun formatCost(value: Double): String =
    if (value <= 0.0) "$0.00" else String.format(Locale.US, "$%.2f", value)