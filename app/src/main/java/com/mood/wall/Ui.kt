package com.mood.wall

import android.content.ClipboardManager
import android.content.Intent
import android.os.Build
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animate
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import kotlin.math.absoluteValue
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.Job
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
    var seedAt by remember { mutableStateOf(-1 to "") }   // the page a remix belongs to
    var byline by remember { mutableStateOf("") }
    var vary by remember { mutableStateOf(p.getBoolean("vary", false)) }
    var sheet by remember { mutableStateOf("") }
    var phase by remember { mutableStateOf(0) } // 0 idle, 1 busy, 2 done, 3 failed
    var zoom by remember { mutableStateOf<ZoomReq?>(null) }
    var dock by remember { mutableStateOf(false) }
    var switching by remember { mutableStateOf(false) }
    var composing by remember { mutableStateOf(false) }      // Create: the library, or the composer
    var mine by remember { mutableStateOf(creations(ctx)) }   // walls this person made
    var signedIn by remember { mutableStateOf(false) }
    var account by remember { mutableStateOf("") }
    var accountEmail by remember { mutableStateOf("") }
    var cloudBusy by remember { mutableStateOf(false) }
    var cloudMsg by remember { mutableStateOf("") }
    var light by remember { mutableStateOf(p.getBoolean("light", false)) }
    var configured by remember { mutableStateOf(false) }
    // 1.13.0 — a plain float, not an Animatable. Every drag event used to launch a coroutine that called
    // snapTo() on the arc, and snapTo() takes a mutex: the events queued behind each other, the arc lagged
    // behind the finger and the backlog landed out of order — the stutter when a shelf is thrown. A drag is
    // an assignment now; only the release animates.
    var slide by remember { mutableFloatStateOf(0f) } // the whole arc: -1 gone upward, 0 seated, +1 waiting below
    val cardPxRef = remember { intArrayOf(540) }      // the card's width in px, for the prefetch and the switch
    val dragRange = with(LocalDensity.current) { 320.dp.toPx() }

    val pool = if (tab == "Saved") saved else if (cat == Category.All) quotes else quotes.filter { it.category() == cat }
    val list = pool
    val today = (slot(24) % list.size.coerceAtLeast(1)).toInt()
    val pager = key(tab, cat, list.size) { rememberPagerState(if (tab == "Discover") today else 0) { list.size } }
    // Draw the neighbours before they are swiped to, so a card is never blank when it arrives.
    LaunchedEffect(pager.currentPage, list, tab) {
        if (tab == "Create") return@LaunchedEffect
        val w = cardPxRef[0]
        listOf(0, 1, -1, 2, -2, 3, -3).forEach { d -> list.getOrNull(pager.currentPage + d)?.let { prefetchWall(ctx, it, w) } }
    }
    val base = if (tab == "Create") custom else list.getOrNull(pager.currentPage)
    val current = base?.let { if (seed == 0 || seedAt != (pager.currentPage to tab)) it else it.copy(seed = seed) }
    val imeUp = WindowInsets.isImeVisible
    // The set-wallpaper dock belongs to a wall you are looking at, not to the shelf of them.
    val showDock = !imeUp && !(tab == "Create" && !composing)
    // The running head is a bonus tier: on short phones the poster keeps the height instead.
    val cfg = LocalConfiguration.current
    val tall = cfg.screenHeightDp > 700
    // Landscape phones, tablets and unfolded foldables: controls on the left, the wheel on the right.
    val wide = cfg.screenWidthDp >= 600 && cfg.screenWidthDp.toFloat() / cfg.screenHeightDp > 1.15f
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
        if (!on && Cloud.user != null) scope.launch { Cloud.push("saved", listOf(s)) }
    }

    fun saveCreation(s: Spec) {
        addCreation(ctx, s)
        mine = creations(ctx)
        composing = false
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        Toast.makeText(ctx, "Saved to your walls", Toast.LENGTH_SHORT).show()
        if (Cloud.user != null) scope.launch { Cloud.push("creations", listOf(s)) }
    }

    /** Push what is here, pull what is on the account, keep the union. Safe to call any time. */
    fun syncNow() = scope.launch {
        if (Cloud.user == null) return@launch
        cloudBusy = true
        val ok = withContext(Dispatchers.IO) {
            runCatching {
                Cloud.push("saved", saved).getOrThrow()
                Cloud.push("creations", mine).getOrThrow()
                mergeSaved(ctx, Cloud.pull("saved").getOrDefault(emptyList()))
                mergeCreations(ctx, Cloud.pull("creations").getOrDefault(emptyList()))
            }.isSuccess
        }
        saved = favs(ctx)
        mine = creations(ctx)
        cloudBusy = false
        cloudMsg = if (ok) "Synced." else "Sync failed — check your connection."
        Toast.makeText(ctx, cloudMsg, Toast.LENGTH_SHORT).show()
    }

    // Accounts: off unless the build carries credentials, and the app is whole either way.
    DisposableEffect(Unit) {
        Cloud.start(ctx)
        configured = Cloud.configured
        val off = Cloud.listen { u ->
            signedIn = u != null
            if (u != null) {
                accountEmail = u.email.orEmpty()
                account = u.displayName?.takeIf { it.isNotBlank() }
                    ?: accountEmail.substringBefore("@").ifBlank { "You" }
            }
        }
        onDispose { off() }
    }
    LaunchedEffect(Unit) {
        if (Cloud.user != null) {
            signedIn = true
            accountEmail = Cloud.user?.email.orEmpty()
            account = Cloud.user?.displayName?.takeIf { it.isNotBlank() }
                ?: accountEmail.substringBefore("@").ifBlank { "You" }
            syncNow()
        }
    }

    /** Swipe up = next shelf, down = previous. The old arc leaves, the new one fans in from below. */
    fun goCat(dir: Int, to: Category? = null) {
        if (tab != "Discover" || switching) return
        val n = Category.entries.size
        val next = to ?: Category.entries[(cat.ordinal + dir + n) % n]
        if (next == cat) return
        switching = true
        val target = if (next == Category.All) quotes else quotes.filter { it.category() == next }
        val first = (slot(24) % target.size.coerceAtLeast(1)).toInt()
        // 1.13.0 — the size the pager asks for, not a fixed 540: a pre-draw at a size the card never asks
        // for fills the cache with something nobody reads, and the arc still arrives empty.
        val pw = cardPxRef[0]
        val drawing = (-1..1).mapNotNull { target.getOrNull(first + it) }
            .map { sp -> scope.async { wall(ctx, sp, pw, (pw * 1170f / 540f).toInt()) } }
        scope.launch {
            animate(slide, -dir.toFloat(), animationSpec = tween(360, easing = FastOutLinearInEasing)) { x, _ -> slide = x }
            withTimeoutOrNull(900) { drawing.awaitAll() }   // never bring an empty arc in
            cat = next; seed = 0
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            slide = dir.toFloat()
            animate(slide, 0f, animationSpec = tween(850, easing = Cine)) { x, _ -> slide = x }
            switching = false
        }
    }

    // --- motion: intro, hero fade per tab, ambient colour that follows the mood ---
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    val intro by animateFloatAsState(if (shown) 1f else 0f, tween(1400, easing = FastOutSlowInEasing), label = "intro")
    // 1.13.0 — from .45, not 0: a tab change re-keys the pager, so a fade from zero faded in cards that had
    // not been drawn yet, which reads as the screen going black and coming back.
    val heroAlpha = remember(tab) { Animatable(.45f) }
    LaunchedEffect(tab) { heroAlpha.animateTo(1f, tween(900)) }
    val mood = current?.mood ?: Mood.REFLECT
    // 1.14.0 — the light behind the poster is the poster's own. The renderer tints a palette by hour and nudges
    // it by seed; the app ignored all of that for seven fixed mood pairs, so two CALM walls lit the room the
    // same way. Two clocks, too: the colours arrive at 2.4 s and 3.0 s, the breaths run at 9 s and 13 s, so the
    // field never comes back into step with itself.
    val pal = remember(current) { current?.let { paletteOf(it) } }
    val glow by animateColorAsState(pal?.let { Color(it.glow) } ?: mood.glow(), tween(2400, easing = Cine), label = "glow")
    val deep by animateColorAsState(pal?.let { Color(it.bottom) } ?: mood.deep(), tween(3000, easing = Cine), label = "deep")
    val breathe = rememberInfiniteTransition(label = "breathe")
    val pulse by breathe.animateFloat(0f, 1f, infiniteRepeatable(tween(9000, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "pulse")
    val swell by breathe.animateFloat(0f, 1f, infiniteRepeatable(tween(13000, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "swell")

    Box(
        Modifier.fillMaxSize().background(Ink).drawBehind {
            // the deep end of the wall, from the top, breathing on the slow clock
            drawRect(Brush.verticalGradient(listOf(deep.copy(alpha = .30f + .08f * swell), Color.Transparent), startY = 0f, endY = size.height * .85f))
            // the counter-light: the same wall coming up from under the dock, so the field has a floor
            drawRect(Brush.verticalGradient(listOf(Color.Transparent, glow.copy(alpha = .06f + .05f * pulse)), startY = size.height * .58f, endY = size.height))
            // the high glow drifts a little and breathes in size, so the light is never quite still
            val cx = size.width * (.5f + .018f * (pulse - .5f))
            val cy = size.height * (.40f + .012f * (swell - .5f))
            val r = size.width * (1.0f + .22f * pulse)
            drawCircle(Brush.radialGradient(listOf(glow.copy(alpha = .18f + .10f * swell), Color.Transparent), center = Offset(cx, cy), radius = r), radius = r, center = Offset(cx, cy))
        }
    ) {
        val header: @Composable () -> Unit = {
            Spacer(Modifier.height(10.dp))
            if (tall) Masthead()
            Tabs(listOf("Discover", "Create", "Saved"), tab, saved.size) { tab = it; seed = 0 }

            if (tab == "Discover") CategoryRow(cat) { c -> goCat(if (c.ordinal > cat.ordinal) 1 else -1, c) }
        }

        val stage: @Composable (Modifier) -> Unit = { mod ->
            BoxWithConstraints(
                mod.fillMaxWidth()
                    .draggable(
                        rememberDraggableState { dy -> slide = (slide + dy / dragRange).coerceIn(-1f, 1f) },
                        Orientation.Vertical, enabled = tab == "Discover" && !switching,
                        onDragStopped = { v ->
                            when {
                                slide < -.3f || v < -900f -> goCat(1)
                                slide > .3f || v > 900f -> goCat(-1)
                                else -> scope.launch {
                                    animate(slide, 0f, animationSpec = spring(dampingRatio = .8f, stiffness = 300f)) { x, _ -> slide = x }
                                }
                            }
                        }
                    )
                    .padding(vertical = 6.dp)
                    .graphicsLayer {
                        // 1.13.0 — was `1f - |slide|`: at the crossover of a shelf switch the stage hit zero
                        // and the screen went black until the incoming arc was drawn. The arc still leaves (it
                        // also travels .35 of the height); it just does not dissolve.
                        alpha = heroAlpha.value * (1f - .82f * slide.absoluteValue)
                        translationY = slide * size.height * .35f
                    },
                contentAlignment = Alignment.Center
            ) {
                val pageW = min(maxWidth * .78f, maxHeight * .94f * RATIO).coerceAtLeast(60.dp)
                // the card's own width in pixels, clamped: below 540 is a visible upscale, above 900 is
                // memory the full-screen preview needs (each card is w × w/RATIO × 4 bytes)
                val cardPx = with(LocalDensity.current) { pageW.toPx() }.roundToInt().coerceIn(540, 900)
                cardPxRef[0] = cardPx   // a plain array write: the prefetch needs it, and this must not recompose
                val gap = 16.dp
                when {
                    tab == "Create" && !composing -> MyWalls(mine, pageW, cardPx) { s, r, b -> zoom = ZoomReq(s, r, b) }
                    tab == "Create" -> current?.let { c ->
                        Preview(c, Modifier.width(pageW), px = cardPx, debounce = true, onOpen = { r, b -> zoom = ZoomReq(c, r, b) })
                    } ?: Ghost(Modifier.width(pageW))
                    list.isEmpty() -> Empty()
                    else -> HorizontalPager(
                        pager, Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = (maxWidth - pageW) / 2),
                        pageSize = PageSize.Fixed(pageW), pageSpacing = gap, beyondViewportPageCount = 2,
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
                                // the arc closes up as it leaves and fans open as it arrives
                                val fan = intro * (1f - .7f * slide.absoluteValue)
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
                                spec, Modifier.fillMaxWidth(), px = cardPx,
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
                if (tab == "Discover") ShelfRail(cat, Modifier.align(Alignment.CenterEnd).padding(end = 8.dp))
            }
        }

        val footer: @Composable () -> Unit = {
            val ready = current != null
            val made = current != null && mine.any { it.encode() == current!!.encode() }
            val kept = if (tab == "Create") made else current != null && current in saved
            val tools: @Composable () -> Unit = {
                Tools(
                    kept, ready, style = true,
                    onRemix = { seed++; seedAt = pager.currentPage to tab },
                    onKeep = { current?.let { if (tab == "Create") saveCreation(it) else keep(it) } },
                    onExport = { current?.let { s -> run("Saved to Pictures") { save(ctx, s) } } },
                    onStyle = {
                        if (tab == "Create") sheet = "style"
                        else current?.let { s0 ->
                            // make it yours: take this wall into the composer, with its look, and open Style
                            input = s0.text; byline = s0.author; custom = s0; manual = true
                            composing = true; tab = "Create"; sheet = "style"
                        }
                    }
                )
            }
            if (tab == "Create") {
                if (composing) {
                    Prompt(
                        input, byline,
                        onByline = { byline = it.take(40); custom = custom?.copy(author = byline) }
                    ) {
                        input = it.take(160)
                        val a = if (input.isBlank()) null else analyze(input).copy(author = byline)
                        custom = if (a != null && manual) custom?.let { c ->
                            a.copy(mood = c.mood, pattern = c.pattern, texture = c.texture, depth = c.depth,
                                layout = c.layout, face = c.face, hour = c.hour, seed = c.seed)
                        } ?: a else a
                    }
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 24.dp),
                        Arrangement.SpaceBetween, Alignment.CenterVertically
                    ) {
                        Txt("My walls", 15f, 700, alpha = .75f,
                            modifier = Modifier.tap { composing = false }.padding(vertical = 16.dp))
                        Box(Modifier.offset(x = 12.dp)) { tools() }
                    }
                } else {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
                        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                            Txt("YOUR WALLS", 11f, 700, alpha = .4f, track = .16f)
                            if (mine.isNotEmpty()) Txt("${mine.size}", 11f, 700, alpha = .35f, track = .1f)
                        }
                        Spacer(Modifier.height(12.dp))
                        SetButton("Create one", true) { input = ""; byline = ""; custom = null; manual = false; composing = true }
                    }
                }
            } else Caption(current, pager.currentPage + 1, list.size, tools)
        }

        val enterMod = Modifier.safeDrawingPadding()
            .graphicsLayer { alpha = intro; translationY = (1f - intro) * 32.dp.toPx() }
        if (wide) Row(enterMod) {
            Column(Modifier.weight(.42f).fillMaxHeight()) {
                header()
                Spacer(Modifier.weight(1f))
                footer()
                // room for the dock's closed state, which lives in the overlay below
                if (showDock) Spacer(Modifier.height(84.dp))
            }
            stage(Modifier.weight(.58f).fillMaxHeight())
        } else Column(enterMod) {
            header()
            stage(Modifier.weight(1f))
            footer()
            if (showDock) Spacer(Modifier.height(84.dp))
        }

        if (showDock) Dock(
            open = dock, setOpen = { dock = it }, phase = phase, ready = current != null, wide = wide,
            target = target,
            pickTarget = { target = it + 1; p.edit().putInt("target", target).apply(); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) },
            autoLabel = if (every == 0L) "Off" else "${every}h",
            onAuto = { dock = false; sheet = "auto" },
            onApply = { current?.let { s -> run("", main = true) { apply(ctx, s, target) } } }
        )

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
            sheetMaxWidth = 560.dp,
            containerColor = SheetGround, contentColor = Paper,
            scrimColor = Color.Black.copy(alpha = .4f),
            shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
            dragHandle = { BottomSheetDefaults.DragHandle(color = Paper.copy(alpha = .2f)) }
        ) {
            when (sheet) {
                "auto" -> AutoSheet(
                    every, { every = it; schedule(ctx, it) }, onlyFavs,
                    { onlyFavs = it; p.edit().putBoolean("onlyFavs", it).apply() },
                    vary, { vary = it; p.edit().putBoolean("vary", it).apply() },
                    who, p.getString("email", "").orEmpty(), signedIn, configured
                ) { sheet = "account" }

                "account" -> AccountSheet(
                    configured, signedIn, account.ifBlank { who }, accountEmail, cloudBusy, cloudMsg,
                    onGoogle = {
                        cloudBusy = true; cloudMsg = ""
                        scope.launch {
                            val r = Cloud.google(ctx)
                            cloudBusy = false
                            if (r.isSuccess) syncNow()
                            else cloudMsg = Cloud.errorLine(r.exceptionOrNull())
                        }
                    },
                    onPassword = { mail, pass, create ->
                        cloudBusy = true; cloudMsg = ""
                        scope.launch {
                            val r = if (create) Cloud.register(mail, pass, p.getString("name", "").orEmpty())
                            else Cloud.signIn(mail, pass)
                            cloudBusy = false
                            if (r.isSuccess) syncNow()
                            else cloudMsg = Cloud.errorLine(r.exceptionOrNull())
                        }
                    },
                    onSignOut = { Cloud.signOut(); signedIn = false; cloudMsg = "" },
                    onSync = { syncNow() },
                    onEdit = { sheet = ""; onEditProfile() },
                    onReset = { mail ->
                        cloudBusy = true; cloudMsg = ""
                        scope.launch {
                            val r = Cloud.resetPassword(mail)
                            cloudBusy = false
                            cloudMsg = if (r.isSuccess) "Reset link sent to ${mail.trim()}."
                            else Cloud.errorLine(r.exceptionOrNull())
                        }
                    },
                    onDelete = {
                        cloudBusy = true; cloudMsg = ""
                        scope.launch {
                            val r = Cloud.deleteAccount()
                            cloudBusy = false
                            if (r.isSuccess) { signedIn = false; account = ""; accountEmail = ""; cloudMsg = "Account deleted." }
                            else cloudMsg = Cloud.errorLine(r.exceptionOrNull())
                        }
                    },
                    light = light,
                    onLight = { light = it; setLight(it); p.edit().putBoolean("light", it).apply() },
                    onExport = {
                        val send = Intent(Intent.ACTION_SEND).setType("text/plain")
                            .putExtra(Intent.EXTRA_SUBJECT, "QuoteWalls library")
                            .putExtra(Intent.EXTRA_TEXT, libraryJson(ctx))
                        runCatching { ctx.startActivity(Intent.createChooser(send, "Export your walls")) }
                    },
                    onImport = {
                        val clip = ctx.getSystemService(ClipboardManager::class.java)
                        val text = clip?.primaryClip?.takeIf { it.itemCount > 0 }
                            ?.getItemAt(0)?.coerceToText(ctx)?.toString().orEmpty()
                        val added = importLibrary(ctx, text)
                        saved = favs(ctx); mine = creations(ctx)
                        val msg = if (added == null) "That is not a QuoteWalls library"
                        else if (added.first + added.second == 0) "Nothing new to import"
                        else "Imported ${added.first} saved \u00b7 ${added.second} made"
                        Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show()
                    }
                )

                "looks" -> custom?.let { c -> LooksSheet(c) { custom = it; manual = true } }

                else -> custom?.let { c -> StyleSheet(c, { custom = it; manual = true }) { sheet = "looks" } }
            }
        }
    }
}

