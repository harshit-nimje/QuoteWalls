package com.mood.wall

import android.app.WallpaperManager
import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.work.*
import android.content.ContentValues
import android.content.Intent
import android.os.Build
import android.provider.MediaStore
import android.view.WindowManager
import android.graphics.Bitmap
import android.graphics.drawable.ColorDrawable
import java.util.TimeZone
import kotlin.random.Random
import java.util.concurrent.TimeUnit

fun prefs(ctx: Context) = ctx.getSharedPreferences("mood", 0)
fun favs(ctx: Context) = prefs(ctx).getStringSet("favs", emptySet())!!.sorted().mapNotNull(::decode)

/** The screen as the wallpaper sees it: full window bounds, the shape both surfaces are drawn in. */
private fun screenSize(ctx: Context): Pair<Int, Int> =
    if (Build.VERSION.SDK_INT >= 30) {
        val b = ctx.getSystemService(WindowManager::class.java).maximumWindowMetrics.bounds
        minOf(b.width(), b.height()) to maxOf(b.width(), b.height())
    } else {
        val m = ctx.resources.displayMetrics
        m.widthPixels to m.heightPixels
    }

fun full(ctx: Context, s: Spec): Bitmap {
    val (w, h) = screenSize(ctx)
    return render(ctx, s, w, h)
}

/**
 * 1.13.0 — the screen's own shape, not a fixed 540:1170. The preview was drawn at 2.1667 and the wallpaper at
 * the screen's ratio (2.2222 on a 1080×2400 phone), so the words sat at a different height in each and the wall
 * you set was not the wall you approved. Read through the same bounds as full().
 */
fun previewSize(ctx: Context): Pair<Int, Int> {
    val (sw, sh) = screenSize(ctx)
    val w = minOf(sw, 1440).coerceAtLeast(540)
    return w to (w * sh.toFloat() / sw).toInt().coerceAtLeast(w)
}

fun preview(ctx: Context, s: Spec): Bitmap = previewSize(ctx).let { (w, h) -> render(ctx, s, w, h) }

// flags: 1 home, 2 lock, 3 both
// 1.14.0 — the words sit a little high on the home screen (clear of the dock) and a little low on the lock
// screen (clear of the clock). One bitmap was handed to both, and the launcher crops each surface its own way.
private const val HOME_BIAS = -.02f
private const val LOCK_BIAS = .045f

fun apply(ctx: Context, s: Spec, flags: Int) {
    val wm = WallpaperManager.getInstance(ctx)
    val (w, h) = screenSize(ctx)
    if (flags and WallpaperManager.FLAG_SYSTEM != 0) wm.setBitmap(render(ctx, s, w, h, HOME_BIAS), null, true, WallpaperManager.FLAG_SYSTEM)
    if (flags and WallpaperManager.FLAG_LOCK != 0) wm.setBitmap(render(ctx, s, w, h, LOCK_BIAS), null, true, WallpaperManager.FLAG_LOCK)
}

fun save(ctx: Context, s: Spec) {
    val values = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, "quotewall_${System.currentTimeMillis()}.png")
        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
        put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/QuoteWalls")
    }
    // 1.18.0 — no `!!` on MediaStore. A full disk or a revoked store used to be a null-pointer crash in a
    // background coroutine; it is a thrown error now, which `run(...)` already turns into "Failed".
    val uri = ctx.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
        ?: error("Pictures is not writable")
    ctx.contentResolver.openOutputStream(uri)?.use {
        check(full(ctx, s).compress(Bitmap.CompressFormat.PNG, 100, it))
    } ?: error("Could not write the file")
}

/**
 * 1.15.0 — hand a rendered poster to the share sheet.
 *
 * The bitmap goes into MediaStore first and the sheet gets the content:// URI MediaStore handed back, with a
 * read grant. No FileProvider, no manifest entry, no permission: the file is already somewhere the receiver can
 * read, and it stays in Pictures/QuoteWalls where an export would have left it anyway.
 */
fun shareWall(ctx: Context, s: Spec) {
    val values = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, "quotewall_${System.currentTimeMillis()}.png")
        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
        put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/QuoteWalls")
    }
    val uri = ctx.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return
    ctx.contentResolver.openOutputStream(uri)?.use { full(ctx, s).compress(Bitmap.CompressFormat.PNG, 100, it) }
    val send = Intent(Intent.ACTION_SEND).setType("image/png")
        .putExtra(Intent.EXTRA_STREAM, uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    ctx.startActivity(Intent.createChooser(send, "Share this wall").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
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
            // 1.14.0 — a shuffle seeded by the slot, not `at % size`. The old pick was a metronome: with only
            // saved walls on, the same wall came back at the same hour every few days, for ever. The last wall
            // is skipped, so a two-wall library alternates instead of repeating.
            val at = slot(hours)
            val order = list.shuffled(Random(at))
            val last = p.getString("lastWall", "").orEmpty()
            val pick = order.firstOrNull { it.encode() != last } ?: order.first()
            // "Vary the look": same words, a different scene and hour every slot
            val spec = if (p.getBoolean("vary", false)) pick.copy(seed = (at % 9000).toInt() + 1) else pick
            apply(applicationContext, spec, p.getInt("target", 3))
            p.edit().putLong("last", at).putString("lastWall", pick.encode()).apply()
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
        val light = prefs(this).getBoolean("light", false)
        setLight(light)
        // 1.16.0 — the window is drawn before Compose is: in light mode the theme's black background showed as a
        // black frame under a paper app. Paint the same ground the first frame will.
        if (light) window.setBackgroundDrawable(ColorDrawable(0xFFF6F1E7.toInt()))
        enableEdgeToEdge(
            statusBarStyle = if (light) SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
            else SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = if (light) SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
            else SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        super.onCreate(savedInstanceState)
        setContent { QuoteTheme { Root() } }
    }
}
