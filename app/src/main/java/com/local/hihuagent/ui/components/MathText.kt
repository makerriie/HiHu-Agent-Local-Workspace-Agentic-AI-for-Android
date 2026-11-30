package com.local.hihuagent.ui.components

import android.annotation.SuppressLint
import android.view.View
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.local.hihuagent.ui.theme.HiHuTheme

/**
 * Satu potongan teks hasil pemisahan hybrid:
 *  - [Plain]   -> dirender `Text` Compose (ringan, ikut gulir chat);
 *  - [Formula] -> dirender WebView KaTeX kecil khusus ekspresi itu saja.
 */
sealed interface MathSegment {
    data class Plain(val text: String) : MathSegment
    data class Formula(val latex: String, val display: Boolean) : MathSegment
}

/** Skala font isi WebView KaTeX; kecil agar menyatu dengan bubble chat. */
private const val MATH_BODY_FONT_PX = 13.5f

/**
 * Pecah teks menjadi potongan narasi + rumus. Hanya potongan rumus yang
 * memakai WebView; paragraf narasi tetap `Text` Compose supaya gulir daftar
 * pesan tetap ringan dan tidak ada satu WebView besar per jawaban.
 */
fun splitMathSegments(source: String): List<MathSegment> {
    val normalized = source.replace("\r\n", "\n")
    if (normalized.isEmpty()) return emptyList()

    val out = mutableListOf<MathSegment>()
    val plain = StringBuilder()
    var index = 0

    fun flushPlain() {
        if (plain.isNotEmpty()) {
            out += MathSegment.Plain(plain.toString())
            plain.setLength(0)
        }
    }

    while (index < normalized.length) {
        if (normalized.startsWith("$$", index)) {
            val end = normalized.indexOf("$$", index + 2)
            val inner = if (end > index + 2) normalized.substring(index + 2, end) else ""
            if (end > index + 2 && inner.isNotBlank()) {
                flushPlain()
                out += MathSegment.Formula(inner.trim(), display = true)
                index = end + 2
                continue
            }
        }

        val character = normalized[index]
        if (character == '$' &&
            index + 1 < normalized.length &&
            !normalized[index + 1].isWhitespace() &&
            normalized[index + 1] != '$'
        ) {
            val end = findInlineMathEnd(normalized, index + 1)
            if (end > index + 1) {
                flushPlain()
                out += MathSegment.Formula(
                    normalized.substring(index + 1, end).trim(),
                    display = false,
                )
                index = end + 1
                continue
            }
        }

        plain.append(character)
        index += 1
    }

    flushPlain()
    return out
}

/** Ada tidaknya rumus LaTeX di dalam teks. */
fun containsMath(source: String): Boolean =
    splitMathSegments(source).any { segment -> segment is MathSegment.Formula }

/**
 * Renderer satu ekspresi LaTeX memakai KaTeX offline (`assets/katex/`).
 * WebView-nya kecil, transparan, tanpa scroll internal, dan fontnya diskalakan
 * 13.5px agar tidak lagi tampak raksasa.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun MathText(
    latex: String,
    modifier: Modifier = Modifier,
    display: Boolean = false,
    textColor: Color = HiHuTheme.colors.textPrimary,
    background: Color = HiHuTheme.colors.surface,
) {
    val html = remember(latex, display, textColor, background) {
        buildMathHtml(
            latex = latex,
            display = display,
            textColor = textColor,
            background = background,
        )
    }

    // Tinggi dinamis: diukur dari dokumen WebView setelah KaTeX selesai merender.
    var heightDp by remember(latex, display) { mutableStateOf(MIN_HEIGHT_DP) }

    AndroidView(
        modifier = modifier
            .fillMaxWidth()
            .height(heightDp.dp),
        factory = { context ->
            WebView(context).apply {
                setBackgroundColor(android.graphics.Color.TRANSPARENT)
                setLayerType(View.LAYER_TYPE_SOFTWARE, null)
                isVerticalScrollBarEnabled = false
                isHorizontalScrollBarEnabled = false
                isNestedScrollingEnabled = false
                overScrollMode = View.OVER_SCROLL_NEVER
                isFocusable = false
                settings.javaScriptEnabled = true
                settings.allowFileAccess = true
                settings.useWideViewPort = true
                settings.loadWithOverviewMode = false
                settings.textZoom = 100
                settings.domStorageEnabled = false
                webViewClient = object : WebViewClient() {
                    override fun onPageFinished(view: WebView, url: String?) {
                        // Dua kali ukur: sesudah parse KaTeX, lalu sesudah font lokal siap.
                        view.postDelayed({ measureHeight(view) { heightDp = it } }, 60L)
                        view.postDelayed({ measureHeight(view) { heightDp = it } }, 320L)
                    }
                }
                tag = html
                loadMathHtml(this, html)
            }
        },
        update = { view ->
            if (view.tag != html) {
                view.tag = html
                loadMathHtml(view, html)
            }
        },
        onRelease = { view ->
            runCatching {
                view.stopLoading()
                view.loadUrl("about:blank")
                view.destroy()
            }
        },
    )
}

private const val MIN_HEIGHT_DP = 20

private fun loadMathHtml(view: WebView, html: String) {
    view.loadDataWithBaseURL(ASSET_BASE_URL, html, "text/html", "utf-8", null)
}

private fun measureHeight(view: WebView, onMeasured: (Int) -> Unit) {
    runCatching {
        view.evaluateJavascript(
            "(function(){var b=document.body;if(!b)return 0;" +
                "return Math.ceil(Math.max(b.scrollHeight,b.getBoundingClientRect().height));})()"
        ) { raw: String? ->
            val cssPixels = raw?.trim()?.trim('"')?.toDoubleOrNull()
            if (cssPixels != null && cssPixels > 0.0) {
                onMeasured(cssPixels.toInt().coerceIn(MIN_HEIGHT_DP, 6000))
            }
        }
    }
}

/** Base URL file:///android_asset/katex/ supaya katex.min.css & fontnya terpakai. */
private const val ASSET_BASE_URL = "file:///android_asset/katex/"

