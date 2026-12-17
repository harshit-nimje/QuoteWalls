package com.mood.wall

import android.app.WallpaperManager
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.FlowRowScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import java.util.TimeZone
import java.util.concurrent.TimeUnit
import kotlin.math.absoluteValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

fun prefs(ctx: Context) = ctx.getSharedPreferences("mood", 0)
fun favs(ctx: Context) = prefs(ctx).getStringSet("favs", emptySet())!!.sorted().mapNotNull(::decode)

fun full(ctx: Context, s: Spec): Bitmap {
    if (Build.VERSION.SDK_INT >= 30) {
        val b = ctx.getSystemService(WindowManager::class.java).maximumWindowMetrics.bounds
        return render(ctx, s, minOf(b.width(), b.height()), maxOf(b.width(), b.height()))
    }
    val m = ctx.resources.displayMetrics
    return render(ctx, s, m.widthPixels, m.heightPixels)
}

// flags: 1 home, 2 lock, 3 both
fun apply(ctx: Context, s: Spec, flags: Int) {
    WallpaperManager.getInstance(ctx).setBitmap(full(ctx, s), null, true, flags)
}

fun save(ctx: Context, s: Spec) {
    val values = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, "quotewall_${System.currentTimeMillis()}.png")
        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
        put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/QuoteWalls")
    }
    val uri = ctx.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)!!
    ctx.contentResolver.openOutputStream(uri)!!.use { check(full(ctx, s).compress(Bitmap.CompressFormat.PNG, 100, it)) }
}

fun slot(hours: Long): Long {
    val now = System.currentTimeMillis()
    return (now + TimeZone.getDefault().getOffset(now)) / (hours * 3_600_000)
}

// Wakes hourly, changes only when a new slot starts
class Rotate(c: Context, p: WorkerParameters) : Worker(c, p) {
    override fun doWork(): Result = try {
        val p = prefs(applicationContext)
        val hours = p.getLong("h", 0)
        if (hours > 0 && p.getLong("last", -1) != slot(hours)) {
            val list = (if (p.getBoolean("onlyFavs", false)) favs(applicationContext) else emptyList()).ifEmpty { quotes }
            apply(applicationContext, list[(slot(hours) % list.size).toInt()], p.getInt("target", 3))
            p.edit().putLong("last", slot(hours)).apply()
        }
        Result.success()
    } catch (e: Exception) { Result.retry() }
}

fun schedule(ctx: Context, hours: Long) {
    prefs(ctx).edit().putLong("h", hours).remove("last").apply()
    val wm = WorkManager.getInstance(ctx)
    if (hours == 0L) { wm.cancelUniqueWork("rotate"); return }
    wm.enqueueUniquePeriodicWork("rotate", ExistingPeriodicWorkPolicy.CANCEL_AND_REENQUEUE,
        PeriodicWorkRequestBuilder<Rotate>(1, TimeUnit.HOURS).build())
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        setContent { QuoteWallsTheme { Home() } }
    }
}

private enum class Pane(val label: String) { Discover("Discover"), Create("Create"), Saved("Saved") }
private enum class Sheet { None, Auto, Style }

