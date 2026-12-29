package com.music.bitchord.ui.video

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Build
import android.provider.MediaStore
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.drawable.toBitmap
import androidx.core.graphics.scale
import androidx.core.graphics.withClip
import androidx.core.graphics.withTranslation
import androidx.core.net.toUri
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import com.music.bitchord.R
import com.music.bitchord.data.lyrics.LyricLine
import com.music.bitchord.ui.player.LyricsVideoExportRequest
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Draws a lyrics clip, one frame at a time: the same frames for the preview on
 * screen and for the finished video.
 *
 * Everything that never moves is drawn once, into [still].
 */
class LyricsVideoPainter private constructor(
    private val still: Bitmap,
    private val lines: List<PaintedLine>,
    private val starts: LongArray,
    private val offsetMs: Int,
    private val frame: Frame,
) {
    val width = still.width
    val height = still.height

    private val edges = Paint().apply {
        xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
        shader = LinearGradient(
            0f, frame.top, 0f, frame.bottom,
            intArrayOf(Color.TRANSPARENT, Color.WHITE, Color.WHITE, Color.TRANSPARENT),
            floatArrayOf(0f, 0.08f, 0.9f, 1f),
            Shader.TileMode.CLAMP,
        )
    }

    /** Draws the song at [songMs] onto [canvas], which is [width] by [height]. */
    fun draw(canvas: Canvas, songMs: Long) {
        canvas.drawBitmap(still, 0f, 0f, null)
        if (lines.isEmpty()) return
        val now = songMs - offsetMs
        val focus = focusAt(starts, now)
        val above = lines[focus.toInt().coerceIn(lines.indices)]
        val below = lines[(focus.toInt() + 1).coerceIn(lines.indices)]
        val between = if (focus < 0f) 0f else focus - focus.toInt()
        val scroll = above.middle + (below.middle - above.middle) * between
        val anchor = frame.top + (frame.bottom - frame.top) * 0.44f

        val layer = canvas.saveLayer(0f, frame.top, width.toFloat(), frame.bottom, null)
        lines.forEachIndexed { index, line ->
            val top = anchor + line.top - scroll
            if (top > frame.bottom || top + line.height < frame.top) return@forEachIndexed
            val away = abs(index - focus)
            val alpha = if (away < 1f) 1f - (1f - RESTING) * away else (RESTING - (away - 1f) * 0.12f).coerceAtLeast(0.18f)
            canvas.withTranslation(frame.margin, top) { line.draw(this, alpha, now) }
        }
        canvas.drawRect(0f, frame.top, width.toFloat(), frame.bottom, edges)
        canvas.restoreToCount(layer)
    }

    /** Where the words go: between [top] and [bottom], [margin] in from both sides. */
    private class Frame(val margin: Float, val top: Float, val bottom: Float)

    private class PaintedLine(
        private val line: LyricLine,
        private val words: StaticLayout,
        private val meaning: StaticLayout?,
        val top: Float,
        private val gap: Float,
    ) {
        val height = words.height + (meaning?.let { it.height + gap } ?: 0f)
        val middle = top + height / 2f

        /** Keeps what is already drawn under it, as bright as its shader says. */
        private val light = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN) }

        fun draw(canvas: Canvas, alpha: Float, positionMs: Long) {
            if (line.isWordSynced && alpha > RESTING) {
                drawSung(canvas, alpha, line.revealedChars(positionMs))
            } else {
                drawFaded(canvas, words, alpha)
            }
            if (meaning != null) {
                canvas.withTranslation(0f, words.height + gap) { drawFaded(this, meaning, alpha * 0.85f) }
            }
        }

        /**
         * Draws [text] solid and fades it as a whole. Joined Arabic letters overlap,
         * and see-through ones would show a brighter spot at every join.
         */
        private fun drawFaded(canvas: Canvas, text: StaticLayout, alpha: Float) {
            val layer = canvas.saveLayerAlpha(
                -SPILL, -SPILL, text.width + SPILL, text.height + SPILL, (alpha * 255).toInt(),
            )
            text.draw(canvas)
            canvas.restoreToCount(layer)
        }

        /** The words with [sung] of their letters lit, and the edge between lit and not softened. */
        private fun drawSung(canvas: Canvas, alpha: Float, sung: Float) {
            val layer = canvas.saveLayer(-SPILL, -SPILL, words.width + SPILL, words.height + SPILL, null)
            words.draw(canvas)
            for (row in 0 until words.lineCount) {
                val rtl = words.getParagraphDirection(row) == Layout.DIR_RIGHT_TO_LEFT
                val from = words.getLineStart(row)
                val to = words.getLineVisibleEnd(row)
                val end = if (rtl) words.getLineLeft(row) else words.getLineRight(row)
                fun edgeAt(char: Int) = if (char >= to) end else words.getPrimaryHorizontal(char)
                val soft = words.paint.textSize * 0.4f * if (rtl) -1 else 1
                val edge = when {
                    sung <= from -> edgeAt(from) - soft
                    sung >= to -> end + soft
                    else -> edgeAt(sung.toInt()).let { it + (edgeAt(sung.toInt() + 1) - it) * (sung - sung.toInt()) }
                }
                light.shader = LinearGradient(
                    edge - soft, 0f, edge + soft, 0f,
                    white(alpha), white(RESTING), Shader.TileMode.CLAMP,
                )
                val top = if (row == 0) -SPILL else words.getLineTop(row).toFloat()
                val bottom = if (row == words.lineCount - 1) words.height + SPILL else words.getLineBottom(row).toFloat()
                canvas.drawRect(-SPILL, top, words.width + SPILL, bottom, light)
            }
            canvas.restoreToCount(layer)
        }
    }

    companion object {
        /** Room around a line for its shadow and for letters that reach out of it. */
        private const val SPILL = 24f

        /** How bright a line is while it waits its turn. */
        private const val RESTING = 0.45f

        private val NIGHT = Color.rgb(0x1F, 0x2C, 0x3A)
        private const val FONT = "composeResources/com.music.bitchord.sharedui.resources/font/readex_pro.ttf"

        /**
         * Lays the clip out [width] pixels across. Null when [ClipLook.photo] names a picture
         * that can't be opened; a cover that can't be loaded just leaves plain night blue.
         */
        suspend fun prepare(
            context: Context,
            request: LyricsVideoExportRequest,
            translation: List<LyricLine>?,
            look: ClipLook,
            width: Int = look.shape.width,
        ): LyricsVideoPainter? = withContext(Dispatchers.Default) {
            val cover = request.artworkUrl?.let { loadCover(context, it) }
            val photo = look.photo?.let { loadPhoto(context, it) ?: return@withContext null }
            val height = width * look.shape.height / look.shape.width
            val unit = width / 1080f
            val square = look.shape == ClipShape.SQUARE
            val cell = RectF(0f, 0f, 1f, 1f).apply {
                val side = (if (square) 118f else 152f) * unit
                val top = (if (square) 56f else 136f) * unit
                set(72f * unit, top, 72f * unit + side, top + side)
            }
            val frame = Frame(
                margin = 72f * unit,
                top = cell.bottom + 30f * unit,
                bottom = height - (if (look.signed) 110f else 60f) * unit,
            )
            val font = { weight: Int, size: Float ->
                TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    typeface = Typeface.Builder(context.assets, FONT).setFontVariationSettings("'wght' $weight").build()
                    textSize = size * unit
                    color = Color.WHITE
                    setShadowLayer(4f * unit, 0f, 1.5f * unit, Color.argb(110, 0, 0, 0))
                }
            }

            val still = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            Canvas(still).apply {
                drawBackground(photo ?: cover?.let(::blurred), dimmer = photo != null)
                drawHeader(cell, cover, request.song.title, request.song.artist, font(600, 42f), font(400, 32f), frame.margin)
                if (look.signed) drawSignature(context, font(600, 24f), unit)
            }

            val bold = font(600, 54f)
            val small = font(400, 34f)
            val across = (width - frame.margin * 2).toInt()
            var top = 0f
            val sung = request.lines.withIndex().filter { !it.value.isGap && it.value.text.isNotBlank() }
            val painted = sung.map { (index, line) ->
                val meaning = translation?.getOrNull(index)?.text?.takeIf { look.translated && it.isNotBlank() && it != line.text }
                PaintedLine(line, centred(line.text, bold, across), meaning?.let { centred(it, small, across) }, top, 10f * unit)
                    .also { top += it.height + 44f * unit }
            }
            LyricsVideoPainter(
                still, painted, lineStarts(sung.map { it.value }, request.durationMs), request.lyricsOffsetMs, frame,
            )
        }

        private fun centred(text: String, paint: TextPaint, width: Int): StaticLayout =
            StaticLayout.Builder.obtain(text, 0, text.length, TextPaint(paint), width)
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .setIncludePad(false)
                .build()

        private fun Canvas.drawBackground(picture: Bitmap?, dimmer: Boolean) {
            drawColor(NIGHT)
            if (picture == null) return
            drawCropped(picture, RectF(0f, 0f, width.toFloat(), height.toFloat()))
            val shade = Paint()
            shade.shader = LinearGradient(
                0f, 0f, 0f, height.toFloat(),
                ColorUtils.setAlphaComponent(NIGHT, if (dimmer) 150 else 110),
                ColorUtils.setAlphaComponent(NIGHT, if (dimmer) 205 else 175),
                Shader.TileMode.CLAMP,
            )
            drawPaint(shade)
        }

        private fun Canvas.drawHeader(
            cell: RectF, cover: Bitmap?, title: String, artist: String, bold: TextPaint, small: TextPaint, margin: Float,
        ) {
            val corner = cell.width() * 0.12f
            withClip(Path().apply { addRoundRect(cell, corner, corner, Path.Direction.CW) }) {
                if (cover != null) drawCropped(cover, cell) else drawColor(white(0.14f))
            }
            val left = cell.right + cell.width() * 0.18f
            val room = width - margin - left
            small.alpha = 180
            drawText(TextUtils.ellipsize(title, bold, room, TextUtils.TruncateAt.END).toString(), left, cell.centerY() - bold.descent() * 0.6f, bold)
            drawText(TextUtils.ellipsize(artist, small, room, TextUtils.TruncateAt.END).toString(), left, cell.centerY() - small.ascent() * 1.15f, small)
        }

        /** The app's mark and name, small, at the foot. */
        private fun Canvas.drawSignature(context: Context, paint: TextPaint, unit: Float) {
            val name = context.getString(R.string.app_name)
            val side = 36f * unit
            val gap = 12f * unit
            val left = (width - side - gap - paint.measureText(name)) / 2f
            val middle = height - 54f * unit
            paint.alpha = 170
            ResourcesCompat.getDrawable(context.resources, R.drawable.rivo_logo, null)?.let { mark ->
                val pixels = side.roundToInt()
                drawBitmap(mark.toBitmap(pixels, pixels), left, middle - side / 2f, Paint().apply { alpha = 215 })
            }
            drawText(name, left + side + gap, middle - (paint.ascent() + paint.descent()) / 2f, paint)
        }

        /** Fills [into] with the middle of [picture]. */
        private fun Canvas.drawCropped(picture: Bitmap, into: RectF) {
            val scale = maxOf(into.width() / picture.width, into.height() / picture.height)
            val halfWidth = picture.width * scale / 2f
            val halfHeight = picture.height * scale / 2f
            val spread = RectF(
                into.centerX() - halfWidth, into.centerY() - halfHeight,
                into.centerX() + halfWidth, into.centerY() + halfHeight,
            )
            drawBitmap(picture, null, spread, Paint(Paint.FILTER_BITMAP_FLAG))
        }

        private fun white(alpha: Float) = Color.argb((alpha * 255).toInt().coerceIn(0, 255), 255, 255, 255)

        /** A soft wash of [cover]'s colours, small enough to blur by hand. */
        private fun blurred(cover: Bitmap): Bitmap {
            val side = 128
            var from = IntArray(side * side)
            var to = IntArray(side * side)
            cover.scale(side, side).getPixels(from, 0, side, 0, 0, side, side)
            // Each pass blurs along the rows and turns the picture a quarter, so an even number does both ways.
            repeat(6) {
                blurRowsTurned(from, to, side, reach = 10)
                from = to.also { to = from }
            }
            return Bitmap.createBitmap(from, side, side, Bitmap.Config.ARGB_8888)
        }

        private fun blurRowsTurned(from: IntArray, to: IntArray, side: Int, reach: Int) {
            val window = reach * 2 + 1
            for (row in 0 until side) {
                fun at(x: Int) = from[row * side + x.coerceIn(0, side - 1)]
                var red = 0
                var green = 0
                var blue = 0
                for (x in -reach..reach) {
                    red += Color.red(at(x)); green += Color.green(at(x)); blue += Color.blue(at(x))
                }
                for (x in 0 until side) {
                    to[x * side + row] = Color.rgb(red / window, green / window, blue / window)
                    val enters = at(x + reach + 1)
                    val leaves = at(x - reach)
                    red += Color.red(enters) - Color.red(leaves)
                    green += Color.green(enters) - Color.green(leaves)
                    blue += Color.blue(enters) - Color.blue(leaves)
                }
            }
        }

        private suspend fun loadCover(context: Context, url: String): Bitmap? {
            val request = ImageRequest.Builder(context).data(url).allowHardware(false).build()
            return (SingletonImageLoader.get(context).execute(request) as? SuccessResult)?.image?.toBitmap()
        }

        private suspend fun loadPhoto(context: Context, uri: String): Bitmap? = withContext(Dispatchers.IO) {
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri.toUri())) { decoder, info, _ ->
                        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                        val shrink = minOf(info.size.width, info.size.height) / 1080
                        if (shrink > 1) decoder.setTargetSampleSize(shrink)
                    }
                } else {
                    @Suppress("DEPRECATION")
                    MediaStore.Images.Media.getBitmap(context.contentResolver, uri.toUri())
                }
            }.getOrNull()
        }
    }
}
