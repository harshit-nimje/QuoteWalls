package com.mood.wall

import android.os.Build
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import kotlin.math.absoluteValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val RATIO = 540f / 1170f
private val CARD = RoundedCornerShape(28.dp)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun Home(onEditProfile: () -> Unit = {}) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val p = remember { prefs(ctx) }
    var every by remember { mutableStateOf(p.getLong("h", 0)) }
    var target by remember { mutableStateOf(p.getInt("target", 3)) }
    var onlyFavs by remember { mutableStateOf(p.getBoolean("onlyFavs", false)) }
    var saved by remember { mutableStateOf(favs(ctx)) }
    var tab by remember { mutableStateOf("Discover") }
    var cat by remember { mutableStateOf(Category.All) }
    var input by remember { mutableStateOf("") }
    var custom by remember { mutableStateOf<Spec?>(null) }
    var manual by remember { mutableStateOf(false) }
    var seed by remember { mutableStateOf(0) }
    var sheet by remember { mutableStateOf("") }
    var phase by remember { mutableStateOf(0) } // 0 idle, 1 busy, 2 done, 3 failed

    val pool = if (tab == "Saved") saved else if (cat == Category.All) quotes else quotes.filter { it.category() == cat }
    val list = pool
    val today = (slot(24) % list.size.coerceAtLeast(1)).toInt()
    val pager = key(tab, cat, list.size) { rememberPagerState(if (tab == "Discover") today else 0) { list.size } }
    val base = if (tab == "Create") custom else list.getOrNull(pager.currentPage)
    val current = base?.let { if (seed == 0) it else it.copy(seed = seed) }
    val imeUp = WindowInsets.isImeVisible
    // The filmstrip is a bonus tier: on short phones the poster keeps the height instead.
    val tall = LocalConfiguration.current.screenHeightDp > 700
    val who = p.getString("name", "").orEmpty().ifBlank { "Guest" }

    LaunchedEffect(pager.currentPage, tab) { seed = 0 }

    fun run(done: String, main: Boolean = false, work: () -> Unit) = scope.launch {
        if (main) phase = 1
        val ok = withContext(Dispatchers.Default) { runCatching(work).isSuccess }
        if (main) {
            phase = if (ok) 2 else 3
            if (ok) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            delay(1600); phase = 0
        } else Toast.makeText(ctx, if (ok) done else "Failed", Toast.LENGTH_SHORT).show()
    }

    fun keep(s: Spec) {
        val all = p.getStringSet("favs", emptySet())!!
        val on = s.encode() in all
        p.edit().putStringSet("favs", if (on) all - s.encode() else all + s.encode()).apply()
        saved = favs(ctx)
        if (on) seed = 0
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    // --- motion: intro, hero fade per tab, ambient colour that follows the mood ---
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    val intro by animateFloatAsState(if (shown) 1f else 0f, tween(1400, easing = FastOutSlowInEasing), label = "intro")
    val heroAlpha = remember(tab) { Animatable(0f) }
    LaunchedEffect(tab) { heroAlpha.animateTo(1f, tween(900)) }
    val mood = current?.mood ?: Mood.REFLECT
    val glow by animateColorAsState(mood.glow(), tween(1800), label = "glow")
    val deep by animateColorAsState(mood.deep(), tween(1800), label = "deep")
    val breathe = rememberInfiniteTransition(label = "breathe")
    val pulse by breathe.animateFloat(0f, 1f, infiniteRepeatable(tween(7000, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "pulse")

    Box(
        Modifier.fillMaxSize().background(Ink).drawBehind {
            drawRect(Brush.verticalGradient(listOf(deep.copy(alpha = .34f), Color.Transparent), startY = 0f, endY = size.height * .85f))
            val c = Offset(size.width / 2f, size.height * .40f)
            val r = size.width * (1.0f + .2f * pulse)
            drawCircle(Brush.radialGradient(listOf(glow.copy(alpha = .20f + .08f * pulse), Color.Transparent), center = c, radius = r), radius = r, center = c)
        }
    ) {
        Column(
            Modifier.safeDrawingPadding().padding(horizontal = 24.dp)
                .graphicsLayer { alpha = intro; translationY = (1f - intro) * 32.dp.toPx() }
        ) {
            Spacer(Modifier.height(10.dp))
            Tabs(listOf("Discover", "Create", "Saved"), tab) { tab = it; seed = 0 }

            if (tab == "Discover") CategoryRow(cat) { cat = it; seed = 0 }

            BoxWithConstraints(
                Modifier.weight(1f).fillMaxWidth().padding(vertical = 12.dp).clipToBounds()
                    .graphicsLayer { alpha = heroAlpha.value },
                contentAlignment = Alignment.Center
            ) {
                val pageW = min(maxWidth * .74f, maxHeight * RATIO).coerceAtLeast(60.dp)
                when {
                    tab == "Create" -> current?.let { Preview(it, Modifier.width(pageW)) } ?: Ghost(Modifier.width(pageW))
                    list.isEmpty() -> Empty()
                    else -> HorizontalPager(
                        pager, Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = (maxWidth - pageW) / 2),
                        pageSize = PageSize.Fixed(pageW), pageSpacing = 16.dp
                    ) { page ->
                        val off = (pager.currentPage - page) + pager.currentPageOffsetFraction
                        val spec = if (page == pager.currentPage && current != null) current!! else list[page]
                        Box(
                            Modifier.fillMaxWidth().graphicsLayer {
                                val k = 1f - off.absoluteValue.coerceIn(0f, 1f)
                                scaleX = .84f + .16f * k; scaleY = scaleX; alpha = .3f + .7f * k
                            },
                            contentAlignment = Alignment.Center
                        ) {
                            Preview(spec, Modifier.fillMaxWidth(), shift = off * 12.dp.value * 3f) { keep(spec) }
                        }
                    }
                }
            }

            if (tall && tab != "Create" && list.size > 1) Filmstrip(list, pager.currentPage) { i ->
                scope.launch { pager.animateScrollToPage(i) }
            }

            if (tab == "Create") Prompt(input) {
                input = it.take(160)
                val a = if (input.isBlank()) null else analyze(input)
                custom = if (a != null && manual) custom?.let { c -> a.copy(mood = c.mood, pattern = c.pattern, texture = c.texture) } ?: a else a
            } else Caption(current, pager.currentPage + 1, list.size)

            Spacer(Modifier.height(14.dp))
            AnimatedVisibility(!imeUp) {
                val ready = current != null
                Column(Modifier.padding(bottom = 12.dp), Arrangement.spacedBy(12.dp)) {
                    SetButton(listOf("Set wallpaper", "Applying…", "Done", "Couldn’t set")[phase], ready && phase == 0) {
                        current?.let { s -> run("", main = true) { apply(ctx, s, target) } }
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Segmented(listOf("Home", "Lock", "Both"), target - 1) { target = it + 1; p.edit().putInt("target", target).apply() }
                        Spacer(Modifier.weight(1f))
                        Txt(if (every == 0L) "Auto off" else "Auto · ${every}h", 14f, 700, alpha = .6f,
                            modifier = Modifier.tap { sheet = "auto" }.padding(vertical = 15.dp, horizontal = 6.dp))
                    }
                    Row(Modifier.fillMaxWidth()) {
                        Action("Remix", enabled = ready) { seed++ }
                        val kept = current != null && current in saved
                        Action(if (kept) "Saved" else "Save", on = kept, enabled = ready) {
                            current?.let { s -> keep(s) }
                        }
                        if (Build.VERSION.SDK_INT >= 29) Action("Export", enabled = ready) {
                            current?.let { s -> run("Saved to Pictures") { save(ctx, s) } }
                        }
                        if (tab == "Create") Action("Style", enabled = ready) { sheet = "style" }
                    }
                }
            }
        }

        if (sheet.isNotEmpty()) ModalBottomSheet(
            onDismissRequest = { sheet = "" },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = Color(0xFF0D0D10), contentColor = Paper,
            scrimColor = Color.Black.copy(alpha = .4f),
            shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
            dragHandle = { BottomSheetDefaults.DragHandle(color = Paper.copy(alpha = .2f)) }
        ) {
            if (sheet == "auto") AutoSheet(
                every, { every = it; schedule(ctx, it) }, onlyFavs,
                { onlyFavs = it; p.edit().putBoolean("onlyFavs", it).apply() },
                who, p.getString("email", "").orEmpty()
            ) { sheet = ""; onEditProfile() }
            else custom?.let { c -> StyleSheet(c) { custom = it; manual = true } }
        }
    }
}

@Composable
fun Tabs(items: List<String>, selected: String, pick: (String) -> Unit) =
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(16.dp), Alignment.Bottom) {
        items.forEach { t ->
            val a by animateFloatAsState(if (t == selected) 1f else .3f, tween(600), label = "tab")
            Txt(t, 25f, 800, alpha = a, track = -.03f, modifier = Modifier.tap { pick(t) }.padding(vertical = 12.dp))
        }
    }

