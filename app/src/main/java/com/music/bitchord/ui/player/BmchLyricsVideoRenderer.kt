package com.music.bitchord.ui.player

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.net.Uri
import android.os.Build
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.drawable.toBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import com.music.bitchord.R
import com.music.bitchord.data.lyrics.CharGrowth
import com.music.bitchord.data.lyrics.LyricLine
import com.music.bitchord.data.model.Song
import com.music.bitchord.ui.graphics.FADE_CURVE_STOPS
import com.music.bitchord.ui.graphics.smootherStep
import com.music.bitchord.ui.replay.Fonts
import com.music.bitchord.ui.replay.ellipsised
import com.music.bitchord.ui.replay.loadBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.Bidi
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Parameters controlling what [BmchLyricsVideoRenderer] draws into each frame
 * (shared identically between the live 9:16 preview and the Media3 MP4 export).
 */
internal data class BmchLyricsVideoRenderSpec(
    val song: Song,
    val artworkUrl: String?,
    val durationMs: Long,
    val lines: List<LyricLine>,
    val translatedLines: List<LyricLine>?,
    val showTranslation: Boolean,
    val showWatermark: Boolean,
    val blurUnfocusedLines: Boolean,
    val animatedBackdrop: Boolean,
    val lyricsOffsetMs: Int,
    val width: Int,
    val height: Int,
    val backgroundMode: LyricsVideoBackgroundMode = LyricsVideoBackgroundMode.ANIMATED_COVER,
    val customMediaUri: String? = null,
    val customPreviewBitmap: Bitmap? = null,
    val solidColorArgb: Int = SOLID_COLOR_PRESETS.first(),
    val backgroundBlur: Float = 0.35f,
    val backgroundDim: Float = 0.40f,
    val lyricFontScale: Float = 1.0f,
    val drawBackground: Boolean = true,
)

/**
 * Shared 9:16 lyrics video frame renderer matching BMCHUSIC's full-screen player
 * lyrics presentation:
 * - Animated artwork mesh & blurred full-bleed cover backdrop,
 * - Rounded album sleeve top-left with song title & artist beside it,
 * - Centered vertical scrolling lyrics using exact `PlayerLyrics` easing,
 *   staggered row follow, alpha/blur falloff, word-by-word sweep/lift/glow,
 *   instrumental gap dots, and optional Arabic translation in Vazirmatn,
 * - Optional subtle bottom BMCHUSIC watermark,
 * - Zero player controls or system chrome.
 *
 * Not thread-safe: hold one instance per rendering thread (one for live UI
 * preview, one for Media3's GL/overlay export thread) and call [dispose] when done.
 */
