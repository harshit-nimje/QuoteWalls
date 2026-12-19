package com.mood.wall

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 1.18.0 — the things that break silently.
 *
 * A wall is a string in SharedPreferences and a string in Firestore; if `encode` and `decode` ever
 * disagree, hearts stop matching and synced walls come back changed, with nothing to see in the UI. Same for
 * the palette: it is what the app lights itself with, and it has to be the same palette every time.
 */
class SpecTest {

    private val base = Spec("Fortune favours the bold.", "Virgil", Mood.COURAGE, Pattern.HORIZON, Texture.STOIC)

    @Test fun everyAxisRoundTrips() {
        for (m in Mood.entries) for (p in Pattern.entries) for (t in Texture.entries) {
            val s = base.copy(mood = m, pattern = p, texture = t)
            assertEquals("$m/$p/$t", s, decode(s.encode()))
        }
    }

    @Test fun theLookAxesRoundTrip() {
        for (l in Layout.entries) for (f in Face.entries) for (h in Hour.entries) for (d in 0..2) {
            val s = base.copy(layout = l, face = f, hour = h, depth = d)
            assertEquals("$l/$f/$h/$d", s, decode(s.encode()))
        }
    }

    @Test fun aWallSavedByAnOlderBuildIsUnchanged() {
        // six fields, exactly as 1.0 wrote them: the extras are only appended when they differ from the default
        val old = "Fortune favours the bold.|Virgil|COURAGE|HORIZON|STOIC|7"
        val s = decode(old)!!
        assertEquals(old, s.encode())
        assertEquals(1, s.depth)
        assertEquals(Layout.AUTO, s.layout)
        assertEquals(Hour.AUTO, s.hour)
    }

    @Test fun aSeparatorCanNeverLeakIntoAField() {
        // the encoder is the only thing standing between a quote with a pipe in it and a wall that decodes as
        // a different mood, a different scene, and nothing anyone can do about it
        val s = base.copy(text = "One | two", author = "A | B")
        val back = decode(s.encode())!!
        assertEquals("One   two", back.text)
        assertEquals("A   B", back.author)
        assertEquals(s.mood, back.mood)
        assertEquals(s.pattern, back.pattern)
    }

    @Test fun nonsenseDecodesToNullInsteadOfThrowing() {
        assertEquals(null, decode(""))
        assertEquals(null, decode("not|a|wall"))
        assertEquals(null, decode("a|b|NOT_A_MOOD|HORIZON|STOIC|0"))
    }

    @Test fun thePaletteIsTheSameEveryTime() {
        val a = paletteOf(base)
        val b = paletteOf(base)
        assertEquals(a.glow, b.glow)
        assertEquals(a.bottom, b.bottom)
        // a different seed is a different nudge, which is the point of it
        assertNotEquals(paletteOf(base.copy(seed = 99)).glow, a.glow)
    }

    @Test fun theRotationSlotIsStableWithinItsBucket() {
        val h = slot(6)
        assertEquals(h, slot(6))
        assertTrue(slot(6) <= slot(1))
    }

    @Test fun todaysWallIsStableForTheDay() {
        assertEquals(WallWidget.today(), WallWidget.today())
    }

    @Test fun firebaseErrorsBecomeSentences() {
        assertEquals("That email and password do not match.", Cloud.errorLine(Exception("The password is invalid or the user does not have a password.")))
        assertEquals("No account with that email.", Cloud.errorLine(Exception("There is no user record corresponding to this identifier.")))
        assertEquals("That email already has an account — sign in instead.", Cloud.errorLine(Exception("The email address is already in use by another account.")))
        assertEquals("No connection. Try again in a moment.", Cloud.errorLine(Exception("A network error (such as timeout) occurred.")))
        assertEquals("Sign in again, then delete the account.", Cloud.errorLine(Exception("This operation is sensitive and requires recent authentication.")))
        assertTrue(Cloud.errorLine(null).isNotBlank())
    }
}
