package com.mood.wall

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout as TextLayout
import android.text.StaticLayout
import android.text.TextPaint
import android.util.LruCache
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

// ---- Type -------------------------------------------------------------------------------------

private val faces = HashMap<String, Typeface>()

/**
 * The width the type block is laid out against, whatever bitmap it is drawn into.
 *
 * A wall is asked for at several sizes — a card, a screen-wide preview, a wallpaper — and every
 * measurement in the words is a fraction of this number, so all three are the same picture. Measuring in
 * the bitmap's own pixels made the line breaks depend on the size asked for: the card fitted a line the
 * preview did not, and opening a wall re-broke it.
 */
private const val REF_W = 1080

private fun face(ctx: Context, file: String, weight: Int): Typeface = synchronized(faces) {
    faces.getOrPut("$file@$weight") {
        Typeface.Builder(ctx.assets, file).setFontVariationSettings("'wght' $weight").build()!!
    }
}

// ---- Colour -----------------------------------------------------------------------------------

private fun hex(v: Long): Int = v.toInt()

private class Palette(val top: Int, val bottom: Int, val glow: Int, val accent: Int) {
    /** The colour of air: what distant things fade toward. */
    val haze: Int get() = mix(bottom, glow, .32f)
}

private fun moodPalette(m: Mood) = when (m) {
    Mood.CALM -> Palette(hex(0xFF06100F), hex(0xFF102A2B), hex(0xFF9BD9CB), hex(0xFFF2E3B3))
    Mood.HOPE -> Palette(hex(0xFF110B0E), hex(0xFF33202C), hex(0xFFEDAA86), hex(0xFFC9A7F2))
    Mood.COURAGE -> Palette(hex(0xFF120808), hex(0xFF33120F), hex(0xFFE4604A), hex(0xFFF5C26B))
    Mood.REFLECT -> Palette(hex(0xFF07080D), hex(0xFF191E33), hex(0xFFADB4DA), hex(0xFFE8A9B8))
    Mood.LONGING -> Palette(hex(0xFF0D080F), hex(0xFF2E1530), hex(0xFFE59AA6), hex(0xFF9BB7E8))
    Mood.WONDER -> Palette(hex(0xFF070912), hex(0xFF16234A), hex(0xFF8FA8FF), hex(0xFF6FE3D2))
}

/** What the hour does to a mood: the sky it happens under. */
private class Tint(val top: Int, val bottom: Int, val glow: Int, val amount: Float)

private fun tintFor(h: Hour) = when (h) {
    Hour.DAWN -> Tint(hex(0xFF171A33), hex(0xFF6B4A62), hex(0xFFFFC2A0), .55f)
    Hour.DAY -> Tint(hex(0xFF28343E), hex(0xFF566872), hex(0xFFE4EEF0), .55f)
    Hour.GOLDEN -> Tint(hex(0xFF1E130E), hex(0xFF7E4F26), hex(0xFFFFC067), .55f)
    Hour.DUSK -> Tint(hex(0xFF110E24), hex(0xFF58294F), hex(0xFFFF8CA0), .55f)
    Hour.NIGHT -> Tint(hex(0xFF04060D), hex(0xFF0D1932), hex(0xFFA9C2FF), .5f)
    Hour.AUTO -> Tint(0, 0, 0, 0f)
}

private fun channel(c: Int, shift: Int) = (c shr shift) and 0xFF

private fun mix(a: Int, b: Int, t: Float): Int {
    val k = t.coerceIn(0f, 1f)
    fun m(sh: Int) = (channel(a, sh) * (1 - k) + channel(b, sh) * k).toInt().coerceIn(0, 255)
    return (0xFF shl 24) or (m(16) shl 16) or (m(8) shl 8) or m(0)
}

// ---- Blur -------------------------------------------------------------------------------------

/**
 * A blurred field. The shapes are drawn straight onto a small bitmap (the canvas is scaled, so the
 * caller keeps full-size coordinates), then stepped back up by doubling, which smooths far better than
 * one big bilinear jump. Cheaper than drawing at full size, and no full-size layer is ever allocated.
 */
private fun soft(w: Int, h: Int, down: Int, block: (Canvas) -> Unit): Bitmap {
    val sw = max(1, w / down)
    val sh = max(1, h / down)
    var cur = Bitmap.createBitmap(sw, sh, Bitmap.Config.ARGB_8888)
    val cv = Canvas(cur)
    cv.scale(sw / w.toFloat(), sh / h.toFloat())
    block(cv)
    while (cur.width * 2 < w) {
        val next = Bitmap.createScaledBitmap(cur, cur.width * 2, cur.height * 2, true)
        if (next !== cur) cur.recycle()
        cur = next
    }
    if (cur.width == w && cur.height == h) return cur
    val out = Bitmap.createScaledBitmap(cur, w, h, true)
    if (out !== cur) cur.recycle()
    return out
}

// ---- The wall ---------------------------------------------------------------------------------

/**
 * One poster. A wall is a *place* (the scene), an *hour* (the sky it happens under) and a few
 * words, built far to near: sky, distant forms, air, near forms, then lens and film on top.
 * Everything is seeded from the quote, so a wall never changes under you; remix bumps the seed.
 */
private class Wall(val ctx: Context, val s: Spec, val w: Int, val h: Int) {
    val wf = w.toFloat()
    val hf = h.toFloat()
    val r = Random(s.text.hashCode() * 31 + s.seed)
    val depth = s.depth.coerceIn(0, 2)
    val hour = s.hourOf()
    val pal = makePalette()
    val bmp: Bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    val p = Paint(Paint.ANTI_ALIAS_FLAG)

    val hy = hf * (.40f + .10f * r.nextFloat())               // the horizon line
    val lx = wf * (.22f + .56f * r.nextFloat())               // where the light comes from
    val low = hour == Hour.DAWN || hour == Hour.GOLDEN || hour == Hour.DUSK
    val ly = if (low) hy - hf * .015f else hf * (.16f + .08f * r.nextFloat())
    val fleck = mix(Color.WHITE, pal.glow, .4f)

    /** Texture sets how out of focus the soft shapes are. */
    val blurK = when (s.texture) { Texture.SOFT -> 1.5f; Texture.HAZE -> 1.2f; Texture.GRAIN -> 1f; Texture.STOIC -> .75f }

    // -- small tools --

    fun tint(col: Int, a: Int) = (col and 0x00FFFFFF) or (a.coerceIn(0, 255) shl 24)
    fun glow(a: Int) = tint(pal.glow, a)
    fun acc(a: Int) = tint(pal.accent, a)
    fun dark(a: Int) = tint(pal.top, a)
    fun hz(a: Int) = tint(pal.haze, a)
    fun dn(base: Int) = max(1, (base * blurK).roundToInt())

