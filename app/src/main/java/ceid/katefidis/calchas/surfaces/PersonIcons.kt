package ceid.katefidis.calchas.surfaces

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import android.util.Size
import androidx.core.graphics.createBitmap
import ceid.katefidis.calchas.data.Person
import kotlin.math.absoluteValue
import kotlin.math.max

/** Contact photos or initials as bitmaps, for surfaces outside the app (launcher, widget). */
object PersonIcons {
    // Tonal container / on-container pairs from the Calchas palette (light scheme).
    private val tones = listOf(
        0xFFE1E0FF.toInt() to 0xFF2E2A7A.toInt(),
        0xFFFFD8E8.toInt() to 0xFF5D1140.toInt(),
        0xFFCCEBE4.toInt() to 0xFF0B3D35.toInt(),
        0xFFFFDDB8.toInt() to 0xFF4F2600.toInt(),
    )

    /**
     * [adaptive]: a full-bleed square for adaptive icons (the launcher masks it, so content stays in
     * the inner 2/3); otherwise a circle on a transparent background.
     */
    fun bitmap(context: Context, person: Person, sizePx: Int, showPhoto: Boolean, adaptive: Boolean): Bitmap {
        val out = createBitmap(sizePx, sizePx)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val radius = sizePx / 2f
        val photo = person.photoUri?.takeIf { showPhoto }?.let { uri ->
            runCatching { context.contentResolver.loadThumbnail(uri, Size(sizePx, sizePx), null) }.getOrNull()
        }
        if (photo != null) {
            val scale = max(sizePx / photo.width.toFloat(), sizePx / photo.height.toFloat())
            val matrix = Matrix().apply {
                setScale(scale, scale)
                postTranslate((sizePx - photo.width * scale) / 2f, (sizePx - photo.height * scale) / 2f)
            }
            paint.shader = BitmapShader(photo, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply { setLocalMatrix(matrix) }
        } else {
            paint.color = tones[person.name.hashCode().absoluteValue % tones.size].first
        }
        if (adaptive) canvas.drawRect(0f, 0f, sizePx.toFloat(), sizePx.toFloat(), paint)
        else canvas.drawCircle(radius, radius, radius, paint)

        if (photo == null) {
            val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = tones[person.name.hashCode().absoluteValue % tones.size].second
                textAlign = Paint.Align.CENTER
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textSize = sizePx * if (adaptive) 0.3f else 0.44f
            }
            val initial = person.name.firstOrNull { it.isLetter() }?.uppercase() ?: "#"
            canvas.drawText(initial, radius, radius - (text.descent() + text.ascent()) / 2f, text)
        }
        return out
    }
}
