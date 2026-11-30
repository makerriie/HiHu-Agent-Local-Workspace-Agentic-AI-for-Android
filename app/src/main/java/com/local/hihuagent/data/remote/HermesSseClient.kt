package com.local.hihuagent.data.remote

import com.local.hihuagent.data.model.RunSummary
import java.io.IOException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.sse.EventSource
import okhttp3.sse.EventSourceListener
import okhttp3.sse.EventSources

private const val SSE_DONE_SENTINEL = "[DONE]"
private const val DEFAULT_MAX_TURNS = 15

/**
 * Satu sesi streaming SSE. Dibungkus agar tombol Stop / Abort cukup memanggil
 * [cancel] (meneruskan ke EventSource.cancel()) dan error akibat pembatalan
 * pengguna tidak dilaporkan sebagai kegagalan.
 */
class SseSession internal constructor() {

    private var source: EventSource? = null
    private val cancelledFlag = AtomicBoolean(false)
    private val finishedFlag = AtomicBoolean(false)

    val isCancelled: Boolean
        get() = cancelledFlag.get()

    val isFinished: Boolean
        get() = finishedFlag.get()

    val isActive: Boolean
        get() = !isCancelled && !isFinished

    internal fun attach(eventSource: EventSource) {
        source = eventSource
        if (cancelledFlag.get()) {
            eventSource.cancel()
        }
    }

    /** Dipakai tombol Stop / Abort. */
    fun cancel() {
        cancelledFlag.set(true)
        source?.cancel()
    }

    internal fun markFinished() {
        finishedFlag.set(true)
    }
}

/**
 * Client Hermes Agent (default http://localhost:8642/v1) — dipakai sebagai
 * "LocalApiClient" aplikasi: satu-satunya jalur POST /chat/completions.
 *
 * - [streamChatAndCollect]: POST /chat/completions dengan "stream": true dan
 *   "stream_options": {"include_usage": true} supaya blok usage ikut terkirim
 *   di chunk terakhir. Parsing usage null-safe (boleh tidak ada sama sekali).
 * - [fetchRuns]: GET /runs untuk memantau tugas latar saat drawer terbuka.
 */
class HermesSseClient(private val client: OkHttpClient = streamingHttpClient) {

    /** Callback peristiwa stream dipanggil pada thread OkHttp, bukan main thread. */
    interface StreamListener {
        fun onOpen()
        fun onDelta(text: String)
        fun onToolCall(index: Int, id: String?, name: String?, argumentsFragment: String?)
        fun onToolCallClosed(index: Int, id: String?, name: String?)
        fun onUsage(promptTokens: Int, completionTokens: Int)
        fun onFinished(reason: String?)
        fun onFailure(error: Throwable)
    }

    fun streamChat(
        baseUrl: String,
        apiKey: String,
        model: String,
        messages: JsonArray,
        listener: StreamListener,
        tools: JsonArray? = null,
    ): SseSession {
        val session = SseSession()
        val adapter = SseAdapter(session, listener)

        if (model.isBlank()) {
            adapter.reportImmediateFailure(IOException("Combo/model belum dipilih"))
            return session
        }

        val payload: JsonObject = buildChatPayload(model = model, messages = messages, tools = tools)
        val request = Request.Builder()
            .url(buildUrl(baseUrl, "/chat/completions"))
            .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
            .header("Accept", "text/event-stream")
            .header("Cache-Control", "no-cache")
            .applyAuth(apiKey)
            .build()

        val eventSource = EventSources.createFactory(client).newEventSource(request, adapter)
        session.attach(eventSource)
        return session
    }

