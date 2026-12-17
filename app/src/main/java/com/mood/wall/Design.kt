package com.mood.wall

import android.content.res.AssetManager
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/** Ink: one canvas, one paper, one accent per mood. Nothing else. */
object Ink {
    val canvas = Color(0xFF07080A)
    val surface = Color(0xFF101216)
    val paper = Color(0xFFF5F1E9)
    val muted = Color(0xFF868C96)
    val hairline = Color(0x1AFFFFFF)
    val ember = Color(0xFFE2563F)
}

fun accentOf(m: Mood): Color = when (m) {
    Mood.CALM -> Color(0xFF7FB2AE)
    Mood.HOPE -> Color(0xFFE9A07F)
    Mood.COURAGE -> Color(0xFFE2563F)
    Mood.REFLECT -> Color(0xFF9AA3D6)
}

fun accentOf(c: Category): Color = when (c) {
    Category.All -> Color(0xFFF5F1E9)
    Category.Still -> accentOf(Mood.CALM)
    Category.Brave -> accentOf(Mood.COURAGE)
    Category.Recall -> accentOf(Mood.REFLECT)
    Category.Hope -> accentOf(Mood.HOPE)
}

/** Type: a huge quiet serif for voice, tiny tracked caps for chrome. */
class TypeScale(private val serif: FontFamily, private val sans: FontFamily) {

    /** Serif display. Tight tracking, short leading, big. */
    fun display(size: Float, weight: FontWeight = FontWeight.W500) = TextStyle(
        fontFamily = serif,
        fontWeight = weight,
        fontSize = size.sp,
        letterSpacing = (-0.015).em,
        lineHeight = (size * 1.06f).sp,
    )

    /** Tracked caps label — the only way chrome speaks. */
    fun label(size: Float = 9.5f, weight: FontWeight = FontWeight.W600, track: Float = 0.22f) = TextStyle(
        fontFamily = sans,
        fontWeight = weight,
        fontSize = size.sp,
        letterSpacing = track.em,
    )

    fun body(size: Float = 13f) = TextStyle(
        fontFamily = sans,
        fontWeight = FontWeight.W400,
        fontSize = size.sp,
        letterSpacing = 0.01.em,
        lineHeight = (size * 1.5f).sp,
    )
}

val LocalType = staticCompositionLocalOf<TypeScale> { error("no type scale") }
val QuoteWalls: TypeScale
    @Composable get() = LocalType.current

private fun families(assets: AssetManager): Pair<FontFamily, FontFamily> {
    val serif = FontFamily(
        Font("quote.ttf", assets, FontWeight.W400),
        Font("quote.ttf", assets, FontWeight.W600),
    )
    val sans = FontFamily(
        Font("sans.ttf", assets, FontWeight.W400),
        Font("sans.ttf", assets, FontWeight.W600),
    )
    return serif to sans
}

@Composable
fun QuoteWallsTheme(content: @Composable () -> Unit) {
    val assets = LocalContext.current.assets
    val (serif, sans) = remember(assets) { families(assets) }
    val type = remember(serif, sans) { TypeScale(serif, sans) }
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Ink.paper,
            onPrimary = Ink.canvas,
            background = Ink.canvas,
            onBackground = Ink.paper,
            surface = Ink.surface,
            onSurface = Ink.paper,
            surfaceVariant = Ink.surface,
            onSurfaceVariant = Ink.muted,
        )
    ) {
        CompositionLocalProvider(LocalType provides type, content = content)
    }
}