    private fun makePalette(): Palette {
        val b = moodPalette(s.mood)
        val t = tintFor(hour)
        val a = Palette(
            mix(b.top, t.top, t.amount), mix(b.bottom, t.bottom, t.amount),
            mix(b.glow, t.glow, t.amount * .8f), mix(b.accent, t.glow, t.amount * .3f),
        )
        // every wall is nudged a few degrees warm or cool, so two of one mood are never twins
        val target = if (r.nextBoolean()) hex(0xFFFFE2C4) else hex(0xFFC9DCFF)
        val k = .04f + .10f * r.nextFloat()
        return Palette(mix(a.top, target, k * .25f), mix(a.bottom, target, k * .5f), mix(a.glow, target, k), mix(a.accent, target, k * .6f))
    }

    fun layer(down: Int, block: (Canvas, Paint) -> Unit) {
        val b = soft(w, h, dn(down)) { cv -> block(cv, Paint(Paint.ANTI_ALIAS_FLAG)) }
        c.drawBitmap(b, 0f, 0f, null)
        b.recycle()
    }

    fun sharp(block: (Canvas, Paint) -> Unit) = block(c, Paint(Paint.ANTI_ALIAS_FLAG))

    fun blob(cv: Canvas, lp: Paint, x: Float, y: Float, rad: Float, a: Int, col: Int = pal.glow, edge: Float = .5f) {
        val e = edge.coerceIn(.02f, .98f)
        lp.style = Paint.Style.FILL
        lp.shader = RadialGradient(
            x, y, max(rad, 1f),
            intArrayOf(tint(col, a), tint(col, a / 3), tint(col, 0)), floatArrayOf(0f, e, 1f), Shader.TileMode.CLAMP,
        )
        cv.drawCircle(x, y, max(rad, 1f), lp)
        lp.shader = null
    }

    /** A band of air. Put one between two layers of distance and the far one falls back. */
    fun fog(cv: Canvas, lp: Paint, y: Float, thick: Float, a: Int) {
        lp.style = Paint.Style.FILL
        lp.shader = LinearGradient(0f, y - thick, 0f, y + thick, intArrayOf(hz(0), hz(a), hz(0)), floatArrayOf(0f, .5f, 1f), Shader.TileMode.CLAMP)
        cv.drawRect(0f, y - thick, wf, y + thick, lp)
        lp.shader = null
    }

    /** A skyline, hill or dune: sums of sines plus a walk, filled down past the bottom edge. */
    fun ridge(base: Float, amp: Float, freq: Float, jag: Float, smooth: Boolean): Path {
        val steps = 40
        val ph = r.nextFloat() * 6.283f
        val ph2 = r.nextFloat() * 6.283f
        var walk = 0f
        val xs = FloatArray(steps + 1) { wf * (-.05f + 1.1f * it / steps) }
        val ys = FloatArray(steps + 1)
        for (i in 0..steps) {
            val t = i / steps.toFloat()
            walk = walk * .82f + (r.nextFloat() - .5f) * jag
            ys[i] = base - amp * (.55f * sin(t * 6.283f * freq + ph) + .3f * sin(t * 6.283f * freq * 2.3f + ph2) + walk)
        }
        val path = Path()
        path.moveTo(xs[0], hf * 1.05f)
        path.lineTo(xs[0], ys[0])
        if (smooth) {
            for (i in 1..steps) path.quadTo(xs[i - 1], ys[i - 1], (xs[i - 1] + xs[i]) / 2f, (ys[i - 1] + ys[i]) / 2f)
            path.lineTo(xs[steps], ys[steps])
        } else {
            for (i in 1..steps) path.lineTo(xs[i], ys[i])
        }
        path.lineTo(xs[steps], hf * 1.05f)
        path.close()
        return path
    }

    fun stars(n: Int, yMax: Float, aMax: Int) = sharp { cv, sp ->
        repeat(n) {
            val x = wf * r.nextFloat()
            val y = hf * yMax * r.nextFloat().pow(1.3f)
            val rad = wf * (.0006f + .0016f * r.nextFloat().pow(3f))
            sp.color = tint(fleck, (aMax * (.3f + .7f * r.nextFloat())).toInt())
            cv.drawCircle(x, y, rad, sp)
        }
    }

    fun dust(n: Int, cx: Float, cy: Float, spread: Float) = sharp { cv, sp ->
        repeat(n) {
            val ang = r.nextFloat() * 6.283f
            val d = spread * r.nextFloat().pow(1.5f)
            sp.color = glow(40 + r.nextInt(120))
            cv.drawCircle(cx + cos(ang) * d, cy + sin(ang) * d * 1.3f, wf * (.0007f + .0022f * r.nextFloat() * r.nextFloat()), sp)
        }
    }

    // -- scenes: each one is a way light behaves in memory --

    /** Light on water: a path of glitter running toward you. */
    fun sceneWater() {
        val n = 6 + depth * 3
        layer(7) { cv, lp ->
            lp.shader = LinearGradient(0f, hy, 0f, hf, intArrayOf(hz(70), dark(150), dark(235)), floatArrayOf(0f, .45f, 1f), Shader.TileMode.CLAMP)
            cv.drawRect(0f, hy, wf, hf, lp)
            lp.shader = null
            for (i in 0 until n) {
                val t = i / (n - 1f)
                val y = hy + (hf - hy) * (t * t * .9f + .015f)
                val ry = hf * (.003f + .026f * t) * (.7f + .6f * r.nextFloat())
                lp.color = tint(mix(pal.glow, pal.haze, t * .7f), 14 + (26 * (1f - t)).toInt() + r.nextInt(10))
                cv.drawOval(-wf * .1f, y - ry, wf * 1.1f, y + ry, lp)
            }
        }
        layer(3) { cv, lp ->
            val m = 12 + depth * 6
            for (i in 0 until m) {
                val t = i / m.toFloat()
                val y = hy + (hf - hy) * (t * t * .75f + .012f)
                val wd = wf * (.02f + .2f * t) * (.5f + r.nextFloat())
                val x = lx + (r.nextFloat() - .5f) * wf * (.02f + .14f * t)
                val th = hf * (.0012f + .0014f * t)
                lp.color = glow((170 * (1f - t * .75f)).toInt())
                cv.drawRoundRect(RectF(x - wd / 2, y - th, x + wd / 2, y + th), th, th, lp)
            }
        }
    }

