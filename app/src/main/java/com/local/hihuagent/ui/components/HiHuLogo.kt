package com.local.hihuagent.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.local.hihuagent.ui.theme.HiHuTheme

/**
 * Ikon vektor huruf "H" monokrom untuk merek HiHu Agent.
 * Digambar langsung di Canvas supaya tidak bergantung pada aset bitmap
 * dan tetap tajam di semua kerapatan layar.
 */
@Composable
fun HiHuMark(
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
    corner: Dp = 6.dp,
    background: Color = HiHuTheme.colors.accentSolid,
    foreground: Color = HiHuTheme.colors.accentOnSolid,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(corner))
            .background(background),
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(size * 0.2f)) {
            val stroke = this.size.minDimension * 0.19f
            val left = this.size.width * 0.12f
            val right = this.size.width * 0.88f
            val top = this.size.height * 0.08f
            val bottom = this.size.height * 0.92f
            val middle = this.size.height / 2f

            drawLine(foreground, Offset(left, top), Offset(left, bottom), stroke, StrokeCap.Round)
            drawLine(foreground, Offset(right, top), Offset(right, bottom), stroke, StrokeCap.Round)
            drawLine(foreground, Offset(left, middle), Offset(right, middle), stroke, StrokeCap.Round)
        }
    }
}

/** Ikon H tanpa kotak latar (untuk tombol ikon kecil). */
@Composable
fun HiHuGlyph(
    modifier: Modifier = Modifier,
    size: Dp = 16.dp,
    tint: Color = HiHuTheme.colors.textPrimary,
) {
    Canvas(modifier = modifier.size(size)) {
        val stroke = this.size.minDimension * 0.19f
        val left = this.size.width * 0.16f
        val right = this.size.width * 0.84f
        val top = this.size.height * 0.1f
        val bottom = this.size.height * 0.9f
        val middle = this.size.height / 2f
        drawLine(tint, Offset(left, top), Offset(left, bottom), stroke, StrokeCap.Round)
        drawLine(tint, Offset(right, top), Offset(right, bottom), stroke, StrokeCap.Round)
        drawLine(tint, Offset(left, middle), Offset(right, middle), stroke, StrokeCap.Round)
    }
}