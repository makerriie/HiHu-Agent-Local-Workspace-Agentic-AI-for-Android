package com.local.hihuagent.data.local

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.local.hihuagent.data.model.UsageStats
import com.local.hihuagent.domain.LocalAgentTools
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/**
 * Default endpoint lokal.
 * PENTING: gunakan "localhost", bukan "127.0.0.1" — sebagian perangkat Android
 * membinding server Termux ke IPv6 sehingga koneksi ke 127.0.0.1 ditolak.
 */
const val DEFAULT_HERMES_URL: String = "http://localhost:8642/v1"
const val DEFAULT_ROUTER_URL: String = "http://localhost:20128/v1"

/** Mode tema default saat aplikasi pertama dijalankan. */
const val DEFAULT_THEME_MODE: String = "dark"

/** Sapaan default pada Welcome Screen bila pengguna belum mengisi username. */
const val DEFAULT_USERNAME: String = "user"

/** Konfigurasi koneksi & preferensi tampilan yang dipersist di Preferences DataStore. */
data class AppSettings(
    val hermesUrl: String = DEFAULT_HERMES_URL,
    val routerUrl: String = DEFAULT_ROUTER_URL,
    val apiKey: String = "",
    val selectedCombo: String = "",
    /** "dark" atau "light". */
    val themeMode: String = DEFAULT_THEME_MODE,
    /**
     * Token CLI 9Router (16 hex) — dibaca dashboard 9Router lewat header
     * x-9r-cli-token. Didapat dari halaman dashboard CLI Tools / perintah CLI.
     */
    val routerToken: String = "",
    /** Password dashboard 9Router; dipakai untuk login dan memperoleh cookie auth_token. */
    val routerPassword: String = "",
    /** Nama pengguna yang disapa pada Welcome Screen; default "user". */
    val username: String = DEFAULT_USERNAME,
    /** Kunci Bearer shell bridge Termux (port 8643); kosong = pakai default. */
    val bridgeKey: String = LocalAgentTools.DEFAULT_BRIDGE_KEY,
    /**
     * true = endpoint chat AI memakai [hermesUrl] sendiri;
     * false (default) = endpoint chat otomatis mengikuti [routerUrl].
     */
    val useCustomAgentUrl: Boolean = false,
)

private val Context.hihuSettingsStore by preferencesDataStore(name = "hihu_settings")

/** Tanggal lokal yyyy-MM-dd untuk reset harian statistik token. */
fun todayStamp(now: Long = System.currentTimeMillis()): String =
    SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(now))

/** Baca/tulis pengaturan koneksi, preferensi tema, dan statistik token lokal. */
class SettingsPrefs(private val context: Context) {

    private object Keys {
        val HERMES_URL: Preferences.Key<String> = stringPreferencesKey("hermes_url")
        val ROUTER_URL: Preferences.Key<String> = stringPreferencesKey("router_url")
        val API_KEY: Preferences.Key<String> = stringPreferencesKey("api_key")
        val SELECTED_COMBO: Preferences.Key<String> = stringPreferencesKey("selected_combo")
        val THEME_MODE: Preferences.Key<String> = stringPreferencesKey("theme_mode")
        val ROUTER_TOKEN: Preferences.Key<String> = stringPreferencesKey("router_cli_token")
        val ROUTER_PASSWORD: Preferences.Key<String> = stringPreferencesKey("router_password")
        val USERNAME: Preferences.Key<String> = stringPreferencesKey("username")
        val BRIDGE_KEY: Preferences.Key<String> = stringPreferencesKey("bridge_key")
        val USE_CUSTOM_AGENT_URL: Preferences.Key<Boolean> =
            booleanPreferencesKey("use_custom_agent_url")

        val SESSION_PROMPT: Preferences.Key<Long> = longPreferencesKey("usage_session_prompt")
        val SESSION_COMPLETION: Preferences.Key<Long> = longPreferencesKey("usage_session_completion")
        val DAILY_PROMPT: Preferences.Key<Long> = longPreferencesKey("usage_daily_prompt")
        val DAILY_COMPLETION: Preferences.Key<Long> = longPreferencesKey("usage_daily_completion")
        val DAILY_REQUESTS: Preferences.Key<Int> = intPreferencesKey("usage_daily_requests")
        val DAILY_DATE: Preferences.Key<String> = stringPreferencesKey("usage_daily_date")
        val PER_COMBO: Preferences.Key<String> = stringPreferencesKey("usage_per_combo")
    }

