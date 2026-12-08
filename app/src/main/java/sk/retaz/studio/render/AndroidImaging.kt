package sk.retaz.studio.render

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Movie
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.net.Uri
import java.io.File
import java.util.UUID

enum class FitMode { CROP, FIT, STRETCH }

object Imaging {

    fun Frame.toBitmap(): Bitmap {
        val argb = IntArray(px.size) { px[it] or (0xFF shl 24) }
        return Bitmap.createBitmap(argb, w, h, Bitmap.Config.ARGB_8888)
    }

    /** Scales any bitmap to the panel. Transparent areas become black. */
    fun bitmapToFrame(src: Bitmap, w: Int, h: Int, mode: FitMode): Frame {
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        c.drawColor(Color.BLACK)
        val p = Paint().apply { isFilterBitmap = true; isAntiAlias = true }
        val sa = src.width / src.height.toFloat(); val da = w / h.toFloat()
        val dst = when (mode) {
            FitMode.STRETCH -> RectF(0f, 0f, w.toFloat(), h.toFloat())
            FitMode.FIT -> if (sa > da) {
                val nh = w / sa; RectF(0f, (h - nh) / 2, w.toFloat(), (h + nh) / 2)
            } else {
                val nw = h * sa; RectF((w - nw) / 2, 0f, (w + nw) / 2, h.toFloat())
            }
            FitMode.CROP -> if (sa > da) {
                val nw = h * sa; RectF((w - nw) / 2, 0f, (w + nw) / 2, h.toFloat())
            } else {
                val nh = w / sa; RectF(0f, (h - nh) / 2, w.toFloat(), (h + nh) / 2)
            }
        }
        c.drawBitmap(src, Rect(0, 0, src.width, src.height), dst, p)
        val f = Frame(w, h)
        val px = IntArray(w * h)
        out.getPixels(px, 0, w, 0, 0, w, h)
        for (i in px.indices) f.px[i] = px[i] and 0xFFFFFF
        out.recycle()
        return f
    }

    /** Loads a picture or animated GIF from the gallery and fits it to the panel. */
    fun load(context: Context, uri: Uri, w: Int, h: Int, mode: FitMode, maxFrames: Int = 40): List<AnimFrame> {
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return emptyList()
        return decode(bytes, w, h, mode, maxFrames)
    }

    fun decode(bytes: ByteArray, w: Int, h: Int, mode: FitMode, maxFrames: Int = 40): List<AnimFrame> {
        val isGif = bytes.size > 6 && String(bytes, 0, 3, Charsets.US_ASCII) == "GIF"
        if (isGif) {
            @Suppress("DEPRECATION")
            val movie = Movie.decodeByteArray(bytes, 0, bytes.size)
            if (movie != null && movie.duration() > 0 && movie.width() > 0) {
                val dur = movie.duration()
                val step = maxOf(60, dur / maxFrames)
                val bmp = Bitmap.createBitmap(movie.width(), movie.height(), Bitmap.Config.ARGB_8888)
                val canvas = Canvas(bmp)
                val frames = ArrayList<AnimFrame>()
                var t = 0
                while (t < dur && frames.size < maxFrames) {
                    bmp.eraseColor(Color.BLACK)
                    @Suppress("DEPRECATION")
                    movie.setTime(t)
                    @Suppress("DEPRECATION")
                    movie.draw(canvas, 0f, 0f)
                    val f = bitmapToFrame(bmp, w, h, mode)
                    if (frames.isEmpty() || frames.last().frame != f) frames += AnimFrame(f, step)
                    else frames[frames.size - 1] = frames.last().copy(delayMs = frames.last().delayMs + step)
                    t += step
                }
                bmp.recycle()
                if (frames.isNotEmpty()) return frames
            }
        }
        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return emptyList()
        val f = bitmapToFrame(bmp, w, h, mode)
        bmp.recycle()
        return listOf(AnimFrame(f, 1000))
    }

    /** Saves frames as PNG or GIF into app storage; returns the file path. */
    fun saveFrames(context: Context, frames: List<AnimFrame>): String {
        val dir = File(context.filesDir, "images").apply { mkdirs() }
        val gif = frames.size > 1
        val file = File(dir, UUID.randomUUID().toString() + if (gif) ".gif" else ".png")
        file.writeBytes(if (gif) GifEncoder.encode(frames) else PngEncoder.encode(frames[0].frame))
        return file.absolutePath
    }

    /** Loads frames saved by [saveFrames], refitting to the current panel size if needed. */
    fun loadSaved(path: String, w: Int, h: Int): List<AnimFrame> {
        val f = File(path)
        if (!f.exists()) return emptyList()
        val bytes = f.readBytes()
        if (path.endsWith(".gif")) {
            val d = runCatching { GifDecoder.decode(bytes) }.getOrNull()
            if (d != null && d.w == w && d.h == h) {
                return d.frames.mapIndexed { i, px -> AnimFrame(Frame(w, h).also { fr -> System.arraycopy(px, 0, fr.px, 0, px.size) }, d.delays.getOrElse(i) { 100 }.coerceAtLeast(20)) }
            }
        }
        return decode(bytes, w, h, FitMode.FIT)
    }

    /** Pictures the user imported or drew, newest first. */
    fun listSaved(context: Context): List<File> =
        File(context.filesDir, "images").listFiles()?.filter { it.isFile }?.sortedByDescending { it.lastModified() } ?: emptyList()
}