/**
 * 1.14.0 — the sample book. Every scene across, every hour down, all drawn from the same line: the renderer is
 * deterministic and the pool draws off the UI thread, so forty versions of one sentence cost less than a swipe.
 * The cells are built from the look the sheet opened with, so tapping one re-draws nothing but its ring.
 */
@Composable
fun LooksSheet(s: Spec, update: (Spec) -> Unit) {
    val haptic = LocalHapticFeedback.current
    val base = remember(s.text, s.author) { s }
    val hours = Hour.entries.filter { it != Hour.AUTO }
    fun set(n: Spec) { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); update(n) }
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(top = 8.dp, bottom = 28.dp)) {
        Column(Modifier.padding(horizontal = 24.dp)) {
            Txt("Looks", 34f, 800, track = -.03f)
            Spacer(Modifier.height(6.dp))
            Txt("${Pattern.entries.size} scenes × ${hours.size} hours · tap one", 18f, 500, alpha = .55f, serif = true)
            Spacer(Modifier.height(14.dp))
        }
        hours.forEach { hr ->
            Row(
                Modifier.fillMaxWidth().padding(start = 24.dp, top = 10.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) { Txt(hr.label().uppercase(), 10f, 700, alpha = .4f, track = .16f) }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(horizontal = 24.dp)) {
                items(Pattern.entries.toList()) { pt ->
                    val cell = base.copy(pattern = pt, hour = hr)
                    SceneThumb(cell, pt == s.pattern && hr == s.hour, pt.label()) { set(cell) }
                }
            }
        }
    }
}