    val settings: Flow<AppSettings> = context.applicationContext.hihuSettingsStore.data
        .map { prefs: Preferences -> prefs.toSettings() }

    /** Statistik token lokal (fallback bila endpoint statistik 9Router 404). */
    val usage: Flow<UsageStats> = context.applicationContext.hihuSettingsStore.data
        .map { prefs: Preferences -> prefs.toUsage() }

    suspend fun current(): AppSettings = settings.first()

    suspend fun currentUsage(): UsageStats = usage.first()

    suspend fun save(settings: AppSettings) {
        context.applicationContext.hihuSettingsStore.edit { prefs ->
            prefs[Keys.HERMES_URL] = settings.hermesUrl.trim().ifBlank { DEFAULT_HERMES_URL }
            prefs[Keys.ROUTER_URL] = settings.routerUrl.trim().ifBlank { DEFAULT_ROUTER_URL }
            prefs[Keys.API_KEY] = settings.apiKey.trim()
            prefs[Keys.SELECTED_COMBO] = settings.selectedCombo.trim()
            prefs[Keys.THEME_MODE] = settings.themeMode.trim().ifBlank { DEFAULT_THEME_MODE }
            prefs[Keys.ROUTER_TOKEN] = settings.routerToken.trim()
            prefs[Keys.ROUTER_PASSWORD] = settings.routerPassword.trim()
            prefs[Keys.USERNAME] = settings.username.trim().ifBlank { DEFAULT_USERNAME }
            prefs[Keys.BRIDGE_KEY] = settings.bridgeKey.trim()
            prefs[Keys.USE_CUSTOM_AGENT_URL] = settings.useCustomAgentUrl
        }
    }

    suspend fun saveSelectedCombo(combo: String) {
        context.applicationContext.hihuSettingsStore.edit { prefs ->
            prefs[Keys.SELECTED_COMBO] = combo.trim()
        }
    }

    suspend fun saveThemeMode(mode: String) {
        context.applicationContext.hihuSettingsStore.edit { prefs ->
            prefs[Keys.THEME_MODE] = mode.trim().ifBlank { DEFAULT_THEME_MODE }
        }
    }

    /**
     * Catat pemakaian token satu request. Bila tanggal lokal sudah berganti,
     * angka harian & porsi per combo direset lebih dulu.
     */
    suspend fun recordUsage(combo: String, promptTokens: Int, completionTokens: Int) {
        if (promptTokens <= 0 && completionTokens <= 0) return
        val today = todayStamp()
        context.applicationContext.hihuSettingsStore.edit { prefs ->
            val storedDate = prefs[Keys.DAILY_DATE].orEmpty()
            val sameDay = storedDate == today
            val dailyPrompt = if (sameDay) prefs[Keys.DAILY_PROMPT] ?: 0L else 0L
            val dailyCompletion = if (sameDay) prefs[Keys.DAILY_COMPLETION] ?: 0L else 0L
            val dailyRequests = if (sameDay) prefs[Keys.DAILY_REQUESTS] ?: 0 else 0
            val perCombo = if (sameDay) decodeComboMap(prefs[Keys.PER_COMBO].orEmpty()) else emptyMap()

            prefs[Keys.SESSION_PROMPT] = (prefs[Keys.SESSION_PROMPT] ?: 0L) + promptTokens
            prefs[Keys.SESSION_COMPLETION] = (prefs[Keys.SESSION_COMPLETION] ?: 0L) + completionTokens
            prefs[Keys.DAILY_PROMPT] = dailyPrompt + promptTokens
            prefs[Keys.DAILY_COMPLETION] = dailyCompletion + completionTokens
            prefs[Keys.DAILY_REQUESTS] = dailyRequests + 1
            prefs[Keys.DAILY_DATE] = today
            val key = combo.ifBlank { "unknown" }
            val updated = perCombo.plus(key to (perCombo[key] ?: 0L) + promptTokens + completionTokens)
            prefs[Keys.PER_COMBO] = encodeComboMap(updated)
        }
    }

