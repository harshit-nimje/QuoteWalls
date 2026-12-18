package com.mood.wall

import android.content.Context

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
