package com.mood.wall

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * The walls someone made themselves, newest first.
 *
 * Kept as one newline-joined string rather than a StringSet because order is the point here: the
 * last thing you made should be the first thing you see. `Spec.encode()` replaces "|" in the text,
 * so a newline can never appear inside an entry.
 */
fun creations(ctx: Context): List<Spec> =
    prefs(ctx).getString("created", "").orEmpty()
        .split("\n").filter { it.isNotBlank() }.mapNotNull(::decode)

private fun write(ctx: Context, list: List<Spec>) =
    prefs(ctx).edit().putString("created", list.joinToString("\n") { it.encode() }).apply()

fun addCreation(ctx: Context, s: Spec) {
    write(ctx, (listOf(s) + creations(ctx)).distinctBy { it.encode() }.take(60))
}

fun removeCreation(ctx: Context, s: Spec) {
    write(ctx, creations(ctx).filterNot { it.encode() == s.encode() })
}

/** Union of what is here and what came back from the account. Local order wins. */
fun mergeCreations(ctx: Context, remote: List<Spec>) {
    if (remote.isEmpty()) return
    write(ctx, (creations(ctx) + remote).distinctBy { it.encode() }.take(60))
}

fun mergeSaved(ctx: Context, remote: List<Spec>) {
    if (remote.isEmpty()) return
    val all = prefs(ctx).getStringSet("favs", emptySet())!! + remote.map { it.encode() }
    prefs(ctx).edit().putStringSet("favs", all).apply()
}

/**
 * 1.14.0 — the whole library as one string.
 *
 * Saved walls are a StringSet and made walls one newline-joined string, and both are encoded Specs, so the
 * export is those strings and nothing else: no file, no provider, no permission. It leaves through the share
 * sheet as text and comes back through the clipboard, which is the one transport every phone already has.
 */
fun libraryJson(ctx: Context): String {
    val o = JSONObject()
    o.put("app", "QuoteWalls")
    o.put("v", 1)
    o.put("saved", JSONArray(prefs(ctx).getStringSet("favs", emptySet())!!.sorted()))
    o.put("created", JSONArray(creations(ctx).map { it.encode() }))
    return o.toString()
}

/** Merge an exported library back in. Returns (saved, made) added, or null when the text is not one of ours. */
fun importLibrary(ctx: Context, text: String): Pair<Int, Int>? = runCatching {
    val o = JSONObject(text.trim())
    if (o.optInt("v", 0) != 1) return null
    val hadSaved = prefs(ctx).getStringSet("favs", emptySet())!!.size
    val hadMade = creations(ctx).size
    val saved = o.optJSONArray("saved") ?: JSONArray()
    mergeSaved(ctx, (0 until saved.length()).mapNotNull { decode(saved.optString(it)) })
    val made = o.optJSONArray("created") ?: JSONArray()
    mergeCreations(ctx, (0 until made.length()).mapNotNull { decode(made.optString(it)) })
    (prefs(ctx).getStringSet("favs", emptySet())!!.size - hadSaved) to (creations(ctx).size - hadMade)
}.getOrNull()
