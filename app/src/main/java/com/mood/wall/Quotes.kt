package com.mood.wall

enum class Mood { CALM, HOPE, COURAGE, REFLECT }      // colour
enum class Pattern { WAVES, DEPTH, BOKEH, HORIZON, AURORA, PEAKS, ECLIPSE, SILK, BLOOM, ASH }
enum class Texture { GRAIN, HAZE, SOFT, STOIC }       // texture

/** The wall's shelves. Derived from mood, so custom quotes land somewhere sensible. */
enum class Category(val label: String) { All("All"), Still("Still"), Brave("Brave"), Recall("Recall"), Hope("Hope") }

fun categoryOf(m: Mood): Category = when (m) {
    Mood.CALM -> Category.Still
    Mood.COURAGE -> Category.Brave
    Mood.REFLECT -> Category.Recall
    Mood.HOPE -> Category.Hope
}

fun Spec.category() = categoryOf(mood)

data class Spec(val text: String, val author: String, val mood: Mood, val pattern: Pattern, val texture: Texture, val seed: Int = 0) {
    fun encode() = listOf(text.replace("|", " "), author, mood, pattern, texture, seed).joinToString("|")
}

fun decode(s: String) = runCatching { s.split("|").let { Spec(it[0], it[1], Mood.valueOf(it[2]), Pattern.valueOf(it[3]), Texture.valueOf(it[4]), it[5].toInt()) } }.getOrNull()

val quotes = listOf(
    Spec("Adopt the pace of nature: her secret is patience.", "Emerson", Mood.CALM, Pattern.WAVES, Texture.HAZE),
    Spec("We suffer more often in imagination than in reality.", "Seneca", Mood.REFLECT, Pattern.DEPTH, Texture.GRAIN),
    Spec("Fortune favours the bold.", "Virgil", Mood.COURAGE, Pattern.HORIZON, Texture.STOIC),
    Spec("Nothing great was ever achieved without enthusiasm.", "Emerson", Mood.HOPE, Pattern.BOKEH, Texture.SOFT),
    Spec("He who has a why to live can bear almost any how.", "Nietzsche", Mood.COURAGE, Pattern.DEPTH, Texture.GRAIN),
    Spec("Our doubts are traitors.", "Shakespeare", Mood.HOPE, Pattern.HORIZON, Texture.HAZE),
    Spec("Very little is needed to make a happy life.", "Marcus Aurelius", Mood.CALM, Pattern.BOKEH, Texture.SOFT),
) + listOf(
    "What you do speaks so loudly that I cannot hear what you say." to "Emerson",
    "Luck is what happens when preparation meets opportunity." to "Seneca",
    "Difficulties strengthen the mind, as labour does the body." to "Seneca",
    "The soul is dyed the colour of its thoughts." to "Marcus Aurelius",
    "The impediment to action advances action." to "Marcus Aurelius",
    "First say to yourself what you would be, then do what you have to do." to "Epictetus",
    "No great thing is created suddenly." to "Epictetus",
    "Well begun is half done." to "Aristotle",
    "No one steps into the same river twice." to "Heraclitus",
    "Our life is frittered away by detail." to "Thoreau",
    "Only that day dawns to which we are awake." to "Thoreau",
    "To thine own self be true." to "Shakespeare",
    "How far that little candle throws his beams." to "Shakespeare",
    "Whatever you can do, or dream you can, begin it." to "Goethe",
    "We must cultivate our garden." to "Voltaire",
    "The heart has its reasons which reason does not know." to "Pascal",
    "It does not matter how slowly you go so long as you do not stop." to "Confucius",
    "No bird soars too high, if he soars with his own wings." to "Blake",
    "A thing of beauty is a joy for ever." to "Keats",
    "Energy and persistence conquer all things." to "Franklin",
    "Into each life some rain must fall." to "Longfellow",
    "Dripping water hollows out stone." to "Ovid"
).mapIndexed { i, (t, a) ->
    analyze(t).copy(author = a, pattern = Pattern.entries[i % Pattern.entries.size])
}

// shortcut: keyword match, swap for LLM call when nuance matters
fun analyze(text: String): Spec {
    val words = text.lowercase().split(Regex("[^a-z]+")).toSet()
    fun has(s: String) = s.split(" ").any { it in words }
    val mood = when {
        has("fear brave bold fight strength courage rise") -> Mood.COURAGE
        has("hope light dream begin new joy love") -> Mood.HOPE
        has("peace calm still quiet rest patience") -> Mood.CALM
        else -> Mood.REFLECT
    }
    val pattern = when {
        has("flow sea change time river patience") -> Pattern.WAVES
        has("light joy love star dream") -> Pattern.BOKEH
        has("forward path future rise begin journey") -> Pattern.HORIZON
        else -> Pattern.DEPTH
    }
    val texture = when (mood) { Mood.CALM -> Texture.HAZE; Mood.HOPE -> Texture.SOFT; Mood.COURAGE -> Texture.STOIC; Mood.REFLECT -> Texture.GRAIN }
    return Spec(text, "", mood, pattern, texture)
}
