package com.mood.wall

import android.os.Build
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.CubicBezierEasing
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
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerSnapDistance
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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import kotlin.math.absoluteValue
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val RATIO = 540f / 1170f
private val CARD = RoundedCornerShape(28.dp)

/** Long, soft landing. Used for every zoom so the app has one pace. */
private val Cine = CubicBezierEasing(.22f, 1f, .36f, 1f)

/** Tap target handed from a poster to the full-screen preview. */
private class ZoomReq(val spec: Spec, val from: Rect, val lo: ImageBitmap?)

private const val WHEEL_TILT = 9f      // degrees of roll per page away from centre
private const val WHEEL_DROP = 26f     // dp the rim falls per page², the arc's sag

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
    var zoom by remember { mutableStateOf<ZoomReq?>(null) }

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

    // One detent per page, like a ratchet on a wheel.
    val lastPage = remember(pager) { intArrayOf(pager.currentPage) }
    LaunchedEffect(pager.currentPage) {
        if (pager.currentPage != lastPage[0]) {
            lastPage[0] = pager.currentPage
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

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
            if (tall) Masthead()
            Tabs(listOf("Discover", "Create", "Saved"), tab, saved.size) { tab = it; seed = 0 }

            if (tab == "Discover") CategoryRow(cat) { cat = it; seed = 0 }

            BoxWithConstraints(
                Modifier.weight(1f).fillMaxWidth().padding(vertical = 8.dp)
                    .graphicsLayer { alpha = heroAlpha.value },
                contentAlignment = Alignment.Center
            ) {
                val pageW = min(maxWidth * .72f, maxHeight * .86f * RATIO).coerceAtLeast(60.dp)
                val gap = 16.dp
                when {
                    tab == "Create" -> current?.let { c ->
                        Preview(c, Modifier.width(pageW), onOpen = { r, b -> zoom = ZoomReq(c, r, b) })
                    } ?: Ghost(Modifier.width(pageW))
                    list.isEmpty() -> Empty()
                    else -> HorizontalPager(
                        pager, Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = (maxWidth - pageW) / 2),
                        pageSize = PageSize.Fixed(pageW), pageSpacing = gap,
                        flingBehavior = PagerDefaults.flingBehavior(
                            state = pager,
                            pagerSnapDistance = PagerSnapDistance.atMost(3),
                            snapAnimationSpec = spring(dampingRatio = .85f, stiffness = 220f)
                        )
                    ) { page ->
                        val spec = if (page == pager.currentPage && current != null) current!! else list[page]
                        Box(
                            Modifier.fillMaxWidth().graphicsLayer {
                                // k > 0: page sits left of centre. All reads happen here, in the draw phase.
                                val k = ((pager.currentPage - page) + pager.currentPageOffsetFraction).coerceIn(-2.2f, 2.2f)
                                val a = k.absoluteValue.coerceIn(0f, 1f)
                                val fan = intro
                                // The wheel: roll about the card's own centre, sag along a parabola.
                                rotationZ = -k * WHEEL_TILT * fan
                                translationY = k * k * WHEEL_DROP.dp.toPx() * fan
                                // On launch the deck is stacked, then fans out to its seats.
                                translationX = k * (pageW + gap).toPx() * (1f - fan)
                                val sc = 1f - .15f * a
                                scaleX = sc; scaleY = sc
                                alpha = .28f + .72f * (1f - a)
                            },
                            contentAlignment = Alignment.Center
                        ) {
                            Preview(
                                spec, Modifier.fillMaxWidth(),
                                shift = { ((pager.currentPage - page) + pager.currentPageOffsetFraction) * 36f },
                                onOpen = { r, b ->
                                    // Side cards roll to centre first; the centre card opens.
                                    if (page == pager.currentPage) zoom = ZoomReq(spec, r, b)
                                    else scope.launch { pager.animateScrollToPage(page) }
                                }
                            )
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

        zoom?.let { z ->
            Zoom(
                z, kept = z.spec in saved, setLabel = listOf("Set wallpaper", "Applying…", "Done", "Couldn’t set")[phase],
                setReady = phase == 0,
                onKeep = { keep(z.spec) },
                onSet = { run("", main = true) { apply(ctx, z.spec, target) } },
                onClose = { zoom = null }
            )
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

/** Editorial masthead: a running head with the date, over a hairline. */
@Composable
fun Masthead() {
    val date = remember { java.text.SimpleDateFormat("EEE d MMM", java.util.Locale.getDefault()).format(java.util.Date()).uppercase() }
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Txt("QUOTEWALLS", 11f, 800, alpha = .55f, track = .24f)
            Spacer(Modifier.weight(1f))
            Txt(date, 11f, 700, alpha = .35f, track = .18f)
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Paper.copy(alpha = .12f)))
    }
}

@Composable
fun Tabs(items: List<String>, selected: String, savedCount: Int, pick: (String) -> Unit) =
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(16.dp), Alignment.Top) {
        items.forEach { t ->
            val a by animateFloatAsState(if (t == selected) 1f else .3f, tween(600), label = "tab")
            Row(Modifier.tap { pick(t) }.padding(vertical = 12.dp), verticalAlignment = Alignment.Top) {
                Txt(t, 25f, 800, alpha = a, track = -.03f)
                // A superscript tally, the way a footnote would sit.
                if (t == "Saved" && savedCount > 0) Txt("$savedCount", 13f, 600, alpha = a * .8f, serif = true, modifier = Modifier.padding(start = 3.dp, top = 1.dp))
            }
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
fun Preview(
    s: Spec, modifier: Modifier = Modifier, shift: () -> Float = { 0f },
    onOpen: ((Rect, ImageBitmap?) -> Unit)? = null,
) {
    val ctx = LocalContext.current
    val img by produceState<ImageBitmap?>(null, s) {
        delay(80) // debounce typing / fast swipes
        value = withContext(Dispatchers.Default) { render(ctx, s, 540, 1170).asImageBitmap() }
    }
    val where = remember { arrayOfNulls<LayoutCoordinates>(1) } // not state: must not recompose per frame
    Box(
        modifier.aspectRatio(RATIO).clip(CARD).background(Color(0xFF0A0A0A))
            .border(1.dp, Paper.copy(alpha = .08f), CARD)
            .onGloballyPositioned { where[0] = it }
            .then(
                if (onOpen != null) Modifier.tap {
                    where[0]?.takeIf { it.isAttached }?.let { c -> onOpen(c.boundsInRoot(), img) }
                } else Modifier
            )
    ) {
        // Parallax: the art lags the card, so the frame reads as a window.
        Crossfade(
            img, Modifier.fillMaxSize().graphicsLayer { translationX = shift(); scaleX = 1.08f; scaleY = 1.08f },
            tween(900), label = "wall"
        ) { b ->
            if (b != null) Image(b, s.text, Modifier.fillMaxSize())
        }
    }
}

/**
 * Full-screen preview. The card's own rectangle grows to the screen (position, size and corner radius
 * share one progress value), the art settles from its parallax crop and then drifts, very slowly.
 * Swipe down to hand it back; tap or back does the same.
 */
@Composable
private fun Zoom(
    z: ZoomReq, kept: Boolean, setLabel: String, setReady: Boolean,
    onKeep: () -> Unit, onSet: () -> Unit, onClose: () -> Unit,
) {
    val ctx = LocalContext.current
    val d = LocalDensity.current
    val scope = rememberCoroutineScope()
    val p = remember { Animatable(0f) }      // 0 = the card, 1 = the screen
    val pull = remember { Animatable(0f) }   // downward drag, px
    var closing by remember { mutableStateOf(false) }
    var chrome by remember { mutableStateOf(true) }
    val big by produceState<ImageBitmap?>(null, z.spec) {
        value = withContext(Dispatchers.Default) { full(ctx, z.spec).asImageBitmap() }
    }
    val drift by rememberInfiniteTransition(label = "drift")
        .animateFloat(0f, 1f, infiniteRepeatable(tween(18000, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "driftv")
    val chromeA by animateFloatAsState(if (chrome && !closing) 1f else 0f, tween(700), label = "chrome")

    fun close() {
        if (closing) return
        closing = true
        scope.launch {
            launch { pull.animateTo(0f, tween(650, easing = Cine)) }
            p.animateTo(0f, tween(700, easing = Cine))
            onClose()
        }
    }
    BackHandler { close() }
    LaunchedEffect(Unit) {
        p.animateTo(1f, tween(950, easing = Cine))
        delay(3200)
        chrome = false
    }

    BoxWithConstraints(
        Modifier.fillMaxSize()
            .pointerInput(Unit) { detectTapGestures { close() } }
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragEnd = {
                        if (pull.value > size.height * .1f) close()
                        else scope.launch { pull.animateTo(0f, spring(dampingRatio = .8f, stiffness = 300f)) }
                    },
                    onDragCancel = { scope.launch { pull.animateTo(0f) } },
                ) { change, dy ->
                    change.consume()
                    scope.launch { pull.snapTo((pull.value + dy).coerceAtLeast(0f)) }
                }
            }
    ) {
        val w = constraints.maxWidth.toFloat()
        val h = constraints.maxHeight.toFloat()
        val t = p.value
        val pullF = (pull.value / h).coerceIn(0f, .6f)

        // the dark behind: the rest of the app recedes as the wall arrives
        Box(Modifier.fillMaxSize().background(Ink.copy(alpha = (t * .96f * (1f - pullF * 1.4f)).coerceIn(0f, 1f))))

        val corner = lerp(with(d) { 28.dp.toPx() }, 0f, t) + pull.value * .12f
        Box(
            Modifier
                .offset { IntOffset(lerp(z.from.left, 0f, t).roundToInt(), lerp(z.from.top, 0f, t).roundToInt()) }
                .size(with(d) { lerp(z.from.width, w, t).toDp() }, with(d) { lerp(z.from.height, h, t).toDp() })
                .graphicsLayer { translationY = pull.value; val sc = 1f - pullF * .5f; scaleX = sc; scaleY = sc }
                .clip(RoundedCornerShape(with(d) { corner.toDp() })).background(Color(0xFF0A0A0A))
        ) {
            Crossfade(
                big ?: z.lo,
                Modifier.fillMaxSize().graphicsLayer {
                    // starts at the card's parallax crop, ends at 1.0, then breathes toward 1.06
                    val sc = lerp(1.08f, 1f, t) * (1f + .06f * drift * t)
                    scaleX = sc; scaleY = sc
                },
                tween(700), label = "zoomimg"
            ) { b -> if (b != null) Image(b, z.spec.text, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        }

        // quiet controls: they show up once the wall has landed, then step away
        if (chromeA > .02f) Box(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .graphicsLayer { alpha = chromeA * ((t - .8f) / .2f).coerceIn(0f, 1f) * (1f - pullF * 2f).coerceIn(0f, 1f) }
                .background(Brush.verticalGradient(listOf(Color.Transparent, Ink.copy(alpha = .62f))))
                .navigationBarsPadding().padding(horizontal = 24.dp).padding(top = 64.dp, bottom = 20.dp)
        ) {
            Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    Txt(z.spec.author.ifEmpty { "Yours" }, 24f, 600, alpha = .92f, serif = true)
                    Txt(if (kept) "Saved" else "Save", 15f, 700, alpha = if (kept) 1f else .7f,
                        modifier = Modifier.tap { if (chromeA > .5f) onKeep() }.padding(vertical = 14.dp, horizontal = 4.dp))
                }
                SetButton(setLabel, setReady && chromeA > .5f) { onSet() }
                Txt("SWIPE DOWN TO CLOSE", 10f, 700, alpha = .4f, track = .2f)
            }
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
fun Caption(s: Spec?, index: Int, total: Int) = Row(Modifier.fillMaxWidth().height(84.dp), verticalAlignment = Alignment.Bottom) {
    val line = s?.let { (it.author.ifEmpty { "Yours" }) to "${it.mood.name}  ·  ${it.pattern.name}  ·  ${it.texture.name}" } ?: ("" to "")
    if (s != null && total > 0) {
        // Big serif folio that rolls like an odometer as the wheel turns.
        AnimatedContent(
            index, Modifier.clipToBounds(),
            transitionSpec = {
                val up = targetState > initialState
                (fadeIn(tween(550)) + slideInVertically(tween(650, easing = Cine)) { if (up) it else -it }) togetherWith
                    (fadeOut(tween(250)) + slideOutVertically(tween(650, easing = Cine)) { if (up) -it else it })
            }, label = "folio"
        ) { i -> Txt("%02d".format(i), 60f, 500, alpha = .92f, serif = true, track = -.02f, line = 1f) }
        Spacer(Modifier.width(14.dp))
    }
    Box(Modifier.weight(1f).padding(bottom = 6.dp)) {
        AnimatedContent(
            line, Modifier.align(Alignment.BottomStart),
            transitionSpec = {
                (fadeIn(tween(700)) + slideInVertically(tween(700)) { it / 4 }) togetherWith
                    (fadeOut(tween(300)) + slideOutVertically(tween(300)) { -it / 4 })
            }, label = "caption"
        ) { (title, sub) ->
            Column {
                Txt(title, 28f, 800, track = -.03f, maxLines = 1)
                Spacer(Modifier.height(6.dp))
                Txt(sub, 10f, 700, alpha = .45f, track = .14f, maxLines = 1)
            }
        }
    }
    if (total > 0 && s != null) Txt("/ %02d".format(total), 12f, 700, alpha = .35f, track = .1f,
        modifier = Modifier.padding(bottom = 8.dp))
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
