package ceid.katefidis.calchas.data

import android.content.ContentResolver
import android.net.Uri
import android.util.LruCache
import android.util.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap

/**
 * Contact photos that were shown lately, so that scrolling back does not read and decode them again
 * and rows do not flash their initial first. At most [MAX_BYTES]; emptied when the contacts change,
 * because a photo keeps its address when it is replaced.
 */
object PhotoCache {
    private const val MAX_BYTES = 8 * 1024 * 1024
    private val photos = object : LruCache<Pair<Uri, Int>, ImageBitmap>(MAX_BYTES) {
        override fun sizeOf(key: Pair<Uri, Int>, value: ImageBitmap) = value.asAndroidBitmap().allocationByteCount
    }

    /** The photo at [uri] if it is in memory. */
    fun get(uri: Uri, pixels: Int): ImageBitmap? = photos[uri to pixels]

    /** Reads the photo at [uri], about [pixels] wide. Blocking; null when there is none. */
    fun load(resolver: ContentResolver, uri: Uri, pixels: Int): ImageBitmap? = get(uri, pixels)
        ?: runCatching { resolver.loadThumbnail(uri, Size(pixels, pixels), null).asImageBitmap() }.getOrNull()?.also { photos.put(uri to pixels, it) }

    /** Forgets all photos. */
    fun clear() = photos.evictAll()
}
