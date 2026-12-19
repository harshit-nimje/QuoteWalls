package com.mood.wall

enum class Mood { CALM, HOPE, COURAGE, REFLECT, LONGING, WONDER }      // colour
enum class Pattern { WAVES, DEPTH, BOKEH, HORIZON, AURORA, PEAKS, ECLIPSE, SILK, BLOOM, ASH, RAIN, WINDOW, STARS, DUNES, EMBER, LEAK }
enum class Texture { GRAIN, HAZE, SOFT, STOIC }       // texture
enum class Hour { AUTO, DAWN, DAY, GOLDEN, DUSK, NIGHT }   // when the memory happened
enum class Layout { AUTO, LOWER, CENTER, RAIL }            // where the words sit
enum class Face { SERIF, SANS, CAPS }                      // how the words look

/** The wall's shelves. Derived from mood, so custom quotes land somewhere sensible. */
enum class Category(val label: String) {
    All("All"), Still("Still"), Brave("Brave"), Recall("Recall"), Hope("Hope"), Wonder("Wonder"), Yearn("Yearn")
}

fun categoryOf(m: Mood): Category = when (m) {
    Mood.CALM -> Category.Still
    Mood.COURAGE -> Category.Brave
    Mood.REFLECT -> Category.Recall
    Mood.HOPE -> Category.Hope
    Mood.WONDER -> Category.Wonder
    Mood.LONGING -> Category.Yearn
}

fun Spec.category() = categoryOf(mood)

/**
 * One wall. The first six fields are the original format; the rest are optional and only written
 * when they differ from the default, so walls saved by older builds decode (and re-encode) unchanged.
 *
 * depth: 0 flat, 1 layered, 2 deep (fog, rays, a near foreground out of focus).
 */
data class Spec(
    val text: String, val author: String, val mood: Mood, val pattern: Pattern, val texture: Texture,
    val seed: Int = 0,
    val depth: Int = 1, val layout: Layout = Layout.AUTO, val face: Face = Face.SERIF, val hour: Hour = Hour.AUTO,
) {
    fun encode(): String {
        val base = listOf(text.replace("|", " "), author.replace("|", " "), mood, pattern, texture, seed)
        val extra = depth != 1 || layout != Layout.AUTO || face != Face.SERIF || hour != Hour.AUTO
        return (if (extra) base + listOf(depth, layout, face, hour) else base).joinToString("|")
    }
}

fun decode(s: String) = runCatching {
    s.split("|").let { f ->
        Spec(
            f[0], f[1], Mood.valueOf(f[2]), Pattern.valueOf(f[3]), Texture.valueOf(f[4]), f[5].toInt(),
            depth = f.getOrNull(6)?.toIntOrNull()?.coerceIn(0, 2) ?: 1,
            layout = f.getOrNull(7)?.let { v -> runCatching { Layout.valueOf(v) }.getOrNull() } ?: Layout.AUTO,
            face = f.getOrNull(8)?.let { v -> runCatching { Face.valueOf(v) }.getOrNull() } ?: Face.SERIF,
            hour = f.getOrNull(9)?.let { v -> runCatching { Hour.valueOf(v) }.getOrNull() } ?: Hour.AUTO,
        )
    }
}.getOrNull()

// ---- Words for the controls -------------------------------------------------------------------

