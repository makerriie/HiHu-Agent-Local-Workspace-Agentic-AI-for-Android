package com.local.hihuagent.domain

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import com.local.hihuagent.BuildConfig
import java.io.File
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * Alat lokal HiHu Agent yang berjalan langsung di dalam APK — tidak butuh
 * Hermes gateway. Dipakai lewat function-calling OpenAI: model memilih alat,
 * aplikasi mengeksekusinya di perangkat, hasilnya dikirim balik sebagai pesan
 * role "tool".
 *
 * Semua akses berkas dibatasi: root sistem ("/", "/system", "/proc", "/sys",
 * "/data" selain folder aplikasi sendiri) selalu ditolak.
 */
class LocalAgentTools(private val context: Context) {

    private val json: Json = Json { ignoreUnknownKeys = true; isLenient = true }

    // ------------------------------------------------------------------
    // Definisi alat (JSON Schema format OpenAI function-calling)
    // ------------------------------------------------------------------

    fun toolDefinitions(): JsonArray = buildJsonArray {
        add(tool("list_files", "Lihat daftar file dan folder di penyimpanan HP.", "path", "string", "Direktori yang dibaca (default /sdcard/Download)."))
        add(
            tool(
                "read_file",
                "Baca isi file teks/kode dengan nomor baris (maksimal 12000 karakter).",
                "path", "string", "Path file yang dibaca.",
                "start_line", "integer", "Baris awal (opsional, 1-based).",
                "end_line", "integer", "Baris akhir (opsional).",
            )
        )
        add(
            tool(
                "write_file",
                "Buat atau timpa file teks/kode di penyimpanan lokal HP.",
                "path", "string", "Path file tujuan.",
                "content", "string", "Isi file yang ditulis.",
            )
        )
        add(
            tool(
                "patch_file",
                "Ganti potongan teks spesifik di dalam file tanpa menulis ulang seluruh file.",
                "path", "string", "Path file.",
                "target_text", "string", "Teks lama yang dicari.",
                "replacement_text", "string", "Teks pengganti.",
            )
        )
        add(
            tool(
                "search_files",
                "Cari file berdasarkan nama atau isi teks di dalam sebuah direktori.",
                "directory", "string", "Direktori awal pencarian (default /sdcard/Download).",
                "query", "string", "Kata kunci nama file atau isi.",
            )
        )
        add(tool("save_memory", "Simpan catatan memori persisten lokal antar sesi.", "note", "string", "Catatan yang disimpan."))
        add(tool("read_memory", "Muat catatan memori persisten lokal."))
        add(tool("get_device_info", "Baca waktu lokal, baterai, status pengisian, dan sisa penyimpanan."))
        add(
            tool(
                "run_termux_command",
                "Jalankan perintah shell di Termux lewat shell bridge port 8643.",
                "command", "string", "Perintah shell yang dijalankan.",
                "cwd", "string", "Direktori kerja (opsional).",
            )
        )
    }

    private fun tool(
        name: String,
        description: String,
        vararg params: String,
    ): JsonObject {
        val properties = buildJsonObject {
            var index = 0
            while (index + 2 < params.size) {
                val key = params[index]
                val type = params[index + 1]
                val desc = params[index + 2]
                put(
                    key,
                    buildJsonObject {
                        put("type", type)
                        put("description", desc)
                    },
                )
                index += 3
            }
        }
        val required = buildJsonArray {
            var index = 0
            while (index + 2 < params.size) {
                add(JsonPrimitive(params[index]))
                index += 3
            }
        }
        return buildJsonObject {
            put("type", "function")
            put(
                "function",
                buildJsonObject {
                    put("name", name)
                    put("description", description)
                    put(
                        "parameters",
                        buildJsonObject {
                            put("type", "object")
                            put("properties", properties)
                            put("required", required)
                        },
                    )
                },
            )
        }
    }

    // ------------------------------------------------------------------
    // Eksekusi
    // ------------------------------------------------------------------

