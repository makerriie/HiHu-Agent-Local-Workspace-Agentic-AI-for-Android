package com.local.hihuagent.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.local.hihuagent.R
import com.local.hihuagent.data.model.MessageRole
import com.local.hihuagent.data.model.ToolStep
import com.local.hihuagent.data.model.UiMessage
import com.local.hihuagent.ui.formatCount
import com.local.hihuagent.ui.theme.BrandTextStyle
import com.local.hihuagent.ui.theme.ChatTextStyle
import com.local.hihuagent.ui.theme.CodeTextStyle
import com.local.hihuagent.ui.theme.ComboSmallTextStyle
import com.local.hihuagent.ui.theme.ComboTextStyle
import com.local.hihuagent.ui.theme.HiHuTheme
import com.local.hihuagent.ui.theme.MenuLabelTextStyle

/**
 * Satu item percakapan:
 * - pesan user: bubble rata kanan + chip lampiran;
 * - pesan asisten: chat bubble ber-border dengan header merek (H + "HiHu Agent"),
 *   tombol salin, isi Markdown, dan footer combo + token di dalam bubble.
 */
@Composable
fun MessageStreamItem(
    message: UiMessage,
    onCopyText: (String) -> Unit,
    onShareText: (String) -> Unit,
    onOpenUsage: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (message.role == MessageRole.USER) {
        UserMessageItem(message = message, modifier = modifier)
    } else {
        AssistantMessageItem(
            message = message,
            onCopyText = onCopyText,
            onShareText = onShareText,
            onOpenUsage = onOpenUsage,
            modifier = modifier,
        )
    }
}

// ---------------------------------------------------------------------------
// Pesan user
// ---------------------------------------------------------------------------