    /** Ripples seen at a slant, spreading from a point. */
    fun sceneRipples() {
        val cx = wf * (.5f + .14f * (r.nextFloat() - .5f))
        val cy = hf * (.32f + .08f * r.nextFloat())
        val rings = 6 + r.nextInt(3) + depth * 2
        layer(5) { cv, lp ->
            blob(cv, lp, cx, cy, wf * .75f, 70, pal.glow, .5f)
            lp.style = Paint.Style.STROKE
            for (i in 1..rings) {
                val t = i / rings.toFloat()
                val rad = wf * (.04f + .68f * t * t)
                lp.strokeWidth = wf * (.004f + .006f * t)
                lp.color = glow((46 * (1f - t) * (1f - t)).toInt() + 5)
                cv.drawOval(cx - rad, cy - rad * .42f, cx + rad, cy + rad * .42f, lp)
            }
            lp.style = Paint.Style.FILL
        }
        if (depth >= 1) layer(2) { cv, lp ->
            lp.style = Paint.Style.STROKE
            lp.strokeWidth = wf * .0018f
            for (i in 1..3) {
                val rad = wf * (.07f + .13f * i + .04f * r.nextFloat())
                lp.color = glow(60 - i * 13)
                cv.drawOval(cx - rad, cy - rad * .42f, cx + rad, cy + rad * .42f, lp)
            }
            lp.style = Paint.Style.FILL
        }
    }

    /** City lights through a lens, in three planes: far (almost sharp), middle, and huge-and-near. */
    fun sceneCity() {
        fun discs(count: Int, rMin: Float, rMax: Float, yLo: Float, yHi: Float, aLo: Int, aHi: Int, down: Int, rim: Boolean) =
            layer(down) { cv, lp ->
                repeat(count) {
                    val rad = wf * (rMin + (rMax - rMin) * r.nextFloat())
                    val col = when (r.nextInt(4)) { 0 -> pal.glow; 1 -> pal.accent; 2 -> pal.haze; else -> mix(pal.glow, pal.accent, .5f) }
                    val x = wf * (-.05f + 1.1f * r.nextFloat())
                    val y = hf * (yLo + (yHi - yLo) * r.nextFloat())
                    val a = aLo + r.nextInt(max(1, aHi - aLo))
                    lp.style = Paint.Style.FILL
                    lp.color = tint(col, a)
                    cv.drawCircle(x, y, rad, lp)
                    if (rim) {
                        lp.style = Paint.Style.STROKE
                        lp.strokeWidth = rad * .09f
                        lp.color = tint(col, a + 45)
                        cv.drawCircle(x, y, rad * .93f, lp)
                        lp.style = Paint.Style.FILL
                    }
                }
            }
        layer(8) { cv, lp -> blob(cv, lp, wf * .5f, hf * .58f, wf * 1.0f, 40, pal.haze, .5f) }
        discs(30, .004f, .012f, .30f, .62f, 70, 170, 2, false)
        discs(12 + depth * 3, .016f, .042f, .22f, .72f, 30, 85, 5, true)
        if (depth >= 1) discs(5 + depth * 2, .07f, .16f, .52f, 1.0f, 26, 60, 10, false)
    }

    /** A horizon half remembered: low sun, cloud streaks, a treeline. */
    fun sceneHorizon() {
        layer(6) { cv, lp ->
            blob(cv, lp, lx, hy, wf * 1.05f, 120, pal.glow, .6f)
            lp.shader = LinearGradient(0f, hy - hf * .09f, 0f, hy + hf * .05f, intArrayOf(glow(0), glow(70), glow(0)), floatArrayOf(0f, .6f, 1f), Shader.TileMode.CLAMP)
            cv.drawRect(0f, hy - hf * .09f, wf, hy + hf * .05f, lp)
            lp.shader = null
        }
        layer(4) { cv, lp ->
            repeat(3 + depth * 2) {
                val y = hy - hf * (.03f + .2f * r.nextFloat())
                val x = wf * (r.nextFloat() * .6f - .1f)
                val ry = hf * (.004f + .01f * r.nextFloat())
                lp.color = tint(if (r.nextBoolean()) pal.accent else pal.glow, 16 + r.nextInt(26))
                cv.drawOval(x, y - ry, x + wf * (.5f + .7f * r.nextFloat()), y + ry, lp)
            }
        }
        if (low) sharp { cv, sp ->
            cv.save()
            cv.clipRect(0f, 0f, wf, hy)
            sp.shader = RadialGradient(lx, ly, wf * .055f, intArrayOf(glow(255), glow(235), glow(0)), floatArrayOf(0f, .72f, 1f), Shader.TileMode.CLAMP)
            cv.drawCircle(lx, ly, wf * .055f, sp)
            sp.shader = null
            cv.restore()
        }
        layer(6) { cv, lp ->
            lp.shader = LinearGradient(0f, hy, 0f, hf, intArrayOf(hz(60), dark(210), dark(250)), floatArrayOf(0f, .4f, 1f), Shader.TileMode.CLAMP)
            cv.drawRect(0f, hy, wf, hf, lp)
            lp.shader = null
        }
        if (depth >= 1) {
            val far = ridge(hy + hf * .012f, hf * .016f, 7f, .5f, false)
            layer(5) { cv, lp -> lp.color = dark(185); cv.drawPath(far, lp) }
        }
        if (depth >= 2) {
            val near = ridge(hy + hf * .09f, hf * .03f, 4f, .5f, false)
            layer(3) { cv, lp -> lp.color = dark(240); cv.drawPath(near, lp) }
        }
    }

    /** Light through a curtain: vertical strips, hung from a wandering line. */
    fun sceneAurora() {
        stars(40 + depth * 40, .6f, 200)
        for (k in 0 until 2 + depth) {
            val base = hf * (.18f + .12f * k + .05f * r.nextFloat())
            val amp = hf * (.05f + .05f * r.nextFloat())
            val ph = r.nextFloat() * 6.283f
            val fr = 1.2f + r.nextFloat() * 1.6f
            val col = if (k % 2 == 0) pal.accent else pal.glow
            layer(5) { cv, lp ->
                val strips = 70
                val half = wf / strips * .9f
                for (i in 0 until strips) {
                    val t = i / (strips - 1f)
                    val x = wf * t
                    val y0 = base + amp * sin(t * 6.283f * fr + ph)
                    val len = hf * (.12f + .2f * r.nextFloat()) * (.6f + .4f * kotlin.math.abs(sin(t * 9f + ph * 2f)))
                    lp.shader = LinearGradient(x, y0, x, y0 + len, intArrayOf(tint(col, 72), tint(col, 26), tint(col, 0)), floatArrayOf(0f, .35f, 1f), Shader.TileMode.CLAMP)
                    cv.drawRect(x - half, y0, x + half, y0 + len, lp)
                }
                lp.shader = null
            }
        }
    }