internal class BmchLyricsVideoRenderer private constructor(
    private val spec: BmchLyricsVideoRenderSpec,
    private val coverBitmap: Bitmap?,
    private val blurredBackdrop: Bitmap?,
    private val ownsBlurredBackdrop: Boolean,
    private val meshColors: IntArray,
    private val baseColor: Int,
    private val watermarkBitmap: Bitmap?,
    private val preparedLines: List<PreparedLine>,
    private val blockCenterY: FloatArray,
    private val transCount: Int,
    private val transT0: LongArray,
    private val transDur: FloatArray,
    private val transDeltaY: FloatArray,
    private val hasSyncedTimestamps: Boolean,
    fonts: Fonts,
) {
    private val w = spec.width.toFloat()
    private val h = spec.height.toFloat()
    private val scale = w / 1080f
    private val isSquare = h <= w * 1.1f

    // Layout metrics scaled proportionally from 1080px reference width (tightened header in 1:1 mode).
    private val marginX = 72f * scale
    private val headerTop = (if (isSquare) 56f else 136f) * scale
    private val thumbSize = (if (isSquare) 118f else 152f) * scale
    private val thumbRadius = (if (isSquare) 15f else 18f) * scale
    private val textX = marginX + thumbSize + 28f * scale
    private val headerTextMaxW = (w - marginX - textX).coerceAtLeast(120f * scale)
    private val stageTop = headerTop + thumbSize + (if (isSquare) 24f else 36f) * scale
    private val stageBottom = h - (if (spec.showWatermark) (if (isSquare) 104f else 124f) else (if (isSquare) 56f else 76f)) * scale
    private val stageHeight = (stageBottom - stageTop).coerceAtLeast(240f * scale)
    private val stageAnchorY = stageTop + stageHeight * 0.44f
    private val centerX = w * 0.5f

    private val titleLineText: String
    private val artistLineText: String
    private val headerTitleY: Float
    private val headerArtistY: Float

    private val titlePaint = fonts.bodyFor(spec.song.title, 42f * scale, Color.WHITE, bold = true)
    private val artistPaint = fonts.bodyFor(spec.song.artist, 32f * scale, Color.argb(176, 255, 255, 255), bold = false)
    private val watermarkPaint = fonts.body(22f * scale, Color.argb(166, 255, 255, 255), bold = true).apply {
        letterSpacing = 0.06f
    }

    private val bitmapPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val meshPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val scrimPaint = Paint()
    private val headerThumbPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val fallbackNotePaint = fonts.heading(52f * scale, Color.argb(220, 255, 255, 255)).apply {
        textAlign = Paint.Align.CENTER
    }
    private val stageEdgeFadePaint = Paint().apply {
        xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
        val topStop = 0.07f
        val botStop = 0.91f
        shader = LinearGradient(
            0f,
            stageTop,
            0f,
            stageBottom,
            intArrayOf(Color.TRANSPARENT, Color.WHITE, Color.WHITE, Color.TRANSPARENT),
            floatArrayOf(0f, topStop, botStop, 1f),
            Shader.TileMode.CLAMP,
        )
    }

    private val scratch = Paint(Paint.ANTI_ALIAS_FLAG)
    private val glow = Paint(Paint.ANTI_ALIAS_FLAG)
    private val fade = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN) }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val blurFilters = arrayOf(
        BlurMaskFilter((1.2f * scale).coerceAtLeast(0.5f), BlurMaskFilter.Blur.NORMAL),
        BlurMaskFilter((2.1f * scale).coerceAtLeast(0.8f), BlurMaskFilter.Blur.NORMAL),
        BlurMaskFilter((3.2f * scale).coerceAtLeast(1.1f), BlurMaskFilter.Blur.NORMAL),
    )
    private val glowBlurFilter = BlurMaskFilter((9.4f * scale).coerceAtLeast(2f), BlurMaskFilter.Blur.NORMAL)
    private val growth = CharGrowth()
    private val dstRect = RectF()
    private val thumbBounds = RectF(marginX, headerTop, marginX + thumbSize, headerTop + thumbSize)
    private val coverPath = Path().apply {
        addRoundRect(thumbBounds, thumbRadius, thumbRadius, Path.Direction.CW)
    }
    private val watermarkSize = 34f * scale
    private val watermarkBounds = RectF()
    private val watermarkPath = Path()

    // Reusable per-blob stop arrays so animated mesh drawing allocates minimally.
    private val meshStopPositions = FloatArray(FADE_CURVE_STOPS + 1) { i -> i / FADE_CURVE_STOPS.toFloat() }
    private val meshStopColors = Array(4) { blobIdx ->
        val base = meshColors[blobIdx]
        val r = Color.red(base)
        val g = Color.green(base)
        val b = Color.blue(base)
        IntArray(FADE_CURVE_STOPS + 1) { stopIdx ->
            val t = stopIdx / FADE_CURVE_STOPS.toFloat()
            val alpha = (0.76f * (1f - smootherStep(t)) * 255f).roundToInt().coerceIn(0, 255)
            Color.argb(alpha, r, g, b)
        }
    }

    init {
        titleLineText = ellipsised(spec.song.title, titlePaint, headerTextMaxW)
        artistLineText = ellipsised(spec.song.artist, artistPaint, headerTextMaxW)
        val gapBetween = 10f * scale
        val totalHeaderTextH = titlePaint.textSize + gapBetween + artistPaint.textSize
        val startHeaderTextY = headerTop + (thumbSize - totalHeaderTextH) / 2f
        headerTitleY = startHeaderTextY - titlePaint.ascent() * 0.85f
        headerArtistY = startHeaderTextY + titlePaint.textSize + gapBetween - artistPaint.ascent() * 0.85f

        scrimPaint.shader = LinearGradient(
            0f,
            0f,
            0f,
            h,
            intArrayOf(
                Color.argb(72, 0, 0, 0),
                Color.argb(122, 0, 0, 0),
                Color.argb(176, 0, 0, 0),
            ),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP,
        )

        if (spec.showWatermark) {
            val brandW = watermarkPaint.measureText("BMCHUSIC")
            val iconW = if (watermarkBitmap != null) watermarkSize + 12f * scale else 0f
            val totalW = iconW + brandW
            val left = centerX - totalW / 2f
            val centerY = h - 54f * scale
            if (watermarkBitmap != null) {
                watermarkBounds.set(
                    left,
                    centerY - watermarkSize / 2f,
                    left + watermarkSize,
                    centerY + watermarkSize / 2f,
                )
                watermarkPath.addRoundRect(
                    watermarkBounds,
                    watermarkSize * 0.24f,
                    watermarkSize * 0.24f,
                    Path.Direction.CW,
                )
            }
        }
    }

    fun drawFrame(canvas: Canvas, elapsedVideoMs: Long, segmentStartMs: Long) {
        val rawTrackMs = (segmentStartMs + elapsedVideoMs).coerceAtLeast(0L)
        val songMs = if (hasSyncedTimestamps) {
            (rawTrackMs - spec.lyricsOffsetMs).coerceAtLeast(0L)
        } else {
            rawTrackMs
        }

        if (spec.drawBackground) {
            drawBackdrop(canvas, elapsedVideoMs)
        }
        drawHeader(canvas)
        if (preparedLines.isNotEmpty()) {
            drawLyricsStage(canvas, songMs)
        }
        if (spec.showWatermark) {
            drawWatermark(canvas)
        }
    }

    private fun drawBackdrop(canvas: Canvas, elapsedVideoMs: Long) {
        when (spec.backgroundMode) {
            LyricsVideoBackgroundMode.SOLID_COLOR -> {
                canvas.drawColor(spec.solidColorArgb)
                val dimAlpha = (spec.backgroundDim.coerceIn(0f, 0.85f) * 140f).roundToInt().coerceIn(0, 220)
                if (dimAlpha > 0) {
                    canvas.drawColor(Color.argb(dimAlpha, 0, 0, 0))
                }
                return
            }
            LyricsVideoBackgroundMode.GALLERY_IMAGE, LyricsVideoBackgroundMode.GALLERY_VIDEO -> {
                canvas.drawColor(Color.BLACK)
                val media = blurredBackdrop
                if (media != null && !media.isRecycled) {
                    val s = maxOf(w / media.width.toFloat(), h / media.height.toFloat())
                    val bw = media.width * s
                    val bh = media.height * s
                    dstRect.set((w - bw) / 2f, (h - bh) / 2f, (w + bw) / 2f, (h + bh) / 2f)
                    bitmapPaint.alpha = 255
                    canvas.drawBitmap(media, null, dstRect, bitmapPaint)
                }
                val dimAlpha = (spec.backgroundDim.coerceIn(0f, 0.85f) * 255f).roundToInt().coerceIn(0, 230)
                if (dimAlpha > 0) {
                    canvas.drawColor(Color.argb(dimAlpha, 0, 0, 0))
                }
                canvas.drawRect(0f, 0f, w, h, scrimPaint)
                return
            }
            LyricsVideoBackgroundMode.ANIMATED_COVER -> Unit
        }

        canvas.drawColor(baseColor)
        val blur = blurredBackdrop
        if (blur != null && !blur.isRecycled) {
            val s = maxOf(w / blur.width.toFloat(), h / blur.height.toFloat())
            val bw = blur.width * s
            val bh = blur.height * s
            dstRect.set((w - bw) / 2f, (h - bh) / 2f, (w + bw) / 2f, (h + bh) / 2f)
            bitmapPaint.alpha = 235
            canvas.drawBitmap(blur, null, dstRect, bitmapPaint)
            bitmapPaint.alpha = 255
        }
        if (spec.animatedBackdrop) {
            val drift = (elapsedVideoMs.coerceAtLeast(0L) / 1000f) * (2f * PI.toFloat() / 28f)
            val radius = maxOf(w, h) * 0.65f
            val cxOffset = 0.16f
            canvas.save()
            canvas.scale(1.22f, 1.22f, w / 2f, h / 2f)
            for (i in 0 until 4) {
                val anchorX = MESH_ANCHORS_X[i]
                val anchorY = MESH_ANCHORS_Y[i]
                val speed = MESH_SPEEDS[i]
                val cx = (anchorX + cxOffset * cos(drift * speed + i * 1.7f)) * w
                val cy = (anchorY + cxOffset * sin(drift * speed * 0.9f + i * 2.3f)) * h
                meshPaint.shader = RadialGradient(
                    cx,
                    cy,
                    radius,
                    meshStopColors[i],
                    meshStopPositions,
                    Shader.TileMode.CLAMP,
                )
                meshPaint.alpha = 185
                canvas.drawCircle(cx, cy, radius, meshPaint)
            }
            meshPaint.shader = null
            canvas.restore()
        }
        canvas.drawRect(0f, 0f, w, h, scrimPaint)
    }

    private fun drawHeader(canvas: Canvas) {
        val cover = coverBitmap
        if (cover != null && !cover.isRecycled) {
            canvas.save()
            canvas.clipPath(coverPath)
            val s = maxOf(thumbSize / cover.width.toFloat(), thumbSize / cover.height.toFloat())
            val cw = cover.width * s
            val ch = cover.height * s
            dstRect.set(
                thumbBounds.centerX() - cw / 2f,
                thumbBounds.centerY() - ch / 2f,
                thumbBounds.centerX() + cw / 2f,
                thumbBounds.centerY() + ch / 2f,
            )
            canvas.drawBitmap(cover, null, dstRect, bitmapPaint)
            canvas.restore()
        } else {
            headerThumbPaint.color = Color.argb(48, 255, 255, 255)
            canvas.drawRoundRect(thumbBounds, thumbRadius, thumbRadius, headerThumbPaint)
            val y = thumbBounds.centerY() - (fallbackNotePaint.descent() + fallbackNotePaint.ascent()) / 2f
            canvas.drawText("♪", thumbBounds.centerX(), y, fallbackNotePaint)
        }
        canvas.drawText(titleLineText, textX, headerTitleY, titlePaint)
        canvas.drawText(artistLineText, textX, headerArtistY, artistPaint)
    }

    private fun drawWatermark(canvas: Canvas) {
        val brandW = watermarkPaint.measureText("BMCHUSIC")
        val iconW = if (watermarkBitmap != null && !watermarkBitmap.isRecycled) watermarkSize + 12f * scale else 0f
        val totalW = iconW + brandW
        val left = centerX - totalW / 2f
        val baseline = h - 54f * scale - (watermarkPaint.descent() + watermarkPaint.ascent()) / 2f
        val mark = watermarkBitmap
        if (mark != null && !mark.isRecycled) {
            canvas.save()
            canvas.clipPath(watermarkPath)
            bitmapPaint.alpha = 215
            canvas.drawBitmap(mark, null, watermarkBounds, bitmapPaint)
            bitmapPaint.alpha = 255
            canvas.restore()
        }
        canvas.drawText("BMCHUSIC", left + iconW, baseline, watermarkPaint)
    }

    private fun drawLyricsStage(canvas: Canvas, songMs: Long) {
        val layerSave = canvas.saveLayer(0f, stageTop, w, stageBottom, null)
        canvas.clipRect(0f, stageTop, w, stageBottom)

        // Compute unstaggered continuous focus index in O(transCount) with quick bounds.
        var focusFloat = 0f
        for (k in 0 until transCount) {
            val t0 = transT0[k]
            if (songMs <= t0) break
            val dur = transDur[k]
            val u = ((songMs - t0) / dur).coerceIn(0f, 1f)
            focusFloat += if (u >= 1f) 1f else cubicBezierLyricEase(u)
        }
        val activeIdx = focusFloat.roundToInt().coerceIn(0, preparedLines.lastIndex)

        for (i in preparedLines.indices) {
            val line = preparedLines[i]
            var scrollY = blockCenterY[0]
            for (k in 0 until transCount) {
                val dur = transDur[k]
                val steps = minOf(abs(i - (k + 1)), STAGGER_STEPS)
                val delayedStart = transT0[k] + (steps * STAGGER_FRACTION * dur).toLong()
                if (songMs <= delayedStart) break
                val u = ((songMs - delayedStart) / dur).coerceIn(0f, 1f)
                val e = if (u >= 1f) 1f else cubicBezierLyricEase(u)
                scrollY += transDeltaY[k] * e
            }
            val blockTop = stageAnchorY + (line.topOffset - scrollY)
            val blockBottom = blockTop + line.heightPx
            if (blockBottom < stageTop - 40f * scale || blockTop > stageBottom + 40f * scale) continue

            val distFloat = abs(i - focusFloat)
            val focusFactor = (1f - distFloat).coerceIn(0f, 1f)
            val distTier = abs(i - activeIdx).coerceAtMost(LINE_FALLOFF_ALPHA.lastIndex)
            val baseFalloff = lerpFloat(LINE_FALLOFF_ALPHA[distTier], 1f, focusFactor)
            val rowScale = INACTIVE_SCALE + (1f - INACTIVE_SCALE) * focusFactor

            val blurFilter = if (spec.blurUnfocusedLines && distFloat > 0.65f) {
                val idx = ((distFloat - 0.65f) * 1.1f).toInt().coerceIn(0, blurFilters.lastIndex)
                blurFilters[idx]
            } else {
                null
            }

            canvas.save()
            canvas.scale(rowScale, rowScale, centerX, blockTop + line.heightPx * 0.5f)
            drawPreparedLine(
                canvas = canvas,
                line = line,
                blockTop = blockTop,
                songMs = songMs,
                falloffAlpha = baseFalloff,
                focusFactor = focusFactor,
                isActive = i == activeIdx,
                blurFilter = blurFilter,
            )
            canvas.restore()
        }

        // Feather top & bottom viewport edges cleanly.
        canvas.drawRect(0f, stageTop, w, stageBottom, stageEdgeFadePaint)
        canvas.restoreToCount(layerSave)
    }

    private fun drawPreparedLine(
        canvas: Canvas,
        line: PreparedLine,
        blockTop: Float,
        songMs: Long,
        falloffAlpha: Float,
        focusFactor: Float,
        isActive: Boolean,
        blurFilter: BlurMaskFilter?,
    ) {
        if (line.rawLine.isGap) {
            drawGapDots(canvas, line, blockTop, songMs, falloffAlpha * focusFactor)
            return
        }

        val timing = line.rawLine
        val start = line.effectiveStartMs
        val end = maxOf(timing.endMs, start + 300L)

        // Draw primary lyric rows centered horizontally.
        line.mainStaticLayout?.let { staticLayout ->
            val lit = if (songMs >= start || isActive) {
                val fadeIn = ((songMs - start + 140L) / 220f).coerceIn(0f, 1f)
                lerpFloat(UNSUNG_ALPHA, 1f, fadeIn)
            } else {
                UNSUNG_ALPHA
            }
            val tp = staticLayout.paint
            val savedAlpha = tp.alpha
            val savedFilter = tp.maskFilter
            tp.alpha = (255f * falloffAlpha * lit).roundToInt().coerceIn(0, 255)
            tp.maskFilter = blurFilter
            canvas.save()
            canvas.translate(marginX, blockTop + line.mainTopOffset)
            staticLayout.draw(canvas)
            canvas.restore()
            tp.alpha = savedAlpha
            tp.maskFilter = savedFilter
        } ?: run {
            for (row in line.mainRows) {
                val baseline = blockTop + row.yOffset
                drawMainLtrRow(
                    canvas = canvas,
                    row = row,
                    timing = timing,
                    effectiveStartMs = start,
                    effectiveEndMs = end,
                    baseline = baseline,
                    songMs = songMs,
                    falloffAlpha = falloffAlpha,
                    isActive = isActive,
                    blurFilter = blurFilter,
                )
            }
        }

        // Background vocal row if present ("(ooh)" echoed beneath lead).
        line.backgroundRows.forEach { bgRow ->
            val bg = timing.background ?: return@forEach
            val bgLit = if (songMs >= bg.timeMs && songMs <= maxOf(bg.endMs, bg.timeMs) + 300L) 1f else 0.72f
            scratch.set(bgRow.paint)
            scratch.maskFilter = blurFilter
            scratch.alpha = (255f * falloffAlpha * BACKING_ALPHA * bgLit).roundToInt().coerceIn(0, 255)
            val x = centerX - bgRow.widthPx / 2f
            canvas.drawText(bgRow.text, x, blockTop + bgRow.yOffset, scratch)
            scratch.maskFilter = null
        }

        // Optional Arabic translation directly beneath the lyric line (always shaped properly via StaticLayout).
        line.subStaticLayout?.let { subLayout ->
            val subLit = if (songMs >= start || isActive) {
                val fadeIn = ((songMs - start + 140L) / 220f).coerceIn(0f, 1f)
                lerpFloat(0.65f, 1f, fadeIn)
            } else {
                0.65f
            }
            val subAlpha = (255f * falloffAlpha * SUB_LYRIC_ALPHA * subLit).roundToInt().coerceIn(0, 255)
            val tp = subLayout.paint
            val prevAlpha = tp.alpha
            val prevFilter = tp.maskFilter
            tp.alpha = subAlpha
            tp.maskFilter = blurFilter
            canvas.save()
            canvas.translate(marginX, blockTop + line.subTopOffset)
            subLayout.draw(canvas)
            canvas.restore()
            tp.alpha = prevAlpha
            tp.maskFilter = prevFilter
        }
    }

    private fun drawGapDots(
        canvas: Canvas,
        line: PreparedLine,
        blockTop: Float,
        songMs: Long,
        alpha: Float,
    ) {
        if (alpha <= 0.02f) return
        val start = line.effectiveStartMs
        val end = line.nextLineStartMs ?: (start + 4_000L)
        val span = (end - start).coerceAtLeast(600L).toFloat()
        val progress = ((songMs - start) / span).coerceIn(0f, 1f)
        val dotRadius = 8.5f * scale
        val gap = 16f * scale
        val totalW = GAP_DOTS * dotRadius * 2f + (GAP_DOTS - 1) * gap
        val startX = centerX - totalW / 2f + dotRadius
        val cy = blockTop + line.heightPx * 0.5f

        for (d in 0 until GAP_DOTS) {
            val dotStart = d / GAP_DOTS.toFloat()
            val dotSpan = 1f / GAP_DOTS.toFloat()
            val lit = ((progress - dotStart) / dotSpan).coerceIn(0f, 1f)
            val dotAlpha = (GAP_DOT_REST + (1f - GAP_DOT_REST) * lit) * alpha
            dotPaint.color = Color.argb((dotAlpha * 255f).roundToInt().coerceIn(0, 255), 255, 255, 255)
            val r = dotRadius * (GAP_REST_SCALE + (1f - GAP_REST_SCALE) * lit)
            canvas.drawCircle(startX + d * (dotRadius * 2f + gap), cy, r, dotPaint)
        }
    }

    private fun drawMainLtrRow(
        canvas: Canvas,
        row: PreparedRow,
        timing: LyricLine,
        effectiveStartMs: Long,
        effectiveEndMs: Long,
        baseline: Float,
        songMs: Long,
        falloffAlpha: Float,
        isActive: Boolean,
        blurFilter: BlurMaskFilter?,
    ) {
        val leftX = centerX - row.widthPx / 2f
        val swept = timing.isWordSynced && hasSyncedTimestamps

        if (!swept) {
            val lit = when {
                !hasSyncedTimestamps -> if (isActive) 1f else UNSUNG_ALPHA
                songMs >= effectiveStartMs -> 1f
                else -> UNSUNG_ALPHA
            }
            scratch.set(row.paint)
            scratch.maskFilter = blurFilter
            scratch.alpha = (255f * falloffAlpha * lit).roundToInt().coerceIn(0, 255)
            canvas.drawText(row.text, leftX, baseline, scratch)
            scratch.maskFilter = null
            return
        }

        val revealed = (timing.revealedChars(songMs) - row.startChar).coerceIn(0f, row.text.length.toFloat())
        val sung = songMs >= effectiveEndMs
        val dim = if (sung) 1f else UNSUNG_ALPHA

        scratch.set(row.paint)
        scratch.maskFilter = blurFilter
        scratch.alpha = (255f * falloffAlpha * dim).roundToInt().coerceIn(0, 255)
        drawPieces(canvas, row, leftX, baseline, scratch, songMs, timing, bloom = false)
        scratch.maskFilter = null
        if (revealed <= 0f || (sung && revealed >= row.text.length)) return

        scratch.alpha = (255f * falloffAlpha).roundToInt().coerceIn(0, 255)
        if (revealed >= row.text.length) {
            drawPieces(canvas, row, leftX, baseline, scratch, songMs, timing, bloom = true)
            return
        }

        val size = row.paint.textSize
        val edge = leftX + sweepX(row, revealed, timing.sweepSpans)
        val feather = minOf(size * FEATHER_RATIO, (edge - leftX).coerceAtLeast(0f))
        val top = baseline + row.paint.ascent() - size * HEADROOM_RATIO
        val bottom = baseline + row.paint.descent() + size * 0.14f
        val save = canvas.saveLayer(0f, top, w, bottom, null)
        canvas.clipRect(0f, top, edge + feather, bottom)
        drawPieces(canvas, row, leftX, baseline, scratch, songMs, timing, bloom = true)
        if (feather > 0.5f) {
            fade.shader = LinearGradient(
                edge,
                0f,
                edge + feather,
                0f,
                Color.WHITE,
                Color.TRANSPARENT,
                Shader.TileMode.CLAMP,
            )
            canvas.drawRect(0f, top, w, bottom, fade)
        }
        canvas.restoreToCount(save)
    }

    private fun drawPieces(
        canvas: Canvas,
        row: PreparedRow,
        leftX: Float,
        baseline: Float,
        paint: Paint,
        positionMs: Long,
        timing: LyricLine,
        bloom: Boolean,
    ) {
        val text = row.text
        val size = paint.textSize
        val rise = size * RISE_RATIO
        val rowStart = row.startChar
        val rowEnd = rowStart + text.length

        fun run(from: Int, to: Int, dy: Float) {
            if (to <= from) return
            canvas.drawText(
                text,
                from,
                to,
                leftX + paint.measureText(text, 0, from),
                baseline + dy,
                paint,
            )
        }

        var cursor = 0
        timing.wordSpans.forEachIndexed { index, span ->
            val from = maxOf(span.first, rowStart) - rowStart
            val to = minOf(span.last + 1, rowEnd) - rowStart
            if (to <= from) return@forEachIndexed
            run(cursor, from, 0f)
            val grow = timing.growingAt(index)
            if (grow != null && positionMs >= grow.startMs && positionMs <= grow.restsAtMs) {
                for (k in from until to) {
                    val letter = rowStart + k - span.first
                    if (letter < 0 || letter >= timing.words[index].text.length) continue
                    grow.sampleInto(letter, positionMs, growth)
                    val charLeft = leftX + paint.measureText(text, 0, k)
                    val charW = paint.measureText(text, k, k + 1)
                    val cx = charLeft + charW / 2f + growth.shift * size
                    val y = baseline - growth.rise * rise
                    canvas.save()
                    canvas.scale(growth.scale, growth.scale, cx, y)
                    if (bloom && growth.bloom > 0.01f) {
                        glow.set(paint)
                        glow.alpha = (paint.alpha * growth.bloom.coerceAtMost(1f) * GLOW_ALPHA).roundToInt()
                        glow.maskFilter = glowBlurFilter
                        canvas.drawText(text, k, k + 1, cx - charW / 2f, y, glow)
                    }
                    canvas.drawText(text, k, k + 1, cx - charW / 2f, y, paint)
                    canvas.restore()
                }
            } else {
                run(from, to, -timing.wordLift(index, positionMs) * rise)
            }
            cursor = to
        }
        run(cursor, text.length, 0f)
    }

    private fun sweepX(row: PreparedRow, chars: Float, spans: List<IntRange>): Float {
        val text = row.text
        val paint = row.paint
        val at = row.startChar + chars
        val piece = spans.firstOrNull { at >= it.first && at < it.last + 1 }
        if (piece != null && piece.first >= row.startChar && piece.last + 1 <= row.startChar + text.length) {
            val from = paint.measureText(text, 0, piece.first - row.startChar)
            val to = paint.measureText(text, 0, piece.last + 1 - row.startChar)
            val denom = (piece.last + 1 - piece.first).coerceAtLeast(1)
            return from + (to - from) * (at - piece.first) / denom
        }
        val k = chars.toInt().coerceIn(0, text.length)
        val here = paint.measureText(text, 0, k)
        val next = paint.measureText(text, 0, (k + 1).coerceAtMost(text.length))
        return here + (next - here) * (chars - k)
    }

    /** Releases internally owned bitmaps without touching caller or Coil caches. */
    fun dispose() {
        if (ownsBlurredBackdrop) {
            runCatching {
                if (blurredBackdrop != null && !blurredBackdrop.isRecycled) blurredBackdrop.recycle()
            }
        }
        runCatching {
            if (coverBitmap != null && !coverBitmap.isRecycled) coverBitmap.recycle()
        }
        runCatching {
            if (watermarkBitmap != null && !watermarkBitmap.isRecycled) watermarkBitmap.recycle()
        }
    }

    internal class PreparedRow(
        val text: String,
        val paint: Paint,
        val startChar: Int,
        val yOffset: Float,
        val widthPx: Float,
    )

    internal class PreparedLine(
        val rawLine: LyricLine,
        val effectiveStartMs: Long,
        val nextLineStartMs: Long?,
        val topOffset: Float,
        val heightPx: Float,
        val mainRows: List<PreparedRow>,
        val mainStaticLayout: StaticLayout?,
        val mainTopOffset: Float,
        val backgroundRows: List<PreparedRow>,
        val subStaticLayout: StaticLayout?,
        val subTopOffset: Float,
    )

    companion object {
        private val MESH_ANCHORS_X = floatArrayOf(0.20f, 0.80f, 0.75f, 0.25f)
        private val MESH_ANCHORS_Y = floatArrayOf(0.25f, 0.20f, 0.80f, 0.75f)
        private val MESH_SPEEDS = floatArrayOf(1f, -0.7f, 0.85f, -1.15f)
        private val FALLBACK_COLORS = intArrayOf(
            Color.rgb(0x3A, 0x1C, 0x71),
            Color.rgb(0xD7, 0x6D, 0x77),
            Color.rgb(0x2B, 0x58, 0x76),
            Color.rgb(0xFF, 0xAF, 0x7B),
        )
        private val LINE_FALLOFF_ALPHA = floatArrayOf(1f, 0.78f, 0.56f, 0.42f, 0.30f)

        private const val UNSUNG_ALPHA = 0.45f
        private const val BACKING_ALPHA = 0.72f
        private const val SUB_LYRIC_ALPHA = 0.86f
        private const val GLOW_ALPHA = 0.62f
        private const val INACTIVE_SCALE = 0.98f
        private const val FEATHER_RATIO = 30f / 34f
        private const val RISE_RATIO = 2f / 34f
        private const val HEADROOM_RATIO = 0.35f
        private const val GAP_DOTS = 3
        private const val GAP_DOT_REST = 0.25f
        private const val GAP_REST_SCALE = 0.76f
        private const val STAGGER_STEPS = 3
        private const val STAGGER_FRACTION = 0.06f

        /**
         * Prepares an immutable rendering setup off the main thread so per-frame
         * drawing during preview or export performs zero layout allocations.
         */
        suspend fun prepare(
            context: Context,
            spec: BmchLyricsVideoRenderSpec,
        ): BmchLyricsVideoRenderer = withContext(Dispatchers.Default) {
            val loadedCover = spec.artworkUrl?.let { loadBitmap(context, it) }
            // Always own a distinct copy of the cover so dispose() never recycles shared Coil cache entries.
            val ownedCover = loadedCover?.let { src ->
                val targetPx = (spec.width * 0.28f).roundToInt().coerceIn(140, 420)
                val scaled = Bitmap.createScaledBitmap(src, targetPx, targetPx, true)
                if (scaled === src) src.copy(Bitmap.Config.ARGB_8888, false) else scaled
            }

            var ownsBlurred = true
            val backdropBitmap: Bitmap? = when {
                !spec.drawBackground -> {
                    ownsBlurred = false
                    null
                }
                spec.backgroundMode == LyricsVideoBackgroundMode.SOLID_COLOR -> {
                    ownsBlurred = false
                    null
                }
                spec.backgroundMode == LyricsVideoBackgroundMode.GALLERY_IMAGE -> {
                    val customSrc = spec.customPreviewBitmap ?: spec.customMediaUri?.let { loadGalleryBitmap(context, it) }
                    if (customSrc != null) {
                        prepareCustomBackdrop(customSrc, spec.backgroundBlur)
                    } else {
                        ownsBlurred = false
                        null
                    }
                }
                spec.backgroundMode == LyricsVideoBackgroundMode.GALLERY_VIDEO -> {
                    spec.customPreviewBitmap?.let { poster ->
                        prepareCustomBackdrop(poster, spec.backgroundBlur)
                    } ?: run {
                        ownsBlurred = false
                        null
                    }
                }
                else -> loadedCover?.let(::boxBlurredBackdrop)
            }
            val rawColors = loadedCover?.let { bmp ->
                runCatching { artworkMeshColors(bmp.asImageBitmap()).map { it.toArgb() } }.getOrNull()
            }.orEmpty()
            val meshColors = IntArray(4) { i ->
                tuneMeshColor(rawColors.getOrElse(i) { FALLBACK_COLORS[i] })
            }
            val baseColor = if (spec.backgroundMode == LyricsVideoBackgroundMode.SOLID_COLOR) {
                spec.solidColorArgb
            } else {
                dimColor(meshColors[0])
            }

            val watermarkBmp = if (spec.showWatermark) {
                runCatching {
                    val iconPx = ((spec.width / 1080f) * 44f).roundToInt().coerceIn(28, 72)
                    ResourcesCompat.getDrawable(context.resources, R.drawable.bmchusic_logo, null)
                        ?.toBitmap(iconPx, iconPx, Bitmap.Config.ARGB_8888)
                }.getOrNull()
            } else {
                null
            }

            val fonts = Fonts(context)
            val scale = spec.width / 1080f
            val fontScale = spec.lyricFontScale.coerceIn(0.8f, 1.3f)
            val marginX = 72f * scale
            val contentW = (spec.width - marginX * 2f).coerceAtLeast(180f * scale)
            val contentWInt = contentW.roundToInt().coerceAtLeast(180)
            val mainSize = 52f * scale * fontScale
            val mainLead = 64f * scale * fontScale
            val bgSize = 36f * scale * fontScale
            val bgLead = 44f * scale * fontScale
            val subSize = 33f * scale * fontScale
            val subLead = 42f * scale * fontScale
            val blockGap = 44f * scale * fontScale.coerceAtLeast(0.95f)
            val needsShadow = spec.backgroundMode != LyricsVideoBackgroundMode.ANIMATED_COVER || !spec.drawBackground
            val shadowRadius = if (needsShadow) (4f * scale).coerceAtLeast(1f) else 0f
            val shadowDy = if (needsShadow) (1.5f * scale) else 0f

            val rawLines = spec.lines
            val hasSynced = rawLines.any { it.timeMs > 0L }
            val fallbackTotalMs = maxOf(spec.durationMs, rawLines.size * 2_800L, 12_000L)

            val prepared = ArrayList<PreparedLine>(rawLines.size)
            var yCursor = 0f

            for (idx in rawLines.indices) {
                val raw = rawLines[idx]
                val effectiveStart = if (hasSynced) {
                    raw.timeMs
                } else {
                    (idx.toLong() * fallbackTotalMs) / rawLines.size.coerceAtLeast(1)
                }
                val nextStart = rawLines.getOrNull(idx + 1)?.let { next ->
                    if (hasSynced) next.timeMs else ((idx + 1).toLong() * fallbackTotalMs) / rawLines.size.coerceAtLeast(1)
                }

                if (raw.isGap) {
                    val gapH = 54f * scale
                    prepared += PreparedLine(
                        rawLine = raw,
                        effectiveStartMs = effectiveStart,
                        nextLineStartMs = nextStart,
                        topOffset = yCursor,
                        heightPx = gapH,
                        mainRows = emptyList(),
                        mainStaticLayout = null,
                        mainTopOffset = 0f,
                        backgroundRows = emptyList(),
                        subStaticLayout = null,
                        subTopOffset = 0f,
                    )
                    yCursor += gapH + blockGap
                    continue
                }

                var localY = 0f
                val mainRtl = hasArabicScript(raw.text) || isRtlText(raw.text)
                val mainPaint = fonts.bodyFor(raw.text, mainSize, Color.WHITE, bold = true).apply {
                    letterSpacing = if (mainRtl) 0f else -0.02f
                    if (needsShadow) {
                        setShadowLayer(shadowRadius, 0f, shadowDy, Color.argb(145, 0, 0, 0))
                    }
                }

                var mainStatic: StaticLayout? = null
                val mainTopOffset = localY
                val mainRows = if (mainRtl) {
                    val tp = TextPaint(mainPaint)
                    val sl = StaticLayout.Builder.obtain(raw.text, 0, raw.text.length, tp, contentWInt)
                        .setAlignment(Layout.Alignment.ALIGN_CENTER)
                        .setLineSpacing(mainLead - mainSize * 1.15f, 1f)
                        .setIncludePad(false)
                        .build()
                    mainStatic = sl
                    localY += sl.height.toFloat()
                    emptyList()
                } else {
                    val wrapped = wrapLines(raw.text, mainPaint, contentW)
                    var cursor = 0
                    val rows = ArrayList<PreparedRow>(wrapped.size)
                    for (piece in wrapped) {
                        val at = raw.text.indexOf(piece, cursor).takeIf { it >= 0 } ?: cursor
                        cursor = at + piece.length
                        val baseline = localY - mainPaint.ascent()
                        rows += PreparedRow(
                            text = piece,
                            paint = mainPaint,
                            startChar = at,
                            yOffset = baseline,
                            widthPx = mainPaint.measureText(piece),
                        )
                        localY += mainLead
                    }
                    rows
                }

                val bgRows = raw.background?.text?.takeIf { it.isNotBlank() }?.let { bgText ->
                    localY += 6f * scale
                    val bgPaint = fonts.bodyFor(bgText, bgSize, Color.WHITE, bold = false)
                    val wrapped = wrapLines(bgText, bgPaint, contentW)
                    var cursor = 0
                    val rows = ArrayList<PreparedRow>(wrapped.size)
                    for (piece in wrapped) {
                        val at = bgText.indexOf(piece, cursor).takeIf { it >= 0 } ?: cursor
                        cursor = at + piece.length
                        val baseline = localY - bgPaint.ascent()
                        rows += PreparedRow(
                            text = piece,
                            paint = bgPaint,
                            startChar = at,
                            yOffset = baseline,
                            widthPx = bgPaint.measureText(piece),
                        )
                        localY += bgLead
                    }
                    rows
                }.orEmpty()

                val translatedText = if (spec.showTranslation) {
                    resolveTranslationForLine(spec.translatedLines, idx, raw)?.text
                        ?.takeIf { it.isNotBlank() && it != raw.text }
                } else {
                    null
                }
                var subStatic: StaticLayout? = null
                var subTopOffset = localY
                if (translatedText != null) {
                    localY += 10f * scale
                    subTopOffset = localY
                    val subPaint = TextPaint(
                        fonts.bodyFor(translatedText, subSize, Color.WHITE, bold = false),
                    ).apply {
                        letterSpacing = if (hasArabicScript(translatedText) || isRtlText(translatedText)) 0f else -0.02f
                        if (needsShadow) {
                            setShadowLayer(shadowRadius, 0f, shadowDy, Color.argb(145, 0, 0, 0))
                        }
                    }
                    val sl = StaticLayout.Builder.obtain(
                        translatedText,
                        0,
                        translatedText.length,
                        subPaint,
                        contentWInt,
                    )
                        .setAlignment(Layout.Alignment.ALIGN_CENTER)
                        .setLineSpacing(subLead - subSize * 1.15f, 1f)
                        .setIncludePad(false)
                        .build()
                    subStatic = sl
                    localY += sl.height.toFloat()
                }

                val totalLineH = localY.coerceAtLeast(mainLead)
                prepared += PreparedLine(
                    rawLine = raw,
                    effectiveStartMs = effectiveStart,
                    nextLineStartMs = nextStart,
                    topOffset = yCursor,
                    heightPx = totalLineH,
                    mainRows = mainRows,
                    mainStaticLayout = mainStatic,
                    mainTopOffset = mainTopOffset,
                    backgroundRows = bgRows,
                    subStaticLayout = subStatic,
                    subTopOffset = subTopOffset,
                )
                yCursor += totalLineH + blockGap
            }

            val centers = FloatArray(prepared.size) { i ->
                prepared[i].topOffset + prepared[i].heightPx * 0.5f
            }
            val transCount = (prepared.size - 1).coerceAtLeast(0)
            val transT0 = LongArray(transCount)
            val transDur = FloatArray(transCount)
            val transDelta = FloatArray(transCount)
            for (k in 0 until transCount) {
                val curr = prepared[k]
                val next = prepared[k + 1]
                val currEnd = curr.rawLine.endMs.coerceAtLeast(curr.effectiveStartMs)
                val nextStart = next.effectiveStartMs
                val lead = (nextStart - currEnd).coerceIn(350L, 500L)
                transT0[k] = maxOf(curr.effectiveStartMs, nextStart - lead)
                transDur[k] = maxOf(140L, minOf(400L, nextStart - curr.effectiveStartMs + 80L)).toFloat()
                transDelta[k] = centers[k + 1] - centers[k]
            }

            BmchLyricsVideoRenderer(
                spec = spec,
                coverBitmap = ownedCover,
                blurredBackdrop = backdropBitmap,
                ownsBlurredBackdrop = ownsBlurred,
                meshColors = meshColors,
                baseColor = baseColor,
                watermarkBitmap = watermarkBmp,
                preparedLines = prepared,
                blockCenterY = centers,
                transCount = transCount,
                transT0 = transT0,
                transDur = transDur,
                transDeltaY = transDelta,
                hasSyncedTimestamps = hasSynced,
                fonts = fonts,
            )
        }

        private fun resolveTranslationForLine(
            translatedLines: List<LyricLine>?,
            index: Int,
            original: LyricLine,
        ): LyricLine? {
            if (translatedLines.isNullOrEmpty()) return null
            val byIndex = translatedLines.getOrNull(index)
            if (byIndex != null && (original.timeMs <= 0L || byIndex.timeMs == original.timeMs)) {
                return byIndex
            }
            return translatedLines.firstOrNull { it.timeMs == original.timeMs && !it.isGap } ?: byIndex
        }

        private fun wrapLines(text: String, paint: Paint, width: Float): List<String> {
            val source = text.trim()
            if (source.isEmpty()) return listOf("")
            val out = mutableListOf<String>()
            var rest = source
            while (rest.isNotEmpty()) {
                val fit = paint.breakText(rest, true, width, null)
                if (fit <= 0) {
                    out += rest
                    break
                }
                val space = rest.lastIndexOf(' ', fit - 1)
                val take = if (space > 0 && fit < rest.length) space else fit
                if (take <= 0) {
                    out += rest
                    break
                }
                out += rest.substring(0, take).trimEnd()
                rest = rest.substring(take).trimStart()
            }
            return out.filter { it.isNotEmpty() }.ifEmpty { listOf("") }
        }

        private fun isRtlText(text: String): Boolean =
            !Bidi(text, Bidi.DIRECTION_DEFAULT_LEFT_TO_RIGHT).baseIsLeftToRight()

        private fun tuneMeshColor(argb: Int): Int {
            val hsl = FloatArray(3)
            ColorUtils.colorToHSL(argb, hsl)
            hsl[1] = (hsl[1] * 1.35f).coerceAtMost(1f)
            hsl[2] = hsl[2].coerceIn(0.28f, 0.58f)
            return ColorUtils.HSLToColor(hsl)
        }

        private fun dimColor(argb: Int): Int {
            val hsl = FloatArray(3)
            ColorUtils.colorToHSL(argb, hsl)
            hsl[2] = 0.12f
            return ColorUtils.HSLToColor(hsl)
        }

        private fun lerpFloat(a: Float, b: Float, t: Float): Float = a + (b - a) * t

        internal suspend fun loadGalleryBitmap(context: Context, uriString: String): Bitmap? =
            withContext(Dispatchers.IO) {
                runCatching {
                    val parsed = Uri.parse(uriString)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        val source = ImageDecoder.createSource(context.contentResolver, parsed)
                        ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                            val w = info.size.width
                            val h = info.size.height
                            val longest = maxOf(w, h)
                            if (longest > 1080) {
                                val factor = 1080f / longest
                                decoder.setTargetSize(
                                    (w * factor).roundToInt().coerceAtLeast(1),
                                    (h * factor).roundToInt().coerceAtLeast(1),
                                )
                            }
                        }
                    } else {
                        context.contentResolver.openInputStream(parsed)?.use { stream ->
                            BitmapFactory.decodeStream(stream)
                        }
                    }
                }.getOrNull()
            }

        private fun prepareCustomBackdrop(source: Bitmap, blurAmount: Float): Bitmap {
            val blur = blurAmount.coerceIn(0f, 1f)
            if (blur <= 0.02f) {
                val maxSide = 720f
                val longest = maxOf(source.width, source.height).coerceAtLeast(1)
                val scale = if (longest > maxSide) maxSide / longest else 1f
                val tw = (source.width * scale).roundToInt().coerceAtLeast(2)
                val th = (source.height * scale).roundToInt().coerceAtLeast(2)
                val scaled = Bitmap.createScaledBitmap(source, tw, th, true)
                return if (scaled === source) source.copy(Bitmap.Config.ARGB_8888, false) else scaled
            }
            val size = (192f - blur * 96f).roundToInt().coerceIn(72, 192)
            val ratio = source.height.toFloat() / source.width.coerceAtLeast(1).toFloat()
            val bw = if (ratio <= 1f) size else (size / ratio).roundToInt().coerceIn(48, size)
            val bh = if (ratio <= 1f) (size * ratio).roundToInt().coerceIn(48, size) else size
            val scaled = Bitmap.createScaledBitmap(source, bw, bh, true)
            val src = IntArray(bw * bh)
            val dst = IntArray(bw * bh)
            scaled.getPixels(src, 0, bw, 0, 0, bw, bh)
            if (scaled !== source && !scaled.isRecycled) scaled.recycle()
            val radius = (1 + (blur * 14f).roundToInt()).coerceIn(1, 18)
            repeat(3) {
                boxBlurRectPass(src, dst, bw, bh, radius, horizontal = true)
                boxBlurRectPass(dst, src, bw, bh, radius, horizontal = false)
            }
            return Bitmap.createBitmap(src, bw, bh, Bitmap.Config.ARGB_8888)
        }

        private fun boxBlurRectPass(
            src: IntArray,
            dst: IntArray,
            w: Int,
            h: Int,
            radius: Int,
            horizontal: Boolean,
        ) {
            val window = radius * 2 + 1
            val outerLimit = if (horizontal) h else w
            val innerLimit = if (horizontal) w else h
            for (fixed in 0 until outerLimit) {
                var r = 0
                var g = 0
                var b = 0
                fun px(at: Int): Int {
                    val clamped = at.coerceIn(0, innerLimit - 1)
                    return if (horizontal) src[fixed * w + clamped] else src[clamped * w + fixed]
                }
                for (offset in -radius..radius) {
                    val c = px(offset)
                    r += (c shr 16) and 0xFF
                    g += (c shr 8) and 0xFF
                    b += c and 0xFF
                }
                for (moving in 0 until innerLimit) {
                    val outIdx = if (horizontal) fixed * w + moving else moving * w + fixed
                    dst[outIdx] = Color.rgb(
                        (r + window / 2) / window,
                        (g + window / 2) / window,
                        (b + window / 2) / window,
                    )
                    val leaving = px(moving - radius)
                    val entering = px(moving + radius + 1)
                    r += ((entering shr 16) and 0xFF) - ((leaving shr 16) and 0xFF)
                    g += ((entering shr 8) and 0xFF) - ((leaving shr 8) and 0xFF)
                    b += (entering and 0xFF) - (leaving and 0xFF)
                }
            }
        }

        private fun boxBlurredBackdrop(cover: Bitmap): Bitmap {
            val size = 128
            val scaled = Bitmap.createScaledBitmap(cover, size, size, true)
            val src = IntArray(size * size)
            val dst = IntArray(size * size)
            scaled.getPixels(src, 0, size, 0, 0, size, size)
            if (scaled !== cover && !scaled.isRecycled) scaled.recycle()

            val radius = (size / 12).coerceAtLeast(2)
            repeat(3) {
                boxBlurRectPass(src, dst, size, size, radius, horizontal = true)
                boxBlurRectPass(dst, src, size, size, radius, horizontal = false)
            }
            return Bitmap.createBitmap(src, size, size, Bitmap.Config.ARGB_8888)
        }
    }
}