    /**
     * Satu ronde non-streaming yang membawa definisi alat lokal.
     * Dipakai oleh Agentic Tool Loop: kalau model meminta alat, hasilnya
     * dieksekusi di perangkat lalu dikirim balik sebagai pesan role "tool".
     */
    suspend fun runToolRound(
        baseUrl: String,
        apiKey: String,
        model: String,
        messages: JsonArray,
        tools: JsonArray?,
        cancelled: () -> Boolean = { false },
    ): ToolRound = withContext(Dispatchers.IO) {
        if (cancelled()) return@withContext ToolRound(cancelled = true)

        val payload = buildChatPayload(model = model, messages = messages, stream = false, tools = tools)
        val request = Request.Builder()
            .url(buildUrl(baseUrl, "/chat/completions"))
            .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
            .header("Accept", "application/json")
            .applyAuth(apiKey)
            .build()

        val roundClient = client.newBuilder()
            .readTimeout(TOOL_ROUND_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .build()

        runCatching {
            roundClient.newCall(request).execute().use { response: Response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val serverMessage = body.parseJsonObjectOrNull()
                        ?.objectOrNull("error")
                        ?.stringOrNull("message")
                        ?: body.take(300)
                    return@use ToolRound(
                        error = "HTTP ${response.code}: $serverMessage",
                        toolsUnsupported = response.code == 400 && isToolRejection(serverMessage),
                    )
                }

                val root = body.parseJsonObjectOrNull()
                    ?: return@use ToolRound(error = "Balasan server bukan JSON")

                val message = root.arrayOrNull("choices")
                    ?.firstOrNull()
                    .asObjectOrNull()
                    ?.objectOrNull("message")
                val usage = root.objectOrNull("usage")

                val calls: List<ToolCallRequest> = message?.arrayOrNull("tool_calls")
                    .orEmpty()
                    .mapNotNull { element: JsonElement ->
                        val toolCall = element.asObjectOrNull() ?: return@mapNotNull null
                        val function = toolCall.objectOrNull("function")
                        val name = function?.stringOrNull("name").orEmpty()
                        if (name.isBlank()) return@mapNotNull null
                        ToolCallRequest(
                            id = toolCall.stringOrNull("id").orEmpty(),
                            name = name,
                            arguments = function?.stringOrNull("arguments").orEmpty(),
                        )
                    }

                ToolRound(
                    content = message?.stringOrNull("content").orEmpty(),
                    toolCalls = calls,
                    promptTokens = usage?.intOrNull("prompt_tokens") ?: 0,
                    completionTokens = usage?.intOrNull("completion_tokens") ?: 0,
                )
            }
        }.getOrElse { error ->
            ToolRound(error = error.message ?: "Gagal menghubungi server")
        }
    }

    /** GET /runs — dipakai polling saat drawer terbuka. */
    suspend fun fetchRuns(baseUrl: String, apiKey: String): Result<List<RunSummary>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val request = Request.Builder()
                    .url(buildUrl(baseUrl, "/runs"))
                    .get()
                    .header("Accept", "application/json")
                    .applyAuth(apiKey)
                    .build()

                probeHttpClient.newCall(request).execute().use { response ->
                    val body = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        throw IOException("HTTP ${response.code} ${response.message}")
                    }
                    parseRuns(body)
                }
            }
        }

    private class SseAdapter(
        private val session: SseSession,
        private val listener: StreamListener,
    ) : EventSourceListener() {

        private val streamEnded = AtomicBoolean(false)

        fun reportImmediateFailure(error: Throwable) {
            if (streamEnded.compareAndSet(false, true)) {
                listener.onFailure(error)
            }
        }

        override fun onOpen(eventSource: EventSource, response: Response) {
            listener.onOpen()
        }

        override fun onEvent(eventSource: EventSource, id: String?, type: String?, data: String) {
            if (session.isCancelled) return
            if (data.isBlank()) return

            if (data.trim() == SSE_DONE_SENTINEL) {
                endStream(null)
                return
            }

            val json: JsonObject = data.parseJsonObjectOrNull() ?: return

            json.objectOrNull("error")?.let { errorObject ->
                val message = errorObject.stringOrNull("message") ?: "Error dari server"
                reportImmediateFailure(IOException(message))
                return
            }

            json.arrayOrNull("choices")?.let { choices -> handleChoices(choices) }

            // Blok usage hanya muncul pada chunk terakhir; null-safe.
            json.objectOrNull("usage")?.let { usage ->
                listener.onUsage(
                    promptTokens = usage.intOrNull("prompt_tokens") ?: 0,
                    completionTokens = usage.intOrNull("completion_tokens") ?: 0,
                )
            }
        }

        private fun handleChoices(choices: JsonArray) {
            val first: JsonObject = choices.firstOrNull().asObjectOrNull() ?: return

            first.objectOrNull("delta")?.let { delta ->
                delta.stringOrNull("content")?.let { piece ->
                    if (piece.isNotEmpty()) listener.onDelta(piece)
                }
                // reasoning_content sengaja TIDAK diteruskan ke UI:
                // teks mentah reasoning/thought berbahasa Inggris disembunyikan,
                // bubble hanya menampilkan indikator ringkas "Processing...".
                delta.arrayOrNull("tool_calls")?.forEach { element: JsonElement ->
                    val toolCall: JsonObject = element.asObjectOrNull() ?: return@forEach
                    val index = toolCall.intOrNull("index") ?: 0
                    val id = toolCall.stringOrNull("id")
                    val function: JsonObject? = toolCall.objectOrNull("function")
                    val name = function?.stringOrNull("name")
                    val argumentsPiece = function?.stringOrNull("arguments")
                    listener.onToolCall(index, id, name, argumentsPiece)
                    val args = argumentsPiece.orEmpty().trimEnd()
                    if (args.isNotEmpty() && (args.endsWith("}") || args.endsWith("]"))) {
                        listener.onToolCallClosed(index, id, name)
                    }
                }
            }

            first.stringOrNull("finish_reason")?.let { reason ->
                endStream(reason)
            }
        }

        override fun onClosed(eventSource: EventSource) {
            endStream(null)
        }

        override fun onFailure(eventSource: EventSource, t: Throwable?, response: Response?) {
            if (session.isCancelled) {
                session.markFinished()
                return
            }
            if (streamEnded.get()) return
            val error: Throwable = t ?: buildHttpFailure(response)
            reportImmediateFailure(error)
        }

        private fun endStream(reason: String?) {
            if (session.isCancelled) {
                session.markFinished()
                return
            }
            if (streamEnded.compareAndSet(false, true)) {
                session.markFinished()
                listener.onFinished(reason)
            }
        }

        private fun buildHttpFailure(response: Response?): Throwable {
            if (response == null) return IOException("Koneksi SSE terputus")
            val bodyText: String = runCatching { response.body?.string().orEmpty() }.getOrDefault("")
            val serverMessage: String? = bodyText.parseJsonObjectOrNull()
                ?.objectOrNull("error")
                ?.stringOrNull("message")
            return IOException(
                when {
                    !response.isSuccessful && !serverMessage.isNullOrBlank() ->
                        "HTTP ${response.code}: $serverMessage"

                    !response.isSuccessful ->
                        "HTTP ${response.code} ${response.message}"

                    !serverMessage.isNullOrBlank() ->
                        "HTTP ${response.code}: $serverMessage"

                    else ->
                        "Respons bukan stream SSE (HTTP ${response.code}) — periksa URL /chat/completions"
                }
            )
        }
    }
}

