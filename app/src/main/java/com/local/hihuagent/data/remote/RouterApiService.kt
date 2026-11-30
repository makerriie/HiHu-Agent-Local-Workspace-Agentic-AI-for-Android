package com.local.hihuagent.data.remote

import com.local.hihuagent.data.local.normalizeBaseUrl
import com.local.hihuagent.data.model.ComboModel
import com.local.hihuagent.data.model.ProbeStatus
import java.io.IOException
import java.net.ConnectException
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.ConnectionPool
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/** MediaType JSON untuk body request. */
internal val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

/** Konfigurasi JSON yang toleran terhadap field tambahan dari server lokal. */
internal val sharedJson: Json = Json {
    ignoreUnknownKeys = true
    isLenient = true
    coerceInputValues = true
    encodeDefaults = false
}

/**
 * Client bersama untuk request pendek (daftar combo, ping, polling /runs).
 */
internal val httpClient: OkHttpClient by lazy {
    OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .callTimeout(30, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .connectionPool(ConnectionPool(2, 1, TimeUnit.MINUTES))
        .build()
}

/**
 * Client khusus SSE: read timeout dimatikan karena stream bisa lama menganggur.
 */
internal val streamingHttpClient: OkHttpClient by lazy {
    httpClient.newBuilder()
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .callTimeout(0, TimeUnit.MILLISECONDS)
        .build()
}

/** Client probe cepat untuk tombol "Test Koneksi". */
internal val probeHttpClient: OkHttpClient by lazy {
    httpClient.newBuilder()
        .readTimeout(5, TimeUnit.SECONDS)
        .callTimeout(7, TimeUnit.SECONDS)
        .build()
}

/** Gabungkan base URL dengan path, memaksa segmen "/v1" bila belum ada. */
internal fun buildUrl(baseUrl: String, path: String): String {
    val raw = baseUrl.normalizeBaseUrl()
    if (raw.isEmpty()) return path
    val base = if (raw.contains("/v1")) raw else "$raw/v1"
    val suffix = if (path.startsWith("/")) path else "/$path"
    return base.trimEnd('/') + suffix
}

/**
 * URL untuk dashboard API 9Router (/api/...). Prefix "/v1" pada base URL pengguna
 * HARUS dibuang: endpoint statistik hidup di root, bukan di bawah /v1.
 * "http://localhost:20128/v1" + "/api/usage/stats" -> "http://localhost:20128/api/usage/stats".
 */
internal fun buildDashboardUrl(baseUrl: String, path: String): String {
    var base = baseUrl.normalizeBaseUrl().trimEnd('/')
    if (base.endsWith("/v1")) base = base.dropLast(3).trimEnd('/')
    val suffix = if (path.startsWith("/")) path else "/$path"
    return base + suffix
}

/**
 * Autentikasi dashboard 9Router: token CLI (header x-9r-cli-token) dan/atau
 * cookie sesi auth_token hasil POST /api/auth/login.
 */
internal fun Request.Builder.applyDashboardAuth(
    cliToken: String,
    sessionCookie: String?,
): Request.Builder {
    if (cliToken.isNotBlank()) header("x-9r-cli-token", cliToken.trim())
    if (!sessionCookie.isNullOrBlank()) header("Cookie", "auth_token=$sessionCookie")
    return this
}

internal fun Request.Builder.applyAuth(apiKey: String): Request.Builder =
    if (apiKey.isNotBlank()) header("Authorization", "Bearer ${apiKey.trim()}") else this

internal fun Throwable.friendlyMessage(): String = when (this) {
    is UnknownHostException -> "host tidak ditemukan (${message.orEmpty()})"
    is ConnectException -> "koneksi ditolak — pastikan server Termux berjalan"
    is SocketTimeoutException -> "timeout — server tidak merespons"
    is IOException -> message ?: "IO error"
    else -> message ?: this::class.java.simpleName
}

// ---------------------------------------------------------------------------
// Helper JSON toleran
// ---------------------------------------------------------------------------

internal fun JsonElement?.asObjectOrNull(): JsonObject? = this as? JsonObject

internal fun JsonElement?.asArrayOrNull(): JsonArray? = this as? JsonArray

internal fun JsonObject.stringOrNull(key: String): String? {
    val element: JsonElement = this[key] ?: return null
    if (element is JsonNull) return null
    return runCatching { element.jsonPrimitive }.getOrNull()
        ?.let { primitive: JsonPrimitive -> primitive.contentOrNull }
        ?.takeIf { it.isNotBlank() && it != "null" }
}

internal fun JsonObject.intOrNull(key: String): Int? =
    stringOrNull(key)?.toDoubleOrNull()?.toInt()

internal fun JsonObject.longOrNull(key: String): Long? =
    stringOrNull(key)?.toDoubleOrNull()?.toLong()

internal fun JsonObject.doubleOrNull(key: String): Double? =
    stringOrNull(key)?.toDoubleOrNull()

internal fun JsonObject.booleanOrNull(key: String): Boolean? =
    stringOrNull(key)?.toBooleanStrictOrNull()

internal fun JsonObject.objectOrNull(key: String): JsonObject? =
    (this[key] as? JsonObject)

internal fun JsonObject.arrayOrNull(key: String): JsonArray? =
    (this[key] as? JsonArray)

internal fun String.parseJsonObjectOrNull(): JsonObject? =
    runCatching { sharedJson.parseToJsonElement(this).jsonObject }.getOrNull()

/**
 * Parser daftar model/combo 9Router yang tahan berbagai bentuk respons:
 * {"data":[{"id":...}]}, {"models":[...]}, atau ["nama", "nama2"].
 */
internal fun parseCombos(raw: String): List<ComboModel> {
    if (raw.isBlank()) return emptyList()
    val root: JsonElement = runCatching { sharedJson.parseToJsonElement(raw) }.getOrNull()
        ?: return emptyList()

    val array: JsonArray = when (root) {
        is JsonArray -> root
        is JsonObject -> root.arrayOrNull("data")
            ?: root.arrayOrNull("models")
            ?: root.arrayOrNull("combos")
            ?: root.arrayOrNull("result")
            ?: JsonArray(emptyList())
        else -> JsonArray(emptyList())
    }

    return array.mapNotNull { element: JsonElement ->
        when (element) {
            is JsonPrimitive -> element.contentOrNull
                ?.takeIf { it.isNotBlank() }
                ?.let { ComboModel(id = it) }

            is JsonObject -> {
                val id = element.stringOrNull("id")
                    ?: element.stringOrNull("name")
                    ?: element.stringOrNull("model")
                    ?: element.stringOrNull("combo")
                if (id == null) {
                    null
                } else {
                    ComboModel(
                        id = id,
                        label = element.stringOrNull("label")
                            ?: element.stringOrNull("display_name")
                            ?: element.stringOrNull("title")
                            ?: id,
                        ownedBy = element.stringOrNull("owned_by"),
                        created = element.longOrNull("created"),
                    )
                }
            }

            else -> null
        }
    }.distinctBy { it.id }
}

/**
 * Ringkasan pemakaian dari dashboard 9Router.
 *
 * [supported] true bila endpoint statistik menjawab 200; [authenticated] false
 * berarti 401 (token CLI / password dashboard belum diisi di Pengaturan).
 */
data class RouterUsageSnapshot(
    val supported: Boolean = false,
    val authenticated: Boolean = false,
    val note: String = "",
    val totalRequests: Int = 0,
    val promptTokens: Long = 0L,
    val completionTokens: Long = 0L,
    val cachedTokens: Long = 0L,
    val cost: Double = 0.0,
    val models: List<ModelUsage> = emptyList(),
    val accounts: List<AccountStatus> = emptyList(),
    val fetchedAt: Long = 0L,
) {
    val totalTokens: Long get() = promptTokens + completionTokens
}

/** Satu baris distribusi per model dari objek byModel. */
data class ModelUsage(
    val model: String,
    val provider: String,
    val requests: Int,
    val promptTokens: Long,
    val completionTokens: Long,
    val cost: Double,
) {
    val tokens: Long get() = promptTokens + completionTokens
}

/** Satu akun/koneksi di pool rotasi 9Router (dari /api/providers). */
data class AccountStatus(
    val name: String,
    val provider: String,
    val testStatus: String,
    val errorCode: String,
    val backoffLevel: Int,
    val enabled: Boolean,
    val requests: Int,
) {
    /** Aktif = bisa dipakai; selain itu sedang cooldown / dibatasi / error. */
    val healthy: Boolean get() = enabled && testStatus.equals("active", ignoreCase = true)
}

/** Hasil satu request dashboard: kode HTTP + body mentah. */
internal data class DashboardResponse(val code: Int, val body: String)

/**
 * Client 9Router (default http://localhost:20128/v1).
 */
class RouterApiService(private val client: OkHttpClient = httpClient) {

    /** GET /models — daftar combo/model aktif. */
    suspend fun fetchCombos(baseUrl: String, apiKey: String): Result<List<ComboModel>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val request = Request.Builder()
                    .url(buildUrl(baseUrl, "/models"))
                    .get()
                    .applyAuth(apiKey)
                    .build()

                client.newCall(request).execute().use { response ->
                    val body = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        throw IOException("HTTP ${response.code} ${response.message}")
                    }
                    parseCombos(body)
                }
            }
        }

    /** Probe singkat sebuah endpoint untuk tombol Test Koneksi (dengan latensi). */
    suspend fun probe(baseUrl: String, apiKey: String, label: String = "9Router"): ProbeStatus =
        withContext(Dispatchers.IO) {
            val startedAt = System.currentTimeMillis()
            runCatching {
                val request = Request.Builder()
                    .url(buildUrl(baseUrl, "/models"))
                    .get()
                    .applyAuth(apiKey)
                    .build()

                probeHttpClient.newCall(request).execute().use { response ->
                    val elapsed = System.currentTimeMillis() - startedAt
                    val body = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        ProbeStatus(label, false, "HTTP ${response.code} • ${elapsed}ms")
                    } else {
                        val combos = runCatching { parseCombos(body) }.getOrDefault(emptyList())
                        val detail = if (combos.isEmpty()) {
                            "${elapsed}ms • respons OK, daftar combo kosong"
                        } else {
                            "${elapsed}ms • ${combos.size} combo terdeteksi"
                        }
                        ProbeStatus(label, true, detail)
                    }
                }
            }.getOrElse { error: Throwable ->
                val elapsed = System.currentTimeMillis() - startedAt
                ProbeStatus(label, false, "${error.friendlyMessage()} • ${elapsed}ms")
            }
        }

    /**
     * Baca statistik asli 9Router:
     *   1. autentikasi (token CLI, atau login password -> cookie auth_token),
     *   2. GET /api/usage/stats (total request, token, biaya, byModel/byAccount),
     *   3. GET /api/providers   (status tiap akun pool: active / 429 / 503 / cooldown).
     */
    suspend fun fetchUsage(
        baseUrl: String,
        cliToken: String = "",
        password: String = "",
    ): RouterUsageSnapshot = withContext(Dispatchers.IO) {
        var cookie: String? = null
        if (cliToken.isBlank() && password.isNotBlank()) {
            cookie = runCatching { login(baseUrl, password) }.getOrNull()
        }

        val stats = runCatching {
            getDashboard(baseUrl, "/api/usage/stats", cliToken, cookie)
        }.getOrNull()

        if (stats == null) {
            return@withContext RouterUsageSnapshot(
                supported = false,
                authenticated = false,
                note = "9Router tidak merespons",
                fetchedAt = System.currentTimeMillis(),
            )
        }
        if (stats.code == 401 || stats.code == 403) {
            return@withContext RouterUsageSnapshot(
                supported = true,
                authenticated = false,
                note = "butuh token CLI atau password dashboard 9Router",
                fetchedAt = System.currentTimeMillis(),
            )
        }
        if (stats.code != 200) {
            return@withContext RouterUsageSnapshot(
                supported = false,
                authenticated = true,
                note = "HTTP ${stats.code} pada /api/usage/stats",
                fetchedAt = System.currentTimeMillis(),
            )
        }

        val parsed = parseUsageStats(stats.body)
            ?: return@withContext RouterUsageSnapshot(
                supported = false,
                authenticated = true,
                note = "bentuk JSON /api/usage/stats tidak dikenali",
                fetchedAt = System.currentTimeMillis(),
            )

        val providers = runCatching {
            getDashboard(baseUrl, "/api/providers", cliToken, cookie)
        }.getOrNull()
        val accounts = providers?.takeIf { it.code == 200 }
            ?.let { parseAccountPool(it.body, parsed.requestsByAccount) }
            .orEmpty()

        parsed.snapshot.copy(accounts = accounts, fetchedAt = System.currentTimeMillis())
    }

    /** Status pool saja (dipakai panel monitor/diagnostik). */
    suspend fun fetchPool(
        baseUrl: String,
        cliToken: String = "",
        password: String = "",
    ): List<AccountStatus> = fetchUsage(baseUrl, cliToken, password).accounts

    /** Login dashboard: POST /api/auth/login {"password": ...} -> nilai cookie auth_token. */
    suspend fun login(baseUrl: String, password: String): String {
        val payload = buildJsonObject { put("password", password) }.toString()
        val request = Request.Builder()
            .url(buildDashboardUrl(baseUrl, "/api/auth/login"))
            .post(payload.toRequestBody(JSON_MEDIA_TYPE))
            .build()
        val cookie = probeHttpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("login 9Router HTTP ${response.code}")
            }
            response.headers.values("Set-Cookie")
                .firstNotNullOfOrNull { header -> extractCookieValue(header, "auth_token") }
        }
        return cookie ?: throw IOException("cookie auth_token tidak ada pada respons login")
    }

    private fun getDashboard(
        baseUrl: String,
        path: String,
        cliToken: String,
        cookie: String?,
    ): DashboardResponse {
        val request = Request.Builder()
            .url(buildDashboardUrl(baseUrl, path))
            .get()
            .applyDashboardAuth(cliToken, cookie)
            .header("Accept", "application/json")
            .build()
        return probeHttpClient.newCall(request).execute().use { response ->
            DashboardResponse(response.code, response.body?.string().orEmpty())
        }
    }

    /** Cek cepat apakah port 9Router hidup (tanpa memuat daftar model). */
    suspend fun isReachable(baseUrl: String, apiKey: String): Boolean =
        withContext(Dispatchers.IO) {
            runCatching {
                val request = Request.Builder()
                    .url(buildUrl(baseUrl, "/models"))
                    .get()
                    .applyAuth(apiKey)
                    .build()
                probeHttpClient.newCall(request).execute().use { response -> response.isSuccessful }
            }.getOrDefault(false)
        }

    /**
     * Cek level TCP ke host:port tanpa bergantung pada path HTTP apa pun.
     * Dipakai indikator "Connected / Offline" terhadap localhost:8642.
     */
    suspend fun isPortOpen(baseUrl: String): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val httpUrl = buildUrl(baseUrl, "/").toHttpUrlOrNull() ?: return@runCatching false
            Socket().use { socket ->
                socket.connect(InetSocketAddress(httpUrl.host, httpUrl.port), PORT_PROBE_TIMEOUT_MS)
                true
            }
        }.getOrDefault(false)
    }

    private companion object {
        const val PORT_PROBE_TIMEOUT_MS = 1500
    }
}