fun Mood.label() = name.lowercase()
fun Texture.label() = when (this) { Texture.GRAIN -> "film grain"; Texture.HAZE -> "haze"; Texture.SOFT -> "soft"; Texture.STOIC -> "stoic" }
fun Hour.label() = when (this) {
    Hour.AUTO -> "auto"; Hour.DAWN -> "dawn"; Hour.DAY -> "overcast"; Hour.GOLDEN -> "golden hour"; Hour.DUSK -> "dusk"; Hour.NIGHT -> "night"
}
fun Layout.label() = name.lowercase()
fun Face.label() = when (this) { Face.SERIF -> "serif"; Face.SANS -> "sans"; Face.CAPS -> "small caps" }
fun depthLabel(d: Int) = listOf("flat", "layered", "deep")[d.coerceIn(0, 2)]
fun Pattern.label() = when (this) {
    Pattern.WAVES -> "water"; Pattern.DEPTH -> "ripples"; Pattern.BOKEH -> "city lights"; Pattern.HORIZON -> "horizon"
    Pattern.AURORA -> "aurora"; Pattern.PEAKS -> "far hills"; Pattern.ECLIPSE -> "eclipse"; Pattern.SILK -> "silk"
    Pattern.BLOOM -> "bloom"; Pattern.ASH -> "ash"; Pattern.RAIN -> "rain"; Pattern.WINDOW -> "window"
    Pattern.STARS -> "stars"; Pattern.DUNES -> "dunes"; Pattern.EMBER -> "embers"; Pattern.LEAK -> "light leak"
}

// ---- Memory: every wall is a place and an hour ------------------------------------------------

private val hoursFor: Map<Pattern, List<Hour>> = mapOf(
    Pattern.WAVES to listOf(Hour.GOLDEN, Hour.DUSK, Hour.DAWN),
    Pattern.DEPTH to listOf(Hour.NIGHT, Hour.DUSK),
    Pattern.BOKEH to listOf(Hour.NIGHT, Hour.DUSK),
    Pattern.HORIZON to listOf(Hour.DAWN, Hour.GOLDEN, Hour.DUSK),
    Pattern.AURORA to listOf(Hour.NIGHT),
    Pattern.PEAKS to listOf(Hour.DAWN, Hour.DUSK, Hour.DAY),
    Pattern.ECLIPSE to listOf(Hour.NIGHT, Hour.DUSK),
    Pattern.SILK to listOf(Hour.DAY, Hour.GOLDEN, Hour.DAWN),
    Pattern.BLOOM to listOf(Hour.GOLDEN, Hour.DAWN, Hour.DUSK),
    Pattern.ASH to listOf(Hour.DUSK, Hour.NIGHT, Hour.DAY),
    Pattern.RAIN to listOf(Hour.DUSK, Hour.NIGHT, Hour.DAY),
    Pattern.WINDOW to listOf(Hour.GOLDEN, Hour.DAY, Hour.DAWN),
    Pattern.STARS to listOf(Hour.NIGHT),
    Pattern.DUNES to listOf(Hour.GOLDEN, Hour.DAWN, Hour.DUSK),
    Pattern.EMBER to listOf(Hour.NIGHT, Hour.DUSK),
    Pattern.LEAK to listOf(Hour.GOLDEN, Hour.DUSK, Hour.DAWN),
)

/** The hour the wall happens in. Auto picks one that suits the scene, stable per quote, new on remix. */
fun Spec.hourOf(): Hour {
    if (hour != Hour.AUTO) return hour
    val opts = hoursFor.getValue(pattern)
    return opts[((text.hashCode() * 31 + seed) and Int.MAX_VALUE) % opts.size]
}

private fun Pattern.phrase() = when (this) {
    Pattern.WAVES -> "Light on water"; Pattern.DEPTH -> "Ripples, spreading"; Pattern.BOKEH -> "City lights, out of focus"
    Pattern.HORIZON -> "The edge of the day"; Pattern.AURORA -> "A curtain of light"; Pattern.PEAKS -> "Far hills"
    Pattern.ECLIPSE -> "The moon, remembered wrong"; Pattern.SILK -> "Cloth in a window"; Pattern.BLOOM -> "A flare at the edge"
    Pattern.ASH -> "What settles"; Pattern.RAIN -> "Rain on the glass"; Pattern.WINDOW -> "A room, light coming in"
    Pattern.STARS -> "The sky, as it was"; Pattern.DUNES -> "A long walk, sand"; Pattern.EMBER -> "A fire, going down"
    Pattern.LEAK -> "An old photograph, light-struck"
}

private fun Hour.phrase() = when (this) {
    Hour.DAWN -> "first light"; Hour.DAY -> "an overcast noon"; Hour.GOLDEN -> "late afternoon"
    Hour.DUSK -> "dusk"; Hour.NIGHT -> "after midnight"; Hour.AUTO -> ""
}

