package com.ian.notwin

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.compose.runtime.*
import androidx.core.content.FileProvider
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject

class Release(val code: Int, val name: String, val notes: String, val url: String, val size: Long, val beta: Boolean = false)

/** Update dari GitHub Release: cek, unduh, batal, hapus, dan pasang. */
object Updater {
    private lateinit var app: Context
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null
    private var lastCheck = 0L

    var release by mutableStateOf<Release?>(null)
        private set
    var checking by mutableStateOf(false)
        private set
    /** 0..1 selama mengunduh, null bila tidak. */
    var progress by mutableStateOf<Float?>(null)
        private set
    var ready by mutableStateOf(false)
        private set
    var message by mutableStateOf("")
        private set
    var popup by mutableStateOf(false)

    private val file get() = File(app.cacheDir, "update/notwin.apk")
    private val part get() = File(app.cacheDir, "update/notwin.apk.part")

    fun init(c: Context) {
        app = c.applicationContext
        // APK sisa yang sudah terpasang atau rusak dibuang
        if (file.exists() && downloadedCode() <= BuildConfig.VERSION_CODE) file.delete()
        ready = file.exists()
    }

    private fun downloadedCode(): Int {
        val info = app.packageManager.getPackageArchiveInfo(file.path, 0) ?: return 0
        @Suppress("DEPRECATION")
        return if (info.packageName == app.packageName) info.versionCode else 0
    }

    private fun open(url: String) = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 15_000
        readTimeout = 15_000
        setRequestProperty("User-Agent", "NotwinLauncher")
        if (responseCode != 200) throw java.io.IOException("server membalas $responseCode")
    }

    /** auto = cek diam-diam paling sering tiap 6 jam, lalu munculkan pop up bila ada versi baru. */
    fun check(auto: Boolean = false) {
        val now = System.currentTimeMillis()
        if (checking || progress != null || (auto && release?.beta == true) || (auto && now - lastCheck < 6 * 3_600_000L)) return
        if (BuildConfig.UPDATE_REPO.isEmpty()) { message = "Update hanya aktif di APK hasil GitHub Actions"; return }
        checking = true
        if (!auto) message = ""
        // file beta yang sudah diunduh jangan sampai dikira update stabil
        if (release?.beta == true) { file.delete(); ready = false; release = null }
        scope.launch {
            try {
                val json = JSONObject(open("https://api.github.com/repos/${BuildConfig.UPDATE_REPO}/releases/latest")
                    .inputStream.bufferedReader().use { it.readText() })
                val code = json.getString("tag_name").substringAfterLast('.').toInt()
                val assets = json.getJSONArray("assets")
                val apk = (0 until assets.length()).map { assets.getJSONObject(it) }.first {
                    it.getString("name").let { n -> n.endsWith(".apk") && BuildConfig.FLAVOR in n }
                }
                lastCheck = now
                if (code > BuildConfig.VERSION_CODE) {
                    ready = file.exists() && downloadedCode() == code
                    release = Release(code, json.getString("tag_name").split('.').take(2).joinToString("."), json.optString("body"),
                        apk.getString("browser_download_url"), apk.getLong("size"))
                    message = ""
                    if (auto) popup = true
                } else {
                    release = null
                    if (!auto) message = "Sudah versi terbaru"
                }
            } catch (t: Throwable) {
                if (!auto) message = "Gagal cek update: ${t.message}"
            } finally {
                checking = false
            }
        }
    }

    /** Pre-release terbaru bertag beta-N. Hanya dipanggil setelah tanda tangan admin cocok. */
    fun checkBeta() {
        if (checking || progress != null) return
        if (BuildConfig.UPDATE_REPO.isEmpty()) { message = "Update hanya aktif di APK hasil GitHub Actions"; return }
        checking = true
        message = ""
        file.delete()
        ready = false
        release = null
        scope.launch {
            try {
                val list = JSONArray(open("https://api.github.com/repos/${BuildConfig.UPDATE_REPO}/releases?per_page=50")
                    .inputStream.bufferedReader().use { it.readText() })
                val found = (0 until list.length()).map { list.getJSONObject(it) }
                    .filter { it.optBoolean("prerelease") && !it.optBoolean("draft") && it.getString("tag_name").startsWith("beta-") }
                    .maxByOrNull { it.getString("tag_name").removePrefix("beta-").toIntOrNull() ?: 0 }
                val number = found?.getString("tag_name")?.removePrefix("beta-")?.toIntOrNull() ?: 0
                if (found == null || number <= BuildConfig.BETA) {
                    message = if (found == null) "Belum ada versi beta" else "Sudah beta terbaru"
                } else {
                    val assets = found.getJSONArray("assets")
                    val apk = (0 until assets.length()).map { assets.getJSONObject(it) }.first {
                        it.getString("name").let { n -> n.endsWith(".apk") && BuildConfig.FLAVOR in n }
                    }
                    release = Release(number, "Beta $number", found.optString("body"),
                        apk.getString("browser_download_url"), apk.getLong("size"), beta = true)
                }
            } catch (t: Throwable) {
                message = "Gagal cek beta: ${t.message}"
            } finally {
                checking = false
            }
        }
    }

    fun download() {
        val target = release ?: return
        if (progress != null) return
        progress = 0f
        ready = false
        message = ""
        val old = job
        job = scope.launch {
            old?.join()
            try {
                file.parentFile?.mkdirs()
                file.delete()
                open(target.url).inputStream.use { input ->
                    part.outputStream().use { out ->
                        val buffer = ByteArray(64 * 1024)
                        var done = 0L
                        while (true) {
                            val n = input.read(buffer)
                            ensureActive()
                            if (n < 0) break
                            out.write(buffer, 0, n)
                            done += n
                            progress = (done.toFloat() / target.size).coerceIn(0f, 1f)
                        }
                        if (done != target.size) throw java.io.IOException("unduhan tidak lengkap")
                    }
                }
                if (!part.renameTo(file)) throw java.io.IOException("gagal menyimpan")
                ready = true
                progress = null
            } catch (e: CancellationException) {
                part.delete()
                throw e
            } catch (t: Throwable) {
                part.delete()
                message = "Gagal mengunduh: ${t.message}"
                progress = null
            }
        }
    }

    fun cancel() {
        job?.cancel()
        progress = null
        message = "Download dibatalkan"
    }

    fun delete() {
        file.delete()
        ready = false
        message = "File update dihapus"
    }

    fun install(c: Context) {
        runCatching {
            if (!c.packageManager.canRequestPackageInstalls()) {
                Toast.makeText(c, tr("Izinkan pemasangan, lalu ketuk Pasang lagi"), Toast.LENGTH_LONG).show()
                c.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${c.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } else {
                val uri = FileProvider.getUriForFile(c, "${c.packageName}.update", file)
                c.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }.onFailure { message = "Gagal memasang: ${it.message}" }
    }
}
