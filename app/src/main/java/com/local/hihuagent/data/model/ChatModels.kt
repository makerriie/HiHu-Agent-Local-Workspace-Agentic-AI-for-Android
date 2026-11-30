package com.local.hihuagent.data.model

import com.local.hihuagent.data.local.AppSettings
import com.local.hihuagent.data.remote.RouterUsageSnapshot
import kotlinx.serialization.Serializable

/**
 * Peran pengirim pesan memakai penamaan OpenAI-compatible.
 */
enum class MessageRole(val wire: String) {
    USER("user"),
    ASSISTANT("assistant"),
    SYSTEM("system");

    companion object {
        fun fromWire(value: String): MessageRole =
            MessageRole.entries.firstOrNull { it.wire.equals(value, ignoreCase = true) } ?: ASSISTANT
    }
}

/** Jenis lampiran yang dikenali parser. */
enum class AttachmentKind { IMAGE, TEXT_FILE, OTHER_FILE }

/** Metadata lampiran yang disimpan permanen ke Room (tanpa isi berkas,
 * supaya database tetap kecil dan bebas OOM). */
@Serializable
data class AttachmentRef(
    val id: String,
    val displayName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val uriString: String,
    val kind: AttachmentKind,
)

/**
 * Lampiran siap kirim: menyimpan payload (teks / base64 data URL) di memori
 * hanya selama sesi berjalan, lalu dibuang setelah request selesai.
 */
data class PendingAttachment(
    val ref: AttachmentRef,
    val textContent: String? = null,
    val base64DataUrl: String? = null,
)

/** Pesan yang dirender di UI. */
data class UiMessage(
    val id: Long = 0L,
    val sessionId: Long = 0L,
    val role: MessageRole = MessageRole.USER,
    val text: String = "",
    val attachments: List<AttachmentRef> = emptyList(),
    val toolSteps: List<ToolStep> = emptyList(),
    val timestamp: Long = 0L,
    val isStreaming: Boolean = false,
    val isError: Boolean = false,
    /** Token prompt yang dilaporkan server untuk pesan ini (0 bila tidak ada). */
    val promptTokens: Int = 0,
    /** Token completion yang dilaporkan server untuk pesan ini (0 bila tidak ada). */
    val completionTokens: Int = 0,
    /** Combo/model yang menghasilkan jawaban ini (footer bubble AI). */
    val combo: String = "",
    /** True bila token dihitung lokal karena server tidak mengirim blok usage. */
    val tokensEstimated: Boolean = false,
    /** Ringkasan alat lokal yang dieksekusi untuk jawaban ini ("Akses lokal: ..."). */
    val localToolLog: String = "",
) {
    val totalTokens: Int get() = promptTokens + completionTokens
}

/** Ringkasan sesi untuk Navigation Drawer. */
data class SessionSummary(
    val id: Long,
    val title: String,
    val updatedAt: Long,
    val messageCount: Int = 0,
    /** Combo/model jawaban terakhir di sesi ini (label kecil di drawer). */
    val combo: String = "",
)

/**
 * Endpoint chat yang dipakai untuk POST /chat/completions: URL AI Agent khusus
 * bila sakelar aktif, kalau tidak otomatis mengikuti URL 9Router.
 */
val AppSettings.chatEndpoint: String
    get() = if (useCustomAgentUrl) hermesUrl else routerUrl

/** Status koneksi ringkas ke Hermes Agent (localhost:8642). */
enum class ConnectionStatus { UNKNOWN, CHECKING, CONNECTED, OFFLINE, NO_NETWORK }

/** Hasil satu probe port lokal pada dialog Settings. */
data class ProbeStatus(
    val label: String,
    val ok: Boolean,
    val detail: String,
)

data class ConnectionTestResult(
    val running: Boolean = false,
    val hermes: ProbeStatus? = null,
    val router: ProbeStatus? = null,
    val finishedAt: Long = 0L,
)

/**
 * Statistik token lokal (fallback ketika endpoint statistik 9Router tidak ada).
 * Disimpan di Preferences DataStore, bukan Room, supaya tidak perlu migrasi skema.
 */
data class UsageStats(
    val sessionPrompt: Long = 0L,
    val sessionCompletion: Long = 0L,
    val dailyPrompt: Long = 0L,
    val dailyCompletion: Long = 0L,
    val dailyRequests: Int = 0,
    /** Tanggal lokal (yyyy-MM-dd) pemilik angka harian; berganti hari = reset harian. */
    val dailyDate: String = "",
    /** Akumulasi token hari ini per combo. */
    val perCombo: Map<String, Long> = emptyMap(),
) {
    val sessionTotal: Long get() = sessionPrompt + sessionCompletion
    val dailyTotal: Long get() = dailyPrompt + dailyCompletion

    /** Persentase porsi tiap combo terhadap total hari ini (0..100). */
    fun shareOf(combo: String): Float {
        val total = perCombo.values.sum()
        if (total <= 0L) return 0f
        return (perCombo[combo] ?: 0L).toFloat() / total.toFloat()
    }
}

/**
 * Satu-satunya sumber state untuk seluruh UI (MVVM + StateFlow).
 */
data class ChatUiState(
    val sessions: List<SessionSummary> = emptyList(),
    val messages: List<UiMessage> = emptyList(),
    val currentSessionId: Long? = null,
    val inputText: String = "",
    val attachments: List<PendingAttachment> = emptyList(),
    val combos: List<ComboModel> = emptyList(),
    val selectedCombo: String = "",
    val isLoadingCombos: Boolean = false,
    val isStreaming: Boolean = false,
    val connection: ConnectionStatus = ConnectionStatus.UNKNOWN,
    val activity: AgentActivity = AgentActivity(),
    val settings: AppSettings = AppSettings(),
    val isDrawerOpen: Boolean = false,
    val showSettings: Boolean = false,
    val showUsageSheet: Boolean = false,
    val isDarkTheme: Boolean = true,
    val usage: UsageStats = UsageStats(),
    /** Snapshot endpoint statistik 9Router; null = belum diperiksa. */
    val routerUsage: RouterUsageSnapshot? = null,
    val backgroundRuns: List<RunSummary> = emptyList(),
    val testResult: ConnectionTestResult = ConnectionTestResult(),
    val toast: String? = null,
) {
    val activeCombo: String
        get() = selectedCombo.ifBlank { combos.firstOrNull()?.displayName.orEmpty() }

    /**
     * Endpoint chat efektif: URL AI Agent khusus bila sakelar "Gunakan Endpoint
     * AI Agent Terpisah" aktif, selain itu otomatis mengikuti URL 9Router.
     */
    val chatEndpoint: String
        get() = settings.chatEndpoint

    val lastMessage: UiMessage?
        get() = messages.lastOrNull()
}