    /** Ranges falling back into air: each farther one lighter, bluer, softer. */
    fun scenePeaks() {
        val n = 3 + depth
        for (k in 0 until n) {
            val t = k / (n - 1f)
            val base = hf * (.42f + .2f * t)
            val amp = hf * (.05f + .055f * t)
            val path = ridge(base, amp, 2.2f + 1.2f * t, .4f, false)
            val tone = mix(pal.haze, pal.top, .12f + .88f * t.pow(.8f))
            layer(9 - (5 * t).toInt()) { cv, lp ->
                lp.style = Paint.Style.FILL
                lp.shader = LinearGradient(
                    0f, base - amp, 0f, base + hf * .3f,
                    intArrayOf(tint(tone, 150 + (95 * t).toInt()), tint(mix(tone, pal.top, .5f), 255)), floatArrayOf(0f, 1f), Shader.TileMode.CLAMP,
                )
                cv.drawPath(path, lp)
                lp.shader = null
                lp.style = Paint.Style.STROKE
                lp.strokeWidth = wf * .0035f
                lp.color = glow((70 * (1f - t) + 14).toInt())
                cv.drawPath(path, lp)
                lp.style = Paint.Style.FILL
            }
            if (k < n - 1) layer(9) { cv, lp -> fog(cv, lp, base + amp * .6f, hf * .05f, 70 + depth * 25) }
        }
    }

    /** The moon, remembered wrong: a black disc, a corona, one edge that still catches light. */
    fun sceneEclipse() {
        val cx = wf * (.5f + .18f * (r.nextFloat() - .5f))
        val cy = hf * (.27f + .05f * r.nextFloat())
        val rad = wf * (.18f + .05f * r.nextFloat())
        stars(60 + depth * 50, .75f, 190)
        layer(6) { cv, lp ->
            blob(cv, lp, cx, cy, rad * 4.6f, 100, pal.glow, .35f)
            blob(cv, lp, cx, cy, rad * 2.2f, 80, pal.accent, .55f)
        }
        sharp { cv, sp ->
            sp.color = dark(252)
            cv.drawCircle(cx, cy, rad, sp)
            sp.style = Paint.Style.STROKE
            sp.strokeWidth = wf * .0028f
            sp.color = glow(60)
            cv.drawCircle(cx, cy, rad * 1.012f, sp)
            sp.strokeWidth = wf * .006f
            sp.color = glow(170)
            cv.drawArc(RectF(cx - rad, cy - rad, cx + rad, cy + rad), 200f + 80f * r.nextFloat(), 70f + 40f * r.nextFloat(), false, sp)
        }
        if (depth >= 1) layer(8) { cv, lp -> fog(cv, lp, hf * .62f, hf * .09f, 80) }
        if (depth >= 2) {
            val near = ridge(hf * .8f, hf * .035f, 3f, .5f, false)
            layer(5) { cv, lp -> lp.color = dark(235); cv.drawPath(near, lp) }
        }
    }

    /** Cloth held up to a window: folds as ribbons, wide and soft behind, narrow and bright in front. */
    fun sceneSilk() {
        fun ribbon(cv: Canvas, lp: Paint, a: Int, thick: Float) {
            val yA = hf * (.04f + .75f * r.nextFloat())
            val yB = yA + hf * (r.nextFloat() - .5f) * .6f
            val c1 = yA + hf * (r.nextFloat() - .5f) * .7f
            val c2 = yB + hf * (r.nextFloat() - .5f) * .7f
            val th = hf * thick * (.6f + .8f * r.nextFloat())
            val path = Path()
            path.moveTo(-wf * .1f, yA)
            path.cubicTo(wf * .3f, c1, wf * .7f, c2, wf * 1.1f, yB)
            path.lineTo(wf * 1.1f, yB + th)
            path.cubicTo(wf * .7f, c2 + th * 1.6f, wf * .3f, c1 - th * .4f, -wf * .1f, yA + th)
            path.close()
            val col = if (r.nextBoolean()) pal.glow else pal.accent
            lp.shader = LinearGradient(
                0f, 0f, wf, 0f, intArrayOf(tint(col, 0), tint(col, a), tint(col, a / 2), tint(col, 0)),
                floatArrayOf(0f, .3f, .7f, 1f), Shader.TileMode.CLAMP,
            )
            cv.drawPath(path, lp)
            lp.shader = null
        }
        layer(9) { cv, lp -> repeat(3 + depth) { ribbon(cv, lp, 44, .12f) } }
        layer(4) { cv, lp -> repeat(3 + depth * 2) { ribbon(cv, lp, 38, .035f) } }
    }

    /** One huge bloom bleeding in from a corner, with the smear a lens gives a bright point. */
    fun sceneBloom() {
        val cx = wf * (if (r.nextBoolean()) .06f else .94f)
        val cy = hf * (.05f + .12f * r.nextFloat())
        layer(9) { cv, lp ->
            blob(cv, lp, cx, cy, wf * 1.35f, 95, pal.glow, .32f)
            blob(cv, lp, cx, cy, wf * .55f, 70, pal.glow, .7f)
            blob(cv, lp, wf - cx, cy + hf * .28f, wf * .8f, 44, pal.accent, .5f)
        }
        if (depth >= 1) layer(3) { cv, lp ->
            lp.color = glow(80)
            cv.drawOval(cx - wf * .8f, cy - hf * .0035f, cx + wf * .8f, cy + hf * .0035f, lp)
            lp.color = acc(40)
            cv.drawOval(cx - wf * .5f, cy - hf * .002f, cx + wf * .5f, cy + hf * .002f, lp)
        }
        dust(30 + depth * 30, cx, cy, wf * .7f)
    }

    /** What settles: soft layers at the bottom, flecks still falling. */
    fun sceneAsh() {
        layer(7) { cv, lp ->
            blob(cv, lp, wf * (.25f + .5f * r.nextFloat()), hf * .2f, wf * .95f, 70, pal.glow, .5f)
            for (i in 0 until 4 + depth) {
                val y = hf * (.46f + i * .1f)
                lp.color = dark(60 + i * 34)
                cv.drawOval(-wf * .25f, y - hf * .12f, wf * 1.25f, y + hf * .16f, lp)
            }
        }
        val n = 50 + depth * 40
        layer(2) { cv, lp ->
            repeat(n) {
                lp.color = tint(fleck, 25 + r.nextInt(80))
                cv.drawCircle(wf * r.nextFloat(), hf * (.1f + .8f * r.nextFloat().pow(.8f)), wf * (.0008f + .0024f * r.nextFloat() * r.nextFloat()), lp)
            }
        }
        if (depth >= 2) layer(8) { cv, lp ->
            repeat(6) {
                lp.color = tint(fleck, 16 + r.nextInt(22))
                cv.drawCircle(wf * r.nextFloat(), hf * (.2f + .7f * r.nextFloat()), wf * (.02f + .03f * r.nextFloat()), lp)
            }
        }
    }

