package com.local.hihuagent.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.local.hihuagent.R
import com.local.hihuagent.data.model.AttachmentKind
import com.local.hihuagent.data.model.AttachmentRef
import com.local.hihuagent.data.model.PendingAttachment
import com.local.hihuagent.domain.FileAttachmentParser
import com.local.hihuagent.domain.formatBytes
import com.local.hihuagent.ui.theme.ChatInputTextStyle
import com.local.hihuagent.ui.theme.ChatMetaTextStyle
import com.local.hihuagent.ui.theme.HiHuTheme
import com.local.hihuagent.ui.theme.MenuLabelTextStyle
import com.local.hihuagent.ui.theme.MenuTextStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Footer prompt: pratinjau lampiran, indikator perekaman suara, dan kotak input
 * ber-border dengan tombol kamera/galeri/berkas serta tombol kanan yang cerdas —
 * mikrofon saat kolom kosong, tombol Kirim saat sudah ada teks, dan Stop saat streaming.
 */
@Composable
fun FloatingPromptBar(
    inputText: String,
    attachments: List<PendingAttachment>,
    isStreaming: Boolean,
    isListening: Boolean,
    onInputChange: (String) -> Unit,
    onRemoveAttachment: (String) -> Unit,
    onPickGallery: () -> Unit,
    onPickDocument: () -> Unit,
    onPickCamera: () -> Unit,
    onMicClick: () -> Unit,
    onCancelListening: () -> Unit,
    onFinishListening: () -> Unit,
    onSend: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = HiHuTheme.colors
    var showAttachSheet by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 6.dp),
    ) {
        if (attachments.isNotEmpty()) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(bottom = 7.dp),
            ) {
                attachments.forEach { item: PendingAttachment ->
                    AttachmentChip(
                        attachment = item.ref,
                        onRemove = { onRemoveAttachment(item.ref.id) },
                    )
                }
            }
        }

        if (isListening) {
            ListeningBanner(
                onCancel = onCancelListening,
                onFinish = onFinishListening,
                modifier = Modifier.padding(bottom = 7.dp),
            )
        }

        Surface(
            color = colors.surface,
            contentColor = colors.textPrimary,
            shape = RoundedCornerShape(24.dp),
            border = BorderStroke(1.dp, colors.border),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 3.dp, vertical = 2.dp),
            ) {
                // Satu tombol "+" untuk kamera, galeri, dan berkas (menghemat ruang).
                IconButton(
                    onClick = { showAttachSheet = true },
                    modifier = Modifier.size(34.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = stringResource(R.string.prompt_add_attachment),
                        tint = colors.textSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                }

                TextField(
                    value = inputText,
                    onValueChange = onInputChange,
                    placeholder = {
                        Text(
                            text = stringResource(
                                if (isListening) R.string.prompt_hint_listening else R.string.prompt_hint
                            ),
                            style = ChatInputTextStyle,
                            color = colors.textSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    maxLines = 5,
                    textStyle = ChatInputTextStyle,
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent,
                        disabledContainerColor = Color.Transparent,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                        disabledIndicatorColor = Color.Transparent,
                        cursorColor = colors.textPrimary,
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary,
                        focusedPlaceholderColor = colors.textSecondary,
                        unfocusedPlaceholderColor = colors.textSecondary,
                    ),
                    modifier = Modifier.weight(1f),
                )

                Spacer(modifier = Modifier.width(2.dp))

                PrimaryActionButton(
                    isStreaming = isStreaming,
                    hasText = inputText.isNotBlank(),
                    onMic = onMicClick,
                    onSend = onSend,
                    onStop = onStop,
                )

                Spacer(modifier = Modifier.width(3.dp))
            }
        }
    }

    if (showAttachSheet) {
        AttachmentSheet(
            onDismiss = { showAttachSheet = false },
            onTakePhoto = {
                showAttachSheet = false
                onPickCamera()
            },
            onInsertImage = {
                showAttachSheet = false
                onPickGallery()
            },
            onInsertFile = {
                showAttachSheet = false
                onPickDocument()
            },
        )
    }
}