private const val HERO = 0.4615f // 9 : 19.5, a phone poster
private val Ease = CubicBezierEasing(.22f, .61f, .24f, 1f)
private val heroShape = RoundedCornerShape(26.dp)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Home() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val p = remember { prefs(ctx) }
    val t = QuoteWalls

    var pane by remember { mutableStateOf(Pane.Discover) }
    var target by remember { mutableIntStateOf(p.getInt("target", 3)) }
    var every by remember { mutableLongStateOf(p.getLong("h", 0)) }
    var onlyFavs by remember { mutableStateOf(p.getBoolean("onlyFavs", false)) }
    var saved by remember { mutableStateOf(favs(ctx)) }
    var base by remember { mutableStateOf<Spec?>(null) }
    var remix by remember { mutableIntStateOf(0) }
    var input by remember { mutableStateOf("") }
    var custom by remember { mutableStateOf<Spec?>(null) }
    var sheet by remember { mutableStateOf(Sheet.None) }
    var note by remember { mutableStateOf<String?>(null) }
    val flash = remember { Animatable(0f) }

    val today = (slot(24) % quotes.size).toInt()
    val shown = base?.let { if (remix == 0) it else it.copy(seed = it.seed + remix) }
    val isSaved = shown != null && saved.any { it.encode() == shown.encode() }

    fun say(m: String) {
        note = m
        scope.launch { delay(1900); if (note == m) note = null }
    }

    fun setWallpaper() {
        val s = shown ?: return
        scope.launch {
            val ok = withContext(Dispatchers.Default) { runCatching { apply(ctx, s, target) }.isSuccess }
            if (ok) {
                flash.snapTo(.5f)
                flash.animateTo(0f, tween(900, easing = LinearOutSlowInEasing))
                say("Wallpaper set")
            } else say("Could not set wallpaper")
        }
    }

    fun toggleSave() {
        val s = shown ?: return
        val all = p.getStringSet("favs", emptySet())!!.toMutableSet()
        val key = s.encode()
        val on = key in all
        if (on) all.remove(key) else all.add(key)
        p.edit().putStringSet("favs", all).apply()
        saved = favs(ctx)
        say(if (on) "Removed" else "Saved")
    }

    fun export() {
        val s = shown ?: return
        scope.launch {
            val ok = withContext(Dispatchers.Default) { runCatching { save(ctx, s) }.isSuccess }
            say(if (ok) "Saved to Pictures" else "Export failed")
        }
    }

    Box(Modifier.fillMaxSize().background(Ink.canvas)) {
        AmbientGlow(shown?.mood ?: Mood.REFLECT)

        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 22.dp)) {
            Row(Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("QuoteWalls", style = t.display(19f, FontWeight.W600), color = Ink.paper)
                Spacer(Modifier.weight(1f))
                GhostPill(if (every == 0L) "Auto off" else "Auto ${every}h") { sheet = Sheet.Auto }
            }

            Hairline()

            Tabs(pane) { pane = it; remix = 0; if (it == Pane.Create) base = custom }

            Box(Modifier.weight(1f).fillMaxWidth()) {
                AnimatedContent(
                    targetState = pane,
                    transitionSpec = {
                        (fadeIn(tween(460, easing = Ease)) + scaleIn(tween(460, easing = Ease), initialScale = .985f))
                            .togetherWith(fadeOut(tween(220)))
                    },
                    label = "pane",
                ) { tb ->
                    when (tb) {
                        Pane.Discover -> QuotePager(quotes, today) { base = it }
                        Pane.Saved -> if (saved.isEmpty()) EmptySaved() else QuotePager(saved, 0) { base = it }
                        Pane.Create -> SingleHero(custom) { base = it }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            if (pane == Pane.Create) {
                CreateField(input) {
                    input = it
                    custom = if (it.isBlank()) null else analyze(it)
                    base = custom
                }
                Spacer(Modifier.height(12.dp))
                MetaRow(shown, onEdit = { sheet = Sheet.Style })
                Spacer(Modifier.height(16.dp))
                PrimaryButton("Set wallpaper", shown != null) { setWallpaper() }
                Spacer(Modifier.height(4.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                    TextAction("Style") { sheet = Sheet.Style }
                    TextAction("Save", isSaved) { toggleSave() }
                }
            } else {
                MetaRow(shown)
                Spacer(Modifier.height(16.dp))
                PrimaryButton("Set wallpaper", shown != null) { setWallpaper() }
                Spacer(Modifier.height(4.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                    TextAction("Remix") { remix++ }
                    TextAction("Save", isSaved) { toggleSave() }
                    TextAction("Export") { export() }
                }
            }
            Spacer(Modifier.height(10.dp))
        }

        if (flash.value > .001f) {
            Box(Modifier.fillMaxSize().background(Ink.paper.copy(alpha = flash.value * .16f)))
        }

        AnimatedVisibility(note != null, modifier = Modifier.align(Alignment.BottomCenter), enter = fadeIn(tween(240)), exit = fadeOut(tween(320))) {
            Text(
                note ?: "",
                style = t.label(9f, track = .26f),
                color = Ink.canvas,
                modifier = Modifier.padding(bottom = 84.dp).background(Ink.paper, CircleShape).padding(horizontal = 16.dp, vertical = 9.dp),
            )
        }
    }

    if (sheet == Sheet.Auto) AutoSheet(every, onlyFavs, target,
        onEvery = { every = it; schedule(ctx, it) },
        onFavs = { onlyFavs = it; p.edit().putBoolean("onlyFavs", it).apply() },
        onTarget = { target = it; p.edit().putInt("target", it).apply() },
        onClose = { sheet = Sheet.None })

    if (sheet == Sheet.Style) StyleSheet(shown, onPick = { custom = it; base = it },
        onClose = { sheet = Sheet.None })
}

@Composable
private fun AmbientGlow(m: Mood) {
    val inf = rememberInfiniteTransition(label = "glow")
    val pulse by inf.animateFloat(
        .55f, 1f,
        infiniteRepeatable(tween(7600, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "pulse",
    )
    val c = accentOf(m)
    val radius = with(LocalDensity.current) { 430.dp.toPx() }
    Box(
        Modifier.fillMaxSize().background(
            Brush.radialGradient(
                listOf(c.copy(alpha = .15f * pulse), c.copy(alpha = .04f * pulse), Color.Transparent),
                center = Offset.Unspecified,
                radius = radius,
            )
        )
    )
}

@Composable
private fun Hairline() {
    Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.hairline))
}

@Composable
private fun Tabs(selected: Pane, onSelect: (Pane) -> Unit) {
    val t = QuoteWalls
    BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 12.dp)) {
        val cell = maxWidth / 3
        val indW = 16.dp
        val x by animateDpAsState(
            targetValue = cell * selected.ordinal.toFloat() + (cell - indW) / 2,
            animationSpec = tween(480, easing = Ease),
            label = "ind",
        )
        Row(Modifier.fillMaxWidth()) {
            Pane.entries.forEach { tb ->
                val on = tb == selected
                Box(
                    Modifier.weight(1f)
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onSelect(tb) }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(tb.label.uppercase(), style = t.label(9.5f, track = if (on) .3f else .2f), color = if (on) Ink.paper else Ink.muted)
                }
            }
        }
        Box(Modifier.align(Alignment.BottomStart).offset(x = x).width(indW).height(1.5.dp).background(Ink.paper, CircleShape))
    }
}

