package com.mood.wall

enum class Mood { CALM, HOPE, COURAGE, REFLECT, NOSTALGIA, WONDER, LONGING }      // colour
enum class Pattern {
    WAVES, DEPTH, BOKEH, HORIZON, AURORA, PEAKS, ECLIPSE, SILK, BLOOM, ASH,
    LANTERNS, RAIN, FOG, STARS, LEAK, EMBERS, PATH, POLAROID,
}
enum class Texture { GRAIN, HAZE, SOFT, STOIC }       // texture

/** How the wall is remembered. AUTO picks one from the quote, so the shelf is never uniform. */
enum class Memory { AUTO, CLEAN, FADED, FILM, DREAM, ECHO, DOUBLE }
/** A colour grade laid over the mood. AUTO leaves the mood alone. */
enum class Grade { AUTO, WARM, COOL, MONO, SEPIA, ROSE, MIDNIGHT }
/** Who is speaking. */
enum class Voice { AUTO, SERIF, ITALIC, SANS, WHISPER }
/** Where the words sit. */
enum class Place { AUTO, LOWER, CENTER, RAIL, RIGHT, QUIET }
/** What surrounds the picture. */
enum class Frame { AUTO, NONE, HAIRLINE, PAPER, VIEWFINDER }

/** The wall's shelves. Derived from mood, so custom quotes land somewhere sensible. */
enum class Category(val label: String) {
    All("All"), Still("Still"), Brave("Brave"), Recall("Recall"), Hope("Hope"), Fond("Fond"), Wonder("Wonder")
}

fun categoryOf(m: Mood): Category = when (m) {
    Mood.CALM -> Category.Still
    Mood.COURAGE -> Category.Brave
    Mood.REFLECT -> Category.Recall
    Mood.HOPE -> Category.Hope
    Mood.NOSTALGIA, Mood.LONGING -> Category.Fond
    Mood.WONDER -> Category.Wonder
}

fun Spec.category() = categoryOf(mood)

/**
 * One wall, as data. The first six fields are the original format; the rest are optional extras that
 * are written only when they differ from AUTO, so walls saved by older builds keep the exact same
 * encoded string (saved hearts still match) and older builds can still read newer walls.
 */
data class Spec(
    val text: String, val author: String, val mood: Mood, val pattern: Pattern, val texture: Texture, val seed: Int = 0,
    val memory: Memory = Memory.AUTO, val grade: Grade = Grade.AUTO, val voice: Voice = Voice.AUTO,
    val place: Place = Place.AUTO, val frame: Frame = Frame.AUTO, val note: String = "",
) {
    private fun clean(v: String) = v.replace("|", " ").replace("\n", " ")

    fun encode(): String {
        val base = listOf(text.replace("|", " "), author, mood, pattern, texture, seed)
        val plain = memory == Memory.AUTO && grade == Grade.AUTO && voice == Voice.AUTO &&
            place == Place.AUTO && frame == Frame.AUTO && note.isEmpty()
        return (if (plain) base else base + listOf(memory, grade, voice, place, frame, clean(note))).joinToString("|")
    }

    /** Everything about the look, none of the words: used to keep a style while the text is being edited. */
    fun styledLike(o: Spec) = copy(
        mood = o.mood, pattern = o.pattern, texture = o.texture, memory = o.memory, grade = o.grade,
        voice = o.voice, place = o.place, frame = o.frame, author = o.author, note = o.note, seed = o.seed,
    )
}

private inline fun <reified T : Enum<T>> enumOr(v: String, d: T): T = runCatching { enumValueOf<T>(v) }.getOrDefault(d)

fun decode(s: String) = runCatching {
    val f = s.split("|")
    val base = Spec(f[0], f[1], Mood.valueOf(f[2]), Pattern.valueOf(f[3]), Texture.valueOf(f[4]), f[5].toInt())
    if (f.size < 12) base else base.copy(
        memory = enumOr(f[6], Memory.AUTO), grade = enumOr(f[7], Grade.AUTO), voice = enumOr(f[8], Voice.AUTO),
        place = enumOr(f[9], Place.AUTO), frame = enumOr(f[10], Frame.AUTO), note = f[11],
    )
}.getOrNull()