/**
 * Drawer lampiran monokrom: Kamera, Galeri, Berkas (ikon vektor + teks).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AttachmentSheet(
    onDismiss: () -> Unit,
    onTakePhoto: () -> Unit,
    onInsertImage: () -> Unit,
    onInsertFile: () -> Unit,
) {
    val colors = HiHuTheme.colors
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = colors.surface,
        contentColor = colors.textPrimary,
        scrimColor = colors.scrim,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp)
                .padding(bottom = 20.dp),
        ) {
            Text(
                text = stringResource(R.string.attach_sheet_title),
                style = MenuTextStyle,
                color = colors.textSecondary,
                modifier = Modifier.padding(bottom = 8.dp),
            )
            AttachmentSheetRow(
                icon = Icons.Rounded.PhotoCamera,
                title = stringResource(R.string.attach_take_photo),
                subtitle = stringResource(R.string.attach_take_photo_desc),
                onClick = onTakePhoto,
            )
            AttachmentSheetRow(
                icon = Icons.Rounded.Image,
                title = stringResource(R.string.attach_insert_image),
                subtitle = stringResource(R.string.attach_insert_image_desc),
                onClick = onInsertImage,
            )
            AttachmentSheetRow(
                icon = Icons.Rounded.AttachFile,
                title = stringResource(R.string.attach_insert_file),
                subtitle = stringResource(R.string.attach_insert_file_desc),
                onClick = onInsertFile,
            )
        }
    }
}

@Composable
private fun AttachmentSheetRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    val colors = HiHuTheme.colors
    Surface(
        onClick = onClick,
        color = colors.elevated,
        contentColor = colors.textPrimary,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, colors.border),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = colors.textPrimary,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(11.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = ChatMetaTextStyle,
                    color = colors.textPrimary,
                    maxLines = 1,
                )
                Text(
                    text = subtitle,
                    style = MenuLabelTextStyle,
                    color = colors.textSecondary,
                    maxLines = 1,
                )
            }
        }
    }
}

/**
 * Tombol kanan yang menyesuaikan konteks: Stop (streaming) > Mikrofon (kolom
 * kosong) > Kirim (kolom berisi teks).
 */