@Composable
private fun QuotePager(list: List<Spec>, start: Int, onSpec: (Spec) -> Unit) {
    val pager = rememberPagerState(initialPage = start.coerceIn(0, (list.size - 1).coerceAtLeast(0))) { list.size }
    LaunchedEffect(pager.currentPage) { list.getOrNull(pager.currentPage)?.let(onSpec) }
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val heroW = minOf(maxWidth, maxHeight * HERO)
        HorizontalPager(
            state = pager,
            contentPadding = PaddingValues(horizontal = 26.dp),
            pageSpacing = 14.dp,
            modifier = Modifier.fillMaxSize(),
        ) { page ->
            val off = ((pager.currentPage - page) + pager.currentPageOffsetFraction).absoluteValue
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Hero(
                    list.getOrNull(page),
                    Modifier.size(heroW, heroW / HERO).graphicsLayer {
                        val k = (1f - off).coerceIn(0f, 1f)
                        val s = .93f + .07f * k
                        scaleX = s
                        scaleY = s
                        alpha = .3f + .7f * k
                    },
                )
            }
        }
    }
}

@Composable
private fun SingleHero(spec: Spec?, onSpec: (Spec?) -> Unit) {
    LaunchedEffect(spec) { onSpec(spec) }
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val heroW = minOf(maxWidth * .82f, maxHeight * HERO)
        if (spec == null) {
            Box(
                Modifier.size(heroW, heroW / HERO).clip(heroShape).border(1.dp, Ink.hairline, heroShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "Your line,\non a wall.",
                    style = QuoteWalls.display(21f),
                    color = Ink.muted,
                    textAlign = TextAlign.Center,
                )
            }
        } else Hero(spec, Modifier.size(heroW, heroW / HERO))
    }
}