/**
 * Bangun dokumen HTML untuk SATU ekspresi saja (bukan seluruh paragraf).
 * Viewport dikunci `maximum-scale=1.0`, body 13.5px, dan .katex 1.05em supaya
 * huruf rumus tidak lagi raksasa.
 */
private fun buildMathHtml(
    latex: String,
    display: Boolean,
    textColor: Color,
    background: Color,
): String {
    val textHex = hexOf(textColor)
    val backgroundHex = hexOf(background)
    return buildString {
        append("<!DOCTYPE html><html><head>")
        append("<meta charset=\"utf-8\">")
        append(
            "<meta name=\"viewport\" " +
                "content=\"width=device-width, initial-scale=1.0, maximum-scale=1.0\">"
        )
        append("<link rel=\"stylesheet\" href=\"katex.min.css\">")
        append("<style>")
        append("html,body{margin:0;padding:0;background:transparent;}")
        append("body{color:").append(textHex).append(';')
        append("background:").append(backgroundHex).append(';')
        append("font-size:").append(MATH_BODY_FONT_PX).append("px;")
        append("line-height:1.4;margin:0;padding:2px 0;")
        append("font-family:Roboto,sans-serif;")
        append("word-wrap:break-word;overflow-wrap:anywhere;}")
        append(".katex{color:").append(textHex).append(";font-size:1.05em !important;}")
        append(".katex-display{margin:2px 0;overflow:hidden;}")
        append(".math-display{text-align:center;}")
        append("</style>")
        append("</head><body>")
        append("<div id=\"m\"></div>")
        append("<script src=\"katex.min.js\"></script>")
        append("<script>")
        append("try{katex.render(")
        append(jsString(latex))
        append(",document.getElementById('m'),{displayMode:")
        append(if (display) "true" else "false")
        append(",throwOnError:false,strict:false,output:'html'});}")
        append("catch(e){document.getElementById('m').textContent=")
        append(jsString(latex))
        append(";}")
        append("</script></body></html>")
    }
}

/** String literal JS yang aman untuk LaTeX (backslash, kutip, dan tag HTML). */
private fun jsString(raw: String): String {
    val out = StringBuilder(raw.length + 8)
    out.append('\'')
    raw.forEach { character ->
        when (character) {
            '\\' -> out.append("\\\\")
            '\'' -> out.append("\\'")
            '\n' -> out.append("\\n")
            '\r' -> Unit
            '<' -> out.append("\\x3C")
            '>' -> out.append("\\x3E")
            '&' -> out.append("\\x26")
            else -> out.append(character)
        }
    }
    out.append('\'')
    return out.toString()
}

/**
 * Cari `$` penutup yang wajar: tidak melewati baris, tidak diawali/diakhiri
 * spasi, panjang wajar, dan `\$` diperlakukan sebagai dolar literal — sehingga
 * harga seperti "$5.00 dan $10.00" tidak salah dianggap rumus.
 */
private fun findInlineMathEnd(source: String, from: Int): Int {
    var index = from
    while (index < source.length) {
        val character = source[index]
        if (character == '\n') return -1
        if (character == '\\' && index + 1 < source.length) {
            index += 2
            continue
        }
        if (character == '$') {
            if (source[index - 1].isWhitespace()) return -1
            if (index - from > MAX_INLINE_MATH_CHARS) return -1
            val inner = source.substring(from, index)
            if (inner.isBlank() || !inner.any { !it.isLetterOrDigit() }) return -1
            return index
        }
        index += 1
    }
    return -1
}

private const val MAX_INLINE_MATH_CHARS = 400

private fun hexOf(color: Color): String {
    val argb = color.toArgb()
    val rgb = argb and 0x00FFFFFF
    return "#" + Integer.toHexString(rgb).padStart(6, '0')
}