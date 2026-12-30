package com.ian.notwin

import android.content.Context
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.material3.Text as M3Text

/** Bahasa tampilan: Indonesia (bawaan) atau Jawa. Teks yang belum ada di kamus tetap bahasa Indonesia. */
object Lang {
    var jv by mutableStateOf(false)
        private set
    fun init(c: Context) { jv = c.getSharedPreferences("notwin", Context.MODE_PRIVATE).getBoolean("jawa", false) }
    fun set(c: Context, jawa: Boolean) {
        jv = jawa
        c.getSharedPreferences("notwin", Context.MODE_PRIVATE).edit().putBoolean("jawa", jv).apply()
    }
}

private val Jawa = mapOf(
    "Bahasa" to "Basa",
    "Jam" to "Jam",
    "Cuaca" to "Hawa",
    "Pengaturan" to "Setelan",
    "Semua aplikasi  →" to "Kabeh aplikasi  →",
    "Semua aplikasi" to "Kabeh aplikasi",
    "Start" to "Wiwit",
    "Kini" to "Saiki",
    "Sebelumnya" to "Sadurunge",
    "Berikutnya" to "Sabanjure",
    "Jeda" to "Lèrèn",
    "Putar" to "Setèl",
    "Tampilkan foto" to "Tuduhaké foto",
    "Tampilkan agenda" to "Tuduhaké agendha",
    "Cerah" to "Padhang",
    "Cerah berawan" to "Padhang méga",
    "Mendung" to "Mendhung",
    "Berkabut" to "Pedhut",
    "Gerimis" to "Grimis",
    "Hujan" to "Udan",
    "Hujan lokal" to "Udan lokal",
    "Badai petir" to "Udan bledhèg",
    "Salju" to "Salju",
    "Curah hujan" to "Curah udan",
    "Angin" to "Angin",
    "Matahari" to "Srengéngé",
    "Indeks UV" to "Indhèks UV",
    "Kualitas udara" to "Kualitas hawa",
    "Jarak pandang" to "Jarak pandeleng",
    "Kelembapan" to "Kelembapan",
    "Tekanan" to "Tekanan",
    "Total hujan\nhari ini" to "Gunggung udan\ndina iki",
    "Titik embun" to "Titik ebun",
    "Rendah" to "Cendhèk",
    "Sedang" to "Sedhengan",
    "Tinggi" to "Dhuwur",
    "Sangat tinggi" to "Dhuwur banget",
    "Ekstrem" to "Èkstrim",
    "Belum ada data" to "Durung ana data",
    "Udara baik" to "Hawané apik",
    "Udara sedang" to "Hawané sedhengan",
    "Udara tidak sehat" to "Hawané ora séhat",
    "Memuat data…" to "Lagi ngemot data…",
    "Memuat cuaca" to "Lagi ngemot hawa",
    "Bawa payung" to "Gawanen payung",
    "Pakai pelindung" to "Nganggoa pelindung",
    "Minum yang cukup" to "Ngombé sing cukup",
    "Enak buat keluar" to "Kepénak kanggo metu",
    "hujan" to "udan",
    "Kembali" to "Bali",
    "Tema & ikon" to "Téma & ikon",
    "Widget cuaca" to "Widget hawa",
    "Widget jam" to "Widget jam",
    "Widget musik" to "Widget musik",
    "Layout start menu" to "Tata start menu",
    "Animasi start menu" to "Animasi start menu",
    "Ikon Start" to "Ikon Start",
    "Antrean Musik" to "Antrian Musik",
    "Tombol shortcut" to "Tombol trabasan",
    "Ketuk 2x untuk tidur" to "Tuthuk ping 2 kanggo turu",
    "Izin kunci layar" to "Idin ngunci layar",
    "Launcher default" to "Launcher utama",
    "Akses penggunaan" to "Aksès panganggoan",
    "Akses notifikasi" to "Aksès notifikasi",
    "Gunakan root" to "Anggo root",
    "Pairing wireless" to "Pairing tanpa kabel",
    "Sambungkan lewat USB" to "Sambungaké liwat USB",
    "Tes koneksi" to "Jajal sambungan",
    "Tentang" to "Ngenani",
    "Tampilan" to "Tampilan",
    "Umum" to "Umum",
    "Gestur" to "Obahan driji",
    "Izin" to "Idin",
    "Aplikasi" to "Aplikasi",
    "Aktif" to "Urip",
    "Nonaktif" to "Mati",
    "Matikan animasi" to "Patèni animasi",
    "Aktif, launcher tanpa animasi" to "Urip, launcher tanpa animasi",
    "Hanya berlaku di launcher ini" to "Mung kanggo launcher iki",
    "Bahasa Jawa" to "Basa Jawa",
    "Pilih dari galeri" to "Pilih saka galeri",
    "Wallpaper sistem & live" to "Wallpaper sistem & live",
    "Jadikan launcher default" to "Dadèkaké launcher utama",
    "Setelan" to "Setelan",
    "Tidak bisa dibuka" to "Ora bisa dibukak",
    "Ketuk gaya yang ingin dipakai" to "Tuthuk gaya sing arep dianggo",
    "Font jam" to "Font jam",
    "Bawaan" to "Asliné",
    "Pilih file TTF/OTF" to "Pilih berkas TTF/OTF",
    "Pakai bawaan" to "Anggo asliné",
    "Tidak ada musik" to "Ora ana musik",
    "Sedang diputar" to "Lagi disetèl",
    "Tutup" to "Tutup",
    "Salin" to "Salin",
    "Shortcut disimpan" to "Trabasan disimpen",
    "Panel notifikasi tidak bisa dibuka" to "Panel notifikasi ora bisa dibukak",
    "Ikon aplikasi" to "Ikon aplikasi",
    "Widget lain" to "Widget liyané",
    "Lebar" to "Amba",
    "Jumlah kolom" to "Cacahé kolom",
    "Jumlah baris" to "Cacahé larik",
)

