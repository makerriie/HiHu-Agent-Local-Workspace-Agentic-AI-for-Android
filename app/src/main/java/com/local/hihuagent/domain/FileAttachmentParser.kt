package com.local.hihuagent.domain

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import com.local.hihuagent.R
import com.local.hihuagent.data.model.AttachmentKind
import com.local.hihuagent.data.model.AttachmentRef
import com.local.hihuagent.data.model.PendingAttachment
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Batas ukuran & kompresi agar operasi gambar anti-OOM. */
object AttachmentLimits {
    const val MAX_IMAGE_SIDE_PX: Int = 1280
    const val JPEG_QUALITY: Int = 80
    const val MAX_TEXT_BYTES: Int = 512 * 1024
    const val MAX_IMAGE_BYTES: Int = 24 * 1024 * 1024
    const val THUMBNAIL_SIDE_PX: Int = 256
    const val MAX_ATTACHMENTS_PER_MESSAGE: Int = 6
}

/**
 * Pembaca lampiran lokal:
 * - Gambar  -> dikecilkan di memori (maks 1280px, JPEG 80%) lalu dikirim
 *   sebagai data URL base64 multimodal {"type":"image_url"}.
 * - File teks/kode -> dibaca lewat ContentResolver dan digabung ke prompt
 *   dalam blok kode terstruktur berisi nama file + ukuran.
 */
class FileAttachmentParser(private val context: Context) {

    sealed interface Outcome {
        data class Success(val attachment: PendingAttachment) : Outcome
        data class Failure(val message: String) : Outcome
        data class Skipped(val message: String) : Outcome
    }

    private data class FileMeta(
        val displayName: String,
        val sizeBytes: Long,
        val mimeType: String,
        val extension: String,
    )

    suspend fun parse(uri: Uri, mimeTypeHint: String? = null): Outcome =
        withContext(Dispatchers.IO) {
            val meta = queryMeta(uri)
            val mime = mimeTypeHint?.takeIf { it.isNotBlank() } ?: meta.mimeType
            val isImage = mime.startsWith("image/") ||
                meta.extension in IMAGE_EXTENSIONS
            val isText = mime.startsWith("text/") ||
                mime in TEXT_MIME_TYPES ||
                meta.extension in TEXT_EXTENSIONS

            when {
                isImage -> parseImage(uri, meta)
                isText -> parseTextFile(uri, meta)
                meta.sizeBytes in 1..AttachmentLimits.MAX_TEXT_BYTES.toLong() ->
                    parseTextFile(uri, meta, note = "(dibaca sebagai teks biasa)")

                else -> Outcome.Failure(
                    "${meta.displayName} tidak didukung — hanya gambar atau file teks/kode"
                )
            }
        }

    /** Gambar -> data URL base64 multimodal. */
    private suspend fun parseImage(uri: Uri, metaOverride: FileMeta? = null): Outcome =
        withContext(Dispatchers.IO) {
            val meta = metaOverride ?: queryMeta(uri)
            if (meta.displayName.isBlank()) {
                return@withContext Outcome.Failure("Lampiran tanpa nama tidak dapat dibaca")
            }
            val bitmap = runCatching { decodeScaledBitmap(uri) }.getOrNull()
                ?: return@withContext Outcome.Failure(
                    "Gagal men-decode gambar ${meta.displayName}"
                )

            val encoded = runCatching {
                ByteArrayOutputStream().use { output ->
                    bitmap.compress(Bitmap.CompressFormat.JPEG, AttachmentLimits.JPEG_QUALITY, output)
                    output.toByteArray()
                }
            }.getOrElse { error ->
                bitmap.recycle()
                return@withContext Outcome.Failure(
                    "Gagal mengompres ${meta.displayName}: ${error.message.orEmpty()}"
                )
            }
            bitmap.recycle()

            val dataUrl = "data:image/jpeg;base64," +
                Base64.encodeToString(encoded, Base64.NO_WRAP)

            Outcome.Success(
                PendingAttachment(
                    ref = AttachmentRef(
                        id = UUID.randomUUID().toString(),
                        displayName = meta.displayName.ifBlank { "gambar.jpg" },
                        mimeType = "image/jpeg",
                        sizeBytes = encoded.size.toLong(),
                        uriString = uri.toString(),
                        kind = AttachmentKind.IMAGE,
                    ),
                    base64DataUrl = dataUrl,
                )
            )
        }