/** The shelf: one level above the pager. */
@Composable
fun CategoryRow(selected: Category, pick: (Category) -> Unit) =
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        Arrangement.spacedBy(20.dp), Alignment.CenterVertically
    ) {
        Category.entries.forEach { c ->
            val on = c == selected
            val a by animateFloatAsState(if (on) 1f else .28f, tween(450), label = "cat")
            Box(Modifier.height(48.dp).tap { pick(c) }, contentAlignment = Alignment.Center) {
                Txt(c.label, 15f, 700, alpha = a, track = .01f)
            }
        }
    }

@Composable
fun Filmstrip(list: List<Spec>, current: Int, pick: (Int) -> Unit) =
    LazyRow(
        Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        items(list.size) { i -> Thumb(list[i], i == current) { pick(i) } }
    }

@Composable
fun Thumb(s: Spec, on: Boolean, onClick: () -> Unit) {
    val ctx = LocalContext.current
    val bmp by produceState<ImageBitmap?>(null, s) {
        value = withContext(Dispatchers.Default) { thumb(ctx, s).asImageBitmap() }
    }
    val a by animateFloatAsState(if (on) 1f else .32f, tween(400), label = "thA")
    val sc by animateFloatAsState(if (on) 1f else .82f, spring(dampingRatio = .7f, stiffness = 600f), label = "thS")
    Box(Modifier.width(46.dp).height(62.dp).tap(onClick), contentAlignment = Alignment.Center) {
        Box(
            Modifier.width(30.dp).height(62.dp)
                .graphicsLayer { scaleX = sc; scaleY = sc; alpha = a }
                .clip(RoundedCornerShape(9.dp)).background(Color(0xFF0A0A0A))
        ) {
            bmp?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        }
    }
}