/** "Light on water — late afternoon". What the wall is a picture of. */
fun Spec.memory(): String = "${pattern.phrase()} — ${hourOf().phrase()}"

// ---- Library ----------------------------------------------------------------------------------

private fun q(t: String, a: String, m: Mood, p: Pattern, x: Texture) = Spec(t, a, m, p, x)

private val raw = listOf(
    // Still
    q("Adopt the pace of nature: her secret is patience.", "Emerson", Mood.CALM, Pattern.WAVES, Texture.HAZE),
    q("Very little is needed to make a happy life.", "Marcus Aurelius", Mood.CALM, Pattern.WINDOW, Texture.SOFT),
    q("The woods are lovely, dark and deep.", "Frost", Mood.CALM, Pattern.PEAKS, Texture.HAZE),
    q("Still waters run deep.", "Proverb", Mood.CALM, Pattern.DEPTH, Texture.HAZE),
    q("Everything flows.", "Heraclitus", Mood.CALM, Pattern.WAVES, Texture.SOFT),
    q("We must cultivate our garden.", "Voltaire", Mood.CALM, Pattern.WINDOW, Texture.HAZE),
    q("It does not matter how slowly you go so long as you do not stop.", "Confucius", Mood.CALM, Pattern.DUNES, Texture.HAZE),
    // Brave
    q("Fortune favours the bold.", "Virgil", Mood.COURAGE, Pattern.HORIZON, Texture.STOIC),
    q("He who has a why to live can bear almost any how.", "Nietzsche", Mood.COURAGE, Pattern.PEAKS, Texture.GRAIN),
    q("In the depth of winter, I finally learned that within me there lay an invincible summer.", "Camus", Mood.COURAGE, Pattern.EMBER, Texture.STOIC),
    q("I am not afraid of storms, for I am learning how to sail my ship.", "Louisa May Alcott", Mood.COURAGE, Pattern.WAVES, Texture.STOIC),
    q("A ship in harbor is safe, but that is not what ships are built for.", "John A. Shedd", Mood.COURAGE, Pattern.HORIZON, Texture.GRAIN),
    q("Fall seven times, stand up eight.", "Japanese proverb", Mood.COURAGE, Pattern.RAIN, Texture.STOIC),
    q("The best way out is always through.", "Frost", Mood.COURAGE, Pattern.ASH, Texture.STOIC),
    q("The impediment to action advances action.", "Marcus Aurelius", Mood.COURAGE, Pattern.PEAKS, Texture.STOIC),
    q("Difficulties strengthen the mind, as labour does the body.", "Seneca", Mood.COURAGE, Pattern.EMBER, Texture.GRAIN),
    q("First say to yourself what you would be, then do what you have to do.", "Epictetus", Mood.COURAGE, Pattern.ECLIPSE, Texture.STOIC),
    q("No bird soars too high, if he soars with his own wings.", "Blake", Mood.COURAGE, Pattern.PEAKS, Texture.SOFT),
    q("Energy and persistence conquer all things.", "Franklin", Mood.COURAGE, Pattern.EMBER, Texture.GRAIN),
    // Recall
    q("We suffer more often in imagination than in reality.", "Seneca", Mood.REFLECT, Pattern.DEPTH, Texture.GRAIN),
    q("What you do speaks so loudly that I cannot hear what you say.", "Emerson", Mood.REFLECT, Pattern.SILK, Texture.GRAIN),
    q("The soul is dyed the colour of its thoughts.", "Marcus Aurelius", Mood.REFLECT, Pattern.AURORA, Texture.HAZE),
    q("To thine own self be true.", "Shakespeare", Mood.REFLECT, Pattern.ECLIPSE, Texture.GRAIN),
    q("The heart has its reasons which reason does not know.", "Pascal", Mood.REFLECT, Pattern.ASH, Texture.GRAIN),
    q("Not until we are lost do we begin to understand ourselves.", "Thoreau", Mood.REFLECT, Pattern.DUNES, Texture.GRAIN),
    q("Our life is frittered away by detail.", "Thoreau", Mood.REFLECT, Pattern.ASH, Texture.GRAIN),
    q("No one steps into the same river twice.", "Heraclitus", Mood.REFLECT, Pattern.WAVES, Texture.GRAIN),
    q("One must imagine Sisyphus happy.", "Camus", Mood.REFLECT, Pattern.PEAKS, Texture.STOIC),
    q("Dripping water hollows out stone.", "Ovid", Mood.REFLECT, Pattern.DEPTH, Texture.STOIC),
    // Hope
    q("Nothing great was ever achieved without enthusiasm.", "Emerson", Mood.HOPE, Pattern.BOKEH, Texture.SOFT),
    q("Our doubts are traitors.", "Shakespeare", Mood.HOPE, Pattern.HORIZON, Texture.HAZE),
    q("Hope is the thing with feathers that perches in the soul.", "Dickinson", Mood.HOPE, Pattern.BLOOM, Texture.SOFT),
    q("The night is darkest just before the dawn.", "Thomas Fuller", Mood.HOPE, Pattern.HORIZON, Texture.STOIC),
    q("Every moment is a fresh beginning.", "T. S. Eliot", Mood.HOPE, Pattern.AURORA, Texture.SOFT),
    q("Hope springs eternal in the human breast.", "Pope", Mood.HOPE, Pattern.LEAK, Texture.SOFT),
    q("Well begun is half done.", "Aristotle", Mood.HOPE, Pattern.HORIZON, Texture.SOFT),
    q("No great thing is created suddenly.", "Epictetus", Mood.HOPE, Pattern.DUNES, Texture.SOFT),
    q("How far that little candle throws his beams.", "Shakespeare", Mood.HOPE, Pattern.BOKEH, Texture.SOFT),
    q("Only that day dawns to which we are awake.", "Thoreau", Mood.HOPE, Pattern.HORIZON, Texture.HAZE),
    q("A thing of beauty is a joy for ever.", "Keats", Mood.HOPE, Pattern.BLOOM, Texture.SOFT),
    // Wonder
    q("We are such stuff as dreams are made on.", "Shakespeare", Mood.WONDER, Pattern.STARS, Texture.SOFT),
    q("We are all in the gutter, but some of us are looking at the stars.", "Wilde", Mood.WONDER, Pattern.STARS, Texture.GRAIN),
    q("To see a world in a grain of sand.", "Blake", Mood.WONDER, Pattern.DUNES, Texture.HAZE),
    q("Hold fast to dreams, for if dreams die, life is a broken-winged bird.", "Langston Hughes", Mood.WONDER, Pattern.AURORA, Texture.HAZE),
    q("Beauty is truth, truth beauty.", "Keats", Mood.WONDER, Pattern.SILK, Texture.SOFT),
    q("Do I dare disturb the universe?", "T. S. Eliot", Mood.WONDER, Pattern.ECLIPSE, Texture.GRAIN),
    q("We know what we are, but know not what we may be.", "Shakespeare", Mood.WONDER, Pattern.STARS, Texture.HAZE),
    q("I wandered lonely as a cloud.", "Wordsworth", Mood.WONDER, Pattern.AURORA, Texture.SOFT),
    // Yearn
    q("Memory is the diary that we all carry about with us.", "Wilde", Mood.LONGING, Pattern.LEAK, Texture.GRAIN),
    q("Life can only be understood backwards; but it must be lived forwards.", "Kierkegaard", Mood.LONGING, Pattern.WAVES, Texture.HAZE),
    q("There is no greater sorrow than to recall happiness in times of misery.", "Dante", Mood.LONGING, Pattern.RAIN, Texture.GRAIN),
    q("I have measured out my life with coffee spoons.", "T. S. Eliot", Mood.LONGING, Pattern.WINDOW, Texture.GRAIN),
    q("The past is never dead. It’s not even past.", "Faulkner", Mood.LONGING, Pattern.ASH, Texture.GRAIN),
    q("Memory is the treasury and guardian of all things.", "Cicero", Mood.LONGING, Pattern.LEAK, Texture.HAZE),
    q("Into each life some rain must fall.", "Longfellow", Mood.LONGING, Pattern.RAIN, Texture.HAZE),
    q("What we call the beginning is often the end.", "T. S. Eliot", Mood.LONGING, Pattern.HORIZON, Texture.HAZE),
)

