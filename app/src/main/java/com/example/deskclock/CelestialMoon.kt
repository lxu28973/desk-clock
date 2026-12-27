package com.example.deskclock

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import androidx.core.graphics.withClip
import androidx.core.graphics.withTranslation
import org.shredzone.commons.suncalc.MoonIllumination
import org.shredzone.commons.suncalc.MoonPhase
import java.time.ZonedDateTime
import kotlin.math.abs
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** A conventional north-up lunar phase, flipped in the southern hemisphere. */
internal class CelestialMoon {
    var fraction = 0.0
        private set
    var phase = MoonPhase.Phase.NEW_MOON
        private set
    private var litOnRight = true
    private var south = false
    private val lit = Path()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val halo = RadialGradient(0f, 0f, 130f,
        intArrayOf(0x39FFDB90, 0x22FFDB90, 0x00FFDB90), floatArrayOf(0f, .72f, 1f), Shader.TileMode.CLAMP)
    private val shade = RadialGradient(32f, -26f, 143f,
        0xFF514D47.toInt(), 0xFF1D1D1F.toInt(), Shader.TileMode.CLAMP)
    private val light = RadialGradient(36f, -28f, 144f,
        intArrayOf(0xFFFFF8DD.toInt(), 0xFFF8E1AE.toInt(), 0xFFB9946A.toInt()),
        floatArrayOf(0f, .62f, 1f), Shader.TileMode.CLAMP)

    // The large illustration includes low-contrast maria and fine surface detail.
    // The small clock-face marker never allocates or draws this texture.
    private val maria by lazy {
        val random = Random(72)
        Path().apply {
            fun sea(x: Float, y: Float, w: Float, h: Float) {
                for (i in 0 until 72) {
                    val angle = i * PI / 36
                    val radius = .78f + random.nextFloat() * .38f
                    val u = x + cos(angle).toFloat() * w * radius
                    val v = y + sin(angle).toFloat() * h * radius
                    if (i == 0) moveTo(u, v) else lineTo(u, v)
                }
                close()
            }
            sea(-32f, -43f, 30f, 26f)
            sea(-54f, -18f, 22f, 31f)
            sea(-63f, 8f, 15f, 20f)
            sea(17f, -32f, 20f, 18f)
            sea(38f, -12f, 22f, 15f)
            sea(68f, -27f, 10f, 12f)
            sea(55f, 9f, 12f, 15f)
            sea(-29f, 24f, 18f, 16f)
        }
    }
    private val craters by lazy {
        val random = Random(153)
        Path().apply {
            repeat(850) {
                val x = random.nextFloat() * 200 - 100
                val y = random.nextFloat() * 200 - 100
                val radius = .35f + random.nextFloat() * 1.88f
                if (x * x + y * y < (99 - radius) * (99 - radius)) {
                    addCircle(x, y, radius, Path.Direction.CW)
                }
            }
        }
    }

    fun update(now: ZonedDateTime, latitude: Double) {
        val moon = MoonIllumination.compute().on(now).execute()
        fraction = moon.fraction.coerceIn(0.0, 1.0)
        phase = moon.closestPhase
        south = latitude < 0
        litOnRight = (moon.phase < 0) != south
        buildPhase()
    }

    // In the sky the whole disk rotates to the local position angle of its bright limb.
    fun illuminate(visible: Float) {
        if (fraction.toFloat() == visible && litOnRight && !south) return
        fraction = visible.toDouble()
        litOnRight = true
        south = false
        buildPhase()
    }

    private fun buildPhase() {
        // The projected terminator is a half ellipse. Its signed width determines
        // which side of the disk it crosses and gives the exact illuminated area.
        val width = 100f * (1f - 2f * fraction.toFloat())
        lit.rewind()
        lit.arcTo(-100f, -100f, 100f, 100f, -90f, 180f, true)
        if (abs(width) < .01f) lit.lineTo(0f, -100f)
        else lit.arcTo(-abs(width), -100f, abs(width), 100f, 90f, if (width > 0) -180f else 180f, false)
        lit.close()
    }

    fun draw(canvas: Canvas, centerX: Float, centerY: Float, radius: Float) =
        drawDisk(canvas, centerX, centerY, radius, 1f)

    fun drawInSky(canvas: Canvas, radius: Float, darkness: Float) =
        drawDisk(canvas, 0f, 0f, radius, darkness)

    private fun drawDisk(canvas: Canvas, centerX: Float, centerY: Float, radius: Float, darkness: Float) {
        if (radius <= 0f) return
        canvas.withTranslation(centerX, centerY) {
            scale(radius / 100, radius / 100)
            if (!litOnRight) scale(-1f, 1f)
            paint.style = Paint.Style.FILL
            // In daylight only the sunlit portion is visible against the bright sky.
            paint.alpha = (255 * darkness).toInt()
            paint.shader = halo
            drawCircle(0f, 0f, 130f, paint)
            paint.shader = shade
            drawCircle(0f, 0f, 100f, paint)
            paint.alpha = 255
            paint.shader = light
            drawPath(lit, paint)
            paint.shader = null
            if (radius >= 32f) {
                withClip(lit) {
                    // Keep the surface fixed as the illumination changes sides.
                    if (!litOnRight) scale(-1f, 1f)
                    if (south) rotate(180f)
                    paint.color = 0x23533920
                    drawPath(maria, paint)
                    paint.color = 0x1A533920
                    drawPath(craters, paint)
                }
            }
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = (100f / radius).coerceAtLeast(1f)
            paint.color = 0x89FFE2A8.toInt()
            paint.alpha = (137 * darkness).toInt()
            drawCircle(0f, 0f, 100f, paint)
            paint.alpha = 255
        }
    }
}
