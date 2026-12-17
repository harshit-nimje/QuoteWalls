package com.mood.wall

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The gate: first run gets the welcome flow, everyone after goes straight to the wall. */
@Composable
fun Root() {
    val ctx = LocalContext.current
    var onboarded by remember { mutableStateOf(prefs(ctx).getBoolean("onboarded", false)) }
    AnimatedContent(
        onboarded,
        transitionSpec = { fadeIn(tween(700)) togetherWith fadeOut(tween(400)) },
        label = "root",
    ) { done ->
        if (done) Home(onEditProfile = {
            prefs(ctx).edit().putBoolean("onboarded", false).apply()
            onboarded = false
        }) else Welcome { onboarded = true }
    }
}

@Composable
fun Welcome(done: () -> Unit) {
    val ctx = LocalContext.current
    val p = remember { prefs(ctx) }
    val pager = rememberPagerState { 3 }
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf(p.getString("name", "").orEmpty()) }
    var email by remember { mutableStateOf(p.getString("email", "").orEmpty()) }
    val last = pager.currentPage == 2

    fun save() {
        p.edit()
            .putBoolean("onboarded", true)
            .putString("name", name.trim())
            .putString("email", email.trim())
            .apply()
        done()
    }

    Box(Modifier.fillMaxSize().background(Ink)) {
        Backdrop(quotes[2])
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 24.dp)) {
            Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
                Txt("QuoteWalls", 18f, 800, track = -.02f)
                Spacer(Modifier.weight(1f))
                Txt("Skip", 15f, 700, alpha = .5f, modifier = Modifier.tap { save() }.padding(horizontal = 8.dp, vertical = 16.dp))
            }

            HorizontalPager(pager, Modifier.weight(1f)) { page ->
                when (page) {
                    0 -> Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
                        Txt("A wall that\nthinks with you.", 42f, 800, track = -.04f, line = 1.0f)
                        Spacer(Modifier.height(18.dp))
                        Txt("Quotes as posters. One line of type on a field of light, changed on your rhythm.", 20f, 500, alpha = .6f, serif = true, line = 1.35f)
                    }
                    1 -> Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
                        Txt("What shall\nwe call you?", 36f, 800, track = -.04f, line = 1.0f)
                        Spacer(Modifier.height(30.dp))
                        Line(name, { name = it }, "Your name", 28f)
                        Spacer(Modifier.height(14.dp))
                        Txt("Only used to greet you. Nothing leaves this phone.", 11f, 700, alpha = .4f, track = .1f)
                    }
                    else -> Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
                        Txt("Keep it\nsomewhere?", 36f, 800, track = -.04f, line = 1.0f)
                        Spacer(Modifier.height(30.dp))
                        Line(email, { email = it }, "Email (optional)", 24f, KeyboardType.Email)
                        Spacer(Modifier.height(14.dp))
                        Txt(
                            "Optional, and stored on this device only. Cloud sync needs an account service — not wired yet.",
                            11f, 700, alpha = .4f, track = .1f,
                        )
                    }
                }
            }

            Row(Modifier.padding(vertical = 20.dp), Arrangement.spacedBy(6.dp)) {
                repeat(3) { i ->
                    val on = i == pager.currentPage
                    Box(
                        Modifier.width(if (on) 22.dp else 6.dp).height(2.dp)
                            .background(if (on) Paper else Paper.copy(alpha = .18f), CircleShape)
                    )
                }
            }

            SetButton(if (last) "Begin" else "Continue", pager.currentPage != 1 || name.isNotBlank()) {
                if (last) save() else scope.launch { pager.animateScrollToPage(pager.currentPage + 1) }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun Backdrop(s: Spec) {
    val ctx = LocalContext.current
    val bmp by produceState<ImageBitmap?>(null, s) {
        value = withContext(Dispatchers.Default) { render(ctx, s, 720, 1560).asImageBitmap() }
    }
    bmp?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alpha = .4f) }
    Box(
        Modifier.fillMaxSize().background(
            Brush.verticalGradient(listOf(Ink.copy(alpha = .35f), Ink.copy(alpha = .75f), Ink))
        )
    )
}

@Composable
private fun Line(
    value: String,
    onChange: (String) -> Unit,
    hint: String,
    size: Float,
    keyboard: KeyboardType = KeyboardType.Text,
) {
    val t = LocalType.current
    val focus = LocalFocusManager.current
    Column(Modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().heightIn(min = 56.dp), contentAlignment = Alignment.BottomStart) {
            if (value.isEmpty()) Txt(hint, size, 600, alpha = .3f, serif = true)
            BasicTextField(
                value, onChange, Modifier.fillMaxWidth(),
                textStyle = TextStyle(color = Paper, fontSize = size.sp, fontFamily = t.serif, fontWeight = FontWeight(600)),
                cursorBrush = SolidColor(Paper), maxLines = 1,
                keyboardOptions = KeyboardOptions(keyboardType = keyboard, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { focus.clearFocus() })
            )
        }
        Spacer(Modifier.height(8.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(Paper.copy(alpha = .18f)))
    }
}