@Composable
private fun PrimaryActionButton(
    isStreaming: Boolean,
    hasText: Boolean,
    onMic: () -> Unit,
    onSend: () -> Unit,
    onStop: () -> Unit,
) {
    val colors = HiHuTheme.colors
    val showSend = !isStreaming && hasText
    val container = when {
        isStreaming -> colors.elevated
        showSend -> colors.accentSolid
        else -> colors.elevated
    }
    val content = if (showSend) colors.accentOnSolid else colors.textPrimary

    Surface(
        onClick = {
            when {
                isStreaming -> onStop()
                showSend -> onSend()
                else -> onMic()
            }
        },
        color = container,
        contentColor = content,
        shape = CircleShape,
        border = if (showSend) null else BorderStroke(1.dp, colors.border),
        modifier = Modifier.size(38.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            when {
                isStreaming -> Icon(
                    imageVector = Icons.Rounded.Stop,
                    contentDescription = stringResource(R.string.prompt_stop),
                    tint = content,
                    modifier = Modifier.size(18.dp),
                )

                showSend -> Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Send,
                    contentDescription = stringResource(R.string.prompt_send),
                    tint = content,
                    modifier = Modifier.size(18.dp),
                )

                else -> Icon(
                    imageVector = Icons.Rounded.Mic,
                    contentDescription = stringResource(R.string.prompt_mic),
                    tint = content,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

/** Indikator perekaman monokrom: titik berdenyut + label + tombol batal/selesai. */
@Composable
private fun ListeningBanner(
    onCancel: () -> Unit,
    onFinish: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = HiHuTheme.colors
    val transition = rememberInfiniteTransition(label = "listening")
    val pulse by transition.animateFloat(
        initialValue = 1f,
        targetValue = 0.25f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 620, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "listening-pulse",
    )

    Surface(
        color = colors.elevated,
        contentColor = colors.textPrimary,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, colors.border),
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = 11.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .alpha(pulse)
                    .clip(CircleShape)
                    .background(colors.accentSolid),
            )
            Spacer(modifier = Modifier.width(9.dp))
            Text(
                text = stringResource(R.string.prompt_listening),
                style = MenuLabelTextStyle,
                color = colors.textPrimary,
                maxLines = 1,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = onCancel, modifier = Modifier.size(30.dp)) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.prompt_listen_cancel),
                    tint = colors.textSecondary,
                    modifier = Modifier.size(16.dp),
                )
            }
            IconButton(onClick = onFinish, modifier = Modifier.size(30.dp)) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = stringResource(R.string.prompt_listen_done),
                    tint = colors.textPrimary,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

/** Chip lampiran: thumbnail gambar / ikon file, nama, ukuran, dan tombol hapus. */
@Composable
fun AttachmentChip(
    attachment: AttachmentRef,
    modifier: Modifier = Modifier,
    onRemove: (() -> Unit)? = null,
) {
    val colors = HiHuTheme.colors
    val kindLabel = if (attachment.kind == AttachmentKind.IMAGE) {
        stringResource(R.string.msg_attachment_image)
    } else {
        stringResource(R.string.msg_attachment_file)
    }

    Surface(
        color = colors.elevated,
        contentColor = colors.textPrimary,
        shape = RoundedCornerShape(11.dp),
        border = BorderStroke(1.dp, colors.border),
        modifier = modifier,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(
                start = 5.dp,
                end = if (onRemove != null) 2.dp else 8.dp,
                top = 4.dp,
                bottom = 4.dp,
            ),
        ) {
            if (attachment.kind == AttachmentKind.IMAGE) {
                AttachmentThumbnail(uriString = attachment.uriString, size = 28.dp)
            } else {
                Icon(
                    imageVector = Icons.Rounded.Description,
                    contentDescription = null,
                    tint = colors.textSecondary,
                    modifier = Modifier.size(16.dp),
                )
            }

            Spacer(modifier = Modifier.width(6.dp))

            Column {
                Text(
                    text = attachment.displayName,
                    style = ChatMetaTextStyle,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 128.dp),
                )
                Text(
                    text = kindLabel + " • " + formatBytes(attachment.sizeBytes),
                    style = MenuLabelTextStyle,
                    color = colors.textSecondary,
                    maxLines = 1,
                )
            }

            if (onRemove != null) {
                IconButton(
                    onClick = onRemove,
                    modifier = Modifier.size(26.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.prompt_remove_attachment),
                        tint = colors.textSecondary,
                        modifier = Modifier.size(13.dp),
                    )
                }
            }
        }
    }
}

/** Thumbnail kecil di-decode di background thread agar UI tidak tersendat. */
@Composable
private fun AttachmentThumbnail(uriString: String, size: Dp = 28.dp) {
    val colors = HiHuTheme.colors
    val context = LocalContext.current
    val bitmap by produceState<ImageBitmap?>(initialValue = null, uriString) {
        value = withContext(Dispatchers.IO) {
            FileAttachmentParser.decodeThumbnail(context, uriString)?.asImageBitmap()
        }
    }

    val current = bitmap
    if (current != null) {
        Image(
            bitmap = current,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(size)
                .clip(RoundedCornerShape(7.dp)),
        )
    } else {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(size)
                .clip(RoundedCornerShape(7.dp))
                .background(colors.background),
        ) {
            Icon(
                imageVector = Icons.Rounded.Image,
                contentDescription = null,
                tint = colors.textSecondary,
                modifier = Modifier.size(14.dp),
            )
        }
    }
}