    /** A bead of water on glass: it bends the light at its lower edge and keeps one bright point. */
    fun drop(cv: Canvas, sp: Paint, x: Float, y: Float, rad: Float, stretch: Float) {
        val rect = RectF(x - rad, y - rad * stretch, x + rad, y + rad * stretch)
        sp.style = Paint.Style.FILL
        sp.shader = RadialGradient(x, y + rad * .3f, rad * stretch * 1.1f, intArrayOf(glow(6), glow(18), glow(52)), floatArrayOf(0f, .65f, 1f), Shader.TileMode.CLAMP)
        cv.drawOval(rect, sp)
        sp.shader = null
        sp.style = Paint.Style.STROKE
        sp.strokeWidth = max(1f, rad * .28f)
        sp.color = glow(110)
        cv.drawArc(rect, 95f, 85f, false, sp)
        sp.style = Paint.Style.FILL
        sp.color = tint(Color.WHITE, 120)
        cv.drawCircle(x + rad * .35f, y - rad * stretch * .45f, max(.8f, rad * .16f), sp)
    }

    /** Rain on a window: the city dissolved behind it, runs and beads on the glass in front. */
    fun sceneRain() {
        layer(8) { cv, lp ->
            repeat(14 + depth * 4) {
                val col = when (r.nextInt(4)) { 0 -> pal.glow; 1 -> pal.accent; 2 -> pal.haze; else -> mix(pal.glow, pal.accent, .5f) }
                lp.color = tint(col, 36 + r.nextInt(70))
                cv.drawCircle(wf * r.nextFloat(), hf * (.18f + .55f * r.nextFloat()), wf * (.035f + .09f * r.nextFloat()), lp)
            }
        }
        layer(10) { cv, lp ->
            lp.shader = LinearGradient(0f, 0f, 0f, hf, intArrayOf(hz(26), hz(8), hz(30)), floatArrayOf(0f, .5f, 1f), Shader.TileMode.CLAMP)
            cv.drawRect(0f, 0f, wf, hf, lp)
            lp.shader = null
        }
        sharp { cv, sp ->
            repeat(12 + depth * 8) {
                val x = wf * (.04f + .92f * r.nextFloat())
                val y0 = hf * (.05f + .6f * r.nextFloat())
                val len = hf * (.05f + .2f * r.nextFloat())
                sp.style = Paint.Style.STROKE
                sp.strokeCap = Paint.Cap.ROUND
                sp.strokeWidth = wf * (.0016f + .0014f * r.nextFloat())
                sp.shader = LinearGradient(x, y0, x, y0 + len, intArrayOf(glow(0), glow(70), glow(26)), floatArrayOf(0f, .8f, 1f), Shader.TileMode.CLAMP)
                cv.drawLine(x, y0, x, y0 + len, sp)
                sp.shader = null
                drop(cv, sp, x, y0 + len, wf * (.004f + .005f * r.nextFloat()), 1.4f)
            }
            repeat(70 + depth * 50) {
                drop(cv, sp, wf * r.nextFloat(), hf * (.04f + .9f * r.nextFloat()), wf * (.0025f + .008f * r.nextFloat() * r.nextFloat()), 1.25f)
            }
        }
    }

    /** A window's worth of light thrown across a wall, skewed, with dust turning in it. */
    fun sceneWindow() {
        val ox = wf * (.2f + .35f * r.nextFloat())
        val oy = hf * (.06f + .08f * r.nextFloat())
        val skew = -(.22f + .18f * r.nextFloat())
        val pw = wf * .3f
        val ph = hf * .16f
        val gap = wf * .028f
        val cols = 2
        val rows = 3
        val beam = mix(Color.WHITE, pal.glow, .55f)
        fun panes(cv: Canvas, lp: Paint, a: Int, grow: Float) {
            cv.save()
            cv.translate(ox, oy)
            cv.skew(skew, 0f)
            lp.style = Paint.Style.FILL
            lp.color = tint(beam, a)
            for (ri in 0 until rows) for (ci in 0 until cols) {
                val x = ci * (pw + gap)
                val y = ri * (ph + gap)
                cv.drawRect(x - grow, y - grow, x + pw + grow, y + ph + grow, lp)
            }
            cv.restore()
        }
        layer(9) { cv, lp ->
            panes(cv, lp, 85, wf * .02f)
            blob(cv, lp, ox + pw, oy + ph * 1.5f, wf * .9f, 60, pal.glow, .5f)
        }
        layer(2) { cv, lp -> panes(cv, lp, 62, 0f) }
        sharp { cv, sp ->
            repeat(26 + depth * 24) {
                val yy = r.nextFloat() * rows * (ph + gap)
                val xx = r.nextFloat() * cols * (pw + gap)
                sp.color = tint(Color.WHITE, 40 + r.nextInt(130))
                cv.drawCircle(ox + xx + skew * yy, oy + yy, wf * (.0009f + .0026f * r.nextFloat() * r.nextFloat()), sp)
            }
        }
    }

    /** The night sky as it was: a slanted band of milk, pinpoints, a few with a glint, one falling. */
    fun sceneStars() {
        layer(8) { cv, lp ->
            cv.save()
            cv.rotate(-26f + 14f * r.nextFloat(), wf * .5f, hf * .35f)
            val y = hf * .35f
            val bh = hf * (.10f + .05f * r.nextFloat())
            lp.shader = LinearGradient(0f, y - bh, 0f, y + bh, intArrayOf(glow(0), glow(48), acc(26), glow(0)), floatArrayOf(0f, .42f, .6f, 1f), Shader.TileMode.CLAMP)
            cv.drawRect(-wf * .5f, y - bh, wf * 1.5f, y + bh, lp)
            lp.shader = null
            cv.restore()
        }
        stars(150 + depth * 120, .78f, 230)
        val pts = List(5 + depth * 2) { Pair(wf * (.08f + .84f * r.nextFloat()), hf * (.05f + .55f * r.nextFloat())) }
        layer(4) { cv, lp -> pts.forEach { (x, y) -> blob(cv, lp, x, y, wf * (.03f + .035f * r.nextFloat()), 90, fleck, .4f) } }
        sharp { cv, sp ->
            sp.style = Paint.Style.STROKE
            sp.strokeCap = Paint.Cap.ROUND
            sp.strokeWidth = wf * .0012f
            sp.color = tint(fleck, 130)
            pts.forEach { (x, y) ->
                val g = wf * (.012f + .014f * r.nextFloat())
                cv.drawLine(x - g, y, x + g, y, sp)
                cv.drawLine(x, y - g, x, y + g, sp)
            }
            if (depth >= 1) {
                val x1 = wf * (.45f + .4f * r.nextFloat())
                val y1 = hf * (.08f + .22f * r.nextFloat())
                val x0 = x1 - wf * .22f
                val y0 = y1 - hf * .07f
                sp.strokeWidth = wf * .0018f
                sp.shader = LinearGradient(x0, y0, x1, y1, intArrayOf(tint(fleck, 0), tint(fleck, 230)), null, Shader.TileMode.CLAMP)
                cv.drawLine(x0, y0, x1, y1, sp)
                sp.shader = null
            }
        }
        if (depth >= 1) {
            val far = ridge(hf * .8f, hf * .03f, 5f, .5f, false)
            layer(4) { cv, lp -> lp.color = dark(230); cv.drawPath(far, lp) }
        }
    }