/** Editorial masthead: a running head with the date, over a hairline. */
@Composable
fun Masthead() {
    val date = remember { java.text.SimpleDateFormat("EEE d MMM", java.util.Locale.getDefault()).format(java.util.Date()).uppercase() }
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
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
    Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp), Arrangement.spacedBy(16.dp), Alignment.Top) {
        items.forEach { t ->
            val a by animateFloatAsState(if (t == selected) 1f else .3f, tween(600), label = "tab")
            Row(Modifier.press { pick(t) }.padding(vertical = 12.dp), verticalAlignment = Alignment.Top) {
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
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 24.dp),
        Arrangement.spacedBy(20.dp), Alignment.CenterVertically
    ) {
        Category.entries.forEach { c ->
            val on = c == selected
            val a by animateFloatAsState(if (on) 1f else .28f, tween(450), label = "cat")
            Box(Modifier.height(48.dp).press { pick(c) }, contentAlignment = Alignment.Center) {
                Txt(c.label, 15f, 700, alpha = a, track = .01f)
            }
        }
    }

@Composable
fun Preview(
    s: Spec, modifier: Modifier = Modifier, px: Int = 540, shift: () -> Float = { 0f },
    debounce: Boolean = false, lowRes: Boolean = false,
    onOpen: ((Rect, ImageBitmap?) -> Unit)? = null,
) {
    val ctx = LocalContext.current
    // 1.13.0 — the card is drawn at the width it is shown at. A fixed 540 was stretched into an 800–1,100 px
    // card: a 1.5–2× upscale, which is why small caps turned to mush ("UNSENT" read as "UNSET"). The words
    // are laid out in reference space (Art.kt), so a bigger bitmap is the same picture, only sharper.
    val rw = if (lowRes) (px / 4).coerceIn(126, 300) else px.coerceIn(360, 900)
    val rh = (rw * 1170f / 540f).toInt()
    // Already drawn? Show it on the first frame. Otherwise keep what is there until the new one is ready:
    // a card is never blanked, and a swap is one frame, not a fade through black.
    var img by remember { mutableStateOf(peekWall(s, rw, rh)?.asImageBitmap()) }
    val fade = remember { Animatable(if (img != null) 1f else 0f) }
    LaunchedEffect(s, rw) {
        peekWall(s, rw, rh)?.let { img = it.asImageBitmap(); return@LaunchedEffect }
        if (debounce) delay(140)
        img = wall(ctx, s, rw, rh, mini = lowRes).asImageBitmap()
    }
    LaunchedEffect(img != null) { if (img != null && fade.value < 1f) fade.animateTo(1f, tween(380)) }
    val where = remember { arrayOfNulls<LayoutCoordinates>(1) } // not state: must not recompose per frame
    Box(
        // 1.13.0 — a card with no image yet is the mood's own deep colour, not a hole: a poster waiting to be
        // printed reads as dark paper, where #0A0A0A read as a missing card.
        modifier.aspectRatio(RATIO).clip(CARD).background(s.mood.deep().copy(alpha = if (ThemeLight) .28f else .55f))
            .border(1.dp, Paper.copy(alpha = .08f), CARD)
            .onGloballyPositioned { where[0] = it }
            .then(
                if (onOpen != null) Modifier.tap {
                    where[0]?.takeIf { it.isAttached }?.let { c -> onOpen(c.boundsInRoot(), img) }
                } else Modifier
            )
    ) {
        // Parallax: the art lags the card, so the frame reads as a window.
        img?.let { b ->
            Image(
                b, s.text,
                Modifier.fillMaxSize().graphicsLayer { alpha = fade.value; translationX = shift(); scaleX = 1.08f; scaleY = 1.08f }
            )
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
    // Plain floats, not Animatable. Every drag event used to launch a coroutine to snapTo() an
    // Animatable, which fights its mutex; here a drag is an assignment and nothing else.
    var open by remember { mutableFloatStateOf(0f) }   // 0 = the card, 1 = the screen
    var pull by remember { mutableFloatStateOf(0f) }   // drag, px, positive is down
    var closing by remember { mutableStateOf(false) }
    var chrome by remember { mutableStateOf(true) }
    var settleJob by remember { mutableStateOf<Job?>(null) }
    val big by produceState<ImageBitmap?>(null, z.spec) {
        val (pw, ph) = previewSize(ctx)
        value = wall(ctx, z.spec, pw, ph).asImageBitmap()
    }
    val drift by rememberInfiniteTransition(label = "drift")
        .animateFloat(0f, 1f, infiniteRepeatable(tween(18000, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "driftv")
    val chromeA by animateFloatAsState(if (chrome && !closing) 1f else 0f, tween(700), label = "chrome")

    fun close() {
        if (closing) return
        closing = true
        settleJob?.cancel()
        scope.launch {
            launch { animate(pull, 0f, animationSpec = tween(650, easing = Cine)) { v, _ -> pull = v } }
            animate(open, 0f, animationSpec = tween(700, easing = Cine)) { v, _ -> open = v }
            onClose()
        }
    }
    BackHandler { close() }
    // Restarting on `closing` cancels the arrival animation the moment the hand takes over.
    LaunchedEffect(closing) {
        if (closing) return@LaunchedEffect
        animate(0f, 1f, animationSpec = tween(950, easing = Cine)) { v, _ -> open = v }
        delay(3200)
        chrome = false
    }

    BoxWithConstraints(
        Modifier.fillMaxSize()
            .pointerInput(Unit) { detectTapGestures { close() } }
            .pointerInput(Unit) {
                // One gesture, both directions: down hands the wall back, up throws it away.
                var travel = 0f
                detectVerticalDragGestures(
                    onDragStart = { travel = 0f; settleJob?.cancel() },
                    onDragEnd = {
                        if (travel > size.height * .1f || travel < -size.height * .08f) close()
                        else settleJob = scope.launch {
                            animate(pull, 0f, animationSpec = spring(dampingRatio = .8f, stiffness = 300f)) { v, _ -> pull = v }
                        }
                    },
                    onDragCancel = {
                        settleJob = scope.launch { animate(pull, 0f, animationSpec = tween(300)) { v, _ -> pull = v } }
                    },
                ) { change, dy ->
                    change.consume()
                    travel += dy
                    pull = (pull + dy).coerceIn(-size.height * .6f, size.height * .6f)
                }
            }
    ) {
        val w = constraints.maxWidth.toFloat()
        val h = constraints.maxHeight.toFloat()
        val t = open.coerceIn(0f, 1f)
        // h can be 0 for a frame while the overlay is measured; dividing by it produced NaN,
        // and NaN in a graphicsLayer or a corner radius is a native crash, not a Kotlin one.
        val pullF = if (h > 0f) (pull / h).coerceIn(0f, .6f) else 0f

        // the dark behind: the rest of the app recedes as the wall arrives
        Box(Modifier.fillMaxSize().background(Ink.copy(alpha = (t * .96f * (1f - pullF * 1.4f)).coerceIn(0f, 1f))))

        val corner = (lerp(with(d) { 28.dp.toPx() }, 0f, t) + pull * .12f).coerceAtLeast(0f)
        Box(
            Modifier
                .offset { IntOffset(lerp(z.from.left, 0f, t).roundToInt(), lerp(z.from.top, 0f, t).roundToInt()) }
                .size(with(d) { lerp(z.from.width, w, t).toDp() }, with(d) { lerp(z.from.height, h, t).toDp() })
                .graphicsLayer { translationY = pull; val sc = 1f - pullF * .5f; scaleX = sc; scaleY = sc }
                .clip(RoundedCornerShape(with(d) { corner.toDp() })).background(CardGround)
        ) {
            Crossfade(
                big ?: z.lo,
                Modifier.fillMaxSize().graphicsLayer {
                    // starts at the card's parallax crop, ends at 1.0, then breathes toward 1.06
                    val sc = lerp(1.08f, 1f, t) * (1f + .06f * drift * t)
                    scaleX = sc; scaleY = sc
                },
                tween(350), label = "zoomimg"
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
                    Column(Modifier.weight(1f)) {
                        Txt(z.spec.author.ifEmpty { "Yours" }, 24f, 600, alpha = .92f, serif = true)
                        Txt(z.spec.memory(), 15f, 500, alpha = .6f, serif = true, maxLines = 1)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        // 1.15.0 — the poster is already drawn at this size: hand that file to the share sheet
                        Txt("Share", 15f, 700, alpha = .7f,
                            modifier = Modifier.tap { if (chromeA > .5f) shareWall(ctx, z.spec) }
                                .padding(vertical = 14.dp, horizontal = 4.dp))
                        Spacer(Modifier.width(16.dp))
                        Txt(if (kept) "Saved" else "Save", 15f, 700, alpha = if (kept) 1f else .7f,
                            modifier = Modifier.tap { if (chromeA > .5f) onKeep() }.padding(vertical = 14.dp, horizontal = 4.dp))
                    }
                }
                SetButton(setLabel, setReady && chromeA > .5f) { onSet() }
                Txt("SWIPE DOWN TO CLOSE", 10f, 700, alpha = .4f, track = .2f)
            }
        }
    }
}

/** The walls you made, newest first. Tap one to open it full screen. */
@Composable
fun MyWalls(list: List<Spec>, pageW: Dp, px: Int = 540, onOpen: (Spec, Rect, ImageBitmap?) -> Unit) {
    if (list.isEmpty()) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Ghost(Modifier.width(pageW))
            Txt("Nothing of your own yet.", 20f, 500, alpha = .5f, serif = true)
        }
        return
    }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        list.forEach { s -> Preview(s, Modifier.width(pageW), px = px, onOpen = { r, b -> onOpen(s, r, b) }) }
        Spacer(Modifier.height(8.dp))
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

private fun fit(name: String) = when {
    name.length <= 8 -> 32f
    name.length <= 11 -> 28f
    name.length <= 14 -> 25f
    else -> 21f
}

/** The name is the headline; the tools sit on its line, flush right. The folio is a small serif under it. */
@Composable
fun Caption(s: Spec?, index: Int, total: Int, tools: @Composable () -> Unit) =
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).heightIn(min = 76.dp), verticalArrangement = Arrangement.Bottom) {
        val line = s?.let { (it.author.ifEmpty { "Yours" }) to it.memory() } ?: ("" to "")
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            AnimatedContent(
                line.first, Modifier.weight(1f).clipToBounds(),
                transitionSpec = {
                    // 1.13.0 — 700 ms in / 300 ms out per page meant the caption trailed the card by most of a
                    // second while the wheel turned, and restarted on every step of a scrub. 240 / 140 tracks it.
                    (fadeIn(tween(240)) + slideInVertically(tween(240)) { it / 4 }) togetherWith
                        (fadeOut(tween(140)) + slideOutVertically(tween(140)) { -it / 4 })
                }, label = "name"
            ) { n -> Txt(n, fit(n), 800, track = -.03f, maxLines = 1) }
            if (s != null) Box(Modifier.offset(x = 12.dp)) { tools() }
        }
        Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            if (s != null && total > 0) {
                // serif folio that rolls like an odometer as the wheel turns
                AnimatedContent(
                    index, Modifier.clipToBounds(),
                    transitionSpec = {
                        val up = targetState > initialState
                        (fadeIn(tween(180)) + slideInVertically(tween(240, easing = Cine)) { if (up) it else -it }) togetherWith
                            (fadeOut(tween(120)) + slideOutVertically(tween(200, easing = Cine)) { if (up) -it else it })
                    }, label = "folio"
                ) { i -> Txt("%02d".format(i), 22f, 500, alpha = .92f, serif = true) }
                Spacer(Modifier.width(12.dp))
            }
            AnimatedContent(
                line.second,
                transitionSpec = { fadeIn(tween(240)) togetherWith fadeOut(tween(160)) }, label = "sub"
            ) { t -> Txt(t, 16f, 500, alpha = .6f, serif = true, maxLines = 1) }
        }
    }

