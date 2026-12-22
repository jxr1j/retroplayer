package io.github.jxr1j.retroplayer.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SettingsTest {
    private val all = Settings(speed = 150, advanced = true, keepPitch = false, semitones = 12, equalizer = EqPreset.ROCK.gains, loop = Loop("u", 1_000, 2_000))

    @Test
    fun `ADV aus macht alles neutral, vergisst aber nichts`() {
        val off = all.copy(advanced = false)
        assertEquals(1.5f, off.playbackParameters().speed)
        assertEquals(1f, off.playbackParameters().pitch)
        assertEquals(EqCurve.NEUTRAL, off.audibleEqualizer())
        assertEquals(EqCurve(EqPreset.ROCK.gains), all.audibleEqualizer())
        assertEquals("EQ aus", EqCurve.NEUTRAL, all.copy(equalizerOn = false, preamp = 6).audibleEqualizer())
        assertNull(off.audibleLoop("u"))
        assertEquals(all, off.copy(advanced = true))
    }

    @Test
    fun `Kassette koppelt die Tonhöhe an die Geschwindigkeit, Halbtöne kommen dazu`() {
        assertEquals(3f, all.playbackParameters().pitch, 0.001f)
        assertEquals(1.5f, all.copy(semitones = 0).playbackParameters().pitch, 0.001f)
        assertEquals(0.5f, all.copy(keepPitch = true, semitones = -12).playbackParameters().pitch, 0.001f)
    }

    @Test
    fun `Geschwindigkeit wird in jeder üblichen Schreibweise verstanden`() {
        for ((text, expected) in listOf("1.25" to 125, "1,25" to 125, " 0.25x " to 25, "3" to 300, "125%" to 125, "1.234" to 123, ".5" to 50)) {
            assertEquals(text, expected, Settings.parseSpeed(text))
        }
        for (text in listOf("", "abc", "0.24", "3.01", "-1", "1.2.3", "99999999999999")) assertNull(text, Settings.parseSpeed(text))
        assertEquals(listOf("0.25", "1.00", "1.05", "3.00"), listOf(25, 100, 105, 300).map(Settings::formatSpeed))
    }

    @Test
    fun `Schleife gilt nur für ihren Titel`() {
        assertEquals(Loop("u", 1_000, 2_000), all.audibleLoop("u"))
        assertNull(all.audibleLoop("anderer"))
    }

    @Test
    fun `Schleifenpunkte bleiben immer sinnvoll`() {
        val start = Settings(advanced = true).withLoopStart("u", 5_000)
        assertNull("nur A", start.audibleLoop("u"))
        assertEquals(Loop("u", 5_000, 8_000), start.withLoopEnd("u", 8_000, 60_000).loop)
        assertEquals("B vor A ändert nichts", start, start.withLoopEnd("u", 4_000, 60_000))
        assertEquals("B am Titelende", 59_900L, start.withLoopEnd("u", 60_000, 60_000).loop?.endMs)
        assertEquals("A hinter B löscht B", Loop("u", 9_000), start.withLoopEnd("u", 8_000, 60_000).withLoopStart("u", 9_000).loop)
        assertEquals("B ohne A", Loop("v", 0, 3_000), start.withLoopEnd("v", 3_000, 60_000).loop)
    }
}
