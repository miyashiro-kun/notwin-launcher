package com.ian.notwin

import android.app.*
import android.content.*
import android.os.Build
import android.widget.Toast
import io.github.muntashirakon.adb.AbsAdbConnectionManager
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import java.io.File
import java.math.BigInteger
import java.security.*
import java.security.cert.Certificate
import java.security.cert.CertificateFactory
import java.security.spec.PKCS8EncodedKeySpec
import java.util.Date
import kotlin.concurrent.thread

/** Klien ADB di dalam app, tersambung ke adbd HP ini sendiri. */
class Adb private constructor(c: Context) : AbsAdbConnectionManager() {
    private val key: PrivateKey
    private val cert: Certificate

    init {
        setApi(Build.VERSION.SDK_INT)
        val keyFile = File(c.filesDir, "adb.key")
        val certFile = File(c.filesDir, "adb.crt")
        if (!keyFile.exists() || !certFile.exists()) {
            val pair = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
            val name = X500Name("CN=Notwin")
            val now = System.currentTimeMillis()
            val holder = JcaX509v3CertificateBuilder(
                name, BigInteger.ONE, Date(now - 86_400_000L), Date(now + 3650 * 86_400_000L), name, pair.public
            ).build(JcaContentSignerBuilder("SHA256withRSA").build(pair.private))
            keyFile.writeBytes(pair.private.encoded)
            certFile.writeBytes(holder.encoded)
        }
        key = KeyFactory.getInstance("RSA").generatePrivate(PKCS8EncodedKeySpec(keyFile.readBytes()))
        cert = certFile.inputStream().use { CertificateFactory.getInstance("X.509").generateCertificate(it) }
    }

    override fun getPrivateKey() = key
    override fun getCertificate() = cert
    override fun getDeviceName() = "Notwin"

    companion object {
        private var instance: Adb? = null
        @Synchronized fun get(c: Context) = instance ?: Adb(c.applicationContext).also { instance = it }

        /** Coba port 5555 (diaktifkan lewat USB), lalu wireless debugging. Panggil di luar main thread. */
        @Synchronized fun connectAny(c: Context): Boolean {
            val adb = runCatching { get(c) }.getOrNull() ?: return false
            if (adb.isConnected) return true
            runCatching { adb.connect("127.0.0.1", 5555) }
            if (!adb.isConnected) runCatching { adb.connectTls(c.applicationContext, 5000) }
            return adb.isConnected
        }

        fun shell(c: Context, command: String): Boolean = connectAny(c) && runCatching {
            get(c).openStream("shell:$command").use { stream -> runCatching { stream.openInputStream().readBytes() } }
        }.onFailure { runCatching { get(c).disconnect() } }.isSuccess
    }
}

/** Notifikasi dengan kolom balasan, agar dialog kode pairing di Pengaturan tidak tertutup. */
fun showPairNotification(c: Context) {
    val manager = c.getSystemService(NotificationManager::class.java)
    manager.createNotificationChannel(NotificationChannel("adb", "Pairing ADB", NotificationManager.IMPORTANCE_HIGH))
    val flags = if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
    val intent = PendingIntent.getBroadcast(c, 0, Intent(c, PairReceiver::class.java), flags)
    val input = RemoteInput.Builder("code").setLabel("PORT KODE, contoh: 37123 123456").build()
    val action = Notification.Action.Builder(null, "Masukkan port dan kode", intent).addRemoteInput(input).build()
    manager.notify(
        1, Notification.Builder(c, "adb").setSmallIcon(R.drawable.ic_play)
            .setContentTitle("Pairing wireless debugging").setContentText("Balas: port lalu kode 6 digit")
            .addAction(action).build()
    )
}

class PairReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val text = RemoteInput.getResultsFromIntent(intent)?.getCharSequence("code")?.toString().orEmpty()
        val parts = text.trim().split(Regex("\\s+"))
        val app = context.applicationContext
        val pending = goAsync()
        thread {
            val ok = runCatching { Adb.get(app).pair("127.0.0.1", parts[0].toInt(), parts[1]) }.getOrDefault(false)
            app.mainExecutor.execute {
                Toast.makeText(app, if (ok) "Pairing berhasil" else "Pairing gagal, cek port dan kode", Toast.LENGTH_LONG).show()
            }
            app.getSystemService(NotificationManager::class.java).cancel(1)
            if (ok) Adb.connectAny(app)
            pending.finish()
        }
    }
}
