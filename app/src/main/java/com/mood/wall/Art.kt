package com.mood.wall

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.util.LruCache
import kotlin.math.max
import kotlin.random.Random
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/**
 * The width the type block is laid out against, whatever bitmap it is drawn into.
 *
 * A wall is asked for at several sizes — a 540-wide card, a screen-wide preview, a wallpaper — and every
 * measurement in the type block is a fraction of this number, so all three are the same picture. Measuring
 * in the bitmap's own pixels made the line breaks depend on the size asked for.
 */
private const val REF_W = 1080

private fun face(ctx: Context, file: String, weight: Int): Typeface =
    Typeface.Builder(ctx.assets, file).setFontVariationSettings("'wght' $weight").build()!!

private class Palette(val top: Int, val bottom: Int, val glow: Int)

private fun palette(m: Mood) = when (m) {
    Mood.CALM -> Palette(0xFF06100F.toInt(), 0xFF102A2B.toInt(), 0xFF9BD9CB.toInt())
    Mood.HOPE -> Palette(0xFF110B0E.toInt(), 0xFF33202C.toInt(), 0xFFEDAA86.toInt())
    Mood.COURAGE -> Palette(0xFF120808.toInt(), 0xFF33120F.toInt(), 0xFFE4604A.toInt())
    Mood.REFLECT -> Palette(0xFF07080D.toInt(), 0xFF191E33.toInt(), 0xFFADB4DA.toInt())
    // amber afternoons, kept in a drawer
    Mood.NOSTALGIA -> Palette(0xFF110A06.toInt(), 0xFF3A2314.toInt(), 0xFFE8B070.toInt())
    // a sky seen from somewhere dark
    Mood.WONDER -> Palette(0xFF070713.toInt(), 0xFF1B1840.toInt(), 0xFF9FB4FF.toInt())
    // wine and rose: someone who is not in the room
    Mood.LONGING -> Palette(0xFF120709.toInt(), 0xFF3A1522.toInt(), 0xFFE58AA0.toInt())
}

/** Where the type sits. Five compositions, so no two walls read the same. */
private enum class Composition { LOWER, CENTER, RAIL, RIGHT, QUIET }

private fun channel(c: Int, shift: Int) = (c shr shift) and 0xFF

private fun mix(a: Int, b: Int, t: Float): Int {
    val k = t.coerceIn(0f, 1f)
    fun m(sh: Int) = (channel(a, sh) * (1 - k) + channel(b, sh) * k).toInt().coerceIn(0, 255)
    return (0xFF shl 24) or (m(16) shl 16) or (m(8) shl 8) or m(0)
}

private fun withAlpha(c: Int, a: Int) = (c and 0x00FFFFFF) or (a.coerceIn(0, 255) shl 24)

private const val WHITE = 0xFFFFFFFF.toInt()

/** Every wall is nudged a few degrees off the mood, so two quotes of one mood are never twins. */
private fun jittered(p: Palette, r: Random): Palette {
    val warm = 0xFFFFE2C4.toInt()
    val cool = 0xFFC9DCFF.toInt()
    val t = r.nextFloat()
    val target = if (r.nextBoolean()) warm else cool
    val amount = .05f + .13f * t
    return Palette(
        mix(p.top, target, amount * .25f),
        mix(p.bottom, target, amount * .5f),
        mix(p.glow, target, amount),
    )
}

private fun tinted(p: Palette, target: Int, amt: Float) =
    Palette(mix(p.top, target, amt * .25f), mix(p.bottom, target, amt * .55f), mix(p.glow, target, amt))

/** The grade is applied to the palette, so the scene is lit in that colour rather than painted over. */
private fun graded(p: Palette, g: Grade): Palette = when (g) {
    Grade.AUTO, Grade.MONO -> p
    Grade.WARM -> tinted(p, 0xFFFFC890.toInt(), .35f)
    Grade.COOL -> tinted(p, 0xFF9CC4FF.toInt(), .35f)
    Grade.ROSE -> tinted(p, 0xFFFF9DB5.toInt(), .38f)
    Grade.SEPIA -> tinted(p, 0xFFD9A066.toInt(), .5f)
    Grade.MIDNIGHT -> tinted(
        Palette(mix(p.top, 0xFF000000.toInt(), .3f), mix(p.bottom, 0xFF000000.toInt(), .25f), p.glow),
        0xFF5B6CFF.toInt(), .4f,
    )
}

/** Mono, sepia, faded and film also work on the finished picture. */
private fun finalMatrix(g: Grade, memory: Memory): ColorMatrix? {
    var m: ColorMatrix? = null
    fun add(n: ColorMatrix) {
        val cur = m
        if (cur == null) m = n else cur.postConcat(n)
    }
    when (g) {
        Grade.MONO -> {
            add(ColorMatrix().apply { setSaturation(0f) })
            add(ColorMatrix(floatArrayOf(1.08f, 0f, 0f, 0f, -6f, 0f, 1.08f, 0f, 0f, -6f, 0f, 0f, 1.08f, 0f, -6f, 0f, 0f, 0f, 1f, 0f)))
        }
        Grade.SEPIA -> add(ColorMatrix().apply { setSaturation(.45f) })
        else -> {}
    }
    when (memory) {
        Memory.FADED -> {
            add(ColorMatrix().apply { setSaturation(.7f) })
            add(ColorMatrix(floatArrayOf(.9f, 0f, 0f, 0f, 16f, 0f, .9f, 0f, 0f, 16f, 0f, 0f, .9f, 0f, 16f, 0f, 0f, 0f, 1f, 0f)))
        }
        Memory.FILM -> add(ColorMatrix(floatArrayOf(1.05f, 0f, 0f, 0f, 4f, 0f, 1f, 0f, 0f, 0f, 0f, 0f, .93f, 0f, 0f, 0f, 0f, 0f, 1f, 0f)))
        else -> {}
    }
    return m
}

/** A blurred field: draw shapes on a full-size layer, then downscale and back up. Cheap and filmic. */
private fun soft(w: Int, h: Int, down: Int, block: (Canvas) -> Unit): Bitmap {
    val full = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    block(Canvas(full))
    val sw = max(1, w / down)
    val sh = max(1, h / down)
    val small = Bitmap.createScaledBitmap(full, sw, sh, true)
    val out = Bitmap.createScaledBitmap(small, w, h, true)
    if (full !== out) full.recycle()
    if (small !== out && small !== full) small.recycle()
    return out
}

/** A round glow of any colour. */
private fun cblob(lc: Canvas, lp: Paint, x: Float, y: Float, rad: Float, col: Int, a: Int, edge: Float = .5f) {
    val e = edge.coerceIn(.02f, .98f)
    lp.shader = RadialGradient(
        x, y, rad,
        intArrayOf(withAlpha(col, a), withAlpha(col, a / 3), withAlpha(col, 0)),
        floatArrayOf(0f, e, 1f),
        Shader.TileMode.CLAMP,
    )
    lc.drawCircle(x, y, rad, lp)
    lp.shader = null
}

