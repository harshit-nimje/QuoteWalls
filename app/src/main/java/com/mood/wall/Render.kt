package com.mood.wall

import android.content.Context
import android.graphics.Bitmap
import android.util.LruCache
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import java.util.concurrent.Executors

/*
 * Where walls get drawn. The rules that keep scrolling clean:
 *  - one render per wall, ever: a request for something already being drawn joins it;
 *  - renders run on their own threads, a notch below the UI, so a swipe never waits on one;
 *  - the cache is big enough for a screenful of neighbours plus the full-screen preview;
 *  - callers can ask for neighbours ahead of time, so a card is drawn before it is swiped to.
 */

private fun pool(n: Int, prio: Int, name: String) = Executors.newFixedThreadPool(n) { r ->
    Thread(r, name).apply { priority = prio; isDaemon = true }
}.asCoroutineDispatcher()

private val cards = CoroutineScope(SupervisorJob() + pool(2, Thread.NORM_PRIORITY - 1, "wall"))
private val minis = CoroutineScope(SupervisorJob() + pool(1, Thread.MIN_PRIORITY + 2, "wall-mini"))

private val walls = object : LruCache<String, Bitmap>(
    (Runtime.getRuntime().maxMemory() / 4).toInt().coerceIn(24 shl 20, 72 shl 20)
) {
    override fun sizeOf(key: String, value: Bitmap) = value.byteCount
}

private val inflight = HashMap<String, Deferred<Bitmap>>()

private fun key(s: Spec, w: Int, h: Int) = "$s|$w|$h"

/** The wall if it is already drawn. Cheap enough to call while composing. */
fun peekWall(s: Spec, w: Int, h: Int): Bitmap? = walls.get(key(s, w, h))

/** Draw a wall (or wait for the draw already under way). [mini] puts small, unhurried work on its own thread. */
suspend fun wall(ctx: Context, s: Spec, w: Int, h: Int, mini: Boolean = false): Bitmap {
    val k = key(s, w, h)
    walls.get(k)?.let { return it }
    val app = ctx.applicationContext
    val job = synchronized(inflight) {
        inflight.getOrPut(k) {
            (if (mini) minis else cards).async {
                try {
                    render(app, s, w, h).also { walls.put(k, it) }
                } finally {
                    synchronized(inflight) { inflight.remove(k) }
                }
            }
        }
    }
    return job.await()
}

/**
 * Start drawing a card in the background. Does nothing if it is already there.
 *
 * 1.13.0 — the width is the caller's, because a card is drawn at the width it is shown at: a prefetch
 * that always asked for 540 filled the cache with a size the pager never asked for, and the card that
 * arrived was still blank.
 */
fun prefetchWall(ctx: Context, s: Spec, w: Int = 540) {
    val h = (w * 1170f / 540f).toInt()
    if (peekWall(s, w, h) != null) return
    cards.launch { runCatching { wall(ctx, s, w, h) } }
}

/** Blocking version for callers that are already off the main thread. */
fun cached(ctx: Context, s: Spec, w: Int, h: Int): Bitmap =
    peekWall(s, w, h) ?: render(ctx, s, w, h).also { walls.put(key(s, w, h), it) }
