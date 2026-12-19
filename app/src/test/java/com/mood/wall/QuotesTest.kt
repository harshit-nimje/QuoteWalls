package com.mood.wall
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
class QuotesTest {
    @Test fun moodFromWords() {
        assertEquals(Mood.COURAGE, analyze("Be brave.").mood)
        assertEquals(Pattern.WAVES, analyze("Time is a river").pattern)
    }

    @Test fun walls_saved_by_older_builds_still_decode_unchanged() {
        val old = "Fortune favours the bold.|Virgil|COURAGE|HORIZON|STOIC|3"
        val s = decode(old)
        assertNotNull(s)
        assertEquals(old, s!!.encode())
        assertEquals(1, s.depth)
    }

    @Test fun new_options_round_trip() {
        val s = quotes[0].copy(depth = 2, layout = Layout.RAIL, face = Face.CAPS, hour = Hour.DUSK)
        assertEquals(s, decode(s.encode()))
    }

    @Test fun library_is_unique_and_every_shelf_has_walls() {
        assertEquals(quotes.size, quotes.map { it.text }.toSet().size)
        Category.entries.drop(1).forEach { c -> assertTrue(c.label, quotes.count { it.category() == c } >= 5) }
    }
}
