package com.local.hihuagent.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/** Satu sesi percakapan. */
@Entity(tableName = "chat_sessions")
data class ChatSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val createdAt: Long,
    val updatedAt: Long,
)

/** Satu pesan dalam sesi (metadata lampiran disimpan sebagai JSON ringkas). */
@Entity(
    tableName = "chat_messages",
    foreignKeys = [
        ForeignKey(
            entity = ChatSessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE,
        )
    ],
    indices = [Index(value = ["sessionId"])],
)
data class MessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val sessionId: Long,
    val role: String,
    /** Isi yang dikirim ke API (sudah termasuk blok berkas lampiran). */
    val content: String,
    /** Teks yang ditampilkan di UI (tanpa blok berkas lampiran). */
    val displayText: String = "",
    val attachmentsJson: String = EMPTY_JSON_ARRAY,
    val toolStepsJson: String = EMPTY_JSON_ARRAY,
    val isError: Boolean = false,
    val timestamp: Long,
    /** Token prompt/completion dari field usage (footer bubble AI). */
    val promptTokens: Int = 0,
    val completionTokens: Int = 0,
    /** Combo yang menghasilkan jawaban ini (footer bubble AI). */
    val combo: String = "",
    /** True bila token di atas dihitung lokal (server tidak mengirim blok usage). */
    val tokensEstimated: Boolean = false,
    /** Ringkasan alat lokal yang dipakai saat menjawab (baris "Akses lokal: ..."). */
    val localToolLog: String = "",
) {
    companion object {
        const val EMPTY_JSON_ARRAY: String = "[]"
    }
}