    /** A long walk: dunes receding, each with one lit crest and its other side in shadow. */
    fun sceneDunes() {
        val n = 4 + depth
        for (k in 0 until n) {
            val t = k / (n - 1f)
            val base = hf * (.45f + .19f * t)
            val amp = hf * (.03f + .05f * t)
            val path = ridge(base, amp, 1.1f + .5f * t, .2f, true)
            val shade = mix(mix(pal.haze, pal.top, .1f + .85f * t), pal.bottom, .25f)
            layer(8 - (4 * t).toInt()) { cv, lp ->
                lp.style = Paint.Style.FILL
                lp.shader = LinearGradient(
                    0f, base - amp, 0f, base + hf * .28f,
                    intArrayOf(tint(shade, 170 + (80 * t).toInt()), tint(mix(shade, pal.top, .6f), 255)), floatArrayOf(0f, 1f), Shader.TileMode.CLAMP,
                )
                cv.drawPath(path, lp)
                lp.shader = null
                lp.style = Paint.Style.STROKE
                lp.strokeWidth = wf * (.004f + .004f * t)
                lp.color = tint(mix(pal.glow, Color.WHITE, .25f), (110 * (1f - t * .55f)).toInt())
                cv.drawPath(path, lp)
                lp.style = Paint.Style.FILL
            }
            if (k < n - 1) layer(9) { cv, lp -> fog(cv, lp, base + amp * .8f, hf * .045f, 60 + depth * 28) }
        }
        if (depth >= 1) dust(30 + depth * 20, lx, hy, wf * .6f)
    }

    /** A fire going down: a warm floor of light, sparks climbing out of it, some with motion in them. */
    fun sceneEmbers() {
        val cx = wf * (.3f + .4f * r.nextFloat())
        layer(7) { cv, lp ->
            blob(cv, lp, cx, hf * 1.04f, wf * 1.1f, 110, pal.glow, .4f)
            blob(cv, lp, cx, hf * 1.0f, wf * .55f, 90, pal.accent, .55f)
        }
        val n = 46 + depth * 44
        val pts = List(n) {
            val k = r.nextFloat()
            val y = hf * (1.0f - .9f * k.pow(.85f))
            val x = cx + wf * ((r.nextFloat() - .5f) * (.5f + 1.1f * k)) + (hf - y) * .12f * (r.nextFloat() + .3f)
            floatArrayOf(x, y, wf * (.0012f + .0045f * r.nextFloat() * r.nextFloat()), 230f * (1f - k * .75f))
        }
        layer(4) { cv, lp -> pts.forEach { q -> lp.color = acc((q[3] * .22f).toInt()); cv.drawCircle(q[0], q[1], q[2] * 6f, lp) } }
        val core = mix(pal.accent, Color.WHITE, .45f)
        sharp { cv, sp -> pts.forEach { q -> sp.color = tint(core, q[3].toInt()); cv.drawCircle(q[0], q[1], q[2], sp) } }
        if (depth >= 1) sharp { cv, sp ->
            sp.style = Paint.Style.STROKE
            sp.strokeCap = Paint.Cap.ROUND
            pts.take(14 + depth * 8).forEach { q ->
                sp.strokeWidth = q[2] * 1.2f
                sp.shader = LinearGradient(q[0], q[1], q[0] - wf * .02f, q[1] + hf * .03f, intArrayOf(acc(190), acc(0)), null, Shader.TileMode.CLAMP)
                cv.drawLine(q[0], q[1], q[0] - wf * .02f, q[1] + hf * .03f, sp)
            }
            sp.shader = null
        }
    }

    /** An old photograph: colour leaking in from the edge of the frame, dust and scratches on the film. */
    fun sceneLeak() {
        val fromLeft = r.nextBoolean()
        val sign = if (fromLeft) 1f else -1f
        val edge = if (fromLeft) 0f else wf
        val out = if (fromLeft) -wf * .05f else wf * 1.05f
        layer(10) { cv, lp ->
            repeat(3 + depth) { i ->
                val col = when (i % 3) { 0 -> pal.glow; 1 -> pal.accent; else -> mix(pal.glow, pal.accent, .5f) }
                val reach = wf * (.28f + .45f * r.nextFloat())
                val y0 = hf * (-.1f + .6f * r.nextFloat())
                val y1 = y0 + hf * (.3f + .5f * r.nextFloat())
                val lean = hf * (.03f + .08f * r.nextFloat())
                val path = Path()
                path.moveTo(out, y0)
                path.lineTo(edge + sign * reach, y0 + lean)
                path.lineTo(edge + sign * reach * .55f, y1)
                path.lineTo(out, y1 + lean)
                path.close()
                lp.shader = LinearGradient(edge, 0f, edge + sign * reach, 0f, intArrayOf(tint(col, 140), tint(col, 0)), null, Shader.TileMode.CLAMP)
                cv.drawPath(path, lp)
                lp.shader = null
            }
        }
        layer(3) { cv, lp ->
            repeat(4) {
                val x = edge + sign * wf * (.02f + .12f * r.nextFloat())
                lp.color = glow(30 + r.nextInt(30))
                cv.drawRect(x, hf * (.05f + .3f * r.nextFloat()), x + wf * (.004f + .01f * r.nextFloat()), hf * (.5f + .45f * r.nextFloat()), lp)
            }
        }
        sharp { cv, sp ->
            repeat(3) {
                sp.color = tint(Color.WHITE, 14 + r.nextInt(8))
                val x = wf * r.nextFloat()
                cv.drawRect(x, hf * r.nextFloat() * .3f, x + wf * .0009f, hf * (.5f + .5f * r.nextFloat()), sp)
            }
            repeat(26) {
                sp.color = tint(Color.WHITE, 30 + r.nextInt(70))
                cv.drawCircle(wf * r.nextFloat(), hf * r.nextFloat(), wf * (.0007f + .0018f * r.nextFloat()), sp)
            }
        }
    }

    // -- depth: air, shafts of light, something near the lens --

    fun rays(cv: Canvas, lp: Paint) {
        val count = 7
        for (i in 0 until count) {
            val ang = 1.5708f + (i - count / 2f) * .16f + (r.nextFloat() - .5f) * .08f
            val len = hf * 1.3f
            val spread = .035f + .03f * r.nextFloat()
            val path = Path()
            path.moveTo(lx, ly)
            path.lineTo(lx + cos(ang - spread) * len, ly + sin(ang - spread) * len)
            path.lineTo(lx + cos(ang + spread) * len, ly + sin(ang + spread) * len)
            path.close()
            lp.shader = LinearGradient(lx, ly, lx + cos(ang) * len, ly + sin(ang) * len, intArrayOf(glow(40), glow(0)), null, Shader.TileMode.CLAMP)
            cv.drawPath(path, lp)
        }
        lp.shader = null
    }