    /** Reset Statistik Lokal (tombol pada bottom sheet usage). */
    suspend fun resetUsage() {
        context.applicationContext.hihuSettingsStore.edit { prefs ->
            prefs[Keys.SESSION_PROMPT] = 0L
            prefs[Keys.SESSION_COMPLETION] = 0L
            prefs[Keys.DAILY_PROMPT] = 0L
            prefs[Keys.DAILY_COMPLETION] = 0L
            prefs[Keys.DAILY_REQUESTS] = 0
            prefs[Keys.DAILY_DATE] = todayStamp()
            prefs[Keys.PER_COMBO] = ""
        }
    }

    suspend fun resetToDefaults(): AppSettings {
        val previous = current()
        // Token & password 9Router dipertahankan agar statistik tidak putus setelah reset.
        val defaults = AppSettings(
            themeMode = previous.themeMode,
            routerToken = previous.routerToken,
            routerPassword = previous.routerPassword,
            username = previous.username,
            bridgeKey = previous.bridgeKey,
        )
        save(defaults)
        return defaults
    }

    private fun Preferences.toSettings(): AppSettings = AppSettings(
        hermesUrl = this[Keys.HERMES_URL]?.takeIf { it.isNotBlank() } ?: DEFAULT_HERMES_URL,
        routerUrl = this[Keys.ROUTER_URL]?.takeIf { it.isNotBlank() } ?: DEFAULT_ROUTER_URL,
        apiKey = this[Keys.API_KEY].orEmpty(),
        selectedCombo = this[Keys.SELECTED_COMBO].orEmpty(),
        themeMode = this[Keys.THEME_MODE]?.takeIf { it.isNotBlank() } ?: DEFAULT_THEME_MODE,
        routerToken = this[Keys.ROUTER_TOKEN].orEmpty(),
        routerPassword = this[Keys.ROUTER_PASSWORD].orEmpty(),
        username = this[Keys.USERNAME]?.takeIf { it.isNotBlank() } ?: DEFAULT_USERNAME,
        bridgeKey = this[Keys.BRIDGE_KEY]?.takeIf { it.isNotBlank() }
            ?: LocalAgentTools.DEFAULT_BRIDGE_KEY,
        useCustomAgentUrl = this[Keys.USE_CUSTOM_AGENT_URL] ?: false,
    )

    private fun Preferences.toUsage(): UsageStats {
        val today = todayStamp()
        val storedDate = this[Keys.DAILY_DATE].orEmpty()
        val sameDay = storedDate == today
        return UsageStats(
            sessionPrompt = this[Keys.SESSION_PROMPT] ?: 0L,
            sessionCompletion = this[Keys.SESSION_COMPLETION] ?: 0L,
            dailyPrompt = if (sameDay) this[Keys.DAILY_PROMPT] ?: 0L else 0L,
            dailyCompletion = if (sameDay) this[Keys.DAILY_COMPLETION] ?: 0L else 0L,
            dailyRequests = if (sameDay) this[Keys.DAILY_REQUESTS] ?: 0 else 0,
            dailyDate = if (sameDay) storedDate else today,
            perCombo = if (sameDay) decodeComboMap(this[Keys.PER_COMBO].orEmpty()) else emptyMap(),
        )
    }
}

/** Bentuk ringkas "combo=angka;combo=angka" — dipakai untuk porsi token per combo. */
private fun encodeComboMap(map: Map<String, Long>): String =
    map.entries.joinToString(";") { entry -> "${entry.key}=${entry.value}" }

private fun decodeComboMap(raw: String): Map<String, Long> {
    if (raw.isBlank()) return emptyMap()
    return raw.split(';').mapNotNull { chunk: String ->
        val separator = chunk.lastIndexOf('=')
        if (separator <= 0) {
            null
        } else {
            val key = chunk.substring(0, separator)
            val value = chunk.substring(separator + 1).toLongOrNull()
            if (value == null) null else key to value
        }
    }.toMap()
}

/** Normalisasi URL: buang spasi & trailing slash, paksa skema http bila kosong. */
fun String.normalizeBaseUrl(): String {
    val trimmed = trim().trimEnd('/')
    if (trimmed.isEmpty()) return trimmed
    return if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
        trimmed
    } else {
        "http://$trimmed"
    }
}