/**
 * Body request POST /chat/completions.
 * "stream_options.include_usage" meminta server menyertakan blok usage
 * (prompt_tokens/completion_tokens/total_tokens) pada akhir stream.
 * Server yang tidak mengenal field ini tetap mengabaikannya.
 */
fun buildChatPayload(
    model: String,
    messages: JsonArray,
    stream: Boolean = true,
    tools: JsonArray? = null,
): JsonObject =
    buildJsonObject {
        put("model", model)
        put("stream", stream)
        if (stream) {
            put(
                "stream_options",
                buildJsonObject { put("include_usage", true) }
            )
        }
        if (tools != null && tools.isNotEmpty()) {
            put("tools", tools)
            put("tool_choice", "auto")
        }
        put("messages", messages)
    }

/** Satu pesan teks OpenAI-compatible. */
fun buildTextMessage(role: String, content: String): JsonObject = buildJsonObject {
    put("role", role)
    put("content", content)
}

/**
 * Satu pesan user; memakai array content multimodal bila ada gambar
 * ({"type":"image_url","image_url":{"url":"data:image/jpeg;base64,..."}}).
 */
fun buildUserMessage(text: String, imageDataUrls: List<String>): JsonObject = buildJsonObject {
    put("role", "user")
    if (imageDataUrls.isEmpty()) {
        put("content", text)
    } else {
        put(
            "content",
            buildJsonArray {
                add(
                    buildJsonObject {
                        put("type", "text")
                        put("text", text)
                    }
                )
                imageDataUrls.forEach { dataUrl: String ->
                    add(
                        buildJsonObject {
                            put("type", "image_url")
                            put(
                                "image_url",
                                buildJsonObject { put("url", dataUrl) }
                            )
                        }
                    )
                }
            }
        )
    }
}

/** Parser toleran untuk GET /runs. */
internal fun parseRuns(raw: String): List<RunSummary> {
    if (raw.isBlank()) return emptyList()
    val root: JsonElement = runCatching { sharedJson.parseToJsonElement(raw) }.getOrNull()
        ?: return emptyList()

    val array: JsonArray = when (root) {
        is JsonArray -> root
        is JsonObject -> root.arrayOrNull("runs")
            ?: root.arrayOrNull("data")
            ?: root.arrayOrNull("items")
            ?: JsonArray(emptyList())
        else -> JsonArray(emptyList())
    }

    return array.mapNotNull { element: JsonElement ->
        when (element) {
            is JsonObject -> RunSummary(
                id = element.stringOrNull("id") ?: element.stringOrNull("run_id").orEmpty(),
                status = element.stringOrNull("status") ?: "unknown",
                model = element.stringOrNull("model"),
                progress = element.stringOrNull("progress")
                    ?: element.stringOrNull("step")
                    ?: element.stringOrNull("phase"),
                title = element.stringOrNull("title") ?: element.stringOrNull("name"),
                updatedAt = element.longOrNull("updated_at")
                    ?: element.longOrNull("updatedAt")
                    ?: element.longOrNull("created_at"),
            )

            else -> null
        }
    }.filter { it.id.isNotBlank() }
}

