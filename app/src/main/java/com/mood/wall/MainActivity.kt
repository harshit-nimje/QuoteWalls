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
import android.os.Build
import android.provider.MediaStore
import android.view.WindowManager
import android.graphics.Bitmap
import java.util.TimeZone
import java.util.concurrent.TimeUnit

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

/**
 * What the full-screen preview draws. Screen width, capped so a foldable cannot ask for a bitmap
 * nobody can see. Deliberately not cached: one of these is ~10 MB, and holding several to save a
 * re-render is how you run a phone out of heap.
 */
/**
 * 1.13.0 — the screen's own shape, not a fixed 540:1170. The preview was drawn at 2.1667 and the wallpaper at
 * the screen's ratio (2.2222 on a 1080×2400 phone), so the words sat at a different height in each and the wall
 * you set was not the wall you approved. Read through the same bounds as full().
 */
fun previewSize(ctx: Context): Pair<Int, Int> {
    val (sw, sh) = if (Build.VERSION.SDK_INT >= 30) {
        val b = ctx.getSystemService(WindowManager::class.java).maximumWindowMetrics.bounds
        minOf(b.width(), b.height()) to maxOf(b.width(), b.height())
    } else {
        val m = ctx.resources.displayMetrics
        m.widthPixels to m.heightPixels
    }
    val w = minOf(sw, 1440).coerceAtLeast(540)
    return w to (w * sh.toFloat() / sw).toInt().coerceAtLeast(w)
}

fun preview(ctx: Context, s: Spec): Bitmap = previewSize(ctx).let { (w, h) -> render(ctx, s, w, h) }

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
            val pick = list[(slot(hours) % list.size).toInt()]
            // "Vary the look": same words, a different scene and hour every slot
            val spec = if (p.getBoolean("vary", false)) pick.copy(seed = (slot(hours) % 9000).toInt() + 1) else pick
            apply(applicationContext, spec, p.getInt("target", 3))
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
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        super.onCreate(savedInstanceState)
        setContent { QuoteTheme { Root() } }
    }
}