/** Ambil nilai satu cookie dari header Set-Cookie. */
internal fun extractCookieValue(header: String, name: String): String? {
    val prefix = "$name="
    if (!header.startsWith(prefix)) return null
    return header.removePrefix(prefix)
        .substringBefore(';')
        .trim()
        .takeIf { it.isNotBlank() }
}

/** Hasil parse /api/usage/stats + peta request per nama akun. */
internal data class ParsedUsage(
    val snapshot: RouterUsageSnapshot,
    val requestsByAccount: Map<String, Int>,
)

/**
 * Parser bentuk asli 9Router:
 * {"totalRequests":509,"totalPromptTokens":...,"totalCompletionTokens":...,
 *  "totalCachedTokens":...,"totalCost":2.62,"byModel":{...},"byAccount":{...}}
 */
internal fun parseUsageStats(raw: String): ParsedUsage? {
    val obj: JsonObject = raw.parseJsonObjectOrNull() ?: return null

    val requests = obj.intOrNull("totalRequests") ?: obj.intOrNull("total_requests") ?: 0
    val prompt = obj.longOrNull("totalPromptTokens") ?: obj.longOrNull("promptTokens") ?: 0L
    val completion = obj.longOrNull("totalCompletionTokens")
        ?: obj.longOrNull("completionTokens") ?: 0L
    val cached = obj.longOrNull("totalCachedTokens") ?: 0L
    val cost = obj.doubleOrNull("totalCost") ?: obj.doubleOrNull("cost") ?: 0.0

    // byModel: nama kunci sudah berformat "model (provider)".
    val models = mutableListOf<ModelUsage>()
    obj.objectOrNull("byModel")?.forEach { entry: Map.Entry<String, JsonElement> ->
        val value = entry.value.asObjectOrNull() ?: return@forEach
        models += ModelUsage(
            model = value.stringOrNull("rawModel") ?: entry.key,
            provider = value.stringOrNull("provider").orEmpty(),
            requests = value.intOrNull("requests") ?: 0,
            promptTokens = value.longOrNull("promptTokens") ?: 0L,
            completionTokens = value.longOrNull("completionTokens") ?: 0L,
            cost = value.doubleOrNull("cost") ?: 0.0,
        )
    }
    models.sortByDescending { it.tokens }

    // byAccount: tiap entri membawa field accountName (mis. "Deepseek1").
    val requestsByAccount = mutableMapOf<String, Int>()
    obj.objectOrNull("byAccount")?.forEach { entry: Map.Entry<String, JsonElement> ->
        val value = entry.value.asObjectOrNull() ?: return@forEach
        val name = value.stringOrNull("accountName") ?: return@forEach
        requestsByAccount[name] =
            (requestsByAccount[name] ?: 0) + (value.intOrNull("requests") ?: 0)
    }

    // Bila field total tidak dikirim, jumlahkan dari byModel agar tetap terisi.
    val promptFinal = if (prompt > 0L) prompt else models.sumOf { it.promptTokens }
    val completionFinal = if (completion > 0L) completion else models.sumOf { it.completionTokens }
    val requestsFinal = if (requests > 0) requests else models.sumOf { it.requests }

    return ParsedUsage(
        snapshot = RouterUsageSnapshot(
            supported = true,
            authenticated = true,
            totalRequests = requestsFinal,
            promptTokens = promptFinal,
            completionTokens = completionFinal,
            cachedTokens = cached,
            cost = cost,
            models = models,
        ),
        requestsByAccount = requestsByAccount,
    )
}

