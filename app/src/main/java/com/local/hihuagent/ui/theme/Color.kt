package com.local.hihuagent.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/**
 * Palet monokromatik terkunci: satu keluarga abu-abu, tanpa hijau/merah/biru/ungu.
 * Nilai hex mengikuti referensi desain pvhihuagent.html (dark & light).
 */
@Immutable
data class HiHuColors(
    /** Latar paling luar (belakang layar pada perangkat besar). */
    val viewport: Color,
    /** Latar utama aplikasi & top navbar. */
    val background: Color,
    /** Permukaan bubble AI, kartu, sheet, drawer. */
    val surface: Color,
    /** Permukaan naik satu tingkat (header dropdown, chip aktif). */
    val elevated: Color,
    /** Bubble pesan user. */
    val userBubble: Color,
    /** Garis tepi tipis di semua kartu & bubble. */
    val border: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    /** Aksen solid untuk tombol utama / titik status aktif. */
    val accentSolid: Color,
    /** Teks di atas aksen solid. */
    val accentOnSolid: Color,
    /** Latar blok kode. */
    val codeSurface: Color,
    val scrim: Color,
) {
    /** Skala kontras monokrom untuk indikator status, dot, dan progress bar. */
    val inkStrong: Color get() = accentSolid
    val inkMedium: Color get() = textSecondary
    val inkFaint: Color get() = border
    val inkHollow: Color get() = border
}

val HiHuDarkColors = HiHuColors(
    viewport = Color(0xFF070708),
    background = Color(0xFF0F0F10),
    surface = Color(0xFF1C1C1E),
    elevated = Color(0xFF232326),
    userBubble = Color(0xFF262629),
    border = Color(0xFF2E2E32),
    textPrimary = Color(0xFFF2F2F3),
    textSecondary = Color(0xFF8E8E93),
    accentSolid = Color(0xFFE5E5EA),
    accentOnSolid = Color(0xFF111112),
    codeSurface = Color(0xFF171718),
    scrim = Color(0xCC000000),
)

val HiHuLightColors = HiHuColors(
    viewport = Color(0xFFE4E4E7),
    background = Color(0xFFFAFAFA),
    surface = Color(0xFFF0F0F2),
    elevated = Color(0xFFE4E4E7),
    userBubble = Color(0xFFE4E4E7),
    border = Color(0xFFD4D4D8),
    textPrimary = Color(0xFF141415),
    textSecondary = Color(0xFF636366),
    accentSolid = Color(0xFF1C1C1E),
    accentOnSolid = Color(0xFFFAFAFA),
    codeSurface = Color(0xFFEAEAEC),
    scrim = Color(0x99000000),
)