    fun extras() {
        val lit = s.pattern in setOf(Pattern.HORIZON, Pattern.PEAKS, Pattern.WAVES, Pattern.DUNES, Pattern.ECLIPSE, Pattern.BLOOM, Pattern.WINDOW)
        if (depth >= 1) layer(8) { cv, lp ->
            lp.shader = LinearGradient(0f, hf * .5f, 0f, hf, intArrayOf(hz(0), hz(34), hz(0)), floatArrayOf(0f, .5f, 1f), Shader.TileMode.CLAMP)
            cv.drawRect(0f, hf * .5f, wf, hf, lp)
            lp.shader = null
        }
        if (depth >= 2 && lit) layer(7) { cv, lp -> rays(cv, lp) }
        if (depth >= 2 && lit && hour != Hour.DAY) sharp { cv, sp ->
            val dx = wf * .5f - lx
            val dy = hf * .5f - ly
            listOf(.5f to .028f, .95f to .05f, 1.5f to .02f).forEach { (k, rr) ->
                sp.style = Paint.Style.FILL
                sp.color = glow(16)
                cv.drawCircle(lx + dx * k, ly + dy * k, wf * rr, sp)
                sp.style = Paint.Style.STROKE
                sp.strokeWidth = wf * .0016f
                sp.color = glow(34)
                cv.drawCircle(lx + dx * k, ly + dy * k, wf * rr, sp)
            }
        }
        if (depth >= 2) layer(11) { cv, lp ->
            repeat(3) { i ->
                val x = if (i % 2 == 0) wf * (-.05f + .25f * r.nextFloat()) else wf * (.8f + .25f * r.nextFloat())
                lp.color = dark(150)
                cv.drawCircle(x, hf * (.8f + .25f * r.nextFloat()), wf * (.14f + .12f * r.nextFloat()), lp)
            }
            blob(cv, lp, wf * (.1f + .8f * r.nextFloat()), hf * (.9f + .1f * r.nextFloat()), wf * .18f, 46, pal.accent, .5f)
        }
    }

    // -- the whole wall --

    fun draw(): Bitmap {
        // ground: a slow diagonal wash, never flat
        p.shader = LinearGradient(
            0f, 0f, wf * .35f, hf, intArrayOf(pal.top, mix(pal.top, pal.bottom, .55f), pal.bottom),
            floatArrayOf(0f, .5f, 1f), Shader.TileMode.CLAMP,
        )
        c.drawRect(0f, 0f, wf, hf, p)
        p.shader = null

        // the sky: one big warm light, one small cool one, so it is never a single hue
        layer(9) { cv, lp ->
            blob(cv, lp, lx, ly, wf * 1.15f, if (hour == Hour.DAY) 70 else 100, pal.glow, .45f)
            blob(cv, lp, wf - lx, hf * .15f, wf * .8f, 38, pal.accent, .5f)
        }

        when (s.pattern) {
            Pattern.WAVES -> sceneWater()
            Pattern.DEPTH -> sceneRipples()
            Pattern.BOKEH -> sceneCity()
            Pattern.HORIZON -> sceneHorizon()
            Pattern.AURORA -> sceneAurora()
            Pattern.PEAKS -> scenePeaks()
            Pattern.ECLIPSE -> sceneEclipse()
            Pattern.SILK -> sceneSilk()
            Pattern.BLOOM -> sceneBloom()
            Pattern.ASH -> sceneAsh()
            Pattern.RAIN -> sceneRain()
            Pattern.WINDOW -> sceneWindow()
            Pattern.STARS -> sceneStars()
            Pattern.DUNES -> sceneDunes()
            Pattern.EMBER -> sceneEmbers()
            Pattern.LEAK -> sceneLeak()
        }
        extras()

        // split tone: warm light, cool shadow
        p.shader = LinearGradient(
            0f, 0f, wf, hf, intArrayOf(glow(20), 0x00000000, tint(pal.glow, 14)), floatArrayOf(0f, .55f, 1f), Shader.TileMode.CLAMP,
        )
        c.drawRect(0f, 0f, wf, hf, p)

        // vignette
        p.shader = RadialGradient(
            wf * .5f, hf * .42f, hf * .82f, intArrayOf(0x00000000, 0x00000000, 0x99000000.toInt()), floatArrayOf(0f, .5f, 1f), Shader.TileMode.CLAMP,
        )
        c.drawRect(0f, 0f, wf, hf, p)

        // legibility: the lower half sinks a little, wherever the words land
        val day = hour == Hour.DAY
        p.shader = LinearGradient(
            0f, hf * .42f, 0f, hf,
            intArrayOf(0x00000000, tint(Color.BLACK, if (day) 150 else 105), tint(Color.BLACK, if (day) 195 else 150)),
            floatArrayOf(0f, .55f, 1f), Shader.TileMode.CLAMP,
        )
        c.drawRect(0f, hf * .42f, wf, hf, p)

        // top scrim: keeps the clock legible
        p.shader = LinearGradient(0f, 0f, 0f, hf * .18f, 0x70000000, 0x00000000, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, wf, hf * .18f, p)
        p.shader = null

        // grain
        val strength = when (s.texture) { Texture.GRAIN -> 24; Texture.STOIC -> 17; Texture.HAZE -> 11; Texture.SOFT -> 7 }
        val noise = IntArray(256 * 256) { val v = r.nextInt(256); Color.argb(strength, v, v, v) }
        p.shader = BitmapShader(Bitmap.createBitmap(noise, 256, 256, Bitmap.Config.ARGB_8888), Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
        c.drawPaint(p)
        p.shader = null

        type()
        return bmp
    }

    // -- the words --

    fun type() {
        // 1.10.0 — the words are laid out in a fixed 1080-wide space and the canvas is scaled to the
        // bitmap, so a card, a preview and a wallpaper are the same picture and a line never re-breaks
        // because a different size was asked for.
        val ts = w.toFloat() / REF_W
        val tw = REF_W
        val th = REF_W * h / w.toFloat()
        val long = s.text.length > 78
        val comp = if (s.layout != Layout.AUTO) s.layout else
            when (((s.text.hashCode() * 31 + s.seed) and Int.MAX_VALUE) % (if (long) 2 else 3)) {
                0 -> Layout.LOWER; 1 -> Layout.CENTER; else -> Layout.RAIL
            }

        val paper = hex(0xFFF7F3EC)
        val serif = face(ctx, "quote.ttf", if (long) 500 else 600)
        val sansTf = face(ctx, "sans.ttf", 600)
        val body = when (s.face) { Face.SERIF -> serif; Face.SANS -> face(ctx, "sans.ttf", 700); Face.CAPS -> serif }
        val track = when (s.face) { Face.SERIF -> -.012f; Face.SANS -> -.025f; Face.CAPS -> .09f }
        val fscale = when (s.face) { Face.SERIF -> 1f; Face.SANS -> .8f; Face.CAPS -> .6f }
        val lead = when (s.face) { Face.SERIF -> 1.03f; Face.SANS -> 1.08f; Face.CAPS -> 1.22f }
        val text = if (s.face == Face.CAPS) s.text.uppercase() else s.text

        fun paint(size: Float, color: Int, type: Typeface, tr: Float) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size
            this.color = color
            typeface = type
            letterSpacing = tr
            setShadowLayer(size * .5f, 0f, size * .02f, 0x55000000)
        }

        fun layoutOf(tp: TextPaint, str: String, width: Int, leading: Float, align: TextLayout.Alignment) =
            StaticLayout.Builder.obtain(str, 0, str.length, tp, width)
                .setAlignment(align)
                .setLineSpacing(0f, leading)
                .setIncludePad(false)
                .build()

        val box: Int
        val left: Float
        val maxSize: Float
        val align: TextLayout.Alignment
        val bottomAnchor: Float
        when (comp) {
            Layout.CENTER -> {
                box = (tw * .8f).toInt(); left = (tw - box) / 2f; maxSize = tw * (if (long) .092f else .104f) * fscale
                align = TextLayout.Alignment.ALIGN_CENTER; bottomAnchor = th * .66f
            }
            Layout.RAIL -> {
                box = (tw * .6f).toInt(); left = tw * .14f; maxSize = tw * .072f * fscale
                align = TextLayout.Alignment.ALIGN_NORMAL; bottomAnchor = th * .80f
            }
            else -> {
                box = (tw * .77f).toInt(); left = tw * .115f; maxSize = tw * (if (long) .098f else .112f) * fscale
                align = TextLayout.Alignment.ALIGN_NORMAL; bottomAnchor = th * .835f
            }
        }

        var size = maxSize
        var quote = layoutOf(paint(size, paper, body, track), text, box, lead, align)
        val budget = th * (if (comp == Layout.RAIL) .4f else .32f)
        val minSize = tw * .038f * fscale
        while (quote.height > budget && size > minSize) {
            size *= .94f
            quote = layoutOf(paint(size, paper, body, track), text, box, lead, align)
        }

        val authorTp = paint(tw * .0205f, tint(paper, 160), sansTf, .34f)
        val author = layoutOf(authorTp, s.author.uppercase(), box, 1.2f, align)
        val kickerTp = paint(tw * .0135f, tint(paper, 102), sansTf, .42f)
        val kicker = if (comp == Layout.LOWER) null else layoutOf(kickerTp, s.category().label.uppercase(), box, 1.2f, align)
        val memTp = paint(tw * .0245f, tint(paper, 150), serif, 0f)
        val memory = layoutOf(memTp, s.memory(), box, 1.1f, align)
        val markTp = paint(tw * .0125f, tint(paper, 85), sansTf, .42f)
        val mark = layoutOf(markTp, "QUOTEWALLS", box, 1.2f, align)

        val gapRule = tw * .05f
        val gapAuthor = tw * .045f
        val kickerGap = if (kicker != null) tw * .045f + kicker.height.toFloat() else 0f
        val blockH = author.height + gapAuthor + quote.height + gapRule + kickerGap
        val blockBottom = if (comp == Layout.CENTER) th * .52f + blockH / 2 else bottomAnchor
        val authorY = blockBottom - author.height.toFloat()
        val quoteY = authorY - gapAuthor - quote.height
        val ruleY = quoteY - gapRule
        val kickerY = ruleY - kickerGap

        val ruleW = tw * (.055f + .04f * r.nextFloat())
        val ruleX = if (comp == Layout.CENTER) (tw - ruleW) / 2f else left

        c.save(); c.scale(ts, ts)   // everything below is reference px

        p.shader = null
        p.color = glow(150)
        c.drawRect(ruleX, ruleY, ruleX + ruleW, ruleY + tw * .0022f, p)

        kicker?.let { c.save(); c.translate(left, kickerY); it.draw(c); c.restore() }
        c.save(); c.translate(left, quoteY); quote.draw(c); c.restore()
        if (s.author.isNotEmpty()) { c.save(); c.translate(left, authorY); author.draw(c); c.restore() }

        // the foot: what the wall remembers, then the mark
        c.save(); c.translate(left, th * .872f); memory.draw(c); c.restore()
        c.save(); c.translate(left, th * .925f); mark.draw(c); c.restore()

        c.restore()
    }
}

