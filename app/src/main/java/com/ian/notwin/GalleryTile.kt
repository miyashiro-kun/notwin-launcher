package com.ian.notwin

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import android.provider.MediaStore
import android.util.Size
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

private val GalleryNames = setOf("album", "albums", "galeri", "gallery", "foto", "photos", "google foto", "google photos")
private val GalleryPackages = listOf("gallery", "album", "apps.photos")

/** Aplikasi galeri foto, dikenali dari nama atau nama paketnya. */
fun isGallery(app: App) = app.label.lowercase() in GalleryNames || GalleryPackages.any { app.pkg.contains(it, true) }

private val photoPermissions = when {
    Build.VERSION.SDK_INT >= 34 -> arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
    Build.VERSION.SDK_INT >= 33 -> arrayOf(Manifest.permission.READ_MEDIA_IMAGES)
    else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
}

private fun canReadPhotos(c: Context) =
    photoPermissions.any { c.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }

/** Delapan foto terbaru dalam ukuran kecil supaya hemat memori. */
private fun latestPhotos(c: Context): List<ImageBitmap> {
    val base = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
    val ids = mutableListOf<Long>()
    runCatching {
        c.contentResolver.query(base, arrayOf(MediaStore.Images.Media._ID), null, null, "${MediaStore.Images.Media.DATE_ADDED} DESC")
            ?.use { while (ids.size < 8 && it.moveToNext()) ids += it.getLong(0) }
    }
    return ids.mapNotNull { id ->
        val uri = ContentUris.withAppendedId(base, id)
        runCatching {
            val photo: Bitmap = if (Build.VERSION.SDK_INT >= 29) c.contentResolver.loadThumbnail(uri, Size(480, 480), null)
            else {
                val options = BitmapFactory.Options().apply { inSampleSize = 8 }
                c.contentResolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, options)!! }
            }
            photo.asImageBitmap()
        }.getOrNull()
    }
}

/** Isi tile galeri: slideshow foto, atau ikon aplikasi kalau belum ada izin atau foto. */
@Composable
fun BoxScope.PhotoFace(app: App, small: Boolean, iconSize: androidx.compose.ui.unit.Dp) {
    val ctx = LocalContext.current
    val focused = LocalWindowInfo.current.isWindowFocused
    var asked by remember { mutableIntStateOf(0) }
    val granted = remember(focused, asked) { canReadPhotos(ctx) }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { asked++ }
    val photos by produceState(emptyList<ImageBitmap>(), granted, asked) {
        value = if (granted) io { latestPhotos(ctx) } else emptyList()
    }
    var index by remember { mutableIntStateOf(0) }
    // berhenti saat menu tertutup atau tertutup pop up
    val running = Screen.visible && !LocalCovered.current
    LaunchedEffect(photos.size, running) {
        while (running && photos.size > 1) {
            delay(4000)
            index++
        }
    }

    if (photos.isEmpty()) {
        Image(app.icon, app.label, Modifier.align(Alignment.Center).size(iconSize).appIcon())
        // versi Lite tidak meminta izin foto, jadi tombolnya disembunyikan
        if (BuildConfig.FLAVOR == "full" && !granted && !small) Text(
            "Tampilkan foto",
            Modifier.align(Alignment.TopEnd).padding(6.dp).background(Color.Black.copy(alpha = .45f))
                .clickable { request.launch(photoPermissions) }.padding(horizontal = 8.dp, vertical = 4.dp),
            Color.White, 11.sp,
        )
    } else AnimatedContent(
        index % photos.size, Modifier.matchParentSize(),
        transitionSpec = {
            (slideInVertically(tween(600)) { it } + fadeIn(tween(600)))
                .togetherWith(slideOutVertically(tween(600)) { -it } + fadeOut(tween(600)))
        },
        label = "foto",
    ) { i ->
        Image(photos[i.coerceIn(photos.indices)], app.label, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    }
    // redupkan sedikit foto album supaya tidak terlalu mencolok
    if (photos.isNotEmpty()) Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = .25f)))
    if (!small) Text(
        app.label,
        Modifier.align(Alignment.BottomStart).padding(8.dp).background(Color.Black.copy(alpha = if (photos.isEmpty()) 0f else .45f))
            .padding(horizontal = 4.dp),
        if (photos.isEmpty() && Theme.accent.let { .299f * it.red + .587f * it.green + .114f * it.blue } > .62f) Color.Black else Color.White,
        12.sp, maxLines = 1,
    )
}