/** A vertical pip rail: which shelf you are on, and a hint that the wheel also moves up and down. */
@Composable
fun ShelfRail(selected: Category, modifier: Modifier = Modifier) =
    Column(modifier, Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) {
        Category.entries.forEach { c ->
            val h by animateDpAsState(if (c == selected) 22.dp else 5.dp, spring(dampingRatio = .7f, stiffness = 400f), label = "pipH")
            val a by animateFloatAsState(if (c == selected) .9f else .25f, tween(400), label = "pipA")
            Box(Modifier.width(3.dp).height(h).alpha(a).clip(CircleShape).background(Paper))
        }
    }

enum class Glyph { Remix, Heart, Export, Style }

@Composable
fun Tools(
    kept: Boolean, enabled: Boolean, style: Boolean,
    onRemix: () -> Unit, onKeep: () -> Unit, onExport: () -> Unit, onStyle: () -> Unit,
) = Row(verticalAlignment = Alignment.CenterVertically) {
    IconTap(Glyph.Remix, "Remix", enabled = enabled, onClick = onRemix)
    IconTap(Glyph.Heart, if (kept) "Saved" else "Save", on = kept, enabled = enabled, onClick = onKeep)
    if (Build.VERSION.SDK_INT >= 29) IconTap(Glyph.Export, "Export", enabled = enabled, onClick = onExport)
    if (style) IconTap(Glyph.Style, "Style", enabled = enabled, onClick = onStyle)
}