@Composable
private fun Hero(spec: Spec?, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val bmp by produceState<ImageBitmap?>(null, spec) {
        value = spec?.let { withContext(Dispatchers.Default) { render(ctx, it, 540, 1170).asImageBitmap() } }
    }
    val frames = remember { mutableStateOf<Pair<ImageBitmap?, ImageBitmap?>>(null to null) }
    LaunchedEffect(bmp) { bmp?.let { frames.value = frames.value.second to it } }
    val fade = remember { Animatable(0f) }
    LaunchedEffect(frames.value.second) {
        fade.snapTo(0f)
        fade.animateTo(1f, tween(680, easing = Ease))
    }

    Box(modifier.clip(heroShape).background(Ink.surface)) {
        frames.value.first?.let {
            Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
        frames.value.second?.let {
            Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alpha = fade.value)
        }
        if (frames.value.second == null) {
            val inf = rememberInfiniteTransition(label = "wait")
            val a by inf.animateFloat(.35f, .8f, infiniteRepeatable(tween(1400, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "waitA")
            Box(Modifier.fillMaxSize().background(Ink.surface.copy(alpha = a)))
        }
        Box(Modifier.matchParentSize().border(1.dp, Ink.hairline, heroShape))
    }
}

@Composable
private fun MetaRow(spec: Spec?, onEdit: (() -> Unit)? = null) {
    val t = QuoteWalls
    val accent = accentOf(spec?.mood ?: Mood.REFLECT)
    Row(
        Modifier.fillMaxWidth().then(if (onEdit != null) Modifier.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onEdit() } else Modifier),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(5.dp).background(accent, CircleShape))
        Spacer(Modifier.width(9.dp))
        Text(
            if (spec == null) "Awaiting your words" else "${spec.mood.name} · ${spec.pattern.name} · ${spec.texture.name}",
            style = t.label(9f, track = .22f),
            color = Ink.muted,
        )
        if (onEdit != null) {
            Spacer(Modifier.weight(1f))
            Text("Edit", style = t.label(9f, track = .22f), color = Ink.paper)
        }
    }
}

@Composable
private fun PrimaryButton(text: String, enabled: Boolean, onClick: () -> Unit) {
    val press = remember { MutableInteractionSource() }
    val down by press.collectIsPressedAsState()
    val scale by animateFloatAsState(
        if (down) .975f else 1f,
        spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMediumLow),
        label = "press",
    )
    Box(
        Modifier.fillMaxWidth().graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(CircleShape)
            .background(if (enabled) Ink.paper else Ink.paper.copy(alpha = .1f))
            .clickable(enabled = enabled, interactionSource = press, indication = ripple(color = Ink.canvas), onClick = onClick)
            .padding(vertical = 17.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text.uppercase(), style = QuoteWalls.label(10f, track = .28f), color = if (enabled) Ink.canvas else Ink.muted)
    }
}

@Composable
private fun TextAction(text: String, active: Boolean = false, onClick: () -> Unit) {
    val press = remember { MutableInteractionSource() }
    val down by press.collectIsPressedAsState()
    val dim by animateFloatAsState(if (down) .55f else 1f, tween(140), label = "dim")
    Box(
        Modifier.clip(CircleShape)
            .clickable(interactionSource = press, indication = ripple(), onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp),
    ) {
        Text(
            text.uppercase(),
            style = QuoteWalls.label(9f, track = .24f),
            color = if (active) Ink.paper else Ink.muted.copy(alpha = dim),
        )
    }
}

@Composable
private fun GhostPill(text: String, onClick: () -> Unit) {
    Box(
        Modifier.clip(CircleShape)
            .border(1.dp, Ink.hairline, CircleShape)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = ripple(), onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 8.dp),
    ) {
        Text(text.uppercase(), style = QuoteWalls.label(8.5f, track = .22f), color = Ink.muted)
    }
}

@Composable
private fun CreateField(value: String, onValue: (String) -> Unit) {
    val t = QuoteWalls
    val focus = remember { MutableInteractionSource() }
    val focused by focus.collectIsFocusedAsState()
    val rule by animateFloatAsState(if (focused) 1f else .55f, tween(320), label = "rule")
    Column(Modifier.fillMaxWidth()) {
        BasicTextField(
            value = value,
            onValueChange = { onValue(it.take(160)) },
            textStyle = t.display(22f).copy(color = Ink.paper),
            cursorBrush = SolidColor(Ink.ember),
            interactionSource = focus,
            maxLines = 3,
            modifier = Modifier.fillMaxWidth(),
            decorationBox = { inner ->
                Box {
                    if (value.isEmpty()) Text("Type a line…", style = t.display(22f).copy(color = Ink.muted.copy(alpha = .55f)))
                    inner()
                }
            },
        )
        Spacer(Modifier.height(10.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.paper.copy(alpha = .12f + .5f * rule)))
    }
}

