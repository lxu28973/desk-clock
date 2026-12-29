package com.example.deskclock

import android.content.res.Resources
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.withClip
import androidx.core.graphics.withTranslation
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

// Fraction of the picture occupied by the near bank on either side of the lake.
internal fun shoreInset(y: Float, portrait: Boolean) =
    if (portrait) .057f + .22f * smooth(.68f, .935f, y)
    else .027f + .17f * smooth(.71f, .935f, y)

/** East is left and west is right. The sky is compressed vertically above the illustrated
 * ridge to leave the time readable. The sun and moon both use this same projection. */
internal class LakeLight(resources: Resources) {
    // Heights use ten-thousandths of the frame and trace the mountain silhouettes in each plate.
    private val heights = resources.openRawResource(R.raw.lake_ridge).bufferedReader().useLines { lines ->
        lines.map { it.toInt() * .0001f }.toList().toFloatArray()
    }
    private val ridge = Path()
    private var fallback: Paint? = null
    private val moon = CelestialMoon()
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
    private val random = Random(311)
    private val ripples = FloatArray(480 * 4) { random.nextFloat() }
    private var w = 0f
    private var h = 0f
    private var u = 0f
    var split = false
    private val portrait get() = h > w

    fun resize(width: Float, height: Float) {
        w = width
        h = height
        u = minOf(w, h) / 720f
        fallback = null
        ridge.rewind()
        ridge.moveTo(0f, 0f)
        for (i in heights.indices) ridge.lineTo(w * i / (heights.size - 1), h * heights[i])
        ridge.lineTo(w, 0f)
        ridge.close()
    }