@Composable
fun IconTap(g: Glyph, label: String, on: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val down by src.collectIsPressedAsState()
    val press by animateFloatAsState(if (down) .8f else 1f, spring(dampingRatio = .5f, stiffness = 500f), label = "gp")
    var turns by remember { mutableStateOf(0) }
    val rot by animateFloatAsState(turns * 180f, tween(800, easing = Cine), label = "gr")
    val punch = remember { Animatable(1f) }
    val a by animateFloatAsState(if (!enabled) .2f else if (on) 1f else .78f, tween(300), label = "ga")
    LaunchedEffect(on) {
        if (on && g == Glyph.Heart) { punch.snapTo(.6f); punch.animateTo(1f, spring(dampingRatio = .35f, stiffness = 380f)) }
    }
    Box(
        Modifier.size(48.dp).semantics { contentDescription = label }
            .graphicsLayer { scaleX = press; scaleY = press; alpha = a }
            .clickable(src, null, enabled = enabled) { if (g == Glyph.Remix) turns++; onClick() },
        contentAlignment = Alignment.Center
    ) {
        Canvas(
            Modifier.size(24.dp).graphicsLayer {
                rotationZ = if (g == Glyph.Remix) rot else 0f
                val sc = if (g == Glyph.Heart) punch.value else 1f
                scaleX = sc; scaleY = sc
            }
        ) { drawGlyph(g, on, Paper) }
    }
}

