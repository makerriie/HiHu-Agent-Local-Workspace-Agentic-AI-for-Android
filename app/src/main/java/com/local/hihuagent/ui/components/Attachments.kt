package com.local.hihuagent.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.local.hihuagent.data.model.AttachmentKind
import com.local.hihuagent.data.model.AttachmentRef
import com.local.hihuagent.domain.FileAttachmentParser
import com.local.hihuagent.ui.theme.HiHuTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Lebar maksimum thumbnail lampiran di riwayat chat (menempel pada bubble user). */
val HISTORY_ATTACHMENT_MAX_WIDTH: Dp = 240.dp

/** Resolusi decode thumbnail riwayat, cukup tajam untuk lebar 240.dp di layar rapat. */
private const val HISTORY_THUMBNAIL_SIDE_PX = 720

/**
 * Lampiran pada riwayat percakapan. Untuk gambar ditampilkan sebagai thumbnail
 * besar (maks [HISTORY_ATTACHMENT_MAX_WIDTH]); berkas lain memakai chip ringkas.
 * Pemanggil menempatkannya rata kanan tepat di atas bubble pertanyaan user.
 */
@Composable
fun HistoryAttachment(
    attachment: AttachmentRef,
    modifier: Modifier = Modifier,
) {
    if (attachment.kind == AttachmentKind.IMAGE) {
        ImageAttachmentCard(attachment = attachment, modifier = modifier)
    } else {
        AttachmentChip(attachment = attachment, modifier = modifier)
    }
}

@Composable
private fun ImageAttachmentCard(
    attachment: AttachmentRef,
    modifier: Modifier = Modifier,
) {
    val colors = HiHuTheme.colors
    val context = LocalContext.current
    val bitmap by produceState<ImageBitmap?>(initialValue = null, attachment.uriString) {
        value = withContext(Dispatchers.IO) {
            FileAttachmentParser
                .decodeThumbnail(context, attachment.uriString, HISTORY_THUMBNAIL_SIDE_PX)
                ?.asImageBitmap()
        }
    }

    Surface(
        color = colors.elevated,
        contentColor = colors.textPrimary,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, colors.border),
        modifier = modifier.widthIn(max = HISTORY_ATTACHMENT_MAX_WIDTH),
    ) {
        val current = bitmap
        if (current != null) {
            Image(
                bitmap = current,
                contentDescription = attachment.displayName,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .widthIn(max = HISTORY_ATTACHMENT_MAX_WIDTH)
                    .heightIn(max = 320.dp)
                    .clip(RoundedCornerShape(13.dp)),
            )
        } else {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .widthIn(max = HISTORY_ATTACHMENT_MAX_WIDTH)
                    .size(width = HISTORY_ATTACHMENT_MAX_WIDTH, height = 96.dp)
                    .background(colors.background),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Image,
                    contentDescription = null,
                    tint = colors.textSecondary,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
    }
}

/** Kolom lampiran rata kanan di atas bubble pertanyaan user. */
@Composable
fun HistoryAttachmentColumn(
    attachments: List<AttachmentRef>,
    modifier: Modifier = Modifier,
) {
    if (attachments.isEmpty()) return
    Column(
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        attachments.forEach { attachment: AttachmentRef ->
            HistoryAttachment(attachment = attachment)
        }
    }
}