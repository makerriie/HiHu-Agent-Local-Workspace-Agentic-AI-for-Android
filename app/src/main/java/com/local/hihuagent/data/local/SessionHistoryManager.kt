package com.local.hihuagent.data.local

import android.content.Context
import android.os.Environment
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/**
 * Riwayat sesi versi berkas JSON.
 *
 * - Penyimpanan UTAMA: `File(context.filesDir, "hihu_sessions.json")` — selalu
 *   bisa ditulis tanpa izin Android, jadi riwayat tidak pernah hilang karena
 *   izin penyimpanan ditolak.
 * - Salinan cermin: `/sdcard/Download/HiHuAgent/chat_history.json`, ditulis
 *   otomatis bila direktori eksternal memang bisa ditulis (opsional, best-effort).
 * - Retensi: maksimal 25 sesi terbaru. Sesi paling lama dihapus dari berkas
 *   sekaligus dari database Room supaya keduanya tetap sinkron.
 * - Dipakai untuk memulihkan riwayat bila database Room kosong (mis. setelah
 *   aplikasi dibersihkan atau dipasang ulang), dan sebagai cadangan yang bisa
 *   dibaca manusia.
 */
class SessionHistoryManager(private val context: Context) {

    @Serializable
    data class StoredMessage(
        val role: String,
        val text: String,
        val timestamp: Long = 0L,
        val toolLog: String = "",
    )

    @Serializable
    data class StoredSession(
        val id: Long = 0L,
        val title: String = "",
        val combo: String = "",
        val timestamp: Long = 0L,
        val messages: List<StoredMessage> = emptyList(),
    )

    private val json: Json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    /** Berkas utama di penyimpanan internal aplikasi (dijamin bisa ditulis). */
    fun primaryFile(): File = File(context.filesDir, PRIMARY_FILE_NAME)

    /** Lokasi cermin di penyimpanan bersama (dipakai bila bisa ditulis). */
    fun mirrorFile(): File = File(
        Environment.getExternalStorageDirectory(),
        "$EXTERNAL_DIR/$MIRROR_FILE_NAME",
    )

    /** Cermin lama dari versi sebelumnya (filesDir/chat_history.json). */
    private fun legacyInternalFile(): File = File(context.filesDir, LEGACY_FILE_NAME)

    /** Daftar berkas yang dicoba saat membaca, dari yang paling otoritatif. */
    private fun readableFiles(): List<File> = listOf(
        primaryFile(),
        mirrorFile(),
        legacyInternalFile(),
    )

    /** Pastikan direktori cermin ada dan bisa ditulis; null bila tidak memungkinkan. */
    private fun writableMirror(): File? = runCatching {
        val target = mirrorFile()
        target.parentFile?.mkdirs()
        val dir = target.parentFile
        if (dir != null && dir.isDirectory && dir.canWrite()) target else null
    }.getOrNull()

    suspend fun load(): List<StoredSession> = withContext(Dispatchers.IO) {
        runCatching {
            val file = readableFiles().firstOrNull { it.exists() && it.length() > 0L }
                ?: return@runCatching emptyList()
            val list = json.decodeFromString(
                ListSerializer(StoredSession.serializer()),
                file.readText(),
            )
            list.sortedByDescending { session: StoredSession -> session.timestamp }
        }.getOrDefault(emptyList())
    }

    /**
     * Simpan seluruh riwayat dari Room ke berkas utama + cermin, lalu terapkan
     * retensi 25 sesi. Mengembalikan jumlah sesi yang disimpan (<= 25).
     */
    suspend fun persist(dao: ChatDao): Int = withContext(Dispatchers.IO) {
        runCatching { persistInternal(dao) }.getOrDefault(0)
    }