@Composable
fun Preview(s: Spec, modifier: Modifier = Modifier, shift: Float = 0f, onDoubleTap: (() -> Unit)? = null) {
    val ctx = LocalContext.current
    val img by produceState<ImageBitmap?>(null, s) {
        delay(80) // debounce typing / fast swipes
        value = withContext(Dispatchers.Default) { render(ctx, s, 540, 1170).asImageBitmap() }
    }
    Box(
        modifier.aspectRatio(RATIO).clip(CARD).background(Color(0xFF0A0A0A))
            .border(1.dp, Paper.copy(alpha = .08f), CARD)
            .then(
                if (onDoubleTap != null) {
                    Modifier.pointerInput(Unit) { detectTapGestures(onDoubleTap = { onDoubleTap() }) }
                } else Modifier
            )
    ) {
        // Parallax: the art lags the card, so the frame reads as a window.
        Crossfade(
            img, Modifier.fillMaxSize().graphicsLayer { translationX = shift; scaleX = 1.08f; scaleY = 1.08f },
            tween(900), label = "wall"
        ) { b ->
            if (b != null) Image(b, s.text, Modifier.fillMaxSize())
        }
    }
}

@Composable
fun Ghost(modifier: Modifier) {
    val t = rememberInfiniteTransition(label = "ghost")
    val a by t.animateFloat(.35f, 1f, infiniteRepeatable(tween(3200, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "ga")
    Box(modifier.aspectRatio(RATIO).alpha(a).clip(CARD).border(1.dp, Paper.copy(alpha = .16f), CARD), contentAlignment = Alignment.Center) {
        Txt("Your words,\nrendered.", 26f, 600, alpha = .55f, serif = true, align = TextAlign.Center, line = 1.15f)
    }
}

@Composable
fun Empty() = Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Txt("Nothing kept yet.", 30f, 800, track = -.03f)
    Txt("Save a wall and it lives here.", 20f, 500, alpha = .5f, serif = true)
}

@Composable
fun Caption(s: Spec?, index: Int, total: Int) = Box(Modifier.fillMaxWidth().height(74.dp)) {
    val line = s?.let { (it.author.ifEmpty { "Yours" }) to "${it.mood.name}  ·  ${it.pattern.name}  ·  ${it.texture.name}" } ?: ("" to "")
    AnimatedContent(
        line, Modifier.align(Alignment.BottomStart),
        transitionSpec = {
            (fadeIn(tween(700)) + slideInVertically(tween(700)) { it / 4 }) togetherWith
                (fadeOut(tween(300)) + slideOutVertically(tween(300)) { -it / 4 })
        }, label = "caption"
    ) { (title, sub) ->
        Column {
            Txt(title, 32f, 800, track = -.03f, maxLines = 1)
            Spacer(Modifier.height(6.dp))
            Txt(sub, 11f, 700, alpha = .45f, track = .14f)
        }
    }
    if (total > 0 && s != null) Txt("%02d / %02d".format(index, total), 12f, 700, alpha = .35f, track = .1f,
        modifier = Modifier.align(Alignment.BottomEnd).padding(bottom = 2.dp))
}

@Composable
fun Prompt(value: String, onChange: (String) -> Unit) {
    val t = LocalType.current
    val focus = LocalFocusManager.current
    Column(Modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().heightIn(min = 72.dp), contentAlignment = Alignment.BottomStart) {
            if (value.isEmpty()) Txt("Write something worth keeping.", 24f, 600, alpha = .3f, serif = true)
            BasicTextField(
                value, onChange, Modifier.fillMaxWidth(),
                textStyle = TextStyle(color = Paper, fontSize = 24.sp, lineHeight = 28.sp, fontFamily = t.serif, fontWeight = FontWeight(600)),
                cursorBrush = SolidColor(Paper), maxLines = 3,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { focus.clearFocus() })
            )
        }
        Spacer(Modifier.height(8.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(Paper.copy(alpha = .14f)))
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), Arrangement.End) {
            Txt("${value.length} / 160", 11f, 700, alpha = .3f, track = .1f)
        }
    }
}

