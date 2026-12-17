package com.mood.wall

import android.app.WallpaperManager
import android.content.Context
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.work.*
import android.content.ContentValues
import android.os.Build
import android.provider.MediaStore
import android.view.WindowManager
import android.graphics.Bitmap
import java.util.TimeZone
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.*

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
        setContent { MaterialTheme(darkColorScheme()) { Surface(Modifier.fillMaxSize()) { Home() } } }
    }
}

@Composable
fun <T> Chips(items: List<T>, selected: T, label: (T) -> String, pick: (T) -> Unit) =
    Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
        items.forEach { FilterChip(it == selected, { pick(it) }, { Text(label(it)) }) }
    }

@Composable
fun Home() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val p = remember { prefs(ctx) }
    var every by remember { mutableStateOf(p.getLong("h", 0)) }
    var target by remember { mutableStateOf(p.getInt("target", 3)) }
    var onlyFavs by remember { mutableStateOf(p.getBoolean("onlyFavs", false)) }
    var saved by remember { mutableStateOf(favs(ctx)) }
    var tab by remember { mutableStateOf("Discover") }
    var input by remember { mutableStateOf("") }
    var custom by remember { mutableStateOf<Spec?>(null) }
    var seed by remember { mutableStateOf(0) }
    val today = (slot(24) % quotes.size).toInt()
    val list = if (tab == "Saved") saved else quotes
    val pager = key(tab) { rememberPagerState(if (tab == "Discover") today else 0) { list.size } }
    val base = if (tab == "Create") custom else list.getOrNull(pager.currentPage)
    val current = base?.let { if (seed == 0) it else it.copy(seed = seed) }

    fun run(done: String, work: () -> Unit) = scope.launch {
        val ok = withContext(Dispatchers.Default) { runCatching(work).isSuccess }
        Toast.makeText(ctx, if (ok) done else "Failed", Toast.LENGTH_SHORT).show()
    }

    Column(Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(16.dp), Arrangement.spacedBy(12.dp)) {
        Chips(listOf("Discover", "Create", "Saved"), tab, { it }) { tab = it; seed = 0 }
        if (tab == "Create") {
            OutlinedTextField(input, { input = it.take(160); custom = if (input.isBlank()) null else analyze(input) },
                Modifier.fillMaxWidth(), label = { Text("Your quote") })
            custom?.let { s ->
                Chips(Mood.entries, s.mood, { it.name.lowercase() }) { custom = s.copy(mood = it) }
                Chips(Pattern.entries, s.pattern, { it.name.lowercase() }) { custom = s.copy(pattern = it) }
                Chips(Texture.entries, s.texture, { it.name.lowercase() }) { custom = s.copy(texture = it) }
                Box(Modifier.padding(horizontal = 56.dp)) { Preview(current!!) }
            }
        } else if (list.isEmpty()) Text("Nothing saved yet")
        else HorizontalPager(pager, contentPadding = PaddingValues(horizontal = 56.dp), pageSpacing = 12.dp) {
            Preview(if (it == pager.currentPage && current != null) current else list[it])
        }

        current?.let { s ->
            Button({ run("Wallpaper set") { apply(ctx, s, target) } }, Modifier.fillMaxWidth()) { Text("Set wallpaper") }
            Chips(listOf(1, 2, 3), target, { listOf("Home", "Lock", "Both")[it - 1] }) {
                target = it; p.edit().putInt("target", it).apply()
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton({ seed++ }) { Text("Remix") }
                val kept = s in saved
                OutlinedButton({
                    val all = p.getStringSet("favs", emptySet())!!
                    p.edit().putStringSet("favs", if (kept) all - s.encode() else all + s.encode()).apply()
                    saved = favs(ctx); seed = if (kept) 0 else seed
                }) { Text(if (kept) "Unsave" else "Save") }
                if (Build.VERSION.SDK_INT >= 29) OutlinedButton({ run("Saved to Pictures") { save(ctx, s) } }) { Text("Export") }
            }
        }

        Text("Auto change")
        Chips(listOf(0L, 6L, 12L, 24L), every, { if (it == 0L) "Off" else "${it}h" }) { every = it; schedule(ctx, it) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Switch(onlyFavs, { onlyFavs = it; p.edit().putBoolean("onlyFavs", it).apply() })
            Text("  Rotate saved only")
        }
    }
}

@Composable
fun Preview(s: Spec) {
    val ctx = LocalContext.current
    val img by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, s) {
        value = withContext(Dispatchers.Default) { render(ctx, s, 540, 1170).asImageBitmap() }
    }
    Box(Modifier.fillMaxWidth().aspectRatio(540f / 1170f).clip(RoundedCornerShape(24.dp))) {
        img?.let { Image(it, s.text, Modifier.fillMaxSize()) }
    }
}