/** Hand-drawn on a 24-unit grid: 1.8 round strokes, one idea per icon. */
private fun DrawScope.drawGlyph(g: Glyph, on: Boolean, c: Color) {
    val u = size.width / 24f
    val st = Stroke(1.8f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
    fun Path.m(x: Float, y: Float) = moveTo(x * u, y * u)
    fun Path.l(x: Float, y: Float) = lineTo(x * u, y * u)
    fun Path.q(cx: Float, cy: Float, x: Float, y: Float) = quadraticBezierTo(cx * u, cy * u, x * u, y * u)
    fun Path.b(x1: Float, y1: Float, x2: Float, y2: Float, x: Float, y: Float) = cubicTo(x1 * u, y1 * u, x2 * u, y2 * u, x * u, y * u)
    when (g) {
        Glyph.Heart -> {
            val h = Path().apply {
                m(12f, 20f)
                b(6f, 15.5f, 3f, 12.5f, 3f, 8.5f)
                b(3f, 5.8f, 5f, 4f, 7.4f, 4f)
                b(9.4f, 4f, 11f, 5.2f, 12f, 6.8f)
                b(13f, 5.2f, 14.6f, 4f, 16.6f, 4f)
                b(19f, 4f, 21f, 5.8f, 21f, 8.5f)
                b(21f, 12.5f, 18f, 15.5f, 12f, 20f)
                close()
            }
            if (on) drawPath(h, c, style = Fill)
            drawPath(h, c, style = st)
        }
        Glyph.Remix -> {
            val big = Path().apply {
                m(10.5f, 5f); q(11.5f, 11f, 17.5f, 12.5f); q(11.5f, 14f, 10.5f, 20f); q(9.5f, 14f, 3.5f, 12.5f); q(9.5f, 11f, 10.5f, 5f); close()
            }
            val spark = Path().apply {
                m(19f, 2.5f); q(19.4f, 4.6f, 21.5f, 5f); q(19.4f, 5.4f, 19f, 7.5f); q(18.6f, 5.4f, 16.5f, 5f); q(18.6f, 4.6f, 19f, 2.5f); close()
            }
            drawPath(big, c, style = st)
            drawPath(spark, c, style = Fill)
        }
        Glyph.Export -> {
            val arrow = Path().apply { m(12f, 3.5f); l(12f, 14.5f); m(7.5f, 10.5f); l(12f, 15f); l(16.5f, 10.5f) }
            val tray = Path().apply {
                m(4.5f, 15f); l(4.5f, 17.5f); q(4.5f, 20f, 7f, 20f); l(17f, 20f); q(19.5f, 20f, 19.5f, 17.5f); l(19.5f, 15f)
            }
            drawPath(arrow, c, style = st)
            drawPath(tray, c, style = st)
        }
        Glyph.Style -> {
            val rails = Path().apply {
                m(4f, 7f); l(6.5f, 7f); m(11.5f, 7f); l(20f, 7f)
                m(4f, 12f); l(12.5f, 12f); m(17.5f, 12f); l(20f, 12f)
                m(4f, 17f); l(5.5f, 17f); m(10.5f, 17f); l(20f, 17f)
            }
            drawPath(rails, c, style = st)
            drawCircle(c, 2.4f * u, Offset(9f * u, 7f * u), style = st)
            drawCircle(c, 2.4f * u, Offset(15f * u, 12f * u), style = st)
            drawCircle(c, 2.4f * u, Offset(8f * u, 17f * u), style = st)
        }
    }
}

/**
 * The bottom dock. Closed it is one pill. Opened, the pill stays put and a panel rises out of it:
 * where to set the wall, and auto change. The pill becomes Apply.
 */
@Composable
fun BoxScope.Dock(
    open: Boolean, setOpen: (Boolean) -> Unit, phase: Int, ready: Boolean, wide: Boolean,
    target: Int, pickTarget: (Int) -> Unit, autoLabel: String, onAuto: () -> Unit, onApply: () -> Unit,
) {
    val prog by animateFloatAsState(if (open) 1f else 0f, tween(650, easing = Cine), label = "dock")
    BackHandler(open) { setOpen(false) }
    LaunchedEffect(phase) { if (phase == 2) { delay(900); setOpen(false) } }

    if (prog > .01f) Box(Modifier.fillMaxSize().background(Ink.copy(alpha = .6f * prog)).tap { setOpen(false) })

    val shape = RoundedCornerShape(34.dp)
    val where = listOf("Home", "Lock", "Both")[(target - 1).coerceIn(0, 2)]
    val label = if (phase != 0) listOf("", "Applying…", "Done", "Couldn’t set")[phase] else if (open) "Apply to $where" else "Set wallpaper"
    Column(
        Modifier.align(if (wide) Alignment.BottomStart else Alignment.BottomCenter)
            .then(if (wide) Modifier.fillMaxWidth(.42f) else Modifier.fillMaxWidth()).safeDrawingPadding()
            .padding(horizontal = (24f - 12f * prog).dp).padding(bottom = (12f - 0f * prog).dp)
            .clip(shape).background(TrackGround.copy(alpha = prog))
            .border(1.dp, Paper.copy(alpha = .08f * prog), shape)
            .padding((12f * prog).dp)
    ) {
        AnimatedVisibility(
            open,
            enter = expandVertically(tween(600, easing = Cine)) + fadeIn(tween(500, delayMillis = 120)),
            exit = shrinkVertically(tween(450, easing = Cine)) + fadeOut(tween(220))
        ) {
            Column(Modifier.padding(horizontal = 6.dp).padding(top = 10.dp, bottom = 14.dp)) {
                Txt("SET AS", 11f, 700, alpha = .4f, track = .18f)
                Spacer(Modifier.height(12.dp))
                FluidSegment(listOf("Home", "Lock", "Both"), target - 1, pickTarget)
                Spacer(Modifier.height(6.dp))
                Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).tap { onAuto() }, verticalAlignment = Alignment.CenterVertically) {
                    Txt("Auto change", 16f, 700, modifier = Modifier.weight(1f))
                    Txt("$autoLabel  ›", 15f, 700, alpha = .55f)
                }
            }
        }
        SetButton(label, ready && phase == 0) { if (open) onApply() else setOpen(true) }
    }
}

