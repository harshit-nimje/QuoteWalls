package com.mood.wall

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class QuotesTest {
    @Test fun moodFromWords() {
        assertEquals(Mood.COURAGE, analyze("Be brave.").mood)
        assertEquals(Pattern.WAVES, analyze("Time is a river").pattern)
        assertEquals(Mood.NOSTALGIA, analyze("I remember that summer").mood)
        assertEquals(Mood.WONDER, analyze("Look at the stars").mood)
    }

    @Test fun oldWallsKeepTheirEncoding() {
        // Hearts are keyed on the encoded string, so a plain wall must still be six fields.
        val old = "Fortune favours the bold.|Virgil|COURAGE|HORIZON|STOIC|0"
        assertEquals(old, decode(old)!!.encode())
    }

    @Test fun styledWallsRoundTrip() {
        val s = analyze("Some evenings are kept").copy(
            author = "Me", note = "Goa | 2019", memory = Memory.FILM, voice = Voice.ITALIC,
            place = Place.RIGHT, frame = Frame.PAPER, grade = Grade.SEPIA,
        )
        val d = decode(s.encode())!!
        assertEquals(Memory.FILM, d.memory)
        assertEquals(Voice.ITALIC, d.voice)
        assertEquals(Place.RIGHT, d.place)
        assertEquals(Frame.PAPER, d.frame)
        assertEquals(Grade.SEPIA, d.grade)
        assertEquals("Goa   2019", d.note) // the separator can never leak into a field
    }

    @Test fun everyBuiltInWallRoundTrips() {
        quotes.forEach { assertEquals(it, decode(it.encode())) }
        assertEquals(quotes.size, quotes.map { it.text }.toSet().size)
    }

    @Test fun everyShelfHasWalls() {
        Category.entries.filter { it != Category.All }.forEach { c ->
            assertTrue("${c.label} is empty", quotes.any { it.category() == c })
        }
    }
}
