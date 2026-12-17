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
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import kotlin.random.Random

private fun face(ctx: Context, file: String, weight: Int): Typeface =
    Typeface.Builder(ctx.assets, file).setFontVariationSettings("'wght' $weight").build()!!

private class Palette(val top: Int, val bottom: Int, val glow: Int)

private fun palette(m: Mood) = when (m) {
    Mood.CALM -> Palette(0xFF071114.toInt(), 0xFF123034.toInt(), 0xFF8FD6C9.toInt())
    Mood.HOPE -> Palette(0xFF120C10.toInt(), 0xFF39202F.toInt(), 0xFFE9A07F.toInt())
    Mood.COURAGE -> Palette(0xFF120809.toInt(), 0xFF3A1512.toInt(), 0xFFE2563F.toInt())
    Mood.REFLECT -> Palette(0xFF08090F.toInt(), 0xFF1B2036.toInt(), 0xFFA9B0D6.toInt())
}

/**
 * A quote poster: deep ground, one luminous focal point, a hairline rule,
 * then a big quiet serif. Text is bottom-anchored so the artwork breathes above it.
 */
fun render(ctx: Context, s: Spec, w: Int, h: Int): Bitmap {
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    val r = Random(s.text.hashCode() * 31 + s.seed)
    val pal = palette(s.mood)
    val p = Paint(Paint.ANTI_ALIAS_FLAG)

    // Ground: an off-axis gradient, never flat black.
    p.shader = LinearGradient(0f, 0f, w * .45f, h.toFloat(), pal.top, pal.bottom, Shader.TileMode.CLAMP)
    c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)

    fun bloom(x: Float, y: Float, rad: Float, alpha: Int, edge: Float = .55f) {
        val e = edge.coerceIn(.02f, .98f)
        val col = (pal.glow and 0x00FFFFFF) or (alpha shl 24)
        p.shader = RadialGradient(
            x, y, rad,
            intArrayOf(col, (pal.glow and 0x00FFFFFF) or ((alpha / 3) shl 24), pal.glow and 0x00FFFFFF),
            floatArrayOf(0f, e, 1f),
            Shader.TileMode.CLAMP,
        )
        c.drawCircle(x, y, rad, p)
    }

    fun line(alpha: Int) = (pal.glow and 0x00FFFFFF) or (alpha shl 24)

    // The single focal light.
    bloom(w * (.35f + .3f * r.nextFloat()), h * (.26f + .1f * r.nextFloat()), w * 1.15f, 78)

    when (s.pattern) {
        Pattern.WAVES -> {
            p.style = Paint.Style.STROKE
            p.strokeWidth = w * .0035f
            repeat(4) { i ->
                val y = h * (.30f + i * .105f)
                p.shader = LinearGradient(0f, y, w.toFloat(), y, line(0), line(70 - i * 12), Shader.TileMode.CLAMP)
                val path = Path().apply {
                    moveTo(-w * .1f, y)
                    cubicTo(w * .28f, y - h * .05f, w * .62f, y + h * .05f, w * 1.1f, y - h * .012f)
                }
                c.drawPath(path, p)
            }
            p.style = Paint.Style.FILL
        }
        Pattern.DEPTH -> {
            p.style = Paint.Style.STROKE
            p.strokeWidth = w * .0022f
            val cx = w * .5f
            val cy = h * .33f
            for (i in 7 downTo 1) {
                p.shader = null
                p.color = line(10 + i * 4)
                c.drawCircle(cx, cy, w * .1f * i, p)
            }
            bloom(cx, cy, w * .42f, 130, .8f)
            p.style = Paint.Style.FILL
        }
        Pattern.BOKEH -> repeat(18) {
            bloom(w * r.nextFloat(), h * (.05f + .55f * r.nextFloat()), w * (.04f + .16f * r.nextFloat()), 18 + r.nextInt(44))
        }
        Pattern.HORIZON -> {
            val y = h * .42f
            bloom(w * .5f, y, w * .95f, 150, .7f)
            val mass = (pal.top and 0x00FFFFFF) or (200 shl 24)
            p.shader = LinearGradient(
                0f, y - h * .07f, 0f, h * .92f,
                intArrayOf(0x00000000, mass, (pal.top and 0x00FFFFFF) or (245 shl 24)),
                floatArrayOf(0f, .4f, 1f),
                Shader.TileMode.CLAMP,
            )
            c.drawRect(0f, y - h * .07f, w.toFloat(), h.toFloat(), p)
            p.shader = null
            p.color = line(110)
            c.drawRect(0f, y - w * .0018f, w.toFloat(), y + w * .0018f, p)
        }
        Pattern.AURORA -> repeat(4) { i ->
            val x = w * (.08f + .27f * i + .08f * r.nextFloat())
            c.save()
            c.rotate(-24f, x, h * .26f)
            c.scale(.3f, 1f, x, h * .26f)
            bloom(x, h * .26f, h * .3f, 76)
            c.restore()
        }
        Pattern.PEAKS -> repeat(4) { i ->
            val base = h * (.40f + i * .1f)
            val path = Path().apply {
                moveTo(-w * .05f, base)
                for (k in 1..6) lineTo(w * k / 6f, base - h * (.03f + .07f * r.nextFloat()))
                lineTo(w * 1.05f, h.toFloat())
                lineTo(-w * .05f, h.toFloat())
                close()
            }
            p.shader = null
            p.color = (pal.top and 0x00FFFFFF) or ((46 + i * 30) shl 24)
            c.drawPath(path, p)
        }
        Pattern.ECLIPSE -> {
            bloom(w * .5f, h * .31f, w * .78f, 170, .45f)
            p.shader = null
            p.color = (pal.top and 0x00FFFFFF) or 0xF0000000.toInt()
            c.drawCircle(w * .5f, h * .31f - w * .02f, w * .285f, p)
            p.style = Paint.Style.STROKE
            p.strokeWidth = w * .0016f
            p.color = line(90)
            c.drawCircle(w * .5f, h * .31f - w * .02f, w * .285f, p)
            p.style = Paint.Style.FILL
        }
    }

    // Vignette: pull the eye to the middle, settle the edges.
    p.shader = RadialGradient(
        w * .5f, h * .42f, h * .82f,
        intArrayOf(0x00000000, 0x00000000, 0x99000000.toInt()),
        floatArrayOf(0f, .5f, 1f),
        Shader.TileMode.CLAMP,
    )
    c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)

    // Top scrim: keeps the clock and status icons legible on any mood.
    p.shader = LinearGradient(0f, 0f, 0f, h * .16f, 0x66000000, 0x00000000, Shader.TileMode.CLAMP)
    c.drawRect(0f, 0f, w.toFloat(), h * .16f, p)
    p.shader = null

    // Grain: keeps flat gradients from banding.
    val strength = when (s.texture) { Texture.GRAIN -> 26; Texture.STOIC -> 19; Texture.HAZE -> 12; Texture.SOFT -> 7 }
    val noise = IntArray(256 * 256) { val v = r.nextInt(256); Color.argb(strength, v, v, v) }
    p.shader = BitmapShader(Bitmap.createBitmap(noise, 256, 256, Bitmap.Config.ARGB_8888), Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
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

    // Autosize the quote to the widest size that still fits its box.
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
    p.color = line(150)
    c.drawRect(margin, ruleY, margin + w * .07f, ruleY + w * .0022f, p)

    c.save()
    c.translate(margin, quoteY)
    quote.draw(c)
    c.restore()

    if (s.author.isNotEmpty()) {
        c.save()
        c.translate(margin, authorY)
        author.draw(c)
        c.restore()
    }

    c.save()
    c.translate(margin, h * .925f)
    mark.draw(c)
    c.restore()

    return bmp
}