/** A pill that stretches toward where it is going: the leading edge runs ahead, the trailing edge catches up. */
@Composable
fun FluidSegment(items: List<String>, selected: Int, pick: (Int) -> Unit) {
    val prev = remember { intArrayOf(selected) }
    val dir = remember(selected) { val d = selected - prev[0]; prev[0] = selected; d }
    BoxWithConstraints(Modifier.fillMaxWidth().height(56.dp).clip(CircleShape).background(Paper.copy(alpha = .08f))) {
        val pad = 4.dp
        val seg = (maxWidth - pad * 2) / items.size
        val fast = spring<Dp>(dampingRatio = .78f, stiffness = 650f)
        val slow = spring<Dp>(dampingRatio = .78f, stiffness = 230f)
        val left by animateDpAsState(pad + seg * selected, if (dir >= 0) slow else fast, label = "segL")
        val right by animateDpAsState(pad + seg * (selected + 1), if (dir >= 0) fast else slow, label = "segR")
        Box(
            Modifier.offset(x = left, y = pad).width((right - left).coerceAtLeast(0.dp)).height(maxHeight - pad * 2)
                .clip(CircleShape).background(Paper)
        )
        Row(Modifier.fillMaxSize().padding(horizontal = pad)) {
            items.forEachIndexed { i, l ->
                val fg by animateColorAsState(if (i == selected) Ink else Paper.copy(alpha = .6f), tween(300), label = "segfg")
                Box(Modifier.weight(1f).fillMaxHeight().press { pick(i) }, contentAlignment = Alignment.Center) { Txt(l, 15f, 700, color = fg) }
            }
        }
    }
}

@Composable
fun Prompt(value: String, byline: String, onByline: (String) -> Unit, onChange: (String) -> Unit) {
    val t = LocalType.current
    val focus = LocalFocusManager.current
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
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
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f).heightIn(min = 40.dp), contentAlignment = Alignment.CenterStart) {
                if (byline.isEmpty()) Txt("— by (optional)", 16f, 600, alpha = .3f, serif = true)
                BasicTextField(
                    byline, onByline, Modifier.fillMaxWidth(),
                    textStyle = TextStyle(color = Paper.copy(alpha = .85f), fontSize = 16.sp, fontFamily = t.serif, fontWeight = FontWeight(600)),
                    cursorBrush = SolidColor(Paper), maxLines = 1,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { focus.clearFocus() })
                )
            }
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
fun AutoSheet(
    every: Long, setEvery: (Long) -> Unit, onlyFavs: Boolean, setOnly: (Boolean) -> Unit,
    vary: Boolean, setVary: (Boolean) -> Unit,
    who: String, email: String, signedIn: Boolean, configured: Boolean, onAccount: () -> Unit,
) = Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(top = 8.dp, bottom = 32.dp)) {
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
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Txt("Vary the look", 17f, 700)
            Txt("Same quote, a new scene each time.", 15f, 500, alpha = .5f, serif = true)
        }
        Switch(
            vary, setVary,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Ink, checkedTrackColor = Paper, checkedBorderColor = Paper,
                uncheckedThumbColor = Paper.copy(alpha = .6f), uncheckedTrackColor = Paper.copy(alpha = .12f),
                uncheckedBorderColor = Color.Transparent
            )
        )
    }
    // 1.17.0 — a build with no Firebase project has no account, so it has no account row at all. The old sheet
    // offered "Sign in" and then explained, to a student, how to edit local.properties.
    if (configured) {
        Spacer(Modifier.height(24.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(Paper.copy(alpha = .1f)))
        Spacer(Modifier.height(20.dp))
        Row(Modifier.fillMaxWidth().heightIn(min = 64.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Txt("ACCOUNT", 11f, 700, alpha = .4f, track = .16f)
                Spacer(Modifier.height(8.dp))
                Txt(who, 24f, 800, track = -.02f, maxLines = 1)
                if (email.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Txt(email, 13f, 500, alpha = .5f, maxLines = 1)
                }
                Spacer(Modifier.height(6.dp))
                Txt(if (signedIn) "Synced to your account" else "On this device only", 11f, 700, alpha = .3f, track = .1f)
            }
            Txt(if (signedIn) "Account" else "Sign in", 15f, 700, alpha = .8f,
                modifier = Modifier.tap { onAccount() }.padding(16.dp))
        }
    }
    Spacer(Modifier.height(18.dp))
    Txt("QuoteWalls ${BuildConfig.VERSION_NAME}", 11f, 700, alpha = .3f, track = .12f)
}

