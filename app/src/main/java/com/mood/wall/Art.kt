package com.mood.wall

import android.content.Context
import android.graphics.*
import android.text.*
import kotlin.random.Random

private fun font(ctx: Context, file: String, weight: Int) =
    Typeface.Builder(ctx.assets, file).setFontVariationSettings("'wght' $weight").build()!!

fun render(ctx: Context, s: Spec, w: Int, h: Int): Bitmap {
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    val r = Random(s.text.hashCode() * 31 + s.seed)
    val (top, bottom, glow) = when (s.mood) {
        Mood.CALM -> intArrayOf(0xFF17323D.toInt(), 0xFF5F8F95.toInt(), 0xFFCFE8DF.toInt())
        Mood.HOPE -> intArrayOf(0xFF4A3F6B.toInt(), 0xFFD9968A.toInt(), 0xFFFFE3B8.toInt())
        Mood.COURAGE -> intArrayOf(0xFF1F1420.toInt(), 0xFF8E3B35.toInt(), 0xFFF2A65A.toInt())
        Mood.REFLECT -> intArrayOf(0xFF10131F.toInt(), 0xFF3B4266.toInt(), 0xFFA9B0D6.toInt())
    }
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    p.shader = LinearGradient(0f, 0f, 0f, h.toFloat(), top, bottom, Shader.TileMode.CLAMP)
    c.drawPaint(p)

    fun orb(x: Float, y: Float, rad: Float, alpha: Int, edge: Float = 0f) {
        val col = (glow and 0x00FFFFFF) or (alpha shl 24)
        p.shader = RadialGradient(x, y, rad, intArrayOf(col, col, glow and 0x00FFFFFF), floatArrayOf(0f, edge, 1f), Shader.TileMode.CLAMP)
        c.drawCircle(x, y, rad, p)
    }
    orb(w * r.nextFloat(), h * .2f, w * 1.1f, 110)

    when (s.pattern) {
        Pattern.WAVES -> repeat(5) { i ->
            val y = h * (.38f + i * .13f)
            val path = Path().apply {
                moveTo(0f, y)
                cubicTo(w * .3f, y - h * .09f * r.nextFloat(), w * .65f, y + h * .09f * r.nextFloat(), w.toFloat(), y - h * .03f)
                lineTo(w.toFloat(), h.toFloat()); lineTo(0f, h.toFloat()); close()
            }
            p.shader = LinearGradient(0f, y - h * .05f, 0f, y + h * .2f, (glow and 0x00FFFFFF) or (55 shl 24), glow and 0x00FFFFFF, Shader.TileMode.CLAMP)
            c.drawPath(path, p)
        }
        Pattern.DEPTH -> for (i in 7 downTo 1) orb(w * .5f, h * .38f, w * .14f * i, 30, .88f)
        Pattern.BOKEH -> repeat(24) { orb(w * r.nextFloat(), h * r.nextFloat(), w * (.03f + .14f * r.nextFloat()), 25 + r.nextInt(50), .7f) }
        Pattern.HORIZON -> { orb(w * .5f, h * .5f, w * .75f, 170); orb(w * .5f, h * .5f, w * .2f, 220, .85f)
            p.shader = LinearGradient(0f, h * .5f, 0f, h.toFloat(), top, bottom, Shader.TileMode.CLAMP)
            c.drawRect(0f, h * .5f, w.toFloat(), h.toFloat(), p) }
        Pattern.AURORA -> repeat(4) { i ->
            val x = w * (.1f + .26f * i + .1f * r.nextFloat())
            c.save(); c.rotate(-25f, x, h * .3f); c.scale(.28f, 1f, x, h * .3f)
            orb(x, h * .3f, h * .34f, 95); c.restore()
        }
        Pattern.PEAKS -> repeat(4) { i ->
            val base = h * (.46f + i * .12f)
            val path = Path().apply {
                moveTo(0f, base)
                for (k in 1..6) lineTo(w * k / 6f, base - h * .08f * r.nextFloat())
                lineTo(w.toFloat(), h.toFloat()); lineTo(0f, h.toFloat()); close()
            }
            p.shader = null; p.color = (top and 0x00FFFFFF) or ((60 + i * 35) shl 24)
            c.drawPath(path, p); p.color = -1
        }
        Pattern.ECLIPSE -> {
            orb(w * .5f, h * .32f, w * .62f, 200, .5f)
            p.shader = null; p.color = top
            c.drawCircle(w * .5f, h * .32f - w * .025f, w * .3f, p); p.color = -1
        }
    }
    if (s.texture == Texture.HAZE) orb(w * .5f, h * .6f, w * 1.2f, 55)

    val strength = when (s.texture) { Texture.GRAIN -> 34; Texture.STOIC -> 24; Texture.HAZE -> 14; Texture.SOFT -> 8 }
    val noise = IntArray(256 * 256) { val v = r.nextInt(256); Color.argb(strength, v, v, v) }
    p.shader = BitmapShader(Bitmap.createBitmap(noise, 256, 256, Bitmap.Config.ARGB_8888), Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
    c.drawPaint(p)

    fun text(str: String, size: Float, face: Typeface, y: Float): Float {
        val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFF8F4EE.toInt(); textSize = size; typeface = face
            setShadowLayer(size * .4f, 0f, 0f, 0x66000000)
        }
        val box = (w * .76f).toInt()
        val l = StaticLayout.Builder.obtain(str, 0, str.length, tp, box)
            .setAlignment(Layout.Alignment.ALIGN_CENTER).setLineSpacing(0f, 1.15f).build()
        c.save(); c.translate((w - box) / 2f, y); l.draw(c); c.restore()
        return y + l.height
    }
    val size = w * if (s.text.length > 90) .056f else .075f
    val end = text(s.text, size, font(ctx, "quote.ttf", 500), h * .63f)
    if (s.author.isNotEmpty()) text(s.author.uppercase().toList().joinToString("\u2009"), w * .027f,
        font(ctx, "sans.ttf", 500), end + w * .04f)
    return bmp
}
