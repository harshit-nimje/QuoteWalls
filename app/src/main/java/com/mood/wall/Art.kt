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
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.util.LruCache
import kotlin.math.max
import kotlin.random.Random

private fun face(ctx: Context, file: String, weight: Int): Typeface =
    Typeface.Builder(ctx.assets, file).setFontVariationSettings("'wght' $weight").build()!!

private class Palette(val top: Int, val bottom: Int, val glow: Int)

private fun palette(m: Mood) = when (m) {
    Mood.CALM -> Palette(0xFF06100F.toInt(), 0xFF102A2B.toInt(), 0xFF9BD9CB.toInt())
    Mood.HOPE -> Palette(0xFF110B0E.toInt(), 0xFF33202C.toInt(), 0xFFEDAA86.toInt())
    Mood.COURAGE -> Palette(0xFF120808.toInt(), 0xFF33120F.toInt(), 0xFFE4604A.toInt())
    Mood.REFLECT -> Palette(0xFF07080D.toInt(), 0xFF191E33.toInt(), 0xFFADB4DA.toInt())
}

/** Where the type sits. Three compositions, so no two walls read the same. */
private enum class Composition { LOWER, CENTER, RAIL }

private fun channel(c: Int, shift: Int) = (c shr shift) and 0xFF

private fun mix(a: Int, b: Int, t: Float): Int {
    val k = t.coerceIn(0f, 1f)
    fun m(sh: Int) = (channel(a, sh) * (1 - k) + channel(b, sh) * k).toInt().coerceIn(0, 255)
    return (0xFF shl 24) or (m(16) shl 16) or (m(8) shl 8) or m(0)
}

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

/**
 * A quote poster. A field of light, a breath of grain, one line of type.
 * Composition is picked from the quote itself: three layouts, ten ways for light to behave,
 * a palette nudged off the mood. Deterministic, so a wall never changes under you.
 */