    /** File teks/kode -> blok kode terstruktur (nama file + ukuran). */
    private suspend fun parseTextFile(
        uri: Uri,
        metaOverride: FileMeta? = null,
        note: String? = null,
    ): Outcome = withContext(Dispatchers.IO) {
        val meta = metaOverride ?: queryMeta(uri)
        if (meta.sizeBytes > AttachmentLimits.MAX_TEXT_BYTES) {
            return@withContext Outcome.Skipped(
                context.getString(
                    R.string.attachment_too_large,
                    meta.displayName,
                    formatBytes(AttachmentLimits.MAX_TEXT_BYTES.toLong()),
                )
            )
        }

        val content = runCatching { readText(uri, AttachmentLimits.MAX_TEXT_BYTES) }
            .getOrElse { error ->
                return@withContext Outcome.Failure(
                    context.getString(R.string.attachment_read_failed, meta.displayName) +
                        ": " + error.message.orEmpty()
                )
            }
        if (content.isBlank()) {
            return@withContext Outcome.Skipped("${meta.displayName} kosong, dilewati")
        }

        val name = meta.displayName.ifBlank { "file.txt" }
        val language = languageForFileName(name)
        val size = if (meta.sizeBytes > 0) meta.sizeBytes else content.toByteArray().size.toLong()
        val header = buildString {
            append("=== FILE: ")
            append(name)
            append(" (")
            append(formatBytes(size))
            if (note != null) {
                append(" ")
                append(note)
            }
            append(") ===\n")
        }
        val body = "```$language\n${content.trimEnd()}\n```"
        val footer = "=== END FILE: $name ==="

        Outcome.Success(
            PendingAttachment(
                ref = AttachmentRef(
                    id = UUID.randomUUID().toString(),
                    displayName = name,
                    mimeType = meta.mimeType.ifBlank { "text/plain" },
                    sizeBytes = size,
                    uriString = uri.toString(),
                    kind = AttachmentKind.TEXT_FILE,
                ),
                textContent = "$header$body\n$footer",
            )
        )
    }

    /** Thumbnail kecil untuk chip lampiran di prompt bar. */
    fun decodeThumbnail(uri: Uri, maxSide: Int = AttachmentLimits.THUMBNAIL_SIDE_PX): Bitmap? =
        runCatching { decodeScaledBitmap(uri, maxSide) }.getOrNull()

    private fun decodeScaledBitmap(
        uri: Uri,
        maxSide: Int = AttachmentLimits.MAX_IMAGE_SIDE_PX,
    ): Bitmap? {
        val bytes = readBytesBounded(uri, AttachmentLimits.MAX_IMAGE_BYTES) ?: return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        val options = BitmapFactory.Options().apply {
            inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, maxSide)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options) ?: return null

        val (targetWidth, targetHeight) = fitInside(decoded.width, decoded.height, maxSide)
        if (targetWidth == decoded.width && targetHeight == decoded.height) return decoded

