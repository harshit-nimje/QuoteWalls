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
import kotlin.math.max
import kotlin.math.min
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

/** A blurred field: draw shapes on a full-size layer, then downscale and back up. Cheap, soft, filmic. */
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
 * A quote poster. Not a picture of something: a field of light, a breath of grain,
 * and one line of type. Abstract enough to be a thought, quiet enough to live on a wall.
 */
fun render(ctx: Context, s: Spec, w: Int, h: Int): Bitmap {
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    val r = Random(s.text.hashCode() * 31 + s.seed)
    val pal = palette(s.mood)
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
            // water remembered, not water drawn: soft horizontal light
            Pattern.WAVES -> repeat(8) { i ->
                val y = hf * (.28f + i * .07f + r.nextFloat() * .02f)
                val ry = hf * (.008f + .022f * r.nextFloat())
                lp.color = alphaOf(13 + r.nextInt(15))
                lc.drawOval(wf * -.1f, y - ry, wf * 1.1f, y + ry, lp)
            }
            // something receding: quiet rings
            Pattern.DEPTH -> {
                val cx = wf * (.5f + .12f * (r.nextFloat() - .5f))
                val cy = hf * .33f
                lp.style = Paint.Style.STROKE
                lp.strokeWidth = wf * .006f
                for (i in 1..5) {
                    lp.color = alphaOf(22 - i * 3)
                    lc.drawCircle(cx, cy, wf * .085f * i, lp)
                }
                lp.style = Paint.Style.FILL
                blob(cx, cy, wf * .55f, 34, .55f)
            }
            // dust in a sunbeam: small, drifting, unfocused
            Pattern.BOKEH -> {
                val tilt = r.nextFloat() * .3f
                repeat(26) { i ->
                    val t = i / 26f
                    val x = wf * (.1f + .85f * r.nextFloat() + tilt * t) % wf
                    val y = hf * (.05f + .6f * r.nextFloat())
                    val rad = wf * (.008f + .045f * r.nextFloat() * r.nextFloat())
                    lp.color = alphaOf(20 + r.nextInt(60))
                    lc.drawCircle(x, y, rad, lp)
                }
            }
            // a horizon you half remember
            Pattern.HORIZON -> {
                blob(wf * .5f, hf * .44f, wf * 1.0f, 80, .65f)
                lp.shader = LinearGradient(
                    0f, hf * .44f, 0f, hf,
                    intArrayOf(0x00000000, darkOf(150), darkOf(230)),
                    floatArrayOf(0f, .5f, 1f),
                    Shader.TileMode.CLAMP,
                )
                lc.drawRect(0f, hf * .44f, wf, hf, lp)
                lp.shader = null
            }
            // light through a curtain
            Pattern.AURORA -> {
                // light through a curtain: two broad diagonal washes, no geometry to read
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
            Pattern.ECLIPSE -> blob(wf * .5f, hf * .30f, wf * .92f, 86, .4f)
        }
    }
    c.drawBitmap(layer, 0f, 0f, p)
    layer.recycle()

    if (s.pattern == Pattern.ECLIPSE) {
        val cx = wf * .5f
        val cy = hf * .30f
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
    val sparkX = wf * (.3f + .4f * r.nextFloat())
    val sparkY = hf * (.22f + .12f * r.nextFloat())
    p.shader = RadialGradient(
        sparkX, sparkY, wf * .16f,
        intArrayOf(alphaOf(70), alphaOf(18), 0x00000000),
        floatArrayOf(0f, .45f, 1f),
        Shader.TileMode.CLAMP,
    )
    c.drawCircle(sparkX, sparkY, wf * .16f, p)
    p.shader = null

    // Split tone: warm light, cool shadow. Small enough to feel like film, not a filter.
    p.shader = LinearGradient(
        0f, 0f, wf, hf,
        intArrayOf(alphaOf(20), 0x00000000, (pal.glow and 0x00FFFFFF) or (14 shl 24)),
        floatArrayOf(0f, .55f, 1f),
        Shader.TileMode.CLAMP,
    )
    c.drawRect(0f, 0f, wf, hf, p)
    p.shader = null

    // Vignette: settle the edges.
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

    // Grain: the memory texture.
    val strength = when (s.texture) { Texture.GRAIN -> 24; Texture.STOIC -> 17; Texture.HAZE -> 11; Texture.SOFT -> 7 }
    val noise = IntArray(256 * 256) { val v = r.nextInt(256); Color.argb(strength, v, v, v) }
    p.shader = BitmapShader(
        Bitmap.createBitmap(noise, 256, 256, Bitmap.Config.ARGB_8888),
        Shader.TileMode.REPEAT,
        Shader.TileMode.REPEAT,
    )
    c.drawPaint(p)
    p.shader = null

    // --- Type ---
    val margin = w * .115f
    val box = (w - margin * 2f).toInt()
    val paper = 0xFFF7F3EC.toInt()
    val serif = face(ctx, "quote.ttf", if (s.text.length > 70) 500 else 600)
    val sans = face(ctx, "sans.ttf", 600)

    fun paint(size: Float, color: Int, type: Typeface, track: Float) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size
        this.color = color
        typeface = type
        letterSpacing = track
        setShadowLayer(size * .5f, 0f, size * .02f, 0x55000000)
    }

    fun layoutOf(tp: TextPaint, str: String, width: Int, leading: Float) =
        StaticLayout.Builder.obtain(str, 0, str.length, tp, width)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(0f, leading)
            .setIncludePad(false)
            .build()

    var size = w * (if (s.text.length <= 45) .112f else .098f)
    var quote = layoutOf(paint(size, paper, serif, -.012f), s.text, box, 1.03f)
    val budget = h * .32f
    while (quote.height > budget && size > w * .042f) {
        size *= .94f
        quote = layoutOf(paint(size, paper, serif, -.012f), s.text, box, 1.03f)
    }

    val authorTp = paint(w * .0205f, (paper and 0x00FFFFFF) or 0xA0000000.toInt(), sans, .34f)
    val author = layoutOf(authorTp, s.author.uppercase(), box, 1.2f)
    val markTp = paint(w * .0135f, (paper and 0x00FFFFFF) or 0x55000000.toInt(), sans, .42f)
    val mark = layoutOf(markTp, "QUOTEWALLS", box, 1.2f)

    val gapRule = w * .05f
    val gapAuthor = w * .045f
    val authorY = h * .845f - author.height
    val quoteY = authorY - gapAuthor - quote.height
    val ruleY = quoteY - gapRule

    p.shader = null
    p.color = alphaOf(150)
    c.drawRect(margin, ruleY, margin + w * .07f, ruleY + w * .0022f, p)

    c.save(); c.translate(margin, quoteY); quote.draw(c); c.restore()
    if (s.author.isNotEmpty()) {
        c.save(); c.translate(margin, authorY); author.draw(c); c.restore()
    }
    c.save(); c.translate(margin, h * .925f); mark.draw(c); c.restore()

    return bmp
}

/** Thumbnail-sized render, cheap enough for a filmstrip. */
fun thumb(ctx: Context, s: Spec): Bitmap = render(ctx, s, 180, 390)
