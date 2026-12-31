package com.example.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import com.example.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

data class GalleryItemEntry(
    val id: String,
    val title: String,
    val localPath: String? = null,
    val drawableKey: String? = null,
)

private const val CUSTOM_GALLERY_DIR = "custom_gallery"
private const val MAX_IMAGE_EDGE_PX = 1080

fun defaultGalleryEntries(): List<GalleryItemEntry> = listOf(
    GalleryItemEntry(id = "default_alisa", title = "Alisa Mikhailovna", drawableKey = "img_gallery_alisa_mikhailovna"),
    GalleryItemEntry(id = "default_elaina", title = "Elaina", drawableKey = "img_gallery_elaina"),
    GalleryItemEntry(id = "default_vestia", title = "Vestia Zeta", drawableKey = "img_gallery_vestia_zeta"),
    GalleryItemEntry(id = "default_ryo", title = "Ryo Yamada", drawableKey = "img_gallery_ryo_yamada"),
    GalleryItemEntry(id = "default_kaoruko", title = "Kaoruko Waguri", drawableKey = "img_gallery_kaoruko_waguri"),
    GalleryItemEntry(id = "default_hutao", title = "Hu Tao", drawableKey = "img_gallery_hu_tao"),
    GalleryItemEntry(id = "default_nico", title = "Nico", drawableKey = "img_gallery_nico"),
    GalleryItemEntry(id = "default_reze", title = "Reze", drawableKey = "img_home_slide_reze"),
)

fun resolveGalleryDrawable(key: String?): Int? = when (key) {
    "img_gallery_alisa_mikhailovna" -> R.drawable.img_gallery_alisa_mikhailovna
    "img_gallery_elaina" -> R.drawable.img_gallery_elaina
    "img_gallery_vestia_zeta" -> R.drawable.img_gallery_vestia_zeta
    "img_gallery_ryo_yamada" -> R.drawable.img_gallery_ryo_yamada
    "img_gallery_kaoruko_waguri" -> R.drawable.img_gallery_kaoruko_waguri
    "img_gallery_hu_tao" -> R.drawable.img_gallery_hu_tao
    "img_gallery_nico" -> R.drawable.img_gallery_nico
    "img_home_slide_reze" -> R.drawable.img_home_slide_reze
    else -> null
}

fun resolveGalleryAlignment(key: String?): Alignment = when (key) {
    "img_gallery_kaoruko_waguri" -> Alignment.Center
    "img_home_slide_reze" -> BiasAlignment(0f, -0.20f)
    else -> Alignment.TopCenter
}

fun encodeGalleryEntries(entries: List<GalleryItemEntry>): String {
    val array = JSONArray()
    entries.forEach { entry ->
        val obj = JSONObject().apply {
            put("id", entry.id)
            put("title", entry.title)
            if (!entry.localPath.isNullOrBlank()) put("localPath", entry.localPath)
            if (!entry.drawableKey.isNullOrBlank()) put("drawableKey", entry.drawableKey)
        }
        array.put(obj)
    }
    return array.toString()
}

fun decodeGalleryEntries(rawJson: String): List<GalleryItemEntry> {
    if (rawJson.isBlank()) return defaultGalleryEntries()
    return runCatching {
        val array = JSONArray(rawJson)
        val result = ArrayList<GalleryItemEntry>(array.length())
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val id = obj.optString("id").takeIf { it.isNotBlank() } ?: continue
            val title = obj.optString("title").ifBlank { "Galeri ${i + 1}" }
            val localPath = obj.optString("localPath").takeIf { it.isNotBlank() }
            val drawableKey = obj.optString("drawableKey").takeIf { it.isNotBlank() }
            if (localPath != null && File(localPath).exists()) {
                result.add(GalleryItemEntry(id = id, title = title, localPath = localPath))
            } else if (drawableKey != null && resolveGalleryDrawable(drawableKey) != null) {
                result.add(GalleryItemEntry(id = id, title = title, drawableKey = drawableKey))
            }
        }
        result
    }.getOrElse {
        defaultGalleryEntries()
    }
}

suspend fun copyImageToInternalGallery(
    context: Context,
    uri: Uri,
): Result<String> = withContext(Dispatchers.IO) {
    runCatching {
        val bitmap = decodeScaledBitmap(context, uri)
            ?: throw IllegalStateException("Gambar tidak dapat dibaca")

        val dir = File(context.filesDir, CUSTOM_GALLERY_DIR).apply {
            if (!exists()) mkdirs()
        }
        val outFile = File(dir, "gal_${UUID.randomUUID()}.jpg")
        FileOutputStream(outFile).use { stream ->
            val ok = bitmap.compress(Bitmap.CompressFormat.JPEG, 88, stream)
            if (!ok) throw IllegalStateException("Gagal menyimpan gambar")
        }
        if (!bitmap.isRecycled) {
            bitmap.recycle()
        }
        outFile.absolutePath
    }
}

private fun decodeScaledBitmap(context: Context, uri: Uri): Bitmap? {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        val source = ImageDecoder.createSource(context.contentResolver, uri)
        ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            val width = info.size.width
            val height = info.size.height
            val maxEdge = maxOf(width, height)
            if (maxEdge > MAX_IMAGE_EDGE_PX) {
                val scale = MAX_IMAGE_EDGE_PX.toFloat() / maxEdge.toFloat()
                decoder.setTargetSize(
                    (width * scale).toInt().coerceAtLeast(1),
                    (height * scale).toInt().coerceAtLeast(1),
                )
            }
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
    } else {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOpts)
        }
        var sampleSize = 1
        val maxEdge = maxOf(boundsOpts.outWidth, boundsOpts.outHeight)
        while (maxEdge / sampleSize > MAX_IMAGE_EDGE_PX) {
            sampleSize *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        }
    }
}

fun deleteCustomGalleryFile(context: Context, path: String?) {
    if (path.isNullOrBlank()) return
    runCatching {
        val dir = File(context.filesDir, CUSTOM_GALLERY_DIR).canonicalFile
        val file = File(path).canonicalFile
        if (file.path.startsWith(dir.path + File.separator) && file.exists()) {
            file.delete()
        }
    }
}

fun clearAllCustomGalleryFiles(context: Context) {
    runCatching {
        val dir = File(context.filesDir, CUSTOM_GALLERY_DIR)
        if (dir.exists()) {
            dir.listFiles()?.forEach { it.delete() }
        }
    }
}
