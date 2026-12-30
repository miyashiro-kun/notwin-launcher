package com.ian.notwin

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Paint
import android.graphics.Typeface
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.runtime.*
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.withStyle
import java.io.File

/** Font TTF/OTF pilihan pengguna, khusus angka jam. */
object ClockFont {
    var face by mutableStateOf<Typeface?>(null)
        private set
    var family by mutableStateOf<FontFamily?>(null)
        private set
    var name by mutableStateOf("")
        private set

    private fun file(ctx: Context) = File(ctx.filesDir, "clock_font")

    private fun open(f: File): Typeface? = runCatching { if (f.exists()) Typeface.Builder(f).build() else null }.getOrNull()

    private fun use(t: Typeface?, label: String) {
        face = t
        family = t?.let { FontFamily(androidx.compose.ui.text.font.Typeface(it)) }
        name = if (t == null) "" else label
    }

    fun load(ctx: Context, p: SharedPreferences) = use(open(file(ctx)), p.getString("clockFont", "") ?: "")

    /** Salin file ke penyimpanan aplikasi. false kalau bukan font yang bisa dibaca; font lama tetap dipakai. */
    fun import(ctx: Context, p: SharedPreferences, uri: Uri): Boolean = runCatching {
        val temp = File(ctx.filesDir, "clock_font.tmp")
        ctx.contentResolver.openInputStream(uri)!!.use { from -> temp.outputStream().use { from.copyTo(it) } }
        val head = temp.inputStream().use { s -> ByteArray(4).also { s.read(it) } }
        val known = String(head, Charsets.ISO_8859_1) in listOf("\u0000\u0001\u0000\u0000", "OTTO", "true", "ttcf")
        if (!known || open(temp) == null || !temp.renameTo(file(ctx))) {
            temp.delete()
            return false
        }
        val label = ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null } ?: "Font pilihan"
        p.edit().putString("clockFont", label).apply()
        use(open(file(ctx)), label)
        true
    }.getOrDefault(false)

    fun reset(ctx: Context, p: SharedPreferences) {
        file(ctx).delete()
        p.edit().remove("clockFont").apply()
        use(null, "")
    }

    /** Pasang font jam pada paint; dikecilkan kalau lebih lebar daripada font bawaan supaya tidak terpotong. */
    fun applyTo(paint: Paint, text: String) {
        val custom = face ?: return
        val before = paint.measureText(text)
        paint.typeface = custom
        val after = paint.measureText(text)
        if (after > before) paint.textSize *= before / after
    }

    /** Hanya bagian jam yang memakai font pilihan, sisanya font biasa. */
    fun line(time: String, rest: String): AnnotatedString = buildAnnotatedString {
        withStyle(SpanStyle(fontFamily = family)) { append(time) }
        append(rest)
    }
}