    /** Jalankan satu alat; selalu mengembalikan teks (tidak pernah melempar). */
    suspend fun execute(name: String, argumentsJson: String): String = withContext(Dispatchers.IO) {
        runCatching {
            val args = parseArguments(argumentsJson)
            when (name) {
                "list_files" -> listFiles(args.string("path") ?: DEFAULT_DIRECTORY)
                "read_file" -> readFile(
                    path = args.string("path") ?: return@runCatching "argumen 'path' wajib diisi",
                    startLine = args.int("start_line"),
                    endLine = args.int("end_line"),
                )
                "write_file" -> writeFile(
                    path = args.string("path") ?: return@runCatching "argumen 'path' wajib diisi",
                    content = args.string("content").orEmpty(),
                )
                "patch_file" -> patchFile(
                    path = args.string("path") ?: return@runCatching "argumen 'path' wajib diisi",
                    target = args.string("target_text") ?: return@runCatching "argumen 'target_text' wajib diisi",
                    replacement = args.string("replacement_text").orEmpty(),
                )
                "search_files" -> searchFiles(
                    directory = args.string("directory") ?: DEFAULT_DIRECTORY,
                    query = args.string("query") ?: return@runCatching "argumen 'query' wajib diisi",
                )
                "save_memory" -> saveMemory(args.string("note").orEmpty())
                "read_memory" -> readMemory()
                "get_device_info" -> deviceInfo()
                "run_termux_command" -> runTermuxCommand(
                    command = args.string("command") ?: return@runCatching "argumen 'command' wajib diisi",
                    cwd = args.string("cwd"),
                )
                else -> "Alat '$name' tidak dikenal."
            }
        }.getOrElse { error ->
            "Gagal menjalankan $name: ${error.message ?: error.javaClass.simpleName}"
        }
    }

    /** Ringkasan pendek untuk baris log "Akses lokal: read_file (main.c)". */
    fun describe(name: String, argumentsJson: String): String {
        val args = runCatching { parseArguments(argumentsJson) }.getOrDefault(emptyMap())
        val detail = when (name) {
            "read_file", "write_file", "patch_file" -> args.string("path")?.let { File(it).name }
            "list_files" -> args.string("path")?.let { File(it).name }
            "search_files" -> args.string("query")
            "run_termux_command" -> args.string("command")?.take(24)
            else -> null
        }?.takeIf { it.isNotBlank() }
        return if (detail == null) name else "$name ($detail)"
    }

    fun isLocalTool(name: String): Boolean = LOCAL_TOOL_NAMES.contains(name)

    // ------------------------------------------------------------------
    // Implementasi alat berkas
    // ------------------------------------------------------------------

    private fun listFiles(path: String): String {
        val directory = resolveSafe(path) ?: return "$path ditolak: akses ke root sistem tidak diizinkan."
        if (!directory.exists()) return "Direktori tidak ditemukan: ${directory.absolutePath}"
        if (!directory.isDirectory) return "${directory.absolutePath} bukan direktori."

        val children = directory.listFiles()?.sortedWith(
            compareByDescending<File> { it.isDirectory }.thenBy { it.name.lowercase(Locale.US) }
        ).orEmpty()

        if (children.isEmpty()) return "${directory.absolutePath} kosong."

        val builder = StringBuilder()
        builder.append("Isi ${directory.absolutePath} (${children.size} entri):\n")
        children.take(MAX_LIST_ENTRIES).forEach { child: File ->
            if (child.isDirectory) {
                builder.append("[DIR]  ").append(child.name).append('\n')
            } else {
                builder.append("[FILE] ").append(child.name)
                    .append(" (").append(formatBytes(child.length())).append(")\n")
            }
        }
        if (children.size > MAX_LIST_ENTRIES) {
            builder.append("... dan ").append(children.size - MAX_LIST_ENTRIES).append(" entri lain\n")
        }
        return builder.toString().trimEnd()
    }

    private fun readFile(path: String, startLine: Int?, endLine: Int?): String {
        val file = resolveSafe(path) ?: return "$path ditolak: akses ke root sistem tidak diizinkan."
        if (!file.exists()) return "File tidak ditemukan: ${file.absolutePath}"
        if (file.isDirectory) return "${file.absolutePath} adalah direktori (gunakan list_files)."
        if (file.length() > MAX_READ_BYTES) {
            return "${file.name} terlalu besar (${formatBytes(file.length())}); gunakan start_line/end_line."
        }

        val lines = runCatching { file.readLines() }.getOrElse { error ->
            return "Gagal membaca ${file.name}: ${error.message}"
        }
        val from = ((startLine ?: 1) - 1).coerceIn(0, maxOf(0, lines.lastIndex))
        val to = ((endLine ?: lines.size) - 1).coerceIn(from, maxOf(from, lines.lastIndex))
        val selected = lines.subList(from, minOf(to + 1, lines.size))

        val builder = StringBuilder()
        builder.append("${file.absolutePath} (baris ${from + 1}-${from + selected.size} dari ${lines.size}):\n")
        selected.forEachIndexed { offset: Int, line: String ->
            if (builder.length >= MAX_READ_CHARS) {
                builder.append("...[dipotong pada ${MAX_READ_CHARS} karakter]\n")
                return@forEachIndexed
            }
            builder.append(from + offset + 1).append("| ").append(line).append('\n')
        }
        return builder.toString().take(MAX_READ_CHARS + 200).trimEnd()
    }