/**
 * Parser /api/providers -> daftar akun pool. Field nyata yang dipakai:
 * name, provider, isActive, testStatus ("active"/"unavailable"), errorCode
 * ("429"/"503"), backoffLevel, priority.
 */
internal fun parseAccountPool(
    raw: String,
    requestsByAccount: Map<String, Int>,
): List<AccountStatus> {
    val root: JsonElement = runCatching { sharedJson.parseToJsonElement(raw) }.getOrNull()
        ?: return emptyList()
    val array = when (root) {
        is JsonArray -> root
        is JsonObject -> root.arrayOrNull("connections")
            ?: root.arrayOrNull("providers")
            ?: root.arrayOrNull("data")
            ?: JsonArray(emptyList())
        else -> JsonArray(emptyList())
    }

    return array.mapNotNull { element: JsonElement ->
        val obj = element.asObjectOrNull() ?: return@mapNotNull null
        val name = obj.stringOrNull("name") ?: obj.stringOrNull("email") ?: return@mapNotNull null
        AccountStatus(
            name = name,
            provider = obj.stringOrNull("provider").orEmpty(),
            testStatus = obj.stringOrNull("testStatus") ?: "unknown",
            errorCode = obj.stringOrNull("errorCode").orEmpty(),
            backoffLevel = obj.intOrNull("backoffLevel") ?: 0,
            enabled = obj.booleanOrNull("isActive") ?: true,
            requests = requestsByAccount.entries
                .firstOrNull { (key: String, _: Int) -> key.equals(name, ignoreCase = true) }
                ?.value ?: 0,
        )
    }.sortedWith(compareBy({ it.provider }, { it.name }))
}