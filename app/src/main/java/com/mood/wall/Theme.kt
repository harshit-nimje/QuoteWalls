package com.mood.wall

import android.content.Context
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

val Ink = Color(0xFF000000)
val Paper = Color(0xFFF8F4EE)

@Immutable
class Type(val sans: FontFamily, val serif: FontFamily)

val LocalType = staticCompositionLocalOf<Type> { error("QuoteTheme missing") }

@OptIn(ExperimentalTextApi::class)
private fun family(ctx: Context, file: String, vararg weights: Int) = FontFamily(
    weights.map { w ->
        Font(file, ctx.assets, FontWeight(w), FontStyle.Normal, FontVariation.Settings(FontVariation.weight(w)))
    }
)

@Composable
fun QuoteTheme(content: @Composable () -> Unit) {
    val ctx = LocalContext.current
    val type = remember { Type(family(ctx, "sans.ttf", 500, 700, 800), family(ctx, "quote.ttf", 500, 600)) }
    MaterialTheme(darkColorScheme(background = Ink, surface = Ink, onSurface = Paper, primary = Paper, onPrimary = Ink)) {
        CompositionLocalProvider(LocalType provides type, content = content)
    }
}

/** One text primitive for the whole app. sans = Manrope (500/700/800), serif = Cormorant italic (500/600). */
@Composable
fun Txt(
    text: String, size: Float, weight: Int = 700, modifier: Modifier = Modifier,
    color: Color = Paper, alpha: Float = 1f, serif: Boolean = false, track: Float = 0f,
    align: TextAlign? = null, maxLines: Int = Int.MAX_VALUE, line: Float = 0f,
) {
    val t = LocalType.current
    Text(
        text, modifier, color.copy(alpha = color.alpha * alpha),
        fontSize = size.sp, fontWeight = FontWeight(weight),
        fontFamily = if (serif) t.serif else t.sans,
        letterSpacing = track.em, textAlign = align,
        lineHeight = if (line > 0f) (size * line).sp else TextUnit.Unspecified,
        maxLines = maxLines, overflow = TextOverflow.Ellipsis,
    )
}

/** Tap without ripple: the motion does the talking. */
fun Modifier.tap(onClick: () -> Unit): Modifier = composed {
    clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
}

/** A tap that gives under the finger and springs back, for anything small enough to feel pressed. */
fun Modifier.press(onClick: () -> Unit): Modifier = composed {
    val src = remember { MutableInteractionSource() }
    val down by src.collectIsPressedAsState()
    val sc by animateFloatAsState(if (down) .93f else 1f, spring(dampingRatio = .55f, stiffness = 520f), label = "press")
    graphicsLayer { scaleX = sc; scaleY = sc }
        .clickable(interactionSource = src, indication = null, onClick = onClick)
}

fun Mood.glow() = Color(when (this) {
    Mood.CALM -> 0xFFCFE8DF; Mood.HOPE -> 0xFFFFE3B8; Mood.COURAGE -> 0xFFF2A65A; Mood.REFLECT -> 0xFFA9B0D6
    Mood.LONGING -> 0xFFF0B3BC; Mood.WONDER -> 0xFFB5C4FF
})

fun Mood.deep() = Color(when (this) {
    Mood.CALM -> 0xFF5F8F95; Mood.HOPE -> 0xFFD9968A; Mood.COURAGE -> 0xFF8E3B35; Mood.REFLECT -> 0xFF3B4266
    Mood.LONGING -> 0xFF6B3550; Mood.WONDER -> 0xFF2B3C86
})
