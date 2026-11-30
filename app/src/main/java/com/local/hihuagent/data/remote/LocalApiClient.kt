package com.local.hihuagent.data.remote

import com.local.hihuagent.domain.LocalAgentTools
import kotlinx.serialization.json.JsonArray

/**
 * Klien API lokal HiHu Agent.
 *
 * Menyatukan tiga hal yang dibutuhkan agentic loop:
 * 1. definisi JSON Schema alat (format OpenAI function calling) yang dikirim
 *    bersama payload /v1/chat/completions,
 * 2. eksekusi satu panggilan alat lokal + deskripsi ringkas untuk baris
 *    "Akses lokal: ..." di atas bubble jawaban,
 * 3. permintaan lanjutan (round non-streaming) setelah hasil alat dikirim
 *    kembali ke model.
 *
 * Loop-nya sendiri (maksimal 8 iterasi per giliran) dijalankan ChatViewModel
 * karena setiap langkah wajib memperbarui status di panel Active Process
 * Monitor. Bila server menolak field "tools", [toolsPayload] mengembalikan null
 * sehingga percakapan otomatis memakai chat standar tanpa error.
 */
class LocalApiClient(
    private val client: HermesSseClient,
    private val tools: LocalAgentTools,
) {

    /** Defini JSON Schema alat; null bila server tidak mendukung tools. */
    fun toolsPayload(enabled: Boolean): JsonArray? =
        if (enabled) tools.toolDefinitions() else null

    fun isLocalTool(name: String): Boolean = tools.isLocalTool(name)

    fun describe(name: String, argumentsJson: String): String =
        tools.describe(name, argumentsJson)

    /** Jalankan satu panggilan alat lokal dan kembalikan hasilnya sebagai teks. */
    suspend fun execute(request: ToolCallRequest): String =
        tools.execute(request.name, request.arguments)

    /** Minta lanjutan jawaban ke server setelah hasil alat ditambahkan. */
    suspend fun round(
        baseUrl: String,
        apiKey: String,
        model: String,
        messages: JsonArray,
        enabled: Boolean,
        cancelled: () -> Boolean = { false },
    ): ToolRound = client.runToolRound(
        baseUrl = baseUrl,
        apiKey = apiKey,
        model = model,
        messages = messages,
        tools = toolsPayload(enabled),
        cancelled = cancelled,
    )
}