/** An out-of-focus lamp: a disc with a slightly brighter rim, the way a real lens renders one. */
private fun disc(lc: Canvas, lp: Paint, x: Float, y: Float, rad: Float, col: Int, a: Int) {
    lp.shader = RadialGradient(
        x, y, rad,
        intArrayOf(withAlpha(col, a * 7 / 10), withAlpha(col, a), withAlpha(col, 0)),
        floatArrayOf(0f, .82f, 1f),
        Shader.TileMode.CLAMP,
    )
    lc.drawCircle(x, y, rad, lp)
    lp.shader = null
}

/** Bloom and double exposure: a blurred copy of the picture laid back over itself. */
private fun ghost(c: Canvas, src: Bitmap, down: Int, flipX: Boolean, flipY: Boolean, a: Int, screen: Boolean) {
    val small = Bitmap.createScaledBitmap(src, max(1, src.width / down), max(1, src.height / down), true)
    val gp = Paint(Paint.FILTER_BITMAP_FLAG)
    gp.alpha = a
    if (screen) gp.xfermode = PorterDuffXfermode(PorterDuff.Mode.SCREEN)
    c.save()
    c.scale(if (flipX) -1f else 1f, if (flipY) -1f else 1f, src.width / 2f, src.height / 2f)
    c.drawBitmap(small, null, RectF(0f, 0f, src.width.toFloat(), src.height.toFloat()), gp)
    c.restore()
    small.recycle()
}

private fun hashOf(s: Spec) = (s.text.hashCode() * 31 + s.seed) and 0x7fffffff

private fun memoryOf(s: Spec, h: Int): Memory {
    if (s.memory != Memory.AUTO) return s.memory
    val pool = when (s.mood) {
        Mood.NOSTALGIA -> listOf(Memory.FILM, Memory.FADED, Memory.DREAM)
        Mood.LONGING -> listOf(Memory.DREAM, Memory.ECHO, Memory.FADED)
        Mood.WONDER -> listOf(Memory.DREAM, Memory.DOUBLE, Memory.CLEAN)
        Mood.REFLECT -> listOf(Memory.ECHO, Memory.FADED, Memory.CLEAN, Memory.DOUBLE)
        Mood.CALM -> listOf(Memory.FADED, Memory.DREAM, Memory.CLEAN)
        Mood.HOPE -> listOf(Memory.DREAM, Memory.FILM, Memory.CLEAN)
        Mood.COURAGE -> listOf(Memory.CLEAN, Memory.FILM, Memory.CLEAN)
    }
    return pool[(h / 7) % pool.size]
}

private fun voiceOf(s: Spec, h: Int): Voice {
    if (s.voice != Voice.AUTO) return s.voice
    return when (s.mood) {
        Mood.NOSTALGIA, Mood.LONGING -> if (h % 3 == 0) Voice.WHISPER else Voice.ITALIC
        Mood.REFLECT -> if (h % 4 == 0) Voice.WHISPER else Voice.SERIF
        Mood.COURAGE -> if (s.text.length < 40 && h % 2 == 0) Voice.SANS else Voice.SERIF
        else -> Voice.SERIF
    }
}

/** The small line above the rule: where a thought was had. Chosen from the quote, so it is stable. */
private fun phrase(m: Mood, h: Int): String {
    val p = when (m) {
        Mood.CALM -> listOf("A quiet hour", "Before the noise", "Still water", "Sunday, slowly")
        Mood.HOPE -> listOf("First light", "Something begins", "The morning after", "Almost here")
        Mood.COURAGE -> listOf("Note to self", "What you carry", "At the edge", "One more step")
        Mood.REFLECT -> listOf("A thought at 2 am", "Half remembered", "Turned over again", "Late, thinking")
        Mood.NOSTALGIA -> listOf("Summer, remembered", "The long evening", "A room you knew", "Kept in a drawer")
        Mood.WONDER -> listOf("Under another sky", "Far and close", "When you looked up", "Night, open")
        Mood.LONGING -> listOf("The ones not here", "Unsent", "Somewhere else", "Still you")
    }
    return p[(h / 11) % p.size]
}

/**
 * A quote poster. A field of light, a breath of grain, one line of type, and a way of being
 * remembered: film, fade, dream, echo or double exposure. Eighteen scenes, seven moods, five
 * compositions, four voices. Deterministic, so a wall never changes under you.
 */