/** The shelf order: one from each mood in turn, so "All" never reads as a block of one colour. */
val quotes: List<Spec> = run {
    val groups = raw.groupBy { it.mood }.values.map { it.toMutableList() }
    buildList { while (groups.any { it.isNotEmpty() }) groups.forEach { g -> if (g.isNotEmpty()) add(g.removeAt(0)) } }
}

// ---- Reading a line of text -------------------------------------------------------------------

/** Scenes that suit each mood, for words with nothing in them to go on. */
private fun scenesFor(m: Mood) = when (m) {
    Mood.CALM -> listOf(Pattern.WAVES, Pattern.SILK, Pattern.DUNES, Pattern.WINDOW, Pattern.DEPTH)
    Mood.HOPE -> listOf(Pattern.BOKEH, Pattern.HORIZON, Pattern.BLOOM, Pattern.WINDOW, Pattern.LEAK)
    Mood.COURAGE -> listOf(Pattern.PEAKS, Pattern.HORIZON, Pattern.EMBER, Pattern.ECLIPSE, Pattern.RAIN)
    Mood.REFLECT -> listOf(Pattern.DEPTH, Pattern.ASH, Pattern.RAIN, Pattern.SILK, Pattern.DUNES)
    Mood.LONGING -> listOf(Pattern.RAIN, Pattern.LEAK, Pattern.WINDOW, Pattern.BLOOM, Pattern.ASH)
    Mood.WONDER -> listOf(Pattern.STARS, Pattern.AURORA, Pattern.ECLIPSE, Pattern.BOKEH, Pattern.DEPTH)
}

