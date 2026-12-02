package com.christmasdream.launcher

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.os.SystemClock
import android.util.AttributeSet
import android.view.View
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Photo-based Ramadan hero scene.
 *
 * The supplied photograph stays untouched as the prayer-time artwork. A dark
 * night copy is composed once from that same bitmap; prayer time switches back
 * to the bright photograph and adds warm architectural/lantern light pools.
 */
class RamadanPhotoHeroView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val litBitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val hasSuppliedPhoto: Boolean = runCatching {
        context.assets.open("ramadan_photo.webp").use { true }
    }.getOrDefault(false)
    private val source: Bitmap = runCatching {
        context.assets.open("ramadan_photo.webp").use { stream ->
            BitmapFactory.decodeStream(stream)
        }
    }.getOrNull() ?: Bitmap.createBitmap(1536, 864, Bitmap.Config.ARGB_8888).also { fallback ->
        Canvas(fallback).drawColor(Color.rgb(3, 12, 24))
    }
    private val night: Bitmap = makeNightCopy(source)
    private var prayerLightOn = false
    private var transitionFrom = 0f
    private var transitionTo = 0f
    private var transitionStartedAt = SystemClock.uptimeMillis()
    private var lightingProgress = 0f
    private val transitionDurationMs = 1800L
    private val startedAt = SystemClock.uptimeMillis()

    private val stars = listOf(
        Star(0.700f, 0.230f, 1.7f, 0.2f),
        Star(0.738f, 0.272f, 1.2f, 1.4f),
        Star(0.516f, 0.210f, 1.1f, 2.3f),
        Star(0.814f, 0.232f, 1.5f, 3.1f),
        Star(0.884f, 0.310f, 1.1f, 4.0f),
        Star(0.653f, 0.345f, 1.0f, 5.2f),
        Star(0.391f, 0.282f, 0.9f, 2.8f)
    )

    private data class Star(val x: Float, val y: Float, val radius: Float, val phase: Float)

    init {
        setBackgroundColor(Color.rgb(2, 8, 15))
        isClickable = true
        isFocusable = true
        contentDescription = "Ночная мечеть Рамадана. Подсветка включается во время намаза в Грозном."
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec).coerceAtLeast(1)
        val desiredHeight = (width * 9f / 16f).roundToInt()
        val height = if (MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.EXACTLY) {
            MeasureSpec.getSize(heightMeasureSpec)
        } else {
            desiredHeight
        }
        setMeasuredDimension(width, height)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        postInvalidateOnAnimation()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val sx = width.toFloat() / source.width
        val sy = height.toFloat() / source.height
        val save = canvas.save()
        canvas.scale(sx, sy)

        val now = SystemClock.uptimeMillis()
        val elapsed = (now - transitionStartedAt).coerceAtLeast(0L)
        val fraction = (elapsed.toFloat() / transitionDurationMs).coerceIn(0f, 1f)
        lightingProgress = transitionFrom + (transitionTo - transitionFrom) * fraction

        // Exactly two visual states: the original supplied photo and its darkened copy.
        // Cross-fade between them so the prayer lighting changes gently, without a flash.
        canvas.drawBitmap(night, 0f, 0f, bitmapPaint)
        if (lightingProgress > 0f) {
            litBitmapPaint.alpha = (255f * lightingProgress).roundToInt().coerceIn(0, 255)
            canvas.drawBitmap(source, 0f, 0f, litBitmapPaint)
            litBitmapPaint.alpha = 255
        }
        drawStars(canvas)

        if (lightingProgress > 0f) {
            drawPrayerLighting(canvas, lightingProgress)
        }

        canvas.restoreToCount(save)
        if (isAttachedToWindow) {
            val transitioning = fraction < 1f
            postInvalidateDelayed(if (transitioning) 16L else 180L)
        }
    }

    private fun currentLightingProgress(now: Long): Float {
        val fraction = ((now - transitionStartedAt).toFloat() / transitionDurationMs).coerceIn(0f, 1f)
        return transitionFrom + (transitionTo - transitionFrom) * fraction
    }

    fun setPrayerLightOn(enabled: Boolean) {
        if (prayerLightOn == enabled) return
        val now = SystemClock.uptimeMillis()
        transitionFrom = currentLightingProgress(now)
        transitionTo = if (enabled) 1f else 0f
        transitionStartedAt = now
        prayerLightOn = enabled
        postInvalidateOnAnimation()
    }

    private fun makeNightCopy(original: Bitmap): Bitmap {
        val result = Bitmap.createBitmap(original.width, original.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        val w = original.width.toFloat()
        val h = original.height.toFloat()
        if (hasSuppliedPhoto) {
            canvas.drawBitmap(original, 0f, 0f, bitmapPaint)
        } else {
            canvas.drawColor(Color.rgb(3, 12, 24))
            radial(canvas, 0.59f * w, 0.30f * h, 0.30f * w,
                intArrayOf(Color.argb(55, 255, 211, 142), Color.TRANSPARENT))
        }
        canvas.drawColor(Color.argb(148, 1, 7, 18))

        // Switch off the bright source pixels inside the hanging and floor lanterns,
        // minaret light rooms and the main entrance while retaining their outlines.
        val dimPoints = listOf(
            floatArrayOf(0.052f, 0.145f, 0.040f, 170f),
            floatArrayOf(0.365f, 0.145f, 0.035f, 145f),
            floatArrayOf(0.680f, 0.135f, 0.030f, 145f),
            floatArrayOf(0.978f, 0.145f, 0.040f, 170f),
            floatArrayOf(0.460f, 0.325f, 0.048f, 175f),
            floatArrayOf(0.780f, 0.325f, 0.048f, 175f),
            floatArrayOf(0.460f, 0.425f, 0.040f, 105f),
            floatArrayOf(0.780f, 0.425f, 0.040f, 105f),
            floatArrayOf(0.295f, 0.825f, 0.065f, 220f),
            floatArrayOf(0.910f, 0.825f, 0.065f, 220f),
            floatArrayOf(0.620f, 0.765f, 0.060f, 110f),
            floatArrayOf(0.435f, 0.760f, 0.035f, 85f),
            floatArrayOf(0.785f, 0.760f, 0.035f, 85f)
        )
        dimPoints.forEach { point ->
            val x = point[0] * w
            val y = point[1] * h
            val radius = point[2] * w
            val alpha = point[3].roundToInt().coerceIn(0, 255)
            val mask = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    x, y, radius,
                    intArrayOf(Color.argb(alpha, 0, 0, 0), Color.argb(alpha / 2, 0, 0, 0), Color.TRANSPARENT),
                    floatArrayOf(0f, 0.48f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawCircle(x, y, radius, mask)
        }

        // Soft moonlight remains visible and falls gently toward the central dome.
        radial(canvas, 0.590f * w, 0.255f * h, 0.245f * w,
            intArrayOf(Color.argb(42, 255, 211, 142), Color.argb(20, 255, 188, 112), Color.TRANSPARENT))
        radial(canvas, 0.590f * w, 0.430f * h, 0.335f * w,
            intArrayOf(Color.argb(18, 245, 190, 125), Color.argb(8, 220, 166, 112), Color.TRANSPARENT))
        return result
    }

    private fun drawPrayerLighting(canvas: Canvas, progress: Float) {
        val w = source.width.toFloat()
        val h = source.height.toFloat()
        val pulse = (0.90f + 0.10f * sin((SystemClock.uptimeMillis() - startedAt) / 760.0).toFloat()) * progress

        // Broad illumination that visually joins the separate windows, dome and facade.
        radial(canvas, 0.610f * w, 0.690f * h, 0.255f * w,
            intArrayOf(alphaColor(105 * pulse, 255, 157, 69), alphaColor(54 * pulse, 255, 177, 91), Color.TRANSPARENT))
        radial(canvas, 0.460f * w, 0.385f * h, 0.075f * w,
            intArrayOf(alphaColor(105 * pulse, 255, 178, 91), alphaColor(45 * pulse, 255, 176, 89), Color.TRANSPARENT))
        radial(canvas, 0.780f * w, 0.385f * h, 0.075f * w,
            intArrayOf(alphaColor(105 * pulse, 255, 178, 91), alphaColor(45 * pulse, 255, 176, 89), Color.TRANSPARENT))
        radial(canvas, 0.590f * w, 0.465f * h, 0.115f * w,
            intArrayOf(alphaColor(52 * pulse, 255, 185, 104), alphaColor(20 * pulse, 255, 177, 96), Color.TRANSPARENT))

        // Architectural points: minaret lantern rooms, domes, entrance and side windows.
        val points = listOf(
            0.460f to 0.292f, 0.460f to 0.405f, 0.780f to 0.292f, 0.780f to 0.405f,
            0.590f to 0.520f, 0.505f to 0.585f, 0.690f to 0.585f,
            0.620f to 0.735f, 0.620f to 0.790f,
            0.435f to 0.720f, 0.505f to 0.735f, 0.735f to 0.735f, 0.800f to 0.720f
        )
        points.forEachIndexed { index, point ->
            val radius = if (index < 4) 0.034f * w else 0.026f * w
            radial(canvas, point.first * w, point.second * h, radius,
                intArrayOf(alphaColor(125 * pulse, 255, 191, 111), alphaColor(54 * pulse, 255, 166, 80), Color.TRANSPARENT))
        }

        // Warm light returns inside each lantern and spills onto the wet foreground.
        drawLantern(canvas, 0.295f * w, 0.825f * h, 0.145f * w, pulse)
        drawLantern(canvas, 0.910f * w, 0.825f * h, 0.145f * w, pulse)
        drawLantern(canvas, 0.052f * w, 0.145f * h, 0.067f * w, pulse)
        drawLantern(canvas, 0.365f * w, 0.145f * h, 0.050f * w, pulse)
        drawLantern(canvas, 0.680f * w, 0.135f * h, 0.050f * w, pulse)
        drawLantern(canvas, 0.978f * w, 0.145f * h, 0.067f * w, pulse)
    }

    private fun drawLantern(canvas: Canvas, x: Float, y: Float, radius: Float, pulse: Float) {
        radial(canvas, x, y, radius,
            intArrayOf(alphaColor(155 * pulse, 255, 158, 55), alphaColor(72 * pulse, 255, 177, 78), Color.TRANSPARENT))
        val flame = Path().apply {
            moveTo(x, y - radius * 0.24f)
            cubicTo(x + radius * 0.18f, y - radius * 0.02f, x + radius * 0.10f, y + radius * 0.17f, x, y + radius * 0.21f)
            cubicTo(x - radius * 0.12f, y + radius * 0.14f, x - radius * 0.18f, y - radius * 0.02f, x, y - radius * 0.24f)
            close()
        }
        glowPaint.shader = RadialGradient(x, y, radius * 0.26f,
            intArrayOf(Color.argb(220, 255, 239, 177), Color.argb(210, 255, 156, 49), Color.TRANSPARENT),
            null, Shader.TileMode.CLAMP)
        canvas.drawPath(flame, glowPaint)
        glowPaint.shader = null
    }

    private fun drawStars(canvas: Canvas) {
        val elapsed = (SystemClock.uptimeMillis() - startedAt) / 1000f
        stars.forEach { star ->
            val wave = (0.5f + 0.5f * sin(elapsed * 1.55f + star.phase))
            val alpha = (75f + wave * if (prayerLightOn) 165f else 125f).roundToInt().coerceIn(0, 240)
            val x = star.x * source.width
            val y = star.y * source.height
            val radius = star.radius * (0.82f + wave * 0.42f)
            glowPaint.shader = RadialGradient(x, y, radius * 4f,
                intArrayOf(Color.argb(alpha / 3, 54, 194, 255), Color.TRANSPARENT),
                null, Shader.TileMode.CLAMP)
            canvas.drawCircle(x, y, radius * 4f, glowPaint)
            glowPaint.shader = null
            glowPaint.color = Color.argb(alpha, 117, 218, 255)
            canvas.drawCircle(x, y, radius, glowPaint)
            glowPaint.strokeWidth = maxOf(0.65f, radius * 0.35f)
            canvas.drawLine(x - radius * 2.2f, y, x + radius * 2.2f, y, glowPaint)
            canvas.drawLine(x, y - radius * 2.2f, x, y + radius * 2.2f, glowPaint)
        }
    }

    private fun radial(canvas: Canvas, x: Float, y: Float, radius: Float, colors: IntArray) {
        glowPaint.shader = RadialGradient(
            x, y, radius, colors,
            floatArrayOf(0f, 0.40f, 1f), Shader.TileMode.CLAMP
        )
        canvas.drawCircle(x, y, radius, glowPaint)
        glowPaint.shader = null
    }

    private fun alphaColor(alpha: Float, red: Int, green: Int, blue: Int): Int =
        Color.argb(alpha.roundToInt().coerceIn(0, 255), red, green, blue)
}