    // The ridge comes from a separate path, so even a failed decode can show the local sky.
    fun drawSilhouette(canvas: Canvas) {
        val sky = fallback ?: Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, 0f, 0f, .5f * h, 0xff091327.toInt(), 0xff486184.toInt(),
                Shader.TileMode.CLAMP)
        }.also { fallback = it }
        canvas.drawColor(0xff0a101e.toInt())
        canvas.drawPath(ridge, sky)
        ink.color = 0xff162539.toInt()
        canvas.drawRect(0f, .65f * h, w, h, ink)
    }

    private fun glow(core: Int, middle: Int) = RadialGradient(0f, 0f, 1f,
        intArrayOf(core, middle, middle and 0xffffff), floatArrayOf(0f, .34f, 1f), Shader.TileMode.CLAMP)

    private val gold = glow(0xfffff3b6.toInt(), 0x88ffca72.toInt())
    private val pearl = glow(0xfffff9ed.toInt(), 0x66ffe2a0)
    private val blue = glow(0xffbee2ff.toInt(), 0x567db3ff)
    private val amber = glow(0xfffeb65d.toInt(), 0x8cff8241.toInt())
    private val rose = glow(0xffffd5a2.toInt(), 0x87f39999.toInt())
    private val violet = glow(0xff9168bc.toInt(), 0x536363a4)
    private val mist = glow(0xffe5e9f5.toInt(), 0x83cedde9.toInt())

    private fun wash(canvas: Canvas, shader: Shader, x: Float, y: Float, rx: Float, ry: Float, strength: Float) {
        if (strength < .002f) return
        ink.shader = shader
        ink.alpha = (255f * strength).toInt().coerceIn(0, 255)
        canvas.withTranslation(x, y) {
            scale(rx, ry)
            drawCircle(0f, 0f, 1f, ink)
        }
        ink.shader = null
    }

    private fun x(east: Float): Float {
        // Landscape analog faces occupy the left half. Project into the visible sky.
        val left = if (split) .47f else 0f
        return w * (left + (1f - left) * (.5f - east * .408f))
    }

    private fun y(altitude: Float): Float {
        // Give the first few degrees extra space so a rising disk visibly clears the ridge.
        val high = if (portrait) .110f else .178f
        val arc = .76f * (1f - 1f / (1f + altitude.coerceAtLeast(0f) * .28f)) +
            .24f * sin(altitude.coerceIn(0f, 90f) * .017453293f)
        return h * (.417f - (.417f - high) * arc)
    }

    // Integrate vertical slices of the disk against the same contour that clips it.
    // Interpolate between ridge points so small movements never switch a whole slice on.
    fun exposed(x: Float, y: Float, radius: Float): Float {
        var visible = 0f
        var total = 0f
        for (i in -4..4) {
            val dx = radius * i / 4.5f
            val half = sqrt(radius * radius - dx * dx)
            val at = ((x + dx) / w).coerceIn(0f, 1f) * heights.lastIndex
            val left = at.toInt().coerceAtMost(heights.lastIndex - 1)
            val edge = heights[left] + (heights[left + 1] - heights[left]) * (at - left)
            visible += (h * edge - y + half).coerceIn(0f, 2f * half)
            total += 2f * half
        }
        return visible / total
    }

    fun draw(canvas: Canvas, sky: SkyFrame, lake: LakeScenery, t: Double) {
        val sx = x(sky.sunEast)
        val sy = y(sky.sunAltitude + .83f)
        val mx = x(sky.moonEast)
        val moonHeight = sky.moonAltitude - sky.moonHorizon
        val my = y(moonHeight)
        val open = lake.clearSky
        val morning = smooth(-.45f, .45f, sky.sunEast)
        val sunset = sky.dusk * (.23f + .77f * open)
        val sun = smooth(-.83f, 1.3f, sky.sunAltitude) * open
        val moonlight = smooth(0f, 2.5f, moonHeight) * open *
            smooth(.001f, .065f, sky.moonFraction) * (1f - .73f * sky.daylight)
        val warmth = 1f - smooth(2f, 30f, sky.sunAltitude)
        val sunRadius = u * (16f + 5f * warmth)
        val moonRadius = u * (22f + 4f * (1f - smooth(0f, 24f, moonHeight)))
        val directSun = if (sun > 0f) sun * exposed(sx, sy, sunRadius) else 0f
        val directMoon = if (moonlight > 0f) moonlight * exposed(mx, my, moonRadius) else 0f

        stars(canvas, sky.night * open, t)
        // The lingering horizon light is independent of the visible disk.
        wash(canvas, violet, w - sx, .255f * h, .73f * w, .33f * h, sunset * .44f)
        wash(canvas, rose, sx, .319f * h, .56f * w, .236f * h, sunset * morning * .87f)
        wash(canvas, amber, sx, .35f * h, .50f * w, .225f * h, sunset * (1f - morning) * .92f)
        wash(canvas, gold, sx, .37f * h, .35f * w, .096f * h, sunset * .59f)
        val diffuse = .32f * sun + .68f * directSun +
            sky.daylight * (.21f * lake[WeatherIcon.FOG] + .12f * lake[WeatherIcon.CLOUD])
        wash(canvas, gold, sx, sy, 172f * u, 172f * u, diffuse * (.55f + .26f * warmth))
        wash(canvas, pearl, sx, sy, 69f * u, 69f * u, directSun * .91f)
        wash(canvas, blue, mx, my, 163f * u, 163f * u, directMoon * (.24f + .69f * sky.moonFraction))

        if (sun > 0f || moonlight > 0f) {
            canvas.withClip(ridge) {
                if (sun > 0f) {
                    ink.color = ColorUtils.blendARGB(0xfffff9e5.toInt(), 0xffffdf89.toInt(), warmth)
                    ink.alpha = (255 * sun).toInt()
                    drawCircle(sx, sy, sunRadius, ink)
                    ink.color = 0xfffff9e6.toInt()
                    ink.alpha = (186 * sun).toInt()
                    drawCircle(sx, sy, sunRadius * .93f, ink)
                }
                if (moonlight > 0f) {
                    val box = moonRadius * 1.4f
                    val save = saveLayerAlpha(mx - box, my - box, mx + box, my + box, (255 * moonlight).toInt())
                    translate(mx, my)
                    rotate(sky.moonTilt)
                    scale(moonRadius / 48f, moonRadius / 48f)
                    moon.illuminate(sky.moonFraction)
                    moon.drawInSky(canvas, 48f, 1f - sky.daylight)
                    restoreToCount(save)
                }
            }
        }
        haze(canvas, lake[WeatherIcon.FOG], sky.daylight, t)

        // A broad band of reflected sky lingers after the last sharp glints disappear.
        wash(canvas, rose, sx, .71f * h, .32f * w, .095f * h, sunset * morning * .19f)
        wash(canvas, amber, sx, .71f * h, .32f * w, .095f * h, sunset * (1f - morning) * .21f)
        water(canvas, sx, t, directSun * (.79f + .21f * warmth), gold,
            ColorUtils.blendARGB(0xfffff2bf.toInt(), 0xffffb751.toInt(), warmth))
        water(canvas, mx, t, directMoon * sky.moonFraction, blue, 0xffc2e6ff.toInt())
        val cabin = w * if (portrait) .086f else .070f
        wash(canvas, amber, cabin, .644f * h, 38f * u, 16f * u, .28f * (1f - sky.daylight))
        water(canvas, cabin, t, .84f - .48f * sky.daylight, amber, 0xffffb966.toInt(), true)
    }

    // Batch reflections with similar depth and opacity. The buffers are reused for each
    // light source, so a full lake needs at most 12,288 floats and no per-frame lists.
    private val surfaceLines = Array(3 * 32) { FloatArray(32 * 4) }
    private val sizes = IntArray(surfaceLines.size)

    private fun flush(canvas: Canvas, group: Int, intensity: Float) {
        val count = sizes[group]
        if (count == 0) return
        ink.strokeWidth = u * (1.03f + .46f * (group / 32))
        ink.alpha = (220f * (group % 32 + 1) / 32 * intensity).toInt()
        if (ink.alpha > 0) canvas.drawLines(surfaceLines[group], 0, count, ink)
        sizes[group] = 0
    }

    private fun water(canvas: Canvas, center: Float, t: Double, strength: Float,
                      shader: Shader, color: Int, cabin: Boolean = false) {
        if (strength < .002f) return
        val span = if (cabin) .071f else .199f
        wash(canvas, shader, center, .681f * h, w * (if (cabin) .018f else .063f),
            h * span * .62f, strength * .27f)
        ink.color = color
        val count = if (cabin) 52 else 480
        for (i in 0 until count * 4 step 4) {
            val depth = ripples[i]
            val phase = t * (1.32f + ripples[i + 1] * 1.88f) + i
            val pulse = .51f + .49f * sin(phase).toFloat()
            val spread = if (cabin) .014f else .035f + depth * .11f
            val offset = ripples[i + 2] + ripples[i + 3] - 1f
            val x = center + w * (spread * offset + .004f * sin(phase * .58).toFloat())
            val y = .654f + span * depth + .002f * cos(phase * .86).toFloat()
            val length = (1f + 10f * depth) * u * (.24f + pulse) * if (cabin) .42f else 1f
            val margin = (minOf(x, w - x) - length) / w - shoreInset(y, portrait)
            val fade = smooth(0f, .018f, margin)
            val opacity = (32 * fade * pulse * (1f - offset * offset) * (1f - .62f * depth) + .5f).toInt()
            if (opacity < 1) continue
            val group = (depth * 3).toInt() * 32 + opacity - 1
            val points = surfaceLines[group]
            val at = sizes[group]
            points[at] = x - length
            points[at + 1] = h * y
            points[at + 2] = x + length
            points[at + 3] = h * y
            sizes[group] = at + 4
            if (sizes[group] == points.size) flush(canvas, group, strength)
        }
        for (group in sizes.indices) flush(canvas, group, strength)
    }

    private fun haze(canvas: Canvas, fog: Float, daylight: Float, t: Double) {
        for (i in 0..6) {
            val x = w * (.12f + i * .135f + .105f * sin(.072 * t + i * 1.53).toFloat())
            val y = h * (.455f + i * .025f + .015f * sin(.11 * t + i).toFloat())
            wash(canvas, mist, x, y, .28f * w, h * (.019f + .029f * fog),
                .06f + .042f * daylight + .25f * fog)
        }
    }

    // A brief, faint trail well above the ridge, with long quiet intervals.
    private fun meteor(canvas: Canvas, visibility: Float, seconds: Double) {
        val time = seconds + 57.0
        val progress = (time % 79.0 / 1.65).toFloat()
        if (progress !in 0f..1f) return
        val seed = ((time / 79).toInt() % 120) * 4
        val direction = if (ripples[seed] < .5f) 1 else -1
        val from = .25f + .50f * ripples[seed + 1]
        val x = w * from + direction * 172f * u * progress
        val y = h * (.10f + ripples[seed + 2] * .052f) + 73f * u * progress
        val glow = visibility * smooth(0f, .25f, visibility) *
            smooth(0f, .24f, progress) * (1f - smooth(.55f, 1f, progress))
        ink.color = 0xffe3f1ff.toInt()
        ink.alpha = (205f * glow).toInt()
        canvas.drawCircle(x, y, u * 1.45f, ink)
        ink.strokeWidth = u * 1.15f
        val length = smooth(0f, .38f, progress) * u
        for (i in 0 until 12) {
            val part = i / 12f
            ink.alpha = (130f * glow * (1f - part) * (1f - part)).toInt()
            canvas.drawLine(x - direction * length * i * 6f, y - length * i * 2.55f,
                x - direction * length * (i + 1) * 6f, y - length * (i + 1) * 2.55f, ink)
        }
    }

    private fun stars(canvas: Canvas, intensity: Float, t: Double) {
        if (intensity <= 0f) return
        meteor(canvas, intensity, t)
        ink.color = 0xffe3edff.toInt()
        for (i in 0 until 300 step 3) {
            val k = ripples[i + 2]
            val x = (.02f + ripples[i] * .96f) * w
            val y = (.02f + ripples[i + 1] * .245f) * h
            ink.alpha = ((125 + 108 * sin(t * (.53f + k) + i)) * intensity).toInt()
            canvas.drawCircle(x, y, u * (.52f + k * .88f), ink)
            if (k > .93f) {
                ink.strokeWidth = u * .72f
                ink.alpha /= 2
                canvas.drawLine(x - 4f * u, y, x + 4f * u, y, ink)
                canvas.drawLine(x, y - 4f * u, x, y + 4f * u, ink)
            }
        }
    }
}