@Composable
private fun EmptySaved() {
    Column(
        Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("Nothing\nsaved yet.", style = QuoteWalls.display(30f), color = Ink.paper, textAlign = TextAlign.Center)
        Spacer(Modifier.height(14.dp))
        Text("Tap save on a quote you love.", style = QuoteWalls.label(9f, track = .2f), color = Ink.muted)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SheetFrame(title: String, onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Ink.surface,
        scrimColor = Color.Black.copy(alpha = .6f),
        dragHandle = { Box(Modifier.padding(vertical = 12.dp).size(34.dp, 2.dp).background(Ink.hairline, CircleShape)) },
    ) {
        Column(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 34.dp)) {
            Text(title, style = QuoteWalls.display(26f), color = Ink.paper)
            Spacer(Modifier.height(20.dp))
            content()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun AutoSheet(every: Long, onlyFavs: Boolean, target: Int, onEvery: (Long) -> Unit, onFavs: (Boolean) -> Unit, onTarget: (Int) -> Unit, onClose: () -> Unit) {
    SheetFrame("Auto change", onClose) {
        Text("New quote on your wall, on a rhythm.", style = QuoteWalls.body(12.5f), color = Ink.muted)
        Spacer(Modifier.height(18.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(0L to "Off", 6L to "6 h", 12L to "12 h", 24L to "24 h").forEach { (h, l) ->
                Pill(l, every == h, onClick = { onEvery(h) })
            }
        }
        Spacer(Modifier.height(22.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(1 to "Home", 2 to "Lock", 3 to "Both").forEach { (v, l) ->
                Pill(l, target == v, onClick = { onTarget(v) })
            }
        }
        Spacer(Modifier.height(22.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Rotate saved only", style = QuoteWalls.label(9.5f, track = .18f), color = Ink.paper)
            Spacer(Modifier.weight(1f))
            Switch(
                checked = onlyFavs,
                onCheckedChange = onFavs,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Ink.canvas,
                    checkedTrackColor = Ink.paper,
                    uncheckedThumbColor = Ink.muted,
                    uncheckedTrackColor = Ink.canvas,
                    uncheckedBorderColor = Ink.hairline,
                ),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun StyleSheet(spec: Spec?, onPick: (Spec) -> Unit, onClose: () -> Unit) {
    val s = spec ?: Spec("", "", Mood.REFLECT, Pattern.DEPTH, Texture.GRAIN)
    SheetFrame("Style", onClose) {
        Group("Mood") {
            Mood.entries.forEach { m -> Pill(m.name.lowercase(), s.mood == m, accentOf(m)) { onPick(s.copy(mood = m)) } }
        }
        Spacer(Modifier.height(18.dp))
        Group("Form") {
            Pattern.entries.forEach { pt -> Pill(pt.name.lowercase(), s.pattern == pt) { onPick(s.copy(pattern = pt)) } }
        }
        Spacer(Modifier.height(18.dp))
        Group("Texture") {
            Texture.entries.forEach { tx -> Pill(tx.name.lowercase(), s.texture == tx) { onPick(s.copy(texture = tx)) } }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Group(label: String, content: @Composable FlowRowScope.() -> Unit) {
    Column {
        Text(label.uppercase(), style = QuoteWalls.label(8.5f, track = .26f), color = Ink.muted)
        Spacer(Modifier.height(10.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
    }
}

@Composable
private fun Pill(text: String, selected: Boolean, accent: Color = Ink.paper, onClick: () -> Unit) {
    val press = remember { MutableInteractionSource() }
    val down by press.collectIsPressedAsState()
    val scale by animateFloatAsState(if (down) .95f else 1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium), label = "pill")
    Box(
        Modifier.graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(CircleShape)
            .background(if (selected) accent else Color.Transparent)
            .border(1.dp, if (selected) Color.Transparent else Ink.hairline, CircleShape)
            .clickable(interactionSource = press, indication = ripple(), onClick = onClick)
            .padding(horizontal = 15.dp, vertical = 9.dp),
    ) {
        Text(
            text.uppercase(),
            style = QuoteWalls.label(9f, track = .2f),
            color = if (selected) Ink.canvas else Ink.muted,
        )
    }
}