private val legacyQuotes = listOf(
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
    // % 10, not .size: the legacy shelf was laid out against the original ten patterns, and Pattern grew to
    // eighteen. Indexing against .size would re-shuffle every wall that already exists.
    legacyAnalyze(t).copy(author = a, pattern = Pattern.entries[i % 10])
}

private fun q(
    text: String, author: String, mood: Mood, pattern: Pattern, texture: Texture,
    memory: Memory = Memory.AUTO, voice: Voice = Voice.AUTO, place: Place = Place.AUTO,
) = Spec(text, author, mood, pattern, texture, 0, memory, Grade.AUTO, voice, place)

/** Walls that are meant to feel like a memory or a thought. Hand-set, so each scene suits its line. */
private val moments = listOf(
    q("Memory is the diary that we all carry about with us.", "Oscar Wilde", Mood.NOSTALGIA, Pattern.POLAROID, Texture.GRAIN, Memory.FILM, Voice.ITALIC),
    q("Time flies over us, but leaves its shadow behind.", "Hawthorne", Mood.NOSTALGIA, Pattern.FOG, Texture.HAZE, Memory.FADED),
    q("Look back, and smile on perils past.", "Walter Scott", Mood.NOSTALGIA, Pattern.LEAK, Texture.SOFT, Memory.FILM),
    q("We are such stuff as dreams are made on.", "Shakespeare", Mood.WONDER, Pattern.STARS, Texture.HAZE, Memory.DREAM),
    q("To see a world in a grain of sand.", "Blake", Mood.WONDER, Pattern.DEPTH, Texture.GRAIN, Memory.DOUBLE),
    q("Hope is the thing with feathers.", "Dickinson", Mood.HOPE, Pattern.AURORA, Texture.SOFT, Memory.DREAM, Voice.ITALIC),
    q("Tell all the truth but tell it slant.", "Dickinson", Mood.REFLECT, Pattern.SILK, Texture.GRAIN, Memory.ECHO, Voice.ITALIC),
    q("Life can only be understood backwards; but it must be lived forwards.", "Kierkegaard", Mood.REFLECT, Pattern.PATH, Texture.GRAIN, Memory.FADED),
    q("In the depth of winter, I finally learned that within me there lay an invincible summer.", "Camus", Mood.HOPE, Pattern.EMBERS, Texture.STOIC, Memory.FILM),
    q("Even the darkest night will end and the sun will rise.", "Victor Hugo", Mood.HOPE, Pattern.LEAK, Texture.SOFT, Memory.DREAM),
    q("Hold fast to dreams, for if dreams die, life is a broken-winged bird.", "Langston Hughes", Mood.LONGING, Pattern.FOG, Texture.HAZE, Memory.DREAM),
    q("There is no greater sorrow than to recall happiness in times of misery.", "Dante", Mood.LONGING, Pattern.RAIN, Texture.GRAIN, Memory.ECHO),
    q("The heart wants what it wants.", "Dickinson", Mood.LONGING, Pattern.BLOOM, Texture.SOFT, Memory.DREAM, Voice.WHISPER),
    q("Do I contradict myself? Very well then I contradict myself.", "Whitman", Mood.REFLECT, Pattern.ECLIPSE, Texture.GRAIN, Memory.DOUBLE),
    q("I am large, I contain multitudes.", "Whitman", Mood.WONDER, Pattern.STARS, Texture.SOFT, Memory.DOUBLE, Voice.AUTO, Place.CENTER),
    q("Two roads diverged in a wood, and I took the one less traveled by.", "Frost", Mood.REFLECT, Pattern.PATH, Texture.GRAIN, Memory.FILM),
    q("We are all in the gutter, but some of us are looking at the stars.", "Oscar Wilde", Mood.WONDER, Pattern.STARS, Texture.GRAIN, Memory.CLEAN),
    q("One must still have chaos in oneself to be able to give birth to a dancing star.", "Nietzsche", Mood.WONDER, Pattern.STARS, Texture.STOIC, Memory.DREAM),
    q("Dwell on the beauty of life. Watch the stars, and see yourself running with them.", "Marcus Aurelius", Mood.WONDER, Pattern.STARS, Texture.HAZE, Memory.DREAM),
    q("Hope springs eternal in the human breast.", "Pope", Mood.HOPE, Pattern.LANTERNS, Texture.SOFT, Memory.DREAM),
    q("The mind is its own place.", "Milton", Mood.REFLECT, Pattern.DEPTH, Texture.GRAIN, Memory.CLEAN, Voice.WHISPER),
    q("Nothing is permanent but change.", "Heraclitus", Mood.CALM, Pattern.RAIN, Texture.HAZE, Memory.FADED),
    q("The unexamined life is not worth living.", "Socrates", Mood.REFLECT, Pattern.ASH, Texture.GRAIN, Memory.FILM, Voice.SANS),
    q("Sweet are the uses of adversity.", "Shakespeare", Mood.COURAGE, Pattern.EMBERS, Texture.STOIC, Memory.FILM),
    q("Fall seven times, stand up eight.", "Japanese proverb", Mood.COURAGE, Pattern.PEAKS, Texture.STOIC, Memory.CLEAN, Voice.SANS),
    q("The darkest hour is just before the dawn.", "Thomas Fuller", Mood.HOPE, Pattern.HORIZON, Texture.SOFT, Memory.DREAM),
    q("This too shall pass.", "Persian adage", Mood.CALM, Pattern.WAVES, Texture.HAZE, Memory.FADED, Voice.AUTO, Place.QUIET),
    q("A journey of a thousand miles begins with a single step.", "Lao Tzu", Mood.HOPE, Pattern.PATH, Texture.SOFT, Memory.CLEAN),
    q("The best way out is always through.", "Frost", Mood.COURAGE, Pattern.PATH, Texture.STOIC, Memory.FILM),
    q("Silence is the sleep that nourishes wisdom.", "Francis Bacon", Mood.CALM, Pattern.FOG, Texture.HAZE, Memory.FADED, Voice.WHISPER),
    q("Rest is not idleness.", "John Lubbock", Mood.CALM, Pattern.FOG, Texture.SOFT, Memory.CLEAN, Voice.AUTO, Place.QUIET),
    q("Nothing in life is to be feared, it is only to be understood.", "Marie Curie", Mood.COURAGE, Pattern.DEPTH, Texture.STOIC, Memory.CLEAN),
    q("Sweet is the memory of distant friends.", "Washington Irving", Mood.NOSTALGIA, Pattern.LANTERNS, Texture.SOFT, Memory.FILM, Voice.ITALIC),
    q("Remember me when I am gone away.", "Christina Rossetti", Mood.LONGING, Pattern.FOG, Texture.HAZE, Memory.DREAM, Voice.WHISPER),
    q("I have been here before, but when or how I cannot tell.", "Dante Gabriel Rossetti", Mood.NOSTALGIA, Pattern.POLAROID, Texture.GRAIN, Memory.ECHO, Voice.ITALIC),
    q("What is lovely never dies, but passes into other loveliness.", "Thomas Bailey Aldrich", Mood.NOSTALGIA, Pattern.BLOOM, Texture.SOFT, Memory.DREAM),
    q("Parting is such sweet sorrow.", "Shakespeare", Mood.LONGING, Pattern.LANTERNS, Texture.SOFT, Memory.FILM, Voice.AUTO, Place.QUIET),
    q("Absence makes the heart grow fonder.", "Thomas Haynes Bayly", Mood.LONGING, Pattern.PATH, Texture.HAZE, Memory.FADED, Voice.ITALIC),
    q("Tears, idle tears, I know not what they mean.", "Tennyson", Mood.LONGING, Pattern.RAIN, Texture.GRAIN, Memory.ECHO, Voice.ITALIC),
    q("The old order changeth, yielding place to new.", "Tennyson", Mood.NOSTALGIA, Pattern.HORIZON, Texture.GRAIN, Memory.FADED),
    q("Wonder is the beginning of wisdom.", "Socrates", Mood.WONDER, Pattern.AURORA, Texture.HAZE, Memory.DREAM),
    q("Philosophy begins in wonder.", "Plato", Mood.WONDER, Pattern.STARS, Texture.GRAIN, Memory.DOUBLE, Voice.WHISPER),
    q("I am the master of my fate, I am the captain of my soul.", "Henley", Mood.COURAGE, Pattern.PEAKS, Texture.STOIC, Memory.FILM, Voice.SANS),
)