@Composable
private fun UserMessageItem(message: UiMessage, modifier: Modifier = Modifier) {
    val colors = HiHuTheme.colors

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.End,
    ) {
        if (message.attachments.isNotEmpty()) {
            // Lampiran menempel rata kanan tepat di atas bubble pertanyaan user.
            HistoryAttachmentColumn(
                attachments = message.attachments,
                modifier = Modifier.padding(bottom = 6.dp),
            )
        }

        if (message.text.isNotBlank()) {
            Surface(
                color = colors.userBubble,
                contentColor = colors.textPrimary,
                shape = RoundedCornerShape(
                    topStart = 18.dp,
                    topEnd = 18.dp,
                    bottomEnd = 6.dp,
                    bottomStart = 18.dp,
                ),
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier.widthIn(max = 330.dp),
            ) {
                Text(
                    text = message.text,
                    style = ChatTextStyle,
                    color = colors.textPrimary,
                    modifier = Modifier.padding(horizontal = 13.dp, vertical = 10.dp),
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Pesan asisten: chat bubble penuh
// ---------------------------------------------------------------------------

@Composable
private fun AssistantMessageItem(
    message: UiMessage,
    onCopyText: (String) -> Unit,
    onShareText: (String) -> Unit,
    onOpenUsage: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = HiHuTheme.colors
    val showFooter = message.combo.isNotBlank() || message.totalTokens > 0

    Surface(
        color = colors.surface,
        contentColor = colors.textPrimary,
        shape = RoundedCornerShape(
            topStart = 16.dp,
            topEnd = 16.dp,
            bottomEnd = 16.dp,
            bottomStart = 5.dp,
        ),
        border = BorderStroke(1.dp, colors.border),
        modifier = modifier
            .fillMaxWidth()
            .padding(end = 14.dp),
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            // Header bubble: ikon H vektor + nama merek Lora 700 Italic.
            Row(verticalAlignment = Alignment.CenterVertically) {
                HiHuMark(size = 18.dp, corner = 5.dp)
                Spacer(modifier = Modifier.width(7.dp))
                Text(
                    text = stringResource(R.string.app_name),
                    style = BrandTextStyle.copy(fontSize = 12.5.sp),
                    color = colors.textPrimary,
                    maxLines = 1,
                    modifier = Modifier.weight(1f),
                )
                if (!message.isStreaming && message.text.isNotBlank()) {
                    IconButton(
                        onClick = { onCopyText(message.text) },
                        modifier = Modifier.size(26.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ContentCopy,
                            contentDescription = stringResource(R.string.msg_copy_message),
                            tint = colors.textSecondary,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
            }

            HorizontalDivider(
                color = colors.border,
                modifier = Modifier.padding(top = 6.dp, bottom = 8.dp),
            )

            // Ringkasan alat lokal yang dipakai (monokrom, Roboto 11sp, tanpa emoji).
            if (message.localToolLog.isNotBlank()) {
                Text(
                    text = stringResource(R.string.msg_local_tools_prefix) + message.localToolLog,
                    style = ChatTextStyle.copy(fontSize = 11.sp),
                    color = colors.textSecondary,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(bottom = 7.dp),
                )
            }

            if (message.isError) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.ErrorOutline,
                        contentDescription = null,
                        tint = colors.textPrimary,
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.agent_status_error),
                        style = MenuLabelTextStyle,
                        color = colors.textSecondary,
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
            }

            if (message.toolSteps.isNotEmpty()) {
                ToolCallBadge(steps = message.toolSteps)
                Spacer(modifier = Modifier.height(8.dp))
            }

            if (message.isStreaming && message.text.isBlank()) {
                ProcessingIndicator()
            } else {
                MarkdownContent(
                    text = message.text,
                    streaming = message.isStreaming,
                    onCopyText = onCopyText,
                    onShareText = onShareText,
                )
            }

            if (showFooter) {
                HorizontalDivider(color = colors.border, modifier = Modifier.padding(top = 10.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(onClick = onOpenUsage),
                ) {
                    Text(
                        text = message.combo.ifBlank { stringResource(R.string.msg_combo_unknown) },
                        style = ComboTextStyle,
                        color = colors.textSecondary,
                        maxLines = 1,
                        modifier = Modifier.weight(1f),
                    )
                    if (message.totalTokens > 0) {
                        Text(
                            text = if (message.tokensEstimated) {
                                stringResource(
                                    R.string.msg_token_footer_est,
                                    formatCount(message.promptTokens.toLong()),
                                    formatCount(message.completionTokens.toLong()),
                                    formatCount(message.totalTokens.toLong()),
                                )
                            } else {
                                stringResource(
                                    R.string.msg_token_footer,
                                    formatCount(message.promptTokens.toLong()),
                                    formatCount(message.completionTokens.toLong()),
                                    formatCount(message.totalTokens.toLong()),
                                )
                            },
                            style = ComboSmallTextStyle,
                            color = colors.textSecondary,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

/** Indikator ringkas "Processing" dengan tiga titik monokrom. */
@Composable
fun ProcessingIndicator(modifier: Modifier = Modifier) {
    val colors = HiHuTheme.colors
    val transition = rememberInfiniteTransition(label = "processing-dots")

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.padding(vertical = 2.dp),
    ) {
        HiHuMark(size = 20.dp, corner = 6.dp)
        Spacer(modifier = Modifier.width(9.dp))
        Text(
            text = stringResource(R.string.processing_label),
            style = ChatTextStyle,
            color = colors.textPrimary,
            maxLines = 1,
        )
        Spacer(modifier = Modifier.width(7.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            repeat(3) { index ->
                val alpha by transition.animateFloat(
                    initialValue = 0.25f,
                    targetValue = 1f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(
                            durationMillis = 520,
                            delayMillis = index * 130,
                            easing = FastOutSlowInEasing,
                        ),
                        repeatMode = RepeatMode.Reverse,
                    ),
                    label = "processing-dot-$index",
                )
                Box(
                    modifier = Modifier
                        .padding(end = 4.dp)
                        .size(4.dp)
                        .alpha(alpha)
                        .clip(CircleShape)
                        .background(colors.accentSolid),
                )
            }
        }
    }
}

@Composable
private fun ToolCallBadge(steps: List<ToolStep>, modifier: Modifier = Modifier) {
    val colors = HiHuTheme.colors
    var expanded by remember { mutableStateOf(false) }

    val header = if (steps.size == 1 && steps.first().toolName.isNotBlank()) {
        stringResource(R.string.msg_tool_badge_named, steps.first().toolName)
    } else {
        stringResource(R.string.msg_tool_badge, steps.size)
    }

    Surface(
        onClick = { expanded = !expanded },
        color = colors.background,
        contentColor = colors.textPrimary,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, colors.border),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = header,
                    style = MenuLabelTextStyle,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = null,
                    tint = colors.textSecondary,
                    modifier = Modifier.size(15.dp),
                )
            }

            if (expanded) {
                Spacer(modifier = Modifier.height(6.dp))
                steps.forEach { step: ToolStep ->
                    Row(verticalAlignment = Alignment.Top) {
                        Box(
                            modifier = Modifier
                                .padding(top = 5.dp)
                                .size(5.dp)
                                .clip(CircleShape)
                                .background(colors.accentSolid),
                        )
                        Spacer(modifier = Modifier.width(7.dp))
                        Text(
                            text = step.description.ifBlank { step.toolName },
                            style = MenuLabelTextStyle,
                            color = colors.textSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(modifier = Modifier.height(3.dp))
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Renderer Markdown mandiri (tanpa library eksternal)
// ---------------------------------------------------------------------------

private sealed interface MdBlock {
    data class Paragraph(val text: String) : MdBlock
    data class Bullet(val items: List<String>) : MdBlock
    data class Code(val language: String, val code: String) : MdBlock
}

private val NUMBERED_BULLET = Regex("^\\d+[.)]\\s+")

private fun parseMarkdown(source: String): List<MdBlock> {
    val blocks = mutableListOf<MdBlock>()
    val paragraph = mutableListOf<String>()
    val bullets = mutableListOf<String>()
    val code = mutableListOf<String>()
    var inCode = false
    var language = ""

    fun flushParagraph() {
        if (paragraph.isNotEmpty()) {
            val text = paragraph.joinToString("\n").trim()
            if (text.isNotEmpty()) blocks += MdBlock.Paragraph(text)
            paragraph.clear()
        }
    }

    fun flushBullets() {
        if (bullets.isNotEmpty()) {
            blocks += MdBlock.Bullet(bullets.toList())
            bullets.clear()
        }
    }

    fun flushAll() {
        flushParagraph()
        flushBullets()
    }

    source.replace("\r\n", "\n").split('\n').forEach { rawLine ->
        val trimmed = rawLine.trimStart()
        when {
            inCode -> {
                if (trimmed.startsWith("```")) {
                    blocks += MdBlock.Code(language = language, code = code.joinToString("\n"))
                    code.clear()
                    language = ""
                    inCode = false
                } else {
                    code += rawLine
                }
            }

            trimmed.startsWith("```") -> {
                flushAll()
                language = trimmed.removePrefix("```").trim()
                inCode = true
            }

            trimmed.isBlank() -> flushAll()

            trimmed.startsWith("- ") ||
                trimmed.startsWith("* ") ||
                trimmed.startsWith("• ") -> {
                flushParagraph()
                bullets += trimmed.substring(2).trim()
            }

            trimmed.startsWith("#") -> {
                flushAll()
                paragraph += "**" + trimmed.trimStart('#').trim() + "**"
            }

            else -> {
                val numbered = NUMBERED_BULLET.find(trimmed)
                if (numbered != null) {
                    flushParagraph()
                    bullets += trimmed.substring(numbered.value.length).trim()
                } else {
                    flushBullets()
                    paragraph += rawLine.trimEnd()
                }
            }
        }
    }

    if (inCode && code.isNotEmpty()) {
        blocks += MdBlock.Code(language = language, code = code.joinToString("\n"))
    }
    flushAll()
    return blocks
}

@Composable
private fun MarkdownContent(
    text: String,
    streaming: Boolean,
    onCopyText: (String) -> Unit,
    onShareText: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = HiHuTheme.colors
    val blocks = remember(text) { parseMarkdown(text) }
    val caretText = stringResource(R.string.msg_streaming_indicator)
    val codeStyle = SpanStyle(
        fontFamily = CodeTextStyle.fontFamily,
        color = colors.textPrimary,
        background = colors.codeSurface,
    )

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        blocks.forEachIndexed { index: Int, block: MdBlock ->
            val isLast = index == blocks.lastIndex
            when (block) {
                is MdBlock.Paragraph -> {
                    val segments = remember(block.text) { splitMathSegments(block.text) }
                    val hasFormula = segments.any { segment -> segment is MathSegment.Formula }
                    if (!streaming && hasFormula) {
                        // Hybrid: narasi tetap Text Compose, hanya rumusnya WebView kecil.
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            segments.forEach { segment ->
                                when (segment) {
                                    is MathSegment.Plain -> if (segment.text.isNotBlank()) {
                                        Text(
                                            text = buildInline(
                                                source = segment.text,
                                                codeStyle = codeStyle,
                                                caretColor = colors.accentSolid,
                                                trailingCaret = null,
                                            ),
                                            style = ChatTextStyle,
                                            color = colors.textPrimary,
                                        )
                                    }

                                    is MathSegment.Formula -> MathText(
                                        latex = segment.latex,
                                        display = segment.display,
                                        textColor = colors.textPrimary,
                                        background = colors.surface,
                                    )
                                }
                            }
                        }
                    } else {
                        Text(
                            text = buildInline(
                                source = block.text,
                                codeStyle = codeStyle,
                                caretColor = colors.accentSolid,
                                trailingCaret = if (isLast && streaming) caretText else null,
                            ),
                            style = ChatTextStyle,
                            color = colors.textPrimary,
                        )
                    }
                }

                is MdBlock.Bullet -> Column(
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    block.items.forEachIndexed { itemIndex: Int, item: String ->
                        Row(verticalAlignment = Alignment.Top) {
                            Text(
                                text = "•",
                                style = ChatTextStyle,
                                color = colors.textSecondary,
                                modifier = Modifier.padding(end = 7.dp),
                            )
                            val itemSegments = remember(item) { splitMathSegments(item) }
                            val itemHasFormula = itemSegments.any { segment ->
                                segment is MathSegment.Formula
                            }
                            if (!streaming && itemHasFormula) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    itemSegments.forEach { segment ->
                                        when (segment) {
                                            is MathSegment.Plain -> if (segment.text.isNotBlank()) {
                                                Text(
                                                    text = buildInline(
                                                        source = segment.text,
                                                        codeStyle = codeStyle,
                                                        caretColor = colors.accentSolid,
                                                        trailingCaret = null,
                                                    ),
                                                    style = ChatTextStyle,
                                                    color = colors.textPrimary,
                                                )
                                            }

                                            is MathSegment.Formula -> MathText(
                                                latex = segment.latex,
                                                display = segment.display,
                                                textColor = colors.textPrimary,
                                                background = colors.surface,
                                            )
                                        }
                                    }
                                }
                            } else {
                                Text(
                                    text = buildInline(
                                        source = item,
                                        codeStyle = codeStyle,
                                        caretColor = colors.accentSolid,
                                        trailingCaret = if (isLast &&
                                            streaming &&
                                            itemIndex == block.items.lastIndex
                                        ) {
                                            caretText
                                        } else {
                                            null
                                        },
                                    ),
                                    style = ChatTextStyle,
                                    color = colors.textPrimary,
                                )
                            }
                        }
                    }
                }

                is MdBlock.Code -> CodeBlock(
                    language = block.language,
                    code = block.code,
                    onCopyText = onCopyText,
                    onShareText = onShareText,
                )
            }
        }

        if (streaming && (blocks.isEmpty() || blocks.last() is MdBlock.Code)) {
            Text(
                text = caretText,
                style = ChatTextStyle,
                color = colors.accentSolid,
            )
        }
    }
}

/**
 * Format inline: tebal, kode sebaris, dan miring.
 * Penanda bintang yang tidak berpasangan dibuang supaya tanda bintang mentah
 * tidak pernah muncul di bubble jawaban.
 */
private fun buildInline(
    source: String,
    codeStyle: SpanStyle,
    caretColor: androidx.compose.ui.graphics.Color,
    trailingCaret: String?,
): AnnotatedString {
    val builder = AnnotatedString.Builder()
    var index = 0
    while (index < source.length) {
        val character = source[index]
        when {
            character == '`' -> {
                val end = source.indexOf('`', index + 1)
                if (end > index + 1) {
                    builder.withStyle(codeStyle) {
                        append(source.substring(index + 1, end))
                    }
                    index = end + 1
                } else {
                    // Backtick yatim dibuang agar tidak tampil mentah.
                    index += 1
                }
            }

            source.startsWith("**", index) -> {
                val end = source.indexOf("**", index + 2)
                if (end > index + 2) {
                    builder.withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                        append(dropStarMarkers(source.substring(index + 2, end)))
                    }
                    index = end + 2
                } else {
                    // Tidak berpasangan: buang penandanya, jangan pernah dirender mentah.
                    index += 2
                }
            }

            character == '*' -> {
                val end = source.indexOf('*', index + 1)
                val inner = if (end > index + 1) source.substring(index + 1, end) else ""
                val paired = end > index + 1 &&
                    inner.isNotBlank() &&
                    !inner.contains('\n') &&
                    end - index <= MAX_INLINE_EMPHASIS
                if (paired) {
                    builder.withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                        append(dropStarMarkers(inner))
                    }
                    index = end + 1
                } else {
                    // Bintang tunggal yang bukan pola penekanan (mis. "2*3") dibiarkan.
                    val prev = if (index > 0) source[index - 1] else null
                    val next = if (index + 1 < source.length) source[index + 1] else null
                    if (prev != null && next != null &&
                        prev.isLetterOrDigit() && next.isLetterOrDigit()
                    ) {
                        builder.append('*')
                    }
                    index += 1
                }
            }

            else -> {
                builder.append(character)
                index += 1
            }
        }
    }
    if (trailingCaret != null) {
        builder.withStyle(SpanStyle(color = caretColor)) { append(trailingCaret) }
    }
    return builder.toAnnotatedString()
}

private const val MAX_INLINE_EMPHASIS = 200

/** Hapus penanda bintang di dalam potongan teks yang sudah ditata. */
private fun dropStarMarkers(raw: String): String =
    if (raw.indexOf('*') < 0) raw else raw.replace("*", "")

// ---------------------------------------------------------------------------
// Blok kode berbingkai + Copy & Share
// ---------------------------------------------------------------------------

@Composable
private fun CodeBlock(
    language: String,
    code: String,
    onCopyText: (String) -> Unit,
    onShareText: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = HiHuTheme.colors
    val shape = RoundedCornerShape(11.dp)
    val fallbackLabel = stringResource(R.string.msg_code_language_unknown)
    val label = language.ifBlank { fallbackLabel }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.codeSurface)
            .border(BorderStroke(1.dp, colors.border), shape),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.elevated)
                .padding(start = 10.dp, end = 2.dp),
        ) {
            Text(
                text = label,
                style = MenuLabelTextStyle,
                color = colors.textSecondary,
                maxLines = 1,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = { onCopyText(code) }) {
                Icon(
                    imageVector = Icons.Rounded.ContentCopy,
                    contentDescription = null,
                    tint = colors.textPrimary,
                    modifier = Modifier.size(13.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = stringResource(R.string.msg_code_copy),
                    style = MenuLabelTextStyle,
                    color = colors.textPrimary,
                )
            }
            TextButton(onClick = { onShareText(code) }) {
                Icon(
                    imageVector = Icons.Rounded.Share,
                    contentDescription = null,
                    tint = colors.textSecondary,
                    modifier = Modifier.size(13.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = stringResource(R.string.msg_code_share),
                    style = MenuLabelTextStyle,
                    color = colors.textSecondary,
                )
            }
        }

        HorizontalDivider(color = colors.border, thickness = 1.dp)

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(10.dp),
        ) {
            Text(
                text = code.ifBlank { " " },
                style = CodeTextStyle,
                color = colors.textPrimary,
            )
        }
    }
}