package com.mood.wall

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlin.random.Random

/**
 * 1.15.0 — today's wall, on the home screen, without setting a wallpaper.
 *
 * The poster is the product, so the widget is the poster and not a line of text: one render a day, seeded by
 * the day, at the size a widget is rather than a wallpaper's. Rendering takes ~100 ms, which is too long for the
 * broadcast's main thread, so the update goes through goAsync() and the same render() the app uses — no second
 * renderer, no second look.
 */
class WallWidget : AppWidgetProvider() {

    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        val app = ctx.applicationContext
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                val bmp = render(app, today(), 420, 840)
                val tap = PendingIntent.getActivity(
                    app, 0, Intent(app, MainActivity::class.java),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                for (id in ids) {
                    val views = RemoteViews(app.packageName, R.layout.widget_wall)
                    views.setImageViewBitmap(R.id.wall, bmp)
                    views.setOnClickPendingIntent(R.id.wall, tap)
                    mgr.updateAppWidget(id, views)
                }
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        /** The day's wall: stable for a day, different tomorrow, and never the same look twice in a row. */
        fun today(): Spec {
            val day = slot(24)
            val order = quotes.shuffled(Random(day))
            return order.first().copy(seed = (day % 9000).toInt() + 1)
        }
    }
}