    private fun writeFile(path: String, content: String): String {
        val file = resolveSafe(path) ?: return "$path ditolak: akses ke root sistem tidak diizinkan."
        if (file.isDirectory) return "${file.absolutePath} adalah direktori."
        return runCatching {
            file.parentFile?.mkdirs()
            file.writeText(content)
            "Tersimpan: ${file.absolutePath} (${formatBytes(file.length())}, ${content.count { it == '\n' } + 1} baris)"
        }.getOrElse { error -> "Gagal menulis ${file.absolutePath}: ${error.message}" }
    }

    private fun patchFile(path: String, target: String, replacement: String): String {
        val file = resolveSafe(path) ?: return "$path ditolak: akses ke root sistem tidak diizinkan."
        if (!file.exists()) return "File tidak ditemukan: ${file.absolutePath}"
        if (target.isEmpty()) return "target_text tidak boleh kosong."
        val original = runCatching { file.readText() }.getOrElse { error ->
            return "Gagal membaca ${file.name}: ${error.message}"
        }
        val occurrences = countOccurrences(original, target)
        if (occurrences == 0) {
            return "target_text tidak ditemukan di ${file.name} (file tidak diubah)."
        }
        val updated = original.replace(target, replacement)
        return runCatching {
            file.writeText(updated)
            "Patch diterapkan di ${file.absolutePath}: $occurrences penggantian, " +
                "selisih ${updated.length - original.length} karakter."
        }.getOrElse { error -> "Gagal menulis ${file.name}: ${error.message}" }
    }

    private fun searchFiles(directory: String, query: String): String {
        val root = resolveSafe(directory) ?: return "$directory ditolak: akses ke root sistem tidak diizinkan."
        if (!root.isDirectory) return "${root.absolutePath} bukan direktori."
        val needle = query.lowercase(Locale.US)
        if (needle.isBlank()) return "query tidak boleh kosong."

        val matches = mutableListOf<String>()
        var scanned = 0
        val pending = ArrayDeque<File>()
        pending.add(root)

        while (pending.isNotEmpty() && matches.size < MAX_SEARCH_MATCHES && scanned < MAX_SEARCH_FILES) {
            val current = pending.removeFirst()
            if (isForbidden(current.absolutePath)) continue
            val children = current.listFiles() ?: continue
            for (child in children) {
                if (child.name.startsWith(".")) continue
                if (child.isDirectory) {
                    pending.add(child)
                    continue
                }
                scanned += 1
                if (child.name.lowercase(Locale.US).contains(needle)) {
                    matches.add("nama: ${child.absolutePath}")
                } else if (child.length() in 1..MAX_TEXT_SCAN_BYTES && looksTextual(child)) {
                    runCatching {
                        child.useLines { lines ->
                            lines.forEachIndexed { index: Int, line: String ->
                                if (line.lowercase(Locale.US).contains(needle) && matches.size < MAX_SEARCH_MATCHES) {
                                    matches.add("${child.absolutePath}:${index + 1}: ${line.trim().take(120)}")
                                }
                            }
                        }
                    }
                }
                if (matches.size >= MAX_SEARCH_MATCHES || scanned >= MAX_SEARCH_FILES) break
            }
        }

        if (matches.isEmpty()) {
            return "Tidak ada hasil untuk '$query' di ${root.absolutePath} (${scanned} berkas dipindai)."
        }
        return buildString {
            append("Hasil '$query' di ${root.absolutePath} (${matches.size} cocok):\n")
            matches.forEach { append(it).append('\n') }
            if (matches.size >= MAX_SEARCH_MATCHES) append("...[dibatasi ${MAX_SEARCH_MATCHES} hasil]\n")
        }.trimEnd()
    }

    // ------------------------------------------------------------------
    // Memori persisten
    // ------------------------------------------------------------------

    private fun memoryFile(): File = File(context.filesDir, "hihu_memory.json")

    private fun saveMemory(note: String): String {
        if (note.isBlank()) return "Catatan kosong, tidak disimpan."
        val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date())
        val current = runCatching {
            json.parseToJsonElement(memoryFile().readText()) as JsonArray
        }.getOrElse { JsonArray(emptyList()) }