fun render(ctx: Context, s: Spec, w: Int, h: Int): Bitmap {
    val art = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    var c = Canvas(art)
    val h0 = hashOf(s)
    val r = Random(s.text.hashCode() * 31 + s.seed)
    // A second stream for everything added after v1.7, so the original scenes keep their own sequence.
    val rs = Random(s.text.hashCode() * 17 + s.seed * 131 + 7)
    val memory = memoryOf(s, h0)
    val pal = graded(jittered(palette(s.mood), r), s.grade)
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    val wf = w.toFloat()
    val hf = h.toFloat()

    // Geometry two passes agree on: a vanishing point, a warm or cool side for the far light.
    val pvx = wf * (.5f + .1f * (rs.nextFloat() - .5f))
    val pvy = hf * (.40f + .05f * rs.nextFloat())
    val warmSide = rs.nextBoolean()

    // Ground: a slow diagonal wash, never flat.
    p.shader = LinearGradient(0f, 0f, wf * .4f, hf, pal.top, pal.bottom, Shader.TileMode.CLAMP)
    c.drawRect(0f, 0f, wf, hf, p)
    p.shader = null

    fun alphaOf(a: Int) = withAlpha(pal.glow, a)
    fun darkOf(a: Int) = withAlpha(pal.top, a)

    val down = when (s.texture) { Texture.SOFT -> 9; Texture.HAZE -> 7; Texture.GRAIN -> 5; Texture.STOIC -> 4 }

    // Far light: one very soft, off-colour glow behind everything. Colour separation is most of what
    // reads as depth: the nearer field is the mood, the far one leans warm or cool.
    val accent = mix(pal.glow, if (warmSide) 0xFFFF9A6A.toInt() else 0xFF6A9CFF.toInt(), .6f)
    val far = soft(w, h, down * 2) { lc ->
        val fp = Paint(Paint.ANTI_ALIAS_FLAG)
        cblob(lc, fp, wf * (if (warmSide) .1f else .9f), hf * .78f, wf * 1.0f, accent, 38, .45f)
        cblob(lc, fp, wf * (if (warmSide) .95f else .05f), hf * .12f, wf * .8f, pal.glow, 26, .5f)
    }
    c.drawBitmap(far, 0f, 0f, p)
    far.recycle()

    // The abstract field. Each form is a different way light behaves in memory.
    val layer = soft(w, h, down) { lc ->
        val lp = Paint(Paint.ANTI_ALIAS_FLAG)
        fun blob(x: Float, y: Float, rad: Float, a: Int, edge: Float = .5f) = cblob(lc, lp, x, y, rad, pal.glow, a, edge)

        when (s.pattern) {
            // water remembered, not water drawn
            Pattern.WAVES -> repeat(6 + r.nextInt(4)) { i ->
                val y = hf * (.24f + i * .065f + r.nextFloat() * .02f)
                val ry = hf * (.008f + .022f * r.nextFloat())
                lp.color = alphaOf(12 + r.nextInt(16))
                lc.drawOval(wf * -.1f, y - ry, wf * 1.1f, y + ry, lp)
            }
            // something receding
            Pattern.DEPTH -> {
                val cx = wf * (.5f + .12f * (r.nextFloat() - .5f))
                val cy = hf * (.3f + .08f * r.nextFloat())
                lp.style = Paint.Style.STROKE
                lp.strokeWidth = wf * .006f
                for (i in 1..4 + r.nextInt(3)) {
                    lp.color = alphaOf(24 - i * 3)
                    lc.drawCircle(cx, cy, wf * .085f * i, lp)
                }
                lp.style = Paint.Style.FILL
                blob(cx, cy, wf * .55f, 34, .55f)
            }
            // dust in a sunbeam
            Pattern.BOKEH -> {
                val tilt = r.nextFloat() * .3f
                repeat(18 + r.nextInt(16)) { i ->
                    val t = i / 26f
                    val x = (wf * (.1f + .85f * r.nextFloat() + tilt * t)) % wf
                    val y = hf * (.05f + .6f * r.nextFloat())
                    val rad = wf * (.008f + .045f * r.nextFloat() * r.nextFloat())
                    lp.color = alphaOf(20 + r.nextInt(60))
                    lc.drawCircle(x, y, rad, lp)
                }
            }
            // a horizon you half remember
            Pattern.HORIZON -> {
                val y = hf * (.38f + .12f * r.nextFloat())
                blob(wf * .5f, y, wf * 1.0f, 80, .65f)
                lp.shader = LinearGradient(
                    0f, y, 0f, hf,
                    intArrayOf(0x00000000, darkOf(150), darkOf(230)),
                    floatArrayOf(0f, .5f, 1f),
                    Shader.TileMode.CLAMP,
                )
                lc.drawRect(0f, y, wf, hf, lp)
                lp.shader = null
            }
            // light through a curtain
            Pattern.AURORA -> {
                lp.shader = LinearGradient(
                    0f, 0f, wf * .85f, hf * .75f,
                    intArrayOf(alphaOf(46), alphaOf(8), 0x00000000),
                    floatArrayOf(0f, .5f, 1f),
                    Shader.TileMode.CLAMP,
                )
                lc.drawRect(0f, 0f, wf, hf * .85f, lp)
                lp.shader = LinearGradient(
                    wf, hf * .1f, wf * .2f, hf * .8f,
                    intArrayOf(0x00000000, alphaOf(22), 0x00000000),
                    floatArrayOf(0f, .5f, 1f),
                    Shader.TileMode.CLAMP,
                )
                lc.drawRect(0f, 0f, wf, hf * .85f, lp)
                lp.shader = null
            }
            // massing shapes, softened to almost nothing
            Pattern.PEAKS -> repeat(3) { i ->
                val base = hf * (.52f + i * .12f)
                val path = Path().apply {
                    moveTo(-wf * .1f, base)
                    for (k in 1..5) lineTo(wf * k / 5f, base - hf * (.02f + .05f * r.nextFloat()))
                    lineTo(wf * 1.1f, hf)
                    lineTo(-wf * .1f, hf)
                    close()
                }
                lp.color = darkOf(60 + i * 30)
                lc.drawPath(path, lp)
            }
            // the moon, remembered wrong: glow only; the disc is drawn sharp later
            Pattern.ECLIPSE -> blob(wf * .5f, hf * .3f, wf * .92f, 86, .4f)
            // long diagonal streaks: silk held up to a window
            Pattern.SILK -> repeat(4 + r.nextInt(3)) { i ->
                lc.save()
                lc.rotate(-24f + 10f * r.nextFloat(), wf * .5f, hf * .5f)
                val y = hf * (.1f + .17f * i + .05f * r.nextFloat())
                lp.color = alphaOf(9 + r.nextInt(14))
                lc.drawRect(-wf * .4f, y, wf * 1.4f, y + hf * (.03f + .05f * r.nextFloat()), lp)
                lc.restore()
            }
            // one huge bloom bleeding in from a corner
            Pattern.BLOOM -> {
                val cx = wf * (if (r.nextBoolean()) .08f else .92f)
                val cy = hf * (.06f + .1f * r.nextFloat())
                blob(cx, cy, wf * 1.25f, 74, .32f)
                blob(cx, cy, wf * .55f, 46, .7f)
            }
            // ash: soft layers settling at the bottom
            Pattern.ASH -> {
                blob(wf * (.25f + .5f * r.nextFloat()), hf * .18f, wf * .95f, 52, .5f)
                repeat(4) { i ->
                    val y = hf * (.5f + i * .11f)
                    lp.color = darkOf(50 + i * 34)
                    lc.drawOval(-wf * .2f, y - hf * .12f, wf * 1.2f, y + hf * .16f, lp)
                }
            }
            // a city at night, seen without your glasses
            Pattern.LANTERNS -> {
                blob(wf * .5f, hf * .62f, wf * 1.0f, 34, .55f)
                repeat(16 + rs.nextInt(10)) {
                    val x = wf * (.05f + .9f * rs.nextFloat())
                    val y = hf * (.42f + .3f * rs.nextFloat())
                    val rad = wf * (.05f + .09f * rs.nextFloat() * rs.nextFloat())
                    val col = mix(pal.glow, if (rs.nextInt(3) == 0) 0xFFFFB45A.toInt() else 0xFFFFE2B8.toInt(), .45f)
                    disc(lc, lp, x, y, rad, col, 40 + rs.nextInt(70))
                }
            }
            // a bus window in the rain: the street is only colour
            Pattern.RAIN -> {
                blob(wf * .5f, hf * .55f, wf * 1.1f, 30, .5f)
                val tones = intArrayOf(0xFF6AA8FF.toInt(), 0xFFFF8A5C.toInt(), 0xFFFFE0A0.toInt(), 0xFF8CF0D0.toInt())
                repeat(10) {
                    val col = mix(pal.glow, tones[rs.nextInt(tones.size)], .55f)
                    disc(lc, lp, wf * rs.nextFloat(), hf * (.3f + .5f * rs.nextFloat()), wf * (.05f + .09f * rs.nextFloat()), col, 30 + rs.nextInt(40))
                }
            }
            // ridge behind ridge, each paler and further than the last
            Pattern.FOG -> {
                blob(wf * .5f, hf * .3f, wf * .9f, 40, .45f)
                for (i in 0..3) {
                    val base = hf * (.40f + i * .12f)
                    val path = Path().apply {
                        moveTo(-wf * .1f, hf)
                        lineTo(-wf * .1f, base + hf * .02f * r.nextFloat())
                        for (k in 1..4) {
                            val x1 = wf * (-.1f + 1.2f * (k - .5f) / 4f)
                            val x2 = wf * (-.1f + 1.2f * k / 4f)
                            quadTo(x1, base - hf * (.015f + .05f * rs.nextFloat()), x2, base + hf * .02f * rs.nextFloat() - hf * .01f)
                        }
                        lineTo(wf * 1.1f, hf)
                        close()
                    }
                    lp.color = darkOf(70 + i * 45)
                    lc.drawPath(path, lp)
                    lp.shader = LinearGradient(
                        0f, base - hf * .12f, 0f, base + hf * .03f,
                        intArrayOf(withAlpha(pal.glow, 0), withAlpha(pal.glow, 26), withAlpha(pal.glow, 0)),
                        floatArrayOf(0f, .7f, 1f), Shader.TileMode.CLAMP,
                    )
                    lc.drawRect(0f, base - hf * .12f, wf, base + hf * .03f, lp)
                    lp.shader = null
                }
            }
            // a sky far from any street
            Pattern.STARS -> {
                blob(wf * .3f, hf * .25f, wf * .8f, 34, .5f)
                cblob(lc, lp, wf * .75f, hf * .4f, wf * .7f, mix(pal.glow, 0xFFFF8AD0.toInt(), .5f), 22, .5f)
                lc.save()
                lc.rotate(-28f, wf * .5f, hf * .4f)
                lp.color = alphaOf(12)
                lc.drawOval(-wf * .3f, hf * .28f, wf * 1.3f, hf * .38f, lp)
                lc.restore()
            }
            // a film light-leak: the edge of the roll, burnt orange
            Pattern.LEAK -> {
                val left = rs.nextBoolean()
                val ex = if (left) -wf * .05f else wf * 1.05f
                cblob(lc, lp, ex, hf * (.25f + .3f * rs.nextFloat()), wf * 1.1f, 0xFFFF7A3C.toInt(), 80, .35f)
                cblob(lc, lp, ex, hf * (.55f + .3f * rs.nextFloat()), wf * .9f, 0xFFFF4D7D.toInt(), 56, .4f)
                blob(wf * .5f, -hf * .05f, wf * .8f, 30, .5f)
                lp.shader = LinearGradient(
                    if (left) 0f else wf, 0f, wf * .5f, 0f,
                    intArrayOf(withAlpha(0xFFFFB27A.toInt(), 50), withAlpha(0xFFFFB27A.toInt(), 0)),
                    null, Shader.TileMode.CLAMP,
                )
                lc.drawRect(0f, 0f, wf, hf, lp)
                lp.shader = null
            }
            // heat low in the frame, smoke above it
            Pattern.EMBERS -> {
                cblob(lc, lp, wf * (.35f + .3f * rs.nextFloat()), hf * 1.02f, wf * 1.1f, mix(pal.glow, 0xFFFF6A2A.toInt(), .5f), 90, .4f)
                repeat(3) { i ->
                    lp.color = darkOf(40 + i * 20)
                    val y = hf * (.28f + i * .1f)
                    lc.drawOval(-wf * .2f, y - hf * .08f, wf * 1.2f, y + hf * .1f, lp)
                }
            }
            // the road home, one-point perspective
            Pattern.PATH -> {
                blob(pvx, pvy, wf * .9f, 80, .5f)
                lp.color = darkOf(110)
                lc.drawRect(0f, pvy, wf, hf, lp)
                val road = Path().apply {
                    moveTo(pvx - wf * .012f, pvy)
                    lineTo(pvx + wf * .012f, pvy)
                    lineTo(wf * 1.05f, hf)
                    lineTo(-wf * .05f, hf)
                    close()
                }
                lp.shader = LinearGradient(
                    0f, pvy, 0f, hf,
                    intArrayOf(alphaOf(46), darkOf(90), darkOf(190)),
                    floatArrayOf(0f, .35f, 1f), Shader.TileMode.CLAMP,
                )
                lc.drawPath(road, lp)
                lp.shader = null
            }
            // a photograph in a drawer: only its light is blurred here
            Pattern.POLAROID -> blob(wf * .5f, hf * .3f, wf * .9f, 28, .5f)
        }
    }
    c.drawBitmap(layer, 0f, 0f, p)
    layer.recycle()

    // Sharp pass: the things that stay in focus.
    when (s.pattern) {
        Pattern.ECLIPSE -> {
            val cx = wf * .5f
            val cy = hf * .3f
            val rad = wf * .25f
            p.color = darkOf(250)
            c.drawCircle(cx, cy, rad, p)
            p.style = Paint.Style.STROKE
            p.strokeWidth = wf * .0025f
            p.color = alphaOf(70)
            c.drawCircle(cx, cy, rad, p)
            p.style = Paint.Style.FILL
        }
        Pattern.STARS -> {
            val starCol = mix(WHITE, pal.glow, .25f)
            repeat(150 + rs.nextInt(80)) {
                val u = rs.nextFloat()
                val y = hf * .78f * (u * u * .5f + u * .5f)
                p.color = withAlpha(starCol, 50 + rs.nextInt(180))
                c.drawCircle(wf * rs.nextFloat(), y, wf * (.0007f + .0018f * rs.nextFloat() * rs.nextFloat()), p)
            }
            p.strokeWidth = wf * .0012f
            repeat(6) {
                val x = wf * (.1f + .8f * rs.nextFloat())
                val y = hf * (.06f + .5f * rs.nextFloat())
                val len = wf * (.02f + .015f * rs.nextFloat())
                p.style = Paint.Style.STROKE
                p.color = withAlpha(starCol, 90)
                c.drawLine(x - len, y, x + len, y, p)
                c.drawLine(x, y - len, x, y + len, p)
                p.style = Paint.Style.FILL
                p.color = withAlpha(WHITE, 220)
                c.drawCircle(x, y, wf * .0022f, p)
            }
        }
        Pattern.RAIN -> {
            repeat(70) {
                val x = wf * rs.nextFloat()
                val y = hf * (.1f + .85f * rs.nextFloat())
                val rw = wf * (.005f + .014f * rs.nextFloat() * rs.nextFloat())
                val rh = rw * (1.2f + .8f * rs.nextFloat())
                p.style = Paint.Style.FILL
                p.color = withAlpha(pal.glow, 14)
                c.drawOval(x - rw, y - rh, x + rw, y + rh, p)
                p.color = withAlpha(WHITE, 70)
                c.drawOval(x - rw * .55f, y - rh * .7f, x - rw * .05f, y - rh * .2f, p)
                p.style = Paint.Style.STROKE
                p.strokeWidth = wf * .0016f
                p.color = darkOf(60)
                c.drawOval(x - rw, y - rh, x + rw, y + rh, p)
            }
            p.style = Paint.Style.STROKE
            p.strokeWidth = wf * .002f
            repeat(10) {
                val x = wf * rs.nextFloat()
                val y0 = hf * (.1f + .5f * rs.nextFloat())
                p.color = withAlpha(pal.glow, 18)
                c.drawLine(x, y0, x + wf * .004f, y0 + hf * (.08f + .2f * rs.nextFloat()), p)
            }
            p.style = Paint.Style.FILL
        }
        Pattern.LANTERNS -> repeat(9) {
            val x = wf * rs.nextFloat()
            val y = hf * (.5f + .3f * rs.nextFloat())
            val rad = wf * (.035f + .07f * rs.nextFloat())
            val col = mix(pal.glow, 0xFFFFD9A0.toInt(), .5f)
            p.style = Paint.Style.FILL
            p.color = withAlpha(col, 14)
            c.drawCircle(x, y, rad, p)
            p.style = Paint.Style.STROKE
            p.strokeWidth = wf * .002f
            p.color = withAlpha(col, 46)
            c.drawCircle(x, y, rad, p)
            p.style = Paint.Style.FILL
        }
        Pattern.EMBERS -> {
            val wind = (rs.nextFloat() - .3f) * wf * .12f
            val col = mix(0xFFFFC27A.toInt(), pal.glow, .35f)
            repeat(60) {
                val u = rs.nextFloat()
                val y = hf * (1f - u * u * .9f)
                val x = wf * rs.nextFloat() + wind * (1f - y / hf)
                val rad = wf * (.0009f + .0028f * rs.nextFloat() * rs.nextFloat())
                p.style = Paint.Style.FILL
                p.color = withAlpha(col, 90 + rs.nextInt(150))
                c.drawCircle(x, y, rad, p)
                p.style = Paint.Style.STROKE
                p.strokeWidth = rad * .9f
                p.color = withAlpha(col, 40)
                c.drawLine(x, y, x - wind * .25f, y + hf * .02f * (1f + rs.nextFloat()), p)
            }
            p.style = Paint.Style.FILL
        }
        Pattern.PATH -> {
            val depth = hf - pvy
            val ink = mix(0xFFF7F3EC.toInt(), pal.glow, .25f)
            // dashes down the middle, longer and wider as they come toward you
            for (i in 0..10) {
                val t0 = Math.pow(i / 11.0, 2.2).toFloat()
                val t1 = Math.pow((i + .55) / 11.0, 2.2).toFloat()
                val y0 = pvy + depth * t0
                val y1 = pvy + depth * t1
                val x0 = pvx + (wf * .5f - pvx) * t0
                val x1 = pvx + (wf * .5f - pvx) * t1
                val hw0 = wf * .0015f + t0 * wf * .012f
                val hw1 = wf * .0015f + t1 * wf * .012f
                val dash = Path().apply {
                    moveTo(x0 - hw0, y0); lineTo(x0 + hw0, y0); lineTo(x1 + hw1, y1); lineTo(x1 - hw1, y1); close()
                }
                p.color = withAlpha(ink, 20 + (70 * t1).toInt())
                c.drawPath(dash, p)
            }
            // lamps along both sides, each with its own small halo
            val ts = floatArrayOf(.07f, .16f, .3f, .5f, .78f)
            for (side in intArrayOf(-1, 1)) {
                for (t in ts) {
                    val y = pvy + depth * t
                    val edge = pvx + (if (side < 0) -wf * .05f - pvx else wf * 1.05f - pvx) * t
                    val x = edge + side * wf * .035f * t
                    val top = y - hf * .16f * t - hf * .006f
                    p.style = Paint.Style.STROKE
                    p.strokeWidth = wf * (.0008f + .0016f * t)
                    p.color = withAlpha(ink, 36)
                    c.drawLine(x, y, x, top, p)
                    p.style = Paint.Style.FILL
                    cblob(c, p, x, top, wf * (.012f + .05f * t), mix(pal.glow, 0xFFFFE2B8.toInt(), .5f), 120, .35f)
                    p.color = withAlpha(WHITE, 200)
                    c.drawCircle(x, top, wf * (.0015f + .003f * t), p)
                }
            }
        }
        Pattern.POLAROID -> {
            val cw = wf * .62f
            val ch = cw * 1.1f
            val cx = wf * .5f + wf * .01f * (rs.nextFloat() - .5f)
            val cy = hf * .19f + ch / 2f
            val tilt = (rs.nextFloat() - .5f) * 7f
            val card = RectF(cx - cw / 2f, cy - ch / 2f, cx + cw / 2f, cy + ch / 2f)
            val side = cw * .07f
            val photo = RectF(card.left + side, card.top + side, card.right - side, card.bottom - cw * .22f)
            c.save()
            c.rotate(tilt, cx, cy)
            p.color = mix(0xFFE9E0CE.toInt(), pal.glow, .08f)
            p.setShadowLayer(wf * .035f, 0f, wf * .012f, 0x99000000.toInt())
            c.drawRoundRect(card, wf * .006f, wf * .006f, p)
            p.clearShadowLayer()
            c.save()
            c.clipRect(photo)
            p.shader = LinearGradient(
                0f, photo.top, 0f, photo.bottom,
                mix(pal.bottom, pal.glow, .5f), mix(pal.top, pal.bottom, .3f), Shader.TileMode.CLAMP,
            )
            c.drawRect(photo, p)
            p.shader = null
            cblob(c, p, photo.centerX() + photo.width() * .15f, photo.top + photo.height() * .42f, photo.width() * .6f, mix(pal.glow, 0xFFFFE6C0.toInt(), .5f), 170, .35f)
            for (i in 0..1) {
                val base = photo.top + photo.height() * (.62f + i * .14f)
                val hill = Path().apply {
                    moveTo(photo.left - 4f, photo.bottom + 4f)
                    lineTo(photo.left - 4f, base)
                    quadTo(photo.left + photo.width() * (.3f + .2f * rs.nextFloat()), base - photo.height() * (.08f + .05f * rs.nextFloat()), photo.right + 4f, base + photo.height() * .02f)
                    lineTo(photo.right + 4f, photo.bottom + 4f)
                    close()
                }
                p.color = darkOf(150 + i * 70)
                c.drawPath(hill, p)
            }
            p.shader = RadialGradient(
                photo.centerX(), photo.centerY(), photo.height() * .7f,
                intArrayOf(0x00000000, 0x00000000, 0x88000000.toInt()), floatArrayOf(0f, .55f, 1f), Shader.TileMode.CLAMP,
            )
            c.drawRect(photo, p)
            p.shader = null
            c.restore()
            p.shader = LinearGradient(
                card.left, card.top, card.right, card.bottom,
                intArrayOf(withAlpha(WHITE, 26), withAlpha(WHITE, 0)), null, Shader.TileMode.CLAMP,
            )
            c.drawRoundRect(card, wf * .006f, wf * .006f, p)
            p.shader = null
            // a strip of tape holding it to the wall
            c.save()
            c.rotate(-5f + 10f * rs.nextFloat(), cx, card.top)
            p.color = withAlpha(0xFFE8DCC0.toInt(), 150)
            c.drawRect(cx - wf * .07f, card.top - wf * .025f, cx + wf * .07f, card.top + wf * .02f, p)
            c.restore()
            c.restore()
        }
        else -> {}
    }

    // Atmosphere: air has a colour, and it thickens with distance.
    p.shader = LinearGradient(
        0f, hf * .5f, 0f, hf * .95f,
        intArrayOf(withAlpha(pal.glow, 0), withAlpha(pal.glow, 22), withAlpha(pal.glow, 0)),
        floatArrayOf(0f, .5f, 1f), Shader.TileMode.CLAMP,
    )
    c.drawRect(0f, hf * .5f, wf, hf * .95f, p)
    p.shader = null

    // Shafts of light, only where light is the subject.
    if (s.pattern == Pattern.BLOOM || s.pattern == Pattern.HORIZON || s.pattern == Pattern.FOG || s.pattern == Pattern.LEAK) {
        val ox = wf * (.2f + .6f * rs.nextFloat())
        p.xfermode = PorterDuffXfermode(PorterDuff.Mode.SCREEN)
        for (i in 0..4) {
            c.save()
            c.translate(ox, -hf * .05f)
            c.rotate(-28f + i * 14f + 6f * (rs.nextFloat() - .5f))
            p.shader = LinearGradient(0f, 0f, 0f, hf * 1.1f, withAlpha(pal.glow, 26), withAlpha(pal.glow, 0), Shader.TileMode.CLAMP)
            val bw = wf * (.03f + .05f * rs.nextFloat())
            val beam = Path().apply { moveTo(0f, 0f); lineTo(-bw, hf * 1.1f); lineTo(bw, hf * 1.1f); close() }
            c.drawPath(beam, p)
            c.restore()
        }
        p.shader = null
        p.xfermode = null
    }

    // One small unblurred spark: the thing that stays in focus.
    val sparkX = wf * (.22f + .56f * r.nextFloat())
    val sparkY = hf * (.18f + .16f * r.nextFloat())
    p.shader = RadialGradient(
        sparkX, sparkY, wf * (.1f + .08f * r.nextFloat()),
        intArrayOf(alphaOf(70), alphaOf(18), 0x00000000),
        floatArrayOf(0f, .45f, 1f),
        Shader.TileMode.CLAMP,
    )
    c.drawCircle(sparkX, sparkY, wf * .18f, p)
    p.shader = null

    // Near dust and two big out-of-focus shapes close to the lens: the foreground that makes the rest far away.
    val moteCol = mix(pal.glow, WHITE, .4f)
    repeat(if (s.pattern == Pattern.STARS || s.pattern == Pattern.EMBERS) 20 else 55) {
        val u = rs.nextFloat()
        p.color = withAlpha(moteCol, 25 + rs.nextInt(95))
        c.drawCircle(wf * rs.nextFloat(), hf * Math.pow(rs.nextDouble(), .8).toFloat() * (.6f + .4f * u), wf * (.0014f + .0045f * rs.nextFloat() * rs.nextFloat()), p)
    }
    repeat(2) {
        val edgeX = if (rs.nextBoolean()) wf * (-.02f + .12f * rs.nextFloat()) else wf * (.9f + .12f * rs.nextFloat())
        cblob(c, p, edgeX, hf * (.55f + .4f * rs.nextFloat()), wf * (.14f + .1f * rs.nextFloat()), pal.glow, 18, .6f)
    }

    // Split tone: warm light, cool shadow.
    p.shader = LinearGradient(
        0f, 0f, wf, hf,
        intArrayOf(alphaOf(20), 0x00000000, withAlpha(pal.glow, 14)),
        floatArrayOf(0f, .55f, 1f),
        Shader.TileMode.CLAMP,
    )
    c.drawRect(0f, 0f, wf, hf, p)
    p.shader = null

    // Vignette
    p.shader = RadialGradient(
        wf * .5f, hf * .42f, hf * .82f,
        intArrayOf(0x00000000, 0x00000000, 0x99000000.toInt()),
        floatArrayOf(0f, .5f, 1f),
        Shader.TileMode.CLAMP,
    )
    c.drawRect(0f, 0f, wf, hf, p)

    // Top scrim: keeps the clock legible.
    p.shader = LinearGradient(0f, 0f, 0f, hf * .18f, 0x70000000, 0x00000000, Shader.TileMode.CLAMP)
    c.drawRect(0f, 0f, wf, hf * .18f, p)
    p.shader = null

    // --- How it is remembered ---
    when (memory) {
        Memory.DREAM -> {                      // halation: the bright parts leak into the dark
            ghost(c, art, 10, false, false, 95, true)
            ghost(c, art, 22, false, false, 60, true)
        }
        Memory.DOUBLE -> ghost(c, art, 9, true, true, 70, true)   // a second exposure, upside down
        Memory.FADED -> {                      // blacks lifted, like a print left in a window
            p.color = withAlpha(mix(pal.glow, 0xFF808080.toInt(), .6f), 34)
            c.drawRect(0f, 0f, wf, hf, p)
        }
        else -> {}
    }

    // Grain
    val strength = when (s.texture) { Texture.GRAIN -> 24; Texture.STOIC -> 17; Texture.HAZE -> 11; Texture.SOFT -> 7 } +
        (if (memory == Memory.FILM) 8 else 0)
    val noise = IntArray(256 * 256) { val v = r.nextInt(256); Color.argb(strength, v, v, v) }
    p.shader = BitmapShader(
        Bitmap.createBitmap(noise, 256, 256, Bitmap.Config.ARGB_8888),
        Shader.TileMode.REPEAT,
        Shader.TileMode.REPEAT,
    )
    c.drawPaint(p)
    p.shader = null

    if (memory == Memory.FILM) {               // the edge of the roll, dust, a scratch or two
        val leftEdge = rs.nextBoolean()
        val orange = 0xFFFF8A4A.toInt()
        p.shader = LinearGradient(
            if (leftEdge) 0f else wf, 0f, if (leftEdge) wf * .28f else wf * .72f, 0f,
            intArrayOf(withAlpha(orange, 70), withAlpha(orange, 0)), null, Shader.TileMode.CLAMP,
        )
        c.drawRect(0f, 0f, wf, hf, p)
        p.shader = null
        repeat(14) {
            p.color = withAlpha(WHITE, 40 + rs.nextInt(80))
            c.drawCircle(wf * rs.nextFloat(), hf * rs.nextFloat(), wf * (.0008f + .0014f * rs.nextFloat()), p)
        }
        p.strokeWidth = wf * .0008f
        repeat(2) {
            val x = wf * rs.nextFloat()
            p.color = withAlpha(WHITE, 20)
            c.drawLine(x, 0f, x + wf * .003f, hf, p)
        }
    }

    // Grade the finished picture (mono, sepia, faded, film), then set the type on top of it.
    var bmp = art
    val matrix = finalMatrix(s.grade, memory)
    if (matrix != null) {
        val g = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val gp = Paint()
        gp.colorFilter = ColorMatrixColorFilter(matrix)
        Canvas(g).drawBitmap(art, 0f, 0f, gp)
        art.recycle()
        bmp = g
    }
    c = Canvas(bmp)

    val paper = 0xFFF7F3EC.toInt()

    // Frame
    val frame = if (s.frame != Frame.AUTO) s.frame else if (h0 % 6 == 0) Frame.HAIRLINE else Frame.NONE
    val fi = wf * .04f
    when (frame) {
        Frame.HAIRLINE -> {
            p.style = Paint.Style.STROKE
            p.strokeWidth = wf * .0016f
            p.color = withAlpha(paper, 54)
            c.drawRect(fi, fi, wf - fi, hf - fi, p)
            p.style = Paint.Style.FILL
        }
        Frame.VIEWFINDER -> {
            p.style = Paint.Style.STROKE
            p.strokeWidth = wf * .0028f
            p.color = withAlpha(paper, 110)
            val k = wf * .06f
            val top = hf * .02f + fi
            val bot = hf - hf * .02f - fi
            for (xs in floatArrayOf(fi, wf - fi)) for (ys in floatArrayOf(top, bot)) {
                val dx = if (xs < wf / 2f) k else -k
                val dy = if (ys < hf / 2f) k else -k
                c.drawLine(xs, ys, xs + dx, ys, p)
                c.drawLine(xs, ys, xs, ys + dy, p)
            }
            c.drawLine(wf / 2f - k * .35f, hf / 2f, wf / 2f + k * .35f, hf / 2f, p)
            c.drawLine(wf / 2f, hf / 2f - k * .35f, wf / 2f, hf / 2f + k * .35f, p)
            p.style = Paint.Style.FILL
        }
        Frame.PAPER -> {
            val bw = wf * .032f
            p.color = mix(0xFFEFE6D2.toInt(), pal.glow, .1f)
            c.drawRect(0f, 0f, wf, bw, p)
            c.drawRect(0f, hf - bw, wf, hf, p)
            c.drawRect(0f, bw, bw, hf - bw, p)
            c.drawRect(wf - bw, bw, wf, hf - bw, p)
            p.style = Paint.Style.STROKE
            p.strokeWidth = wf * .0016f
            p.color = 0x50000000
            c.drawRect(bw, bw, wf - bw, hf - bw, p)
            p.style = Paint.Style.FILL
        }
        else -> {}
    }

    // --- Type: five compositions, four voices, chosen from the quote unless you choose ---
    // 1.9.0 — the type is laid out in a fixed 1080-wide space and the canvas is scaled to the bitmap.
    // It used to be measured in the bitmap's own pixels: a card asks for 540 and the preview for 1080, and
    // `.77f * w` rounds to a different fraction of a pixel at each, so a line that fitted at one size did not
    // fit at the other and the wall re-broke its lines the moment it was opened full screen. Reference space
    // makes the composition identical at every size; `ts` is the only thing that knows the bitmap's size.
    val ts = w.toFloat() / REF_W
    val tw = REF_W
    val th = REF_W * h / w.toFloat()
    val long = s.text.length > 78
    val pick = (s.text.hashCode() * 31 + s.seed).let { (if (it < 0) -it else it) % (if (long) 2 else 3) }
    val chosen = when (s.place) {
        Place.LOWER -> Composition.LOWER
        Place.CENTER -> Composition.CENTER
        Place.RAIL -> Composition.RAIL
        Place.RIGHT -> Composition.RIGHT
        Place.QUIET -> Composition.QUIET
        Place.AUTO -> when (pick) { 0 -> Composition.LOWER; 1 -> Composition.CENTER; else -> Composition.RAIL }
    }
    // The photograph owns the top half of its wall.
    val comp = if (s.pattern == Pattern.POLAROID && s.place != Place.QUIET) Composition.LOWER else chosen

    val voice = voiceOf(s, h0)
    val quoteText = if (voice == Voice.WHISPER) s.text.lowercase() else s.text
    val sans = face(ctx, "sans.ttf", 600)
    val quoteFace: Typeface
    val track: Float
    val sizeK: Float
    val skew: Float
    when (voice) {
        Voice.SANS -> { quoteFace = face(ctx, "sans.ttf", 700); track = -.025f; sizeK = .84f; skew = 0f }
        Voice.ITALIC -> { quoteFace = face(ctx, "quote.ttf", 500); track = -.01f; sizeK = 1f; skew = -.2f }
        Voice.WHISPER -> { quoteFace = face(ctx, "quote.ttf", 500); track = .035f; sizeK = .78f; skew = 0f }
        else -> { quoteFace = face(ctx, "quote.ttf", if (long) 500 else 600); track = -.012f; sizeK = 1f; skew = 0f }
    }

    fun paint(size: Float, color: Int, type: Typeface, tr: Float, sk: Float = 0f) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size
        this.color = color
        typeface = type
        letterSpacing = tr
        textSkewX = sk
        setShadowLayer(size * .5f, 0f, size * .02f, 0x55000000)
    }

    fun layoutOf(tp: TextPaint, str: String, width: Int, leading: Float, align: Layout.Alignment) =
        StaticLayout.Builder.obtain(str, 0, str.length, tp, width)
            .setAlignment(align)
            .setLineSpacing(0f, leading)
            .setIncludePad(false)
            .build()

    val box: Int
    val left: Float
    val maxSize: Float
    val align: Layout.Alignment
    val bottomAnchor: Float
    when (comp) {
        Composition.LOWER -> {
            box = (tw * .77f).toInt(); left = tw * .115f; maxSize = tw * (if (long) .098f else .112f)
            align = Layout.Alignment.ALIGN_NORMAL; bottomAnchor = th * (if (s.pattern == Pattern.POLAROID) .88f else .845f)
        }
        Composition.CENTER -> {
            box = (tw * .8f).toInt(); left = (tw - box) / 2f; maxSize = tw * (if (long) .092f else .104f)
            align = Layout.Alignment.ALIGN_CENTER; bottomAnchor = th * .66f
        }
        Composition.RAIL -> {
            box = (tw * .6f).toInt(); left = tw * .14f; maxSize = tw * .072f
            align = Layout.Alignment.ALIGN_NORMAL; bottomAnchor = th * .80f
        }
        Composition.RIGHT -> {
            box = (tw * .72f).toInt(); left = tw * .885f - box; maxSize = tw * (if (long) .092f else .104f)
            align = Layout.Alignment.ALIGN_OPPOSITE; bottomAnchor = th * .845f
        }
        Composition.QUIET -> {
            box = (tw * .62f).toInt(); left = (tw - box) / 2f; maxSize = tw * .064f
            align = Layout.Alignment.ALIGN_CENTER; bottomAnchor = th * .865f
        }
    }

    var size = maxSize * sizeK
    var quote = layoutOf(paint(size, paper, quoteFace, track, skew), quoteText, box, 1.03f, align)
    val budget = th * when {
        s.pattern == Pattern.POLAROID && comp == Composition.LOWER -> .25f
        comp == Composition.RAIL -> .4f
        comp == Composition.QUIET -> .2f
        else -> .32f
    }
    while (quote.height > budget && size > tw * .03f) {
        size *= .94f
        quote = layoutOf(paint(size, paper, quoteFace, track, skew), quoteText, box, 1.03f, align)
    }

    val authorTp = paint(tw * .0205f, (paper and 0x00FFFFFF) or 0xA0000000.toInt(), sans, .34f)
    val author = layoutOf(authorTp, s.author.uppercase(), box, 1.2f, align)
    val kickerText = s.note.ifBlank { if (comp == Composition.LOWER) "" else phrase(s.mood, h0) }
    val kickerTp = paint(tw * .0135f, (paper and 0x00FFFFFF) or 0x66000000.toInt(), sans, .42f)
    val kicker = if (kickerText.isBlank()) null else layoutOf(kickerTp, kickerText.uppercase(), box, 1.2f, align)
    val markTp = paint(tw * .0135f, (paper and 0x00FFFFFF) or 0x55000000.toInt(), sans, .42f)
    val markAlign = when (comp) {
        Composition.RIGHT -> Layout.Alignment.ALIGN_OPPOSITE
        Composition.QUIET -> Layout.Alignment.ALIGN_CENTER
        else -> Layout.Alignment.ALIGN_NORMAL
    }
    val mark = layoutOf(markTp, "QUOTEWALLS", box, 1.2f, markAlign)

    val gapRule = tw * .05f
    val gapAuthor = tw * .045f
    val kickerGap = if (kicker != null) tw * .045f + kicker.height.toFloat() else 0f
    val blockH = author.height + gapAuthor + quote.height + gapRule + kickerGap
    val blockBottom = if (comp == Composition.CENTER) th * .52f + blockH / 2 else bottomAnchor
    val authorY = blockBottom - author.height.toFloat()
    val quoteY = authorY - gapAuthor - quote.height
    val ruleY = quoteY - gapRule
    val kickerY = ruleY - kickerGap

    val ruleW = tw * (.055f + .04f * r.nextFloat())
    val ruleX = when (comp) {
        Composition.CENTER, Composition.QUIET -> (tw - ruleW) / 2f
        Composition.RIGHT -> left + box - ruleW
        else -> left
    }

    c.save(); c.scale(ts, ts)   // everything below is reference px

    // Echo: the same thought, again, fainter, above itself.
    if (memory == Memory.ECHO) {
        val gap = gapAuthor * .6f
        var gy = kickerY - quote.height - gap
        for ((a, blur) in listOf(38 to false, 16 to true)) {
            if (gy < th * .14f) break
            val gp = paint(size, withAlpha(paper, a), quoteFace, track, skew)
            gp.clearShadowLayer()
            if (blur) gp.maskFilter = BlurMaskFilter(size * .04f, BlurMaskFilter.Blur.NORMAL)
            val g = layoutOf(gp, quoteText, box, 1.03f, align)
            c.save(); c.translate(left, gy); g.draw(c); c.restore()
            gy -= quote.height + gap
        }
    }

    p.shader = null
    p.style = Paint.Style.FILL
    p.color = alphaOf(150)
    c.drawRect(ruleX, ruleY, ruleX + ruleW, ruleY + tw * .0022f, p)

    kicker?.let { c.save(); c.translate(left, kickerY); it.draw(c); c.restore() }
    c.save(); c.translate(left, quoteY); quote.draw(c); c.restore()
    if (s.author.isNotEmpty()) { c.save(); c.translate(left, authorY); author.draw(c); c.restore() }

    val markX = if (comp == Composition.CENTER) (tw - box) / 2f + tw * .01f else left
    c.save(); c.translate(markX, th * .925f); mark.draw(c); c.restore()

    c.restore()

    return bmp
}