fun render(ctx: Context, s: Spec, w: Int, h: Int): Bitmap {
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    val r = Random(s.text.hashCode() * 31 + s.seed)
    val pal = jittered(palette(s.mood), r)
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    val wf = w.toFloat()
    val hf = h.toFloat()

    // Ground: a slow diagonal wash, never flat.
    p.shader = LinearGradient(0f, 0f, wf * .4f, hf, pal.top, pal.bottom, Shader.TileMode.CLAMP)
    c.drawRect(0f, 0f, wf, hf, p)
    p.shader = null

    fun alphaOf(a: Int) = (pal.glow and 0x00FFFFFF) or (a shl 24)
    fun darkOf(a: Int) = (pal.top and 0x00FFFFFF) or (a shl 24)

    // The abstract field. Each form is a different way light behaves in memory.
    val down = when (s.texture) { Texture.SOFT -> 9; Texture.HAZE -> 7; Texture.GRAIN -> 5; Texture.STOIC -> 4 }
    val layer = soft(w, h, down) { lc ->
        val lp = Paint(Paint.ANTI_ALIAS_FLAG)
        fun blob(x: Float, y: Float, rad: Float, a: Int, edge: Float = .5f) {
            val e = edge.coerceIn(.02f, .98f)
            lp.shader = RadialGradient(
                x, y, rad,
                intArrayOf(alphaOf(a), alphaOf(a / 3), (pal.glow and 0x00FFFFFF)),
                floatArrayOf(0f, e, 1f),
                Shader.TileMode.CLAMP,
            )
            lc.drawCircle(x, y, rad, lp)
            lp.shader = null
        }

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
            // the moon, remembered wrong — glow only; the disc is drawn sharp later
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
        }
    }
    c.drawBitmap(layer, 0f, 0f, p)
    layer.recycle()

    if (s.pattern == Pattern.ECLIPSE) {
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

    // Split tone: warm light, cool shadow.
    p.shader = LinearGradient(
        0f, 0f, wf, hf,
        intArrayOf(alphaOf(20), 0x00000000, (pal.glow and 0x00FFFFFF) or (14 shl 24)),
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

    // Grain
    val strength = when (s.texture) { Texture.GRAIN -> 24; Texture.STOIC -> 17; Texture.HAZE -> 11; Texture.SOFT -> 7 }
    val noise = IntArray(256 * 256) { val v = r.nextInt(256); Color.argb(strength, v, v, v) }
    p.shader = BitmapShader(
        Bitmap.createBitmap(noise, 256, 256, Bitmap.Config.ARGB_8888),
        Shader.TileMode.REPEAT,
        Shader.TileMode.REPEAT,
    )
    c.drawPaint(p)
    p.shader = null

    // --- Type: three compositions, chosen from the quote ---
    val long = s.text.length > 78
    val pick = (s.text.hashCode() * 31 + s.seed).let { (if (it < 0) -it else it) % (if (long) 2 else 3) }
    val comp = when (pick) { 0 -> Composition.LOWER; 1 -> Composition.CENTER; else -> Composition.RAIL }

    val paper = 0xFFF7F3EC.toInt()
    val serif = face(ctx, "quote.ttf", if (long) 500 else 600)
    val sans = face(ctx, "sans.ttf", 600)

    fun paint(size: Float, color: Int, type: Typeface, track: Float) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size
        this.color = color
        typeface = type
        letterSpacing = track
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
            box = (w * .77f).toInt(); left = w * .115f; maxSize = w * (if (long) .098f else .112f)
            align = Layout.Alignment.ALIGN_NORMAL; bottomAnchor = h * .845f
        }
        Composition.CENTER -> {
            box = (w * .8f).toInt(); left = (w - box) / 2f; maxSize = w * (if (long) .092f else .104f)
            align = Layout.Alignment.ALIGN_CENTER; bottomAnchor = h * .66f
        }
        else -> {
            box = (w * .6f).toInt(); left = w * .14f; maxSize = w * .072f
            align = Layout.Alignment.ALIGN_NORMAL; bottomAnchor = h * .80f
        }
    }

    var size = maxSize
    var quote = layoutOf(paint(size, paper, serif, -.012f), s.text, box, 1.03f, align)
    val budget = h * (if (comp == Composition.RAIL) .4f else .32f)
    while (quote.height > budget && size > w * .038f) {
        size *= .94f
        quote = layoutOf(paint(size, paper, serif, -.012f), s.text, box, 1.03f, align)
    }

    val authorTp = paint(w * .0205f, (paper and 0x00FFFFFF) or 0xA0000000.toInt(), sans, .34f)
    val author = layoutOf(authorTp, s.author.uppercase(), box, 1.2f, align)
    val kickerTp = paint(w * .0135f, (paper and 0x00FFFFFF) or 0x66000000.toInt(), sans, .42f)
    val kicker = if (comp == Composition.LOWER) null else layoutOf(kickerTp, s.category().label.uppercase(), box, 1.2f, align)
    val markTp = paint(w * .0135f, (paper and 0x00FFFFFF) or 0x55000000.toInt(), sans, .42f)
    val mark = layoutOf(markTp, "QUOTEWALLS", box, 1.2f, Layout.Alignment.ALIGN_NORMAL)

    val gapRule = w * .05f
    val gapAuthor = w * .045f
    val kickerGap = if (kicker != null) w * .045f + kicker.height.toFloat() else 0f
    val blockH = author.height + gapAuthor + quote.height + gapRule + kickerGap
    val blockBottom = if (comp == Composition.CENTER) h * .52f + blockH / 2 else bottomAnchor
    val authorY = blockBottom - author.height.toFloat()
    val quoteY = authorY - gapAuthor - quote.height
    val ruleY = quoteY - gapRule
    val kickerY = ruleY - kickerGap

    val ruleW = w * (.055f + .04f * r.nextFloat())
    val ruleX = if (comp == Composition.CENTER) (w - ruleW) / 2f else left

    p.shader = null
    p.color = alphaOf(150)
    c.drawRect(ruleX, ruleY, ruleX + ruleW, ruleY + w * .0022f, p)

    kicker?.let { c.save(); c.translate(left, kickerY); it.draw(c); c.restore() }
    c.save(); c.translate(left, quoteY); quote.draw(c); c.restore()
    if (s.author.isNotEmpty()) { c.save(); c.translate(left, authorY); author.draw(c); c.restore() }

    val markX = if (comp == Composition.CENTER) (w - box) / 2f + w * .01f else left
    c.save(); c.translate(markX, h * .925f); mark.draw(c); c.restore()

    return bmp
}

/** Thumbnail-sized render, cheap enough for a filmstrip. */
fun thumb(ctx: Context, s: Spec): Bitmap = render(ctx, s, 180, 390)

/**
 * Rendered cards, kept between swipes. A wall is deterministic from its Spec, so re-showing one
 * should cost nothing. Bounded by heap and deliberately modest: these are ~2.5 MB each and the
 * screen still needs room for the full-size preview.
 */
private val walls = object : LruCache<String, Bitmap>(
    (Runtime.getRuntime().maxMemory() / 12).toInt().coerceIn(6 shl 20, 24 shl 20)
) {
    override fun sizeOf(key: String, value: Bitmap) = value.byteCount
}

/** Same picture as [render], reused when we already have it. Safe to call off the main thread. */
fun cached(ctx: Context, s: Spec, w: Int, h: Int): Bitmap {
    val key = "$s|$w|$h"
    walls.get(key)?.let { return it }
    return render(ctx, s, w, h).also { walls.put(key, it) }
}