private fun surprise(s: Spec): Spec {
    val rnd = kotlin.random.Random(System.nanoTime())
    return s.copy(
        mood = Mood.entries.random(rnd), pattern = Pattern.entries.random(rnd), texture = Texture.entries.random(rnd),
        hour = Hour.entries.random(rnd), depth = rnd.nextInt(3), seed = rnd.nextInt(1, 999)
    )
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Spacer(Modifier.height(26.dp))
    Txt(title.uppercase(), 11f, 700, alpha = .4f, track = .16f)
    Spacer(Modifier.height(12.dp))
    content()
}

/** A live thumbnail of the wall with one setting changed: you choose by looking, not by name. */
@Composable
private fun SceneThumb(s: Spec, on: Boolean, label: String, onClick: () -> Unit) {
    val ctx = LocalContext.current
    var img by remember { mutableStateOf(peekWall(s, 126, 273)?.asImageBitmap()) }
    LaunchedEffect(s) { img = wall(ctx, s, 126, 273, mini = true).asImageBitmap() }
    val ring by animateFloatAsState(if (on) 1f else 0f, tween(300), label = "ring")
    val shape = RoundedCornerShape(14.dp)
    Column(Modifier.press(onClick), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.width(66.dp).aspectRatio(RATIO).clip(shape).background(CardGround)
                .border((1f + 1.5f * ring).dp, Paper.copy(alpha = .1f + .8f * ring), shape)
        ) { img?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) } }
        Spacer(Modifier.height(6.dp))
        Txt(label, 12f, 700, alpha = .35f + .65f * ring, maxLines = 1)
    }
}

@Composable
private fun MoodDot(m: Mood, on: Boolean, onClick: () -> Unit) {
    val ring by animateFloatAsState(if (on) 1f else 0f, tween(300), label = "mring")
    Column(Modifier.press(onClick), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(48.dp).clip(CircleShape)
                .background(Brush.radialGradient(listOf(m.glow(), m.deep())))
                .border((1f + 2f * ring).dp, Paper.copy(alpha = .1f + .85f * ring), CircleShape)
        )
        Spacer(Modifier.height(6.dp))
        Txt(m.label(), 12f, 700, alpha = .35f + .65f * ring, maxLines = 1)
    }
}

@Composable
@OptIn(ExperimentalLayoutApi::class)
fun <T> Chips(items: List<T>, selected: T, label: (T) -> String, pick: (T) -> Unit) =
    FlowRow(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
        items.forEach { item ->
            val on = item == selected
            val bg by animateColorAsState(if (on) Paper else Paper.copy(alpha = .08f), tween(300), label = "chipbg")
            val fg by animateColorAsState(if (on) Ink else Paper.copy(alpha = .75f), tween(300), label = "chipfg")
            Box(
                Modifier.heightIn(min = 48.dp).clip(CircleShape).background(bg).press { pick(item) }.padding(horizontal = 18.dp),
                contentAlignment = Alignment.Center
            ) { Txt(label(item), 15f, 700, color = fg) }
        }
    }

/**
 * Everything a wall can be, in the order you would think of it: where it is, how it feels, when it
 * was, how far back it goes, how it is grained, how the words sit. A small live preview rides at the top.
 */
@Composable
fun StyleSheet(s: Spec, update: (Spec) -> Unit, onLooks: () -> Unit = {}) {
    val haptic = LocalHapticFeedback.current
    fun set(n: Spec) { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); update(n) }
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp).padding(top = 8.dp, bottom = 32.dp)
    ) {
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f).padding(end = 16.dp)) {
                Txt("Style", 34f, 800, track = -.03f)
                Spacer(Modifier.height(6.dp))
                Txt(s.memory(), 18f, 500, alpha = .55f, serif = true)
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Txt("Surprise me", 15f, 700, alpha = .85f,
                        modifier = Modifier.press { set(surprise(s)) }.padding(vertical = 14.dp))
                    Spacer(Modifier.width(18.dp))
                    Txt("Looks", 15f, 700, alpha = .85f,
                        modifier = Modifier.press(onLooks).padding(vertical = 14.dp))
                }
            }
            Preview(s, Modifier.width(84.dp), lowRes = true)
        }
        Section("Scene") {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(end = 24.dp)) {
                items(Pattern.entries.toList()) { pt ->
                    SceneThumb(s.copy(pattern = pt), pt == s.pattern, pt.label()) { set(s.copy(pattern = pt)) }
                }
            }
        }
        Section("Mood") {
            Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(18.dp)) {
                Mood.entries.forEach { m -> MoodDot(m, m == s.mood) { set(s.copy(mood = m)) } }
            }
        }
        Section("Hour") { Chips(Hour.entries.toList(), s.hour, { it.label() }) { set(s.copy(hour = it)) } }
        Section("Depth") { FluidSegment(listOf("Flat", "Layered", "Deep"), s.depth) { set(s.copy(depth = it)) } }
        Section("Texture") { Chips(Texture.entries.toList(), s.texture, { it.label() }) { set(s.copy(texture = it)) } }
        Section("Words") {
            Chips(Layout.entries.toList(), s.layout, { it.label() }) { set(s.copy(layout = it)) }
            Spacer(Modifier.height(8.dp))
            Chips(Face.entries.toList(), s.face, { it.label() }) { set(s.copy(face = it)) }
        }
        Spacer(Modifier.height(28.dp))
        Txt("QuoteWalls ${BuildConfig.VERSION_NAME}", 11f, 700, alpha = .3f, track = .12f)
    }
}
