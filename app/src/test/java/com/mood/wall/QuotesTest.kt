package com.mood.wall
import org.junit.Assert.assertEquals
import org.junit.Test
class QuotesTest {
    @Test fun moodFromWords() {
        assertEquals(Mood.COURAGE, analyze("Be brave.").mood)
        assertEquals(Pattern.WAVES, analyze("Time is a river").pattern)
    }
}