@Composable
fun SetButton(label: String, enabled: Boolean, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val down by src.collectIsPressedAsState()
    val sc by animateFloatAsState(if (down) .965f else 1f, spring(dampingRatio = .6f, stiffness = 400f), label = "press")
    val a by animateFloatAsState(if (enabled) 1f else .25f, tween(400), label = "en")
    Box(
        Modifier.fillMaxWidth().height(60.dp).scale(sc).alpha(a).clip(CircleShape).background(Paper)
            .clickable(src, null, enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Crossfade(label, label = "setlabel") { Txt(it, 17f, 800, color = Ink, track = .01f) } }
}

@Composable
fun Segmented(items: List<String>, selected: Int, pick: (Int) -> Unit) =
    Row(Modifier.clip(CircleShape).background(Paper.copy(alpha = .08f)).padding(4.dp)) {
        items.forEachIndexed { i, l ->
            val on = i == selected
            val bg by animateColorAsState(if (on) Paper else Paper.copy(alpha = 0f), tween(450), label = "segbg")
            val fg by animateColorAsState(if (on) Ink else Paper.copy(alpha = .55f), tween(450), label = "segfg")
            Box(Modifier.clip(CircleShape).background(bg).tap { pick(i) }.padding(horizontal = 18.dp, vertical = 15.dp)) {
                Txt(l, 14f, 700, color = fg)
            }
        }
    }

@Composable
fun RowScope.Action(label: String, on: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    val a by animateFloatAsState(if (!enabled) .2f else if (on) 1f else .6f, tween(400), label = "act")
    Box(Modifier.weight(1f).heightIn(min = 48.dp).tap { if (enabled) onClick() }, contentAlignment = Alignment.Center) {
        Txt(label, 15f, 700, alpha = a, track = .02f)
    }
}

@Composable
fun AutoSheet(
    every: Long, setEvery: (Long) -> Unit, onlyFavs: Boolean, setOnly: (Boolean) -> Unit,
    who: String, email: String, onEdit: () -> Unit,
) = Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(top = 8.dp, bottom = 32.dp)) {
    Txt("Auto change", 34f, 800, track = -.03f)
    Spacer(Modifier.height(6.dp))
    Txt("A new wall, on its own.", 20f, 500, alpha = .55f, serif = true)
    Spacer(Modifier.height(32.dp))
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(28.dp)) {
        listOf(0L, 6L, 12L, 24L).forEach { h ->
            val a by animateFloatAsState(if (h == every) 1f else .25f, tween(450), label = "ev")
            Txt(if (h == 0L) "Off" else "${h}h", 44f, 800, alpha = a, track = -.03f,
                modifier = Modifier.tap { setEvery(h) }.padding(vertical = 4.dp))
        }
    }
    Spacer(Modifier.height(28.dp))
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
        Txt("Rotate saved only", 17f, 700, modifier = Modifier.weight(1f))
        Switch(
            onlyFavs, setOnly,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Ink, checkedTrackColor = Paper, checkedBorderColor = Paper,
                uncheckedThumbColor = Paper.copy(alpha = .6f), uncheckedTrackColor = Paper.copy(alpha = .12f),
                uncheckedBorderColor = Color.Transparent
            )
        )
    }
    Spacer(Modifier.height(24.dp))
    Box(Modifier.fillMaxWidth().height(1.dp).background(Paper.copy(alpha = .1f)))
    Spacer(Modifier.height(20.dp))
    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Txt("Profile", 11f, 700, alpha = .4f, track = .16f)
            Spacer(Modifier.height(8.dp))
            Txt(who, 24f, 800, track = -.02f, maxLines = 1)
            if (email.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Txt(email, 13f, 500, alpha = .5f, maxLines = 1)
            }
            Spacer(Modifier.height(6.dp))
            Txt("On this device only", 11f, 700, alpha = .3f, track = .1f)
        }
        Txt("Edit", 15f, 700, alpha = .8f, modifier = Modifier.tap { onEdit() }.padding(16.dp))
    }
    Spacer(Modifier.height(18.dp))
    Txt("QuoteWalls ${BuildConfig.VERSION_NAME}", 11f, 700, alpha = .3f, track = .12f)
}