        val updated = JsonArray(
            (current.filterIsInstance<JsonElement>() + JsonPrimitive("[$stamp] ${note.trim()}"))
        )
        memoryFile().parentFile?.mkdirs()
        memoryFile().writeText(updated.toString())
        return "Memori tersimpan (${updated.size} catatan)."
    }

    private fun readMemory(): String {
        val file = memoryFile()
        if (!file.exists()) return "Belum ada catatan memori."
        val notes = runCatching {
            json.parseToJsonElement(file.readText()) as JsonArray
        }.getOrElse { return "Catatan memori tidak terbaca." }
        if (notes.isEmpty()) return "Belum ada catatan memori."
        return buildString {
            append("Memori lokal (${notes.size} catatan):\n")
            notes.takeLast(MAX_MEMORY_NOTES).forEach { element: JsonElement ->
                append("- ").append((element as? JsonPrimitive)?.content.orEmpty()).append('\n')
            }
        }.trimEnd()
    }

    // ------------------------------------------------------------------
    // Info perangkat
    // ------------------------------------------------------------------

    private fun deviceInfo(): String {
        val time = SimpleDateFormat("EEEE, d MMMM yyyy HH:mm:ss", Locale("id", "ID"))
            .format(Date())

        val batteryIntent = runCatching {
            context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull()
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        val percent = if (level >= 0 && scale > 0) level * 100 / scale else -1
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL

        val dataDir = runCatching { StatFs(Environment.getDataDirectory().absolutePath) }.getOrNull()
        val external = runCatching { StatFs(Environment.getExternalStorageDirectory().absolutePath) }
            .getOrNull()

        return buildString {
            append("Waktu lokal: ").append(time).append('\n')
            append("Baterai: ").append(if (percent >= 0) "$percent%" else "tidak terbaca")
                .append(if (charging) " (mengisi daya)" else " (tidak mengisi daya)").append('\n')
            if (dataDir != null) {
                append("Ruang internal bebas: ").append(formatBytes(dataDir.availableBytes))
                    .append(" dari ").append(formatBytes(dataDir.totalBytes)).append('\n')
            }
            if (external != null) {
                append("Ruang penyimpanan bebas: ").append(formatBytes(external.availableBytes))
                    .append(" dari ").append(formatBytes(external.totalBytes)).append('\n')
            }
            append("Perangkat: ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL)
                .append(" • Android ").append(Build.VERSION.RELEASE)
        }.trimEnd()
    }

    // ------------------------------------------------------------------
    // Shell bridge Termux
    // ------------------------------------------------------------------

    private suspend fun runTermuxCommand(command: String, cwd: String?): String =
        withContext(Dispatchers.IO) {
            if (command.isBlank()) return@withContext "Perintah kosong."
            val body = buildJsonObject {
                put("command", command)
                if (!cwd.isNullOrBlank()) put("cwd", cwd)
            }.toString()

            val connection = runCatching {
                (URL(BRIDGE_URL).openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 4000
                    readTimeout = COMMAND_TIMEOUT_MS + 10_000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    setRequestProperty("Authorization", "Bearer $bridgeKey")
                }
            }.getOrElse { error ->
                return@withContext "Shell bridge tidak bisa dibuka: ${error.message}"
            }

            try {
                connection.outputStream.use { stream ->
                    stream.write(body.toByteArray(Charsets.UTF_8))
                }
                val code = connection.responseCode
                val stream = if (code in 200..299) connection.inputStream else connection.errorStream
                val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                if (code == 401) {
                    return@withContext "Shell bridge menolak token (401). Cocokkan 'Kunci Shell Bridge' di Pengaturan."
                }
                if (code !in 200..299) {
                    return@withContext "Shell bridge membalas HTTP $code: $text"
                }
                val payload = runCatching {
                    json.parseToJsonElement(text) as JsonObject
                }.getOrNull() ?: return@withContext "Balasan bridge tidak terbaca: $text"

                val exit = (payload["exit_code"] as? JsonPrimitive)?.content ?: "?"
                val stdout = (payload["stdout"] as? JsonPrimitive)?.content.orEmpty()
                val stderr = (payload["stderr"] as? JsonPrimitive)?.content.orEmpty()
                buildString {
                    append("exit_code: ").append(exit).append('\n')
                    if (stdout.isNotBlank()) append("stdout:\n").append(stdout.trimEnd()).append('\n')
                    if (stderr.isNotBlank()) append("stderr:\n").append(stderr.trimEnd())
                    if (stdout.isBlank() && stderr.isBlank()) append("(tanpa keluaran)")
                }.trimEnd()
            } catch (connectError: ConnectException) {
                "Shell bridge port 8643 tidak aktif. Jalankan ~/start-hihu-services.sh di Termux " +
                    "lalu coba lagi — alat berkas lokal tetap bisa dipakai."
            } catch (error: Exception) {
                "Shell bridge gagal dihubungi: ${error.message ?: error.javaClass.simpleName}"
            } finally {
                runCatching { connection.disconnect() }
            }
        }

    // ------------------------------------------------------------------
    // Util
    // ------------------------------------------------------------------

    private fun parseArguments(raw: String): Map<String, String> {
        if (raw.isBlank()) return emptyMap()
        val element = runCatching { json.parseToJsonElement(raw) }.getOrNull() ?: return emptyMap()
        val root = element as? JsonObject ?: return emptyMap()
        return root.mapValues { (_, value: JsonElement) ->
            when (value) {
                is JsonPrimitive -> value.content
                else -> value.toString()
            }
        }
    }

    private fun Map<String, String>.string(key: String): String? =
        this[key]?.takeIf { it.isNotBlank() }

    private fun Map<String, String>.int(key: String): Int? = this[key]?.trim()?.toIntOrNull()

    private fun resolveSafe(path: String): File? {
        val trimmed = path.trim().ifBlank { DEFAULT_DIRECTORY }
        val file = when {
            trimmed.startsWith("~") -> File(System.getProperty("user.home") ?: "/", trimmed.removePrefix("~"))
            else -> File(trimmed)
        }
        val absolute = if (file.isAbsolute) file else File(DEFAULT_DIRECTORY, file.path)
        return if (isForbidden(absolute.absolutePath)) null else absolute
    }

    /** Root sistem dan direktori sensitif tidak boleh disentuh alat ini. */
    private fun isForbidden(path: String): Boolean {
        val normalized = runCatching { File(path).canonicalPath }.getOrDefault(File(path).absolutePath)
        if (normalized == "/") return true
        val appRoot = context.filesDir.parentFile?.absolutePath.orEmpty()
        if (appRoot.isNotEmpty() && normalized.startsWith(appRoot)) return false
        return FORBIDDEN_PREFIXES.any { prefix -> normalized == prefix || normalized.startsWith("$prefix/") }
    }

    private fun looksTextual(file: File): Boolean {
        val name = file.name.lowercase(Locale.US)
        val dot = name.lastIndexOf('.')
        if (dot <= 0) return true
        return TEXT_EXTENSIONS.contains(name.substring(dot + 1))
    }

    private fun countOccurrences(source: String, needle: String): Int {
        var count = 0
        var index = source.indexOf(needle)
        while (index >= 0) {
            count += 1
            index = source.indexOf(needle, index + needle.length)
        }
        return count
    }

    companion object {
        const val BRIDGE_URL: String = "http://127.0.0.1:8643/command"

        /**
         * Kunci default shell bridge. Nilainya diisi Gradle dari properti
         * `hihu.bridgeKey` (lihat build.gradle.kts) supaya token asli tidak
         * pernah ditulis di sumber publik.
         */
        val DEFAULT_BRIDGE_KEY: String = BuildConfig.DEFAULT_BRIDGE_KEY
        const val DEFAULT_DIRECTORY: String = "/sdcard/Download"

        private const val MAX_LIST_ENTRIES = 200
        private const val MAX_READ_CHARS = 12_000
        private const val MAX_READ_BYTES = 512 * 1024L
        private const val MAX_SEARCH_MATCHES = 40
        private const val MAX_SEARCH_FILES = 1500
        private const val MAX_TEXT_SCAN_BYTES = 256 * 1024L
        private const val MAX_MEMORY_NOTES = 40
        private const val COMMAND_TIMEOUT_MS = 60_000

        /** Kunci shell bridge: dari Pengaturan bila diisi, kalau tidak pakai default. */
        fun resolveBridgeKey(configured: String): String =
            configured.trim().ifBlank { DEFAULT_BRIDGE_KEY }

        val LOCAL_TOOL_NAMES: Set<String> = setOf(
            "list_files",
            "read_file",
            "write_file",
            "patch_file",
            "search_files",
            "save_memory",
            "read_memory",
            "get_device_info",
            "run_termux_command",
        )

        private val FORBIDDEN_PREFIXES = listOf(
            "/system",
            "/proc",
            "/sys",
            "/dev",
            "/vendor",
            "/apex",
            "/etc",
            "/data",
            "/sbin",
            "/root",
        )

        private val TEXT_EXTENSIONS = setOf(
            "txt", "md", "kt", "java", "py", "js", "ts", "json", "xml", "yaml", "yml",
            "c", "h", "cpp", "hpp", "cs", "go", "rs", "rb", "php", "html", "css", "sh",
            "gradle", "properties", "toml", "ini", "cfg", "log", "sql", "csv",
        )
    }

    /** Token bridge aktif (dipasang ViewModel dari Pengaturan). */
    var bridgeKey: String = DEFAULT_BRIDGE_KEY
}