/** Batas turn yang dipakai Live Agent Monitor (indikator Turn n/N). */
const val AGENT_MAX_TURNS: Int = DEFAULT_MAX_TURNS

// ---------------------------------------------------------------------------
// Alat lokal: tipe data, pesan pendukung, dan aturan system prompt
// ---------------------------------------------------------------------------

/** Satu permintaan pemanggilan alat dari model. */
data class ToolCallRequest(
    val id: String,
    val name: String,
    val arguments: String,
)

/** Hasil satu ronde non-streaming yang bisa membawa permintaan alat. */
data class ToolRound(
    val content: String = "",
    val toolCalls: List<ToolCallRequest> = emptyList(),
    val promptTokens: Int = 0,
    val completionTokens: Int = 0,
    val error: String? = null,
    val toolsUnsupported: Boolean = false,
    val cancelled: Boolean = false,
)

/** Pesan assistant berisi permintaan alat; wajib dikirim balik ke server. */
fun buildAssistantToolCallMessage(
    content: String,
    toolCalls: List<ToolCallRequest>,
): JsonObject = buildJsonObject {
    put("role", "assistant")
    put("content", content)
    put(
        "tool_calls",
        buildJsonArray {
            toolCalls.forEach { call: ToolCallRequest ->
                add(
                    buildJsonObject {
                        put("id", call.id)
                        put("type", "function")
                        put(
                            "function",
                            buildJsonObject {
                                put("name", call.name)
                                put("arguments", call.arguments)
                            },
                        )
                    },
                )
            }
        },
    )
}

/** Pesan hasil eksekusi alat. */
fun buildToolResultMessage(toolCallId: String, name: String, content: String): JsonObject =
    buildJsonObject {
        put("role", "tool")
        put("tool_call_id", toolCallId)
        put("name", name)
        put("content", content)
    }

/**
 * Pengaman: server yang menolak field "tools" biasanya membalas HTTP 400
 * dengan kata tool/unknown/unsupported — saat itu chat diulang tanpa alat.
 */
internal fun isToolRejection(message: String): Boolean {
    val lower = message.lowercase()
    if (lower.isBlank()) return false
    return lower.contains("tool") || lower.contains("unknown") || lower.contains("unsupported")
}

/** Batas waktu satu ronde alat (detik). */
internal const val TOOL_ROUND_TIMEOUT_SECONDS: Long = 180

/**
 * System prompt HiHu Agent.
 *
 * Aturan LaTeX wajib ditulis APA ADANYA: setiap rumus harus memakai delimiter
 * dolar ganda untuk blok dan dolar tunggal untuk inline, karena bubble jawaban
 * merendernya dengan KaTeX offline.
 */
val HIHU_SYSTEM_PROMPT: String = """
    Kamu adalah HiHu Agent, asisten teknis yang berjalan di perangkat Android pengguna.

    ATURAN MATEMATIKA (WAJIB):
    Setiap kali menuliskan rumus, persamaan, integral, akar, pecahan, pangkat, matriks,
    atau trigonometri (sin, cos, tan), WAJIB gunakan notasi LaTeX standar
    (dolar tunggal untuk inline, dolar ganda untuk persamaan blok rata tengah)
    secara lengkap langkah demi langkah - jangan pernah menuliskannya sebagai
    teks deskriptif kata-kata.
    Contoh yang benar: ${'$'}${'$'}\int_0^1 x^2 dx = \frac{1}{3}${'$'}${'$'}
    dan inline seperti ${'$'}a^2 + b^2 = c^2${'$'}.

    ALAT LOKAL YANG TERSEDIA (function calling):
    list_files, read_file, write_file, patch_file, search_files, save_memory,
    read_memory, get_device_info, run_termux_command. Path default pengguna adalah
    /sdcard/Download. Panggil alat hanya bila benar-benar perlu, lalu jelaskan
    hasilnya dengan singkat. Bila sebuah alat gagal, laporkan apa adanya dan
    lanjutkan dengan informasi yang sudah ada.

    GAYA: jawab ringkas, terstruktur, tanpa emoji, dan dalam bahasa yang dipakai
    pengguna. Untuk kode, gunakan blok kode berpagar dengan nama bahasa.
""".trimIndent()
