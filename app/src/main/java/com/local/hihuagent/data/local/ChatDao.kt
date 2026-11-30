package com.local.hihuagent.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ChatDao {

    @Query("SELECT * FROM chat_sessions ORDER BY updatedAt DESC")
    fun observeSessions(): Flow<List<ChatSessionEntity>>

    /**
     * Ringkasan sesi + combo jawaban terakhir, satu query untuk Navigation Drawer
     * (menghindari N+1 query per baris).
     */
    @Query(
        "SELECT s.id AS id, s.title AS title, s.updatedAt AS updatedAt, " +
            "(SELECT m.combo FROM chat_messages m " +
            "WHERE m.sessionId = s.id AND m.combo != '' " +
            "ORDER BY m.timestamp DESC, m.id DESC LIMIT 1) AS combo " +
            "FROM chat_sessions s ORDER BY s.updatedAt DESC"
    )
    fun observeSessionSummaries(): Flow<List<SessionRow>>

    @Query(
        "SELECT * FROM chat_messages WHERE sessionId = :sessionId " +
            "ORDER BY timestamp ASC, id ASC"
    )
    fun observeMessages(sessionId: Long): Flow<List<MessageEntity>>

    @Query(
        "SELECT * FROM chat_messages WHERE sessionId = :sessionId " +
            "ORDER BY timestamp ASC, id ASC"
    )
    suspend fun loadMessages(sessionId: Long): List<MessageEntity>

    @Query("SELECT * FROM chat_sessions ORDER BY updatedAt DESC LIMIT 1")
    suspend fun latestSession(): ChatSessionEntity?

    @Query("SELECT * FROM chat_sessions ORDER BY updatedAt DESC")
    suspend fun allSessions(): List<ChatSessionEntity>

    @Query("SELECT COUNT(*) FROM chat_messages WHERE sessionId = :sessionId")
    suspend fun countMessages(sessionId: Long): Int

    @Insert
    suspend fun insertSession(session: ChatSessionEntity): Long

    @Insert
    suspend fun insertMessage(message: MessageEntity): Long

    @Insert
    suspend fun insertMessages(messages: List<MessageEntity>)

    @Update
    suspend fun updateMessage(message: MessageEntity)

    @Query("UPDATE chat_sessions SET title = :title, updatedAt = :updatedAt WHERE id = :id")
    suspend fun renameSession(id: Long, title: String, updatedAt: Long)

    @Query("UPDATE chat_sessions SET updatedAt = :updatedAt WHERE id = :id")
    suspend fun touchSession(id: Long, updatedAt: Long)

    @Query("DELETE FROM chat_messages WHERE sessionId = :sessionId")
    suspend fun deleteMessages(sessionId: Long)

    @Query("DELETE FROM chat_sessions WHERE id = :id")
    suspend fun deleteSession(id: Long)

    @Query("DELETE FROM chat_sessions")
    suspend fun deleteAllSessions()
}

/** Proyeksi baris drawer: sesi + combo jawaban terakhir (boleh null). */
data class SessionRow(
    val id: Long,
    val title: String,
    val updatedAt: Long,
    val combo: String?,
)
