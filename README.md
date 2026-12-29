<div align="center">

<img src="screenshot/icon.svg" width="110" alt="Ikon Notwin Launcher">

# Notwin Launcher

Launcher Android dengan start menu: beragam layout, widget jam, cuaca dan musik,<br>
daftar notifikasi, serta tema yang bisa kamu sesuaikan sendiri.

<a href="../../releases/latest"><img src="https://img.shields.io/badge/UNDUH_APK-Full-3DDC84?style=for-the-badge&logo=android&logoColor=white&labelColor=000000" alt="Unduh APK Full" height="44"></a>
<a href="../../releases/latest"><img src="https://img.shields.io/badge/UNDUH_APK-Lite-4FD1FF?style=for-the-badge&logo=android&logoColor=white&labelColor=000000" alt="Unduh APK Lite" height="44"></a>
<br>
<a href="https://t.me/notwinlauncher"><img src="https://img.shields.io/badge/GRUP-Saran_%26_Masukan-26A5E4?style=for-the-badge&logo=telegram&logoColor=white&labelColor=000000" alt="Grup Telegram" height="44"></a>

**Full** menampilkan notifikasi serta judul dan sampul lagu. **Lite** tidak meminta akses notifikasi.

<img src="screenshot/banner.webp" width="100%" alt="Tampilan Notwin Launcher">

![Android](https://img.shields.io/badge/Android-8.0%2B-3DDC84)
![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack_Compose-7F52FF)
![Lisensi](https://img.shields.io/badge/Lisensi-GPL--3.0-blue)

</div>

## ✨ Fitur

- **43 layout start menu**, dari Standar, Bento, dan Terminal sampai Mesin Kapsul.
- **24 animasi** buka dan tutup start menu.
- **19 gaya widget cuaca, 17 gaya jam, 27 gaya musik.**
- **Tema terang, gelap, atau adaptif**, warna aksen, icon pack, bentuk ikon, dan wallpaper.
- **Floating Start**: tombol Start di atas aplikasi lain.
- **Kill aplikasi** lewat root, Wireless debugging, atau ADB USB.
- **Update dari dalam aplikasi**, langsung dari GitHub Release.

## 📱 Screenshot

|:---:|:---:|:---:|:---:|
| <img src="screenshot/1.jpg" width="200"> | <img src="screenshot/2.jpg" width="200"> | <img src="screenshot/3.jpg" width="200"> | <img src="screenshot/4.jpg" width="200"> |
| <img src="screenshot/5.jpg" width="200"> | <img src="screenshot/6.jpg" width="200"> | <img src="screenshot/7.jpg" width="200"> | <img src="screenshot/8.jpg" width="200"> |
| <img src="screenshot/9.jpg" width="200"> | <img src="screenshot/10.jpg" width="200"> | | |

## 📦 Cara pasang

1. Buka [halaman rilis terbaru](../../releases/latest), lalu unduh APK `full` atau `lite`.
2. Pasang APK dan izinkan pemasangan dari sumber tidak dikenal.
3. Buka Notwin, lalu jadikan sebagai **launcher default**.
4. Berikan izin lain sesuai fitur yang ingin dipakai, lewat menu Pengaturan.

## 🛠️ Build sendiri

Butuh JDK 17, Android SDK 35, Gradle 8.9, dan keystore milikmu:

```bash
export KEYSTORE_FILE=/path/release.keystore
export KEYSTORE_PASSWORD=... KEY_ALIAS=... KEY_PASSWORD=...
gradle assembleRelease
```

Di GitHub Actions, isi secrets `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, dan `KEY_PASSWORD`.

## 👤 Pembuat

[TikTok @miyashiro_ia](https://www.tiktok.com/@miyashiro_ia) · [Instagram @miyashiro_ia](https://www.instagram.com/miyashiro_ia/)

## 📄 Lisensi

[GPL-3.0](LICENSE)
