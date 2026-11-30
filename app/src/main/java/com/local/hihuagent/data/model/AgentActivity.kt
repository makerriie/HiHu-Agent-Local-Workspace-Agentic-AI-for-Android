package com.local.hihuagent.data.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** Status hidup agen, dipakai Live Agent Monitor + indikator berdenyut. */
enum class AgentStatus { IDLE, THINKING, RUNNING_TOOL, STREAMING, DONE, ERROR, ABORTED }

val AgentStatus.isBusy: Boolean
    get() = this == AgentStatus.THINKING ||
        this == AgentStatus.RUNNING_TOOL ||
        this == AgentStatus.STREAMING

enum class StepStatus { RUNNING, DONE, FAILED }

/** Satu langkah eksekusi tool yang terlihat di Live Agent Monitor. */
@Serializable
data class ToolStep(
    val id: String,
    val toolName: String,
    val description: String,
    val arguments: String = "",
    val status: StepStatus = StepStatus.RUNNING,
    val timestamp: Long = System.currentTimeMillis(),
)

/**
 * State Live Agent Monitor: combo aktif, progres turn, aksi saat ini,
 * dan langkah tool terakhir.
 */
data class AgentActivity(
    val status: AgentStatus = AgentStatus.IDLE,
    val combo: String = "",
    val turn: Int = 0,
    val maxTurns: Int = DEFAULT_MAX_TURNS,
    val currentAction: String = "",
    val steps: List<ToolStep> = emptyList(),
    val runId: String? = null,
    val promptTokens: Int = 0,
    val completionTokens: Int = 0,
    val lastError: String? = null,
) {
    /** Hanya 3 langkah terakhir yang ditampilkan di drawer. */
    val recentSteps: List<ToolStep>
        get() = steps.takeLast(RECENT_STEP_WINDOW)

    val turnLabel: String
        get() = "$turn/$maxTurns"

    companion object {
        const val DEFAULT_MAX_TURNS: Int = 15
        const val RECENT_STEP_WINDOW: Int = 3
    }
}

private val TOOL_DESC_JSON: Json = Json {
    ignoreUnknownKeys = true
    isLenient = true
}

/**
 * Menerjemahkan nama tool + argumen JSON menjadi kalimat aksi singkat
 * berbahasa Indonesia untuk Live Agent Monitor, misalnya
 * "Membaca MainActivity.kt" atau "Menjalankan perintah terminal...".
 */
fun describeToolCall(toolName: String, argumentsJson: String): String {
    val name = toolName.ifBlank { "tool" }
    val path = jsonField(argumentsJson, "path")
        ?: jsonField(argumentsJson, "file_path")
        ?: jsonField(argumentsJson, "filename")
        ?: jsonField(argumentsJson, "file")
    val command = jsonField(argumentsJson, "command")
        ?: jsonField(argumentsJson, "cmd")
        ?: jsonField(argumentsJson, "script")
    val query = jsonField(argumentsJson, "query")
        ?: jsonField(argumentsJson, "pattern")
        ?: jsonField(argumentsJson, "search")

    val lowered = name.lowercase()
    return when {
        path != null && lowered.containsAny("read", "cat", "view", "open") -> "Membaca $path"
        path != null && lowered.containsAny("write", "create", "save") -> "Menulis $path"
        path != null && lowered.containsAny("edit", "patch", "replace", "apply") -> "Mengedit $path"
        lowered.containsAny("shell", "terminal", "bash", "exec", "command", "process") ->
            if (!command.isNullOrBlank()) {
                "Menjalankan: ${command.compact(56)}"
            } else {
                "Menjalankan perintah terminal..."
            }
        lowered.containsAny("search", "grep", "find", "glob") ->
            if (!query.isNullOrBlank()) "Mencari ${query.compact(40)}" else "Mencari di dalam proyek..."
        lowered.containsAny("list", "ls", "tree") -> "Mendaftar isi direktori..."
        lowered.containsAny("browser", "navigate", "click", "screenshot") -> "Mengendalikan browser..."
        lowered.containsAny("web", "fetch", "http", "download") -> "Mengambil data dari web..."
        lowered.containsAny("vision", "image", "screenshot") -> "Menganalisis gambar..."
        path != null -> "Mengakses $path"
        !query.isNullOrBlank() -> "Mencari ${query.compact(40)}"
        else -> "Menjalankan $name..."
    }
}

/** Ambil nilai string dari field JSON apa pun (tahan terhadap argumen tidak valid). */
fun jsonField(json: String, key: String): String? {
    if (json.isBlank()) return null
    return runCatching {
        val root: JsonElement = TOOL_DESC_JSON.parseToJsonElement(json)
        val value: JsonElement = root.jsonObject[key] ?: return@runCatching null
        val primitive: JsonPrimitive = value.jsonPrimitive
        primitive.content.takeIf { it.isNotBlank() && it != "null" }
    }.getOrNull()
}

private fun String.containsAny(vararg needles: String): Boolean =
    needles.any { this.contains(it) }

private fun String.compact(max: Int): String {
    val single = replace(Regex("\\s+"), " ").trim()
    return if (single.length <= max) single else single.take(max - 1) + "…"
}