    /**
     * Dipanggil setiap kali pesan user dikirim, setiap balasan AI selesai, dan
     * tepat sebelum "+ Chat Baru" mereset state. Menyegarkan `updatedAt` sesi
     * aktif lalu menulis snapshot JSON (maks 25 sesi terbaru).
     */
    suspend fun saveCurrentSession(dao: ChatDao, sessionId: Long?): Int =
        withContext(Dispatchers.IO) {
            runCatching {
                if (sessionId != null && sessionId > 0L) {
                    runCatching { dao.touchSession(sessionId, System.currentTimeMillis()) }
                }
                persistInternal(dao)
            }.getOrDefault(0)
        }

    private suspend fun persistInternal(dao: ChatDao): Int {
        val sessions = dao.allSessions() // terbaru lebih dulu
        val kept = sessions.take(MAX_SESSIONS)
        val dropped = sessions.drop(MAX_SESSIONS)
        dropped.forEach { session: ChatSessionEntity ->
            runCatching { dao.deleteSession(session.id) }
        }

        val stored = kept.map { session: ChatSessionEntity ->
            val messages = runCatching { dao.loadMessages(session.id) }.getOrDefault(emptyList())
            StoredSession(
                id = session.id,
                title = session.title,
                combo = messages.lastOrNull { entity: MessageEntity -> entity.combo.isNotBlank() }
                    ?.combo.orEmpty(),
                timestamp = session.updatedAt,
                messages = messages.map { entity: MessageEntity ->
                    StoredMessage(
                        role = entity.role,
                        text = entity.displayText.ifBlank { entity.content },
                        timestamp = entity.timestamp,
                        toolLog = entity.localToolLog,
                    )
                },
            )
        }

        val payload = json.encodeToString(ListSerializer(StoredSession.serializer()), stored)
        writeAtomic(primaryFile(), payload)
        writableMirror()?.let { mirror ->
            runCatching { writeAtomic(mirror, payload) }
        }
        return stored.size
    }

    /** Tulis berkas lewat file sementara agar tidak pernah setengah jadi. */
    private fun writeAtomic(target: File, content: String) {
        target.parentFile?.mkdirs()
        val temp = File(target.parentFile, "${target.name}.tmp")
        temp.writeText(content)
        if (target.exists()) target.delete()
        if (!temp.renameTo(target)) {
            target.writeText(content)
            temp.delete()
        }
    }

    /**
     * Isi Room dari JSON bila database kosong. Mengembalikan jumlah sesi
     * yang dipulihkan (0 bila database sudah berisi atau berkas tidak ada).
     */
    suspend fun restoreIfEmpty(dao: ChatDao): Int = withContext(Dispatchers.IO) {
        runCatching {
            if (dao.allSessions().isNotEmpty()) return@runCatching 0
            val stored = load().take(MAX_SESSIONS).reversed() // lama -> baru agar id naik
            if (stored.isEmpty()) return@runCatching 0

            stored.forEach { session: StoredSession ->
                val sessionId = dao.insertSession(
                    ChatSessionEntity(
                        title = session.title.ifBlank { UNTITLED },
                        createdAt = session.timestamp,
                        updatedAt = session.timestamp,
                    ),
                )
                if (session.messages.isNotEmpty()) {
                    dao.insertMessages(
                        session.messages.map { message: StoredMessage ->
                            MessageEntity(
                                sessionId = sessionId,
                                role = message.role,
                                content = message.text,
                                displayText = message.text,
                                timestamp = message.timestamp,
                                localToolLog = message.toolLog,
                                combo = session.combo,
                            )
                        },
                    )
                }
            }
            stored.size
        }.getOrDefault(0)
    }

    companion object {
        const val MAX_SESSIONS: Int = 25
        private const val EXTERNAL_DIR: String = "HiHuAgent"
        private const val PRIMARY_FILE_NAME: String = "hihu_sessions.json"
        private const val MIRROR_FILE_NAME: String = "chat_history.json"
        private const val LEGACY_FILE_NAME: String = "chat_history.json"
        private const val UNTITLED: String = "Sesi tanpa judul"
    }
}