        val scaled = Bitmap.createScaledBitmap(decoded, targetWidth, targetHeight, true)
        if (scaled != decoded) decoded.recycle()
        return scaled
    }

    private fun calculateInSampleSize(width: Int, height: Int, maxSide: Int): Int {
        var sampleSize = 1
        var longest = maxOf(width, height)
        while (longest / 2 >= maxSide * 2) {
            longest /= 2
            sampleSize *= 2
        }
        return sampleSize
    }

    private fun fitInside(width: Int, height: Int, maxSide: Int): Pair<Int, Int> {
        val longest = maxOf(width, height)
        if (longest <= maxSide) return width to height
        val ratio = maxSide.toFloat() / longest.toFloat()
        val newWidth = (width * ratio).toInt().coerceAtLeast(1)
        val newHeight = (height * ratio).toInt().coerceAtLeast(1)
        return newWidth to newHeight
    }

    private fun readBytesBounded(uri: Uri, limit: Int): ByteArray? {
        val stream: InputStream = context.contentResolver.openInputStream(uri) ?: return null
        stream.use { input ->
            val output = ByteArrayOutputStream()
            val buffer = ByteArray(16 * 1024)
            var total = 0
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                total += read
                if (total > limit) {
                    throw IllegalStateException("gambar melebihi ${formatBytes(limit.toLong())}")
                }
                output.write(buffer, 0, read)
            }
            return output.toByteArray()
        }
    }

    private fun readText(uri: Uri, limit: Int): String {
        val stream: InputStream = context.contentResolver.openInputStream(uri)
            ?: throw IllegalStateException("stream tidak tersedia")
        stream.use { input ->
            val output = ByteArrayOutputStream()
            val buffer = ByteArray(8 * 1024)
            var total = 0
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                total += read
                if (total > limit) break
                output.write(buffer, 0, read)
            }
            val bytes = output.toByteArray()
            return decodeText(bytes)
        }
    }

    /** UTF-8 bila valid, kalau tidak jatuh ke ISO-8859-1 agar tidak error. */
    private fun decodeText(bytes: ByteArray): String {
        val utf8 = String(bytes, Charsets.UTF_8)
        val replacementRatio = utf8.count { it == '\uFFFD' }.toFloat() / utf8.length.coerceAtLeast(1)
        return if (replacementRatio > 0.05f) String(bytes, Charsets.ISO_8859_1) else utf8
    }

    private fun queryMeta(uri: Uri): FileMeta {
        val resolver = context.contentResolver
        var displayName: String? = null
        var size = -1L
        runCatching {
            resolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIndex >= 0 && !cursor.isNull(nameIndex)) {
                        displayName = cursor.getString(nameIndex)
                    }
                    if (sizeIndex >= 0 && !cursor.isNull(sizeIndex)) {
                        size = cursor.getLong(sizeIndex)
                    }
                }
            }
        }

        val name = displayName?.takeIf { it.isNotBlank() }
            ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
            ?: "lampiran"
        val mime = runCatching { resolver.getType(uri) }.getOrNull().orEmpty()
        val extension = name.substringAfterLast('.', "").lowercase(Locale.US)

        return FileMeta(
            displayName = name,
            sizeBytes = size,
            mimeType = mime,
            extension = extension,
        )
    }

    companion object {
        val TEXT_EXTENSIONS: Set<String> = setOf(
            "kt", "kts", "java", "py", "c", "cpp", "h", "js", "ts", "json",
            "yaml", "yml", "md", "txt", "html", "css", "xml", "sh", "gradle",
            "properties", "log", "csv", "ini", "cfg", "conf", "toml", "sql",
        )

        val IMAGE_EXTENSIONS: Set<String> = setOf(
            "jpg", "jpeg", "png", "webp", "bmp", "gif", "heic", "heif",
        )

        val TEXT_MIME_TYPES: Set<String> = setOf(
            "application/json",
            "application/xml",
            "application/x-yaml",
            "application/yaml",
            "application/javascript",
            "application/typescript",
            "application/x-sh",
            "application/gradle",
            "application/sql",
            "application/x-httpd-php",
        )

        private val LANGUAGE_BY_EXTENSION: Map<String, String> = mapOf(
            "kt" to "kotlin",
            "kts" to "kotlin",
            "java" to "java",
            "py" to "python",
            "c" to "c",
            "cpp" to "cpp",
            "h" to "c",
            "js" to "javascript",
            "ts" to "typescript",
            "json" to "json",
            "yaml" to "yaml",
            "yml" to "yaml",
            "md" to "markdown",
            "txt" to "text",
            "html" to "html",
            "css" to "css",
            "xml" to "xml",
            "sh" to "bash",
            "gradle" to "groovy",
            "properties" to "properties",
            "sql" to "sql",
            "toml" to "toml",
            "csv" to "csv",
        )

        /** Label bahasa untuk fence kode berdasarkan nama file. */
        fun languageForFileName(fileName: String): String {
            val extension = fileName.substringAfterLast('.', "").lowercase(Locale.US)
            return LANGUAGE_BY_EXTENSION[extension] ?: "text"
        }

        /** Thumbnail chip lampiran; dipakai UI tanpa perlu menyimpan instance parser. */
        fun decodeThumbnail(
            context: Context,
            uriString: String,
            maxSide: Int = AttachmentLimits.THUMBNAIL_SIDE_PX,
        ): Bitmap? = runCatching {
            FileAttachmentParser(context).decodeThumbnail(Uri.parse(uriString), maxSide)
        }.getOrNull()
    }
}

/** Format ukuran berkas agar mudah dibaca (KB/MB). */
fun formatBytes(bytes: Long): String {
    if (bytes < 0) return "?"
    val kb = 1024.0
    val mb = kb * 1024.0
    return when {
        bytes < kb -> "$bytes B"
        bytes < mb -> String.format(Locale.US, "%.1f KB", bytes / kb)
        else -> String.format(Locale.US, "%.2f MB", bytes / mb)
    }
}
