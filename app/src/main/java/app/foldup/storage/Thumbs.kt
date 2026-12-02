package app.foldup.storage

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.media.ThumbnailUtils
import android.os.Build
import android.util.LruCache
import android.util.Size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.core.graphics.drawable.toBitmap
import app.foldup.files.Names
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File

/** Small previews: photos (downsampled), a frame of videos, the icon inside an APK. */
object Thumbs {
    private val IMAGE = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp", "heic", "heif")
    private val VIDEO = setOf("mp4", "mkv", "webm", "3gp", "mov", "avi")

    // About 24 MB of thumbnails at most; the key carries the date so an edited file refreshes.
    private val cache = object : LruCache<String, ImageBitmap>(24 * 1024 * 1024) {
        override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height * 4
    }
    private val gate = Semaphore(3) // a few decodes at a time, the list stays smooth

    fun hasThumb(f: File): Boolean = Names.extension(f).let { it in IMAGE || it in VIDEO || it == "apk" }

    suspend fun load(context: Context, f: File, px: Int): ImageBitmap? {
        val key = "${f.absolutePath}|${f.lastModified()}|$px"
        cache.get(key)?.let { return it }
        return gate.withPermit {
            withContext(Dispatchers.IO) {
                runCatching { decode(context, f, px) }.getOrNull()?.asImageBitmap()?.also { cache.put(key, it) }
            }
        }
    }

    private fun decode(context: Context, f: File, px: Int): Bitmap? {
        val ext = Names.extension(f)
        return when {
            ext in IMAGE -> {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(f.path, bounds)
                var sample = 1
                while (bounds.outWidth / (sample * 2) >= px && bounds.outHeight / (sample * 2) >= px) sample *= 2
                BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = sample })
            }
            ext in VIDEO -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ThumbnailUtils.createVideoThumbnail(f, Size(px, px), null)
            } else {
                MediaMetadataRetriever().run {
                    try { setDataSource(f.path); getFrameAtTime(1_000_000) } finally { release() }
                }
            }
            ext == "apk" -> {
                val pm = context.packageManager
                val info = pm.getPackageArchiveInfo(f.path, 0)?.applicationInfo ?: return null
                info.sourceDir = f.path; info.publicSourceDir = f.path
                info.loadIcon(pm).toBitmap(px, px)
            }
            else -> null
        }
    }
}

@Composable
fun rememberThumb(file: File, px: Int): State<ImageBitmap?> {
    val context = LocalContext.current
    val modified = file.lastModified()
    val thumb = remember(file.absolutePath, modified) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(file.absolutePath, modified, px) {
        if (Thumbs.hasThumb(file)) thumb.value = Thumbs.load(context, file, px)
    }
    return thumb
}