/** Thumbnail-sized render, cheap enough for a filmstrip. */
fun thumb(ctx: Context, s: Spec): Bitmap = render(ctx, s, 180, 390)

/**
 * Rendered cards, kept between swipes. A wall is deterministic from its Spec, so re-showing one
 * should cost nothing. Bounded by heap and deliberately modest: the screen still needs room for the
 * full-size preview, which is ~10 MB and is not cached.
 */
private val walls = object : LruCache<String, Bitmap>(
    // 1.9.0 — a card is drawn at its own width now (up to 900 px, ~6 MB), not a fixed 540 (~2.5 MB), so the
    // same byte budget holds fewer of them. The wheel keeps three on screen; this holds six on a modern phone.
    (Runtime.getRuntime().maxMemory() / 10).toInt().coerceIn(8 shl 20, 32 shl 20)
) {
    override fun sizeOf(key: String, value: Bitmap) = value.byteCount
}

/**
 * 1.9.0 — at most two walls are drawn at once.
 *
 * A shelf change re-keys the pager, so every visible card asks for its render in the same frame. Each render
 * is a handful of full-size bitmaps (`soft()` alone allocates two per call), and five of those at once on a
 * mid-range phone is a heap spike, a GC pause and the dropped frames that read as jitter. The gate makes the
 * pile-up a queue: the centre card lands first, its neighbours follow a frame or two later.
 */
private val renderGate = Semaphore(2)

/** Same picture as [render], reused when we already have it. Safe to call off the main thread. */
suspend fun cached(ctx: Context, s: Spec, w: Int, h: Int): Bitmap = renderGate.withPermit {
    val key = "$s|$w|$h"
    walls.get(key)?.let { return@withPermit it }
    render(ctx, s, w, h).also { walls.put(key, it) }
}
