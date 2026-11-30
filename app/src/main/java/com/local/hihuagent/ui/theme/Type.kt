package com.local.hihuagent.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.local.hihuagent.R

/**
 * Empat peran tipografi (semua font dibundel di res/font, tanpa unduh runtime):
 *  - Lora 700 Italic  -> nama merek "HiHu Agent"
 *  - Lora 400 Regular -> pemilih combo, item dropdown, footer combo/token
 *  - Poppins 400      -> drawer, panel monitor proses, pengaturan, bottom sheet usage
 *  - Roboto 400       -> isi pesan chat, "Processing...", quick prompt, input box
 */
val LoraFamily = FontFamily(
    Font(R.font.lora_regular, FontWeight.Normal, FontStyle.Normal),
    Font(R.font.lora_bold_italic, FontWeight.Bold, FontStyle.Italic),
)

val PoppinsFamily = FontFamily(
    Font(R.font.poppins_regular, FontWeight.Normal, FontStyle.Normal),
)

val RobotoFamily = FontFamily(
    Font(R.font.roboto_regular, FontWeight.Normal, FontStyle.Normal),
)

val MonoFamily = FontFamily.Monospace

/** Nama merek: Lora 700 Italic. */
val BrandTextStyle = TextStyle(
    fontFamily = LoraFamily,
    fontWeight = FontWeight.Bold,
    fontStyle = FontStyle.Italic,
    fontSize = 14.sp,
    lineHeight = 18.sp,
    letterSpacing = (-0.2).sp,
)

/** Nama merek ukuran besar (header modal pengaturan). */
val BrandTitleTextStyle = BrandTextStyle.copy(fontSize = 18.sp, lineHeight = 23.sp)

/** Nama merek ukuran chip kecil (banner sesi lokal, header bubble). */
val BrandChipTextStyle = BrandTextStyle.copy(fontSize = 11.sp, lineHeight = 14.sp)

/** Combo & footer token: Lora 400 Regular. */
val ComboTextStyle = TextStyle(
    fontFamily = LoraFamily,
    fontWeight = FontWeight.Normal,
    fontStyle = FontStyle.Normal,
    fontSize = 12.5.sp,
    lineHeight = 17.sp,
)

val ComboSmallTextStyle = ComboTextStyle.copy(fontSize = 11.sp, lineHeight = 15.sp)

/** Seluruh menu (drawer, pengaturan, usage): Poppins 400. */
val MenuTextStyle = TextStyle(
    fontFamily = PoppinsFamily,
    fontWeight = FontWeight.Normal,
    fontSize = 12.5.sp,
    lineHeight = 18.sp,
)

val MenuLabelTextStyle = MenuTextStyle.copy(fontSize = 11.sp, lineHeight = 15.sp)

val MenuTitleTextStyle = MenuTextStyle.copy(fontSize = 14.sp, lineHeight = 19.sp)

/** Isi pesan chat, status "Processing...", quick prompt, input: Roboto 400. */
val ChatTextStyle = TextStyle(
    fontFamily = RobotoFamily,
    fontWeight = FontWeight.Normal,
    fontSize = 13.5.sp,
    lineHeight = 21.sp,
)

val ChatMetaTextStyle = ChatTextStyle.copy(fontSize = 11.sp, lineHeight = 15.sp)

val ChatInputTextStyle = ChatTextStyle.copy(fontSize = 13.5.sp, lineHeight = 19.sp)

/** Blok kode: monospace. */
val CodeTextStyle = TextStyle(
    fontFamily = MonoFamily,
    fontWeight = FontWeight.Normal,
    fontSize = 12.sp,
    lineHeight = 17.sp,
)

/** Tipografi default Material3 memakai Poppins agar seluruh teks menu konsisten. */
val HiHuTypography = Typography(
    titleLarge = TextStyle(
        fontFamily = LoraFamily,
        fontWeight = FontWeight.Bold,
        fontStyle = FontStyle.Italic,
        fontSize = 20.sp,
        lineHeight = 26.sp,
    ),
    titleMedium = MenuTitleTextStyle,
    titleSmall = TextStyle(
        fontFamily = PoppinsFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp,
    ),
    bodyLarge = ChatTextStyle,
    bodyMedium = MenuTextStyle,
    bodySmall = MenuTextStyle.copy(fontSize = 12.sp, lineHeight = 17.sp),
    labelLarge = MenuTextStyle,
    labelMedium = MenuLabelTextStyle,
    labelSmall = MenuLabelTextStyle.copy(fontSize = 10.5.sp, lineHeight = 14.sp),
)