/**
 * A quote poster: a place, an hour, a few words. Three layouts, three faces, sixteen scenes, three
 * depths, each hour tinting the mood. Deterministic, so a wall never changes under you.
 */
fun render(ctx: Context, s: Spec, w: Int, h: Int): Bitmap = Wall(ctx, s, w, h).draw()

/** Thumbnail-sized render, cheap enough for a filmstrip. */
fun thumb(ctx: Context, s: Spec): Bitmap = render(ctx, s, 180, 390)

/**
 * Rendered cards, kept between swipes. A wall is deterministic from its Spec, so re-showing one
 * should cost nothing. Bounded by heap and deliberately modest: these are ~2.5 MB each and the
 * screen still needs room for the full-size preview.
 */
private val walls = object : LruCache<String, Bitmap>(
    // 1.10.0 — a card is drawn at its own width (up to 900 px, ~6 MB), not a fixed 540 (~2.5 MB), so the
    // same byte budget holds fewer of them. The wheel keeps three on screen; this holds six on a modern phone.
    (Runtime.getRuntime().maxMemory() / 10).toInt().coerceIn(8 shl 20, 32 shl 20)
) {
    override fun sizeOf(key: String, value: Bitmap) = value.byteCount
}

/**
 * 1.10.0 — at most two walls are drawn at once.
 *
 * A shelf change re-keys the pager, so every visible card asks for its render in the same frame. Each render
 * allocates a handful of full-size bitmaps, and five of those at once on a mid-range phone is a heap spike,
 * a GC pause and the dropped frames that read as jitter. The gate turns the pile-up into a queue.
 */
private val renderGate = Semaphore(2)

/**
 * 1.11.0 — the same lookup without the render: a wall that has already been drawn paints on the first frame.
 *
 * A pager re-key (a shelf change, a tab change) throws away every composition, so a card started life with no
 * image and painted its own black box for as long as the render took. The bitmap was usually still in the
 * cache from the last visit; nothing was asking for it synchronously. Main thread only, and cheap: an
 * LruCache get.
 */
fun cachedOrNull(s: Spec, w: Int, h: Int): Bitmap? = walls.get("$s|$w|$h")

/** Same picture as [render], reused when we already have it. Safe to call off the main thread. */
suspend fun cached(ctx: Context, s: Spec, w: Int, h: Int): Bitmap = renderGate.withPermit {
    val key = "$s|$w|$h"
    walls.get(key)?.let { return@withPermit it }
    render(ctx, s, w, h).also { walls.put(key, it) }
}