private val Days = mapOf(
    "Senin" to "Senen", "Selasa" to "Slasa", "Rabu" to "Rebo", "Kamis" to "Kemis", "Jumat" to "Jemuwah",
    "Sabtu" to "Setu", "Minggu" to "Ahad", "Sen" to "Sen", "Sel" to "Sla", "Rab" to "Reb", "Kam" to "Kem",
    "Jum" to "Jem", "Sab" to "Set", "Min" to "Ahd",
)
private val DayWord = Regex("\\b(${Days.keys.joinToString("|")})\\b", RegexOption.IGNORE_CASE)

fun tr(s: String): String = if (Lang.jv) Jawa[s] ?: s else s

fun trDate(s: String): String = if (!Lang.jv) s else DayWord.replace(s) { m ->
    val name = Days.entries.first { it.key.equals(m.value, true) }.value
    if (m.value.all { it.isUpperCase() }) name.uppercase() else name
}

/** Pengganti Text Material di seluruh paket ini supaya teks otomatis diterjemahkan. */
@Composable
fun Text(
    text: String, modifier: Modifier = Modifier, color: Color = Color.Unspecified, fontSize: TextUnit = TextUnit.Unspecified,
    fontStyle: FontStyle? = null, fontWeight: FontWeight? = null, fontFamily: FontFamily? = null,
    letterSpacing: TextUnit = TextUnit.Unspecified, textDecoration: TextDecoration? = null, textAlign: TextAlign? = null,
    lineHeight: TextUnit = TextUnit.Unspecified, overflow: TextOverflow = TextOverflow.Clip, softWrap: Boolean = true,
    maxLines: Int = Int.MAX_VALUE, minLines: Int = 1, onTextLayout: ((TextLayoutResult) -> Unit)? = null,
    style: TextStyle = LocalTextStyle.current,
) = M3Text(tr(text), modifier, color, fontSize, fontStyle, fontWeight, fontFamily, letterSpacing, textDecoration,
    textAlign, lineHeight, overflow, softWrap, maxLines, minLines, onTextLayout, style)

@Composable
fun Text(
    text: AnnotatedString, modifier: Modifier = Modifier, color: Color = Color.Unspecified, fontSize: TextUnit = TextUnit.Unspecified,
    fontStyle: FontStyle? = null, fontWeight: FontWeight? = null, fontFamily: FontFamily? = null,
    letterSpacing: TextUnit = TextUnit.Unspecified, textDecoration: TextDecoration? = null, textAlign: TextAlign? = null,
    lineHeight: TextUnit = TextUnit.Unspecified, overflow: TextOverflow = TextOverflow.Clip, softWrap: Boolean = true,
    maxLines: Int = Int.MAX_VALUE, minLines: Int = 1, inlineContent: Map<String, InlineTextContent> = mapOf(),
    onTextLayout: (TextLayoutResult) -> Unit = {}, style: TextStyle = LocalTextStyle.current,
) = M3Text(text, modifier, color, fontSize, fontStyle, fontWeight, fontFamily, letterSpacing, textDecoration,
    textAlign, lineHeight, overflow, softWrap, maxLines, minLines, inlineContent, onTextLayout, style)