// shortcut: keyword match, swap for LLM call when nuance matters
fun analyze(text: String): Spec {
    val words = text.lowercase().split(Regex("[^a-z]+")).toSet()
    fun has(s: String) = s.split(" ").any { it in words }
    val mood = when {
        has("fear brave bold fight strength courage rise stand storm") -> Mood.COURAGE
        has("miss remember memory yesterday childhood home gone past lost") -> Mood.LONGING
        has("star stars sky universe infinite wonder dream dreams cosmos") -> Mood.WONDER
        has("hope light begin new joy love morning dawn") -> Mood.HOPE
        has("peace calm still quiet rest patience slow gentle breathe") -> Mood.CALM
        else -> Mood.REFLECT
    }
    val h = text.hashCode() and Int.MAX_VALUE
    val pattern = when {
        has("rain tears window") -> Pattern.RAIN
        has("flow sea change time river patience ocean tide water") -> Pattern.WAVES
        has("moon eclipse") -> Pattern.ECLIPSE
        has("star stars night sky cosmos") -> Pattern.STARS
        has("fire burn ember flame") -> Pattern.EMBER
        has("mountain climb peak summit") -> Pattern.PEAKS
        has("desert sand walk journey road") -> Pattern.DUNES
        has("room home house afternoon") -> Pattern.WINDOW
        has("memory remember yesterday past photograph") -> Pattern.LEAK
        has("light joy love dream") -> Pattern.BOKEH
        has("forward path future rise begin morning dawn horizon") -> Pattern.HORIZON
        else -> scenesFor(mood).let { it[h % it.size] }
    }
    val texture = when (mood) {
        Mood.CALM -> Texture.HAZE; Mood.HOPE -> Texture.SOFT; Mood.COURAGE -> Texture.STOIC
        Mood.REFLECT -> Texture.GRAIN; Mood.LONGING -> Texture.GRAIN; Mood.WONDER -> Texture.SOFT
    }
    return Spec(text, "", mood, pattern, texture)
}