/** The full shelf: the original library first, in its original order, then the memory walls. */
val quotes: List<Spec> = legacyQuotes + moments

// The original keyword match. Frozen: the built-in library is derived from it, and hearts are keyed on the result.
private fun legacyAnalyze(text: String): Spec {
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
    val texture = when (mood) { Mood.CALM -> Texture.HAZE; Mood.HOPE -> Texture.SOFT; Mood.COURAGE -> Texture.STOIC; else -> Texture.GRAIN }
    return Spec(text, "", mood, pattern, texture)
}

/**
 * Reads a line someone typed and guesses how it should feel. Wider than the legacy matcher: seven
 * moods and eighteen scenes, with the choice of scene varied by the text so two quotes of one mood
 * do not collapse onto one picture. Everything it picks can be changed in the style sheet.
 */
fun analyze(text: String): Spec {
    val words = text.lowercase().split(Regex("[^a-z]+")).toSet()
    fun has(s: String) = s.split(" ").any { it in words }
    val mood = when {
        has("fear brave bold fight strength courage rise strong stand dare") -> Mood.COURAGE
        has("remember memory memories past yesterday childhood home summer old") -> Mood.NOSTALGIA
        has("miss missed longing lonely alone sorrow gone goodbye heart") -> Mood.LONGING
        has("star stars sky universe moon infinite wonder magic night cosmos") -> Mood.WONDER
        has("hope light dream dreams begin new joy love dawn morning sun") -> Mood.HOPE
        has("peace calm still quiet rest patience slow silence breathe") -> Mood.CALM
        else -> Mood.REFLECT
    }
    val h = (text.hashCode() and 0x7fffffff)
    fun pick(vararg p: Pattern) = p[h % p.size]
    val pattern = when {
        has("flow sea change time river patience tide water") -> Pattern.WAVES
        has("rain cry tears storm weep") -> Pattern.RAIN
        has("star stars sky night moon universe cosmos") -> Pattern.STARS
        has("city street lantern lamp lamps evening tonight") -> Pattern.LANTERNS
        has("path road journey way walk forward future step") -> Pattern.PATH
        has("fire burn flame ember embers") -> Pattern.EMBERS
        has("fog mist silence quiet slow") -> Pattern.FOG
        has("remember memory memories past childhood yesterday photo") -> Pattern.POLAROID
        has("rise begin dawn morning sun") -> Pattern.HORIZON
        has("light joy love dream dreams") -> Pattern.BOKEH
        has("summer golden gold") -> Pattern.LEAK
        else -> when (mood) {
            Mood.CALM -> pick(Pattern.FOG, Pattern.WAVES, Pattern.SILK)
            Mood.HOPE -> pick(Pattern.BLOOM, Pattern.AURORA, Pattern.LEAK)
            Mood.COURAGE -> pick(Pattern.PEAKS, Pattern.EMBERS, Pattern.DEPTH)
            Mood.REFLECT -> pick(Pattern.DEPTH, Pattern.ASH, Pattern.ECLIPSE, Pattern.RAIN)
            Mood.NOSTALGIA -> pick(Pattern.POLAROID, Pattern.LEAK, Pattern.LANTERNS)
            Mood.WONDER -> pick(Pattern.STARS, Pattern.AURORA, Pattern.ECLIPSE)
            Mood.LONGING -> pick(Pattern.RAIN, Pattern.FOG, Pattern.BLOOM)
        }
    }
    val texture = when (mood) {
        Mood.CALM -> Texture.HAZE; Mood.HOPE -> Texture.SOFT; Mood.COURAGE -> Texture.STOIC
        Mood.REFLECT -> Texture.GRAIN; Mood.NOSTALGIA -> Texture.GRAIN; Mood.WONDER -> Texture.HAZE
        Mood.LONGING -> Texture.SOFT
    }
    return Spec(text, "", mood, pattern, texture)
}