@Composable
fun StyleSheet(s: Spec, update: (Spec) -> Unit) =
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(top = 8.dp, bottom = 32.dp)) {
        Txt("Style", 34f, 800, track = -.03f)
        Spacer(Modifier.height(28.dp))
        OptionRow("Mood", Mood.entries, s.mood) { update(s.copy(mood = it)) }
        Spacer(Modifier.height(26.dp))
        OptionRow("Pattern", Pattern.entries, s.pattern) { update(s.copy(pattern = it)) }
        Spacer(Modifier.height(26.dp))
        OptionRow("Texture", Texture.entries, s.texture) { update(s.copy(texture = it)) }
        Spacer(Modifier.height(24.dp))
        Txt("QuoteWalls ${BuildConfig.VERSION_NAME}", 11f, 700, alpha = .3f, track = .12f)
    }

@Composable
fun <T : Enum<T>> OptionRow(title: String, items: List<T>, selected: T, pick: (T) -> Unit) = Column {
    Txt(title.uppercase(), 11f, 700, alpha = .4f, track = .16f)
    Spacer(Modifier.height(10.dp))
    Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(22.dp)) {
        items.forEach { item ->
            val a by animateFloatAsState(if (item == selected) 1f else .28f, tween(450), label = "opt")
            Txt(item.name.lowercase(), 24f, 800, alpha = a, track = -.02f,
                modifier = Modifier.tap { pick(item) }.padding(vertical = 12.dp))
        }
    }
}
