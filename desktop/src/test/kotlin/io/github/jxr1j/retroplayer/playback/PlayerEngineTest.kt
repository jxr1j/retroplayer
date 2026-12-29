package io.github.jxr1j.retroplayer.playback

import androidx.media3.common.Player
import io.github.jxr1j.retroplayer.FakeSpeaker
import io.github.jxr1j.retroplayer.frequency
import io.github.jxr1j.retroplayer.library.address
import io.github.jxr1j.retroplayer.sample
import io.github.jxr1j.retroplayer.waitUntil
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.math.abs

class PlayerEngineTest {
    private val speaker = FakeSpeaker()
    private val messages = CopyOnWriteArrayList<String>()
    private var engine = PlayerEngine(SpectrumTap(), speaker::open, { messages += it }, {})

    @After fun close() = engine.close()

    private fun entry(name: String) = QueueEntry(sample(name).address, name.substringBefore('.'))
    private fun playToEnd(vararg names: String): ShortArray {
        engine.play(names.map(::entry), 0)
        waitForEnd()
        return speaker.left()
    }

    private fun waitForEnd() = waitUntil("Ende der Liste") { !engine.state.playing }
    private fun slow() { engine.close(); engine = PlayerEngine(SpectrumTap(), FakeSpeaker(1)::open, { messages += it }, {}) }

    @Test
    fun tracksFollowWithoutGap() {
        val sound = playToEnd("gapless-1.mp3", "gapless-2.mp3")
        assertEquals(2 * 44_100, sound.size)
        assertEquals(440.0, sound.frequency(44_100), 1.0)
        assertEquals(1, speaker.outputs.size)
        // An der Naht darf der Ton nicht springen: Ein 440-Hz-Ton ändert sich von Wert zu Wert nur wenig.
        val steps = (1 until sound.size).map { abs(sound[it] - sound[it - 1]) }
        assertTrue("Sprung an der Naht", steps.subList(44_000, 44_200).max() <= steps.subList(10_000, 30_000).max() * 1.2)
    }

    @Test
    fun soundPassesUnchangedWithoutEffects() {
        val expected = AudioSource(sample("flac.flac").path).use { it.read()!!.let { sound -> ShortArray(2_000) { i -> sound.getShort(i * 4) } } }
        assertArrayEquals(expected, playToEnd("flac.flac").copyOf(2_000))
    }

    @Test
    fun formatChangesInTheMiddlePlayBothTracksCompletely() {
        playToEnd("flac.flac", "ac3.ac3", "wav16.wav")
        assertEquals(listOf(44_100, 48_000, 44_100), speaker.outputs.map { it.rate })
        assertEquals(66_150, speaker.outputs[0].left().size)
        assertEquals(66_150, speaker.outputs[2].left().size)
        assertEquals(2, engine.state.index)
    }

    @Test
    fun speedKeepsThePitchAndCassetteDoesNot() {
        engine.apply(Settings(speed = 150))
        val fast = playToEnd("flac.flac")
        assertEquals(66_150 / 1.5, fast.size.toDouble(), 1_500.0)
        assertEquals(440.0, fast.frequency(44_100), 4.0)
        engine.apply(Settings(speed = 150, advanced = true, keepPitch = false))
        val both = playToEnd("flac.flac")
        assertEquals(660.0, both.copyOfRange(fast.size, both.size).frequency(44_100), 4.0)
    }

    @Test
    fun semitonesOnlyWorkWithAdvanced() {
        engine.apply(Settings(semitones = 12))
        assertEquals(440.0, playToEnd("flac.flac").frequency(44_100), 1.0)
        val before = speaker.left().size
        engine.apply(Settings(semitones = 12, advanced = true))
        val all = playToEnd("flac.flac")
        assertEquals(880.0, all.copyOfRange(before, all.size).frequency(44_100), 5.0)
    }

    @Test
    fun loopRepeatsExactlyItsSection() {
        val uri = entry("flac.flac").uri
        engine.apply(Settings(advanced = true, loop = Loop(uri, 400, 900)))
        engine.play(listOf(entry("flac.flac")), 0)
        waitUntil("mehrere Runden") { speaker.left().size > 6 * 44_100 }
        assertTrue(engine.positionUs in 390_000..910_000)
        // Nach dem ersten Durchgang wiederholt sich alle 0,5 Sekunden derselbe Ton, auf den Abtastwert genau.
        val sound = speaker.left()
        val round = 22_050
        assertArrayEquals(sound.copyOfRange(40_000, 40_000 + round), sound.copyOfRange(40_000 + round, 40_000 + 2 * round))
        // Ohne Schleife läuft der Titel zu Ende.
        engine.apply(Settings(advanced = false, loop = Loop(uri, 400, 900)))
        waitForEnd()
    }

    @Test
    fun seekingAndPausingShowTheRightPlace() {
        slow()
        engine.play(listOf(entry("youtube.m4a")), 0)
        engine.seekTo(3_000)
        waitUntil("Ton nach dem Sprung") { engine.positionUs > 3_100_000 }
        engine.pause()
        Thread.sleep(50)
        val place = engine.positionUs
        assertTrue("$place", place in 3_100_000..3_400_000)
        Thread.sleep(200)
        assertEquals(place, engine.positionUs)
        engine.resume()
        waitUntil("Weiterspielen") { engine.positionUs > place + 100_000 }
        assertTrue(engine.state.playing)
        assertEquals("AAC", engine.state.info?.codec)
    }

    @Test
    fun positionFollowsTheSpeed() {
        slow()
        engine.apply(Settings(speed = 200))
        engine.play(listOf(entry("youtube.m4a")), 0)
        waitUntil("Start") { engine.positionUs > 200_000 }
        val from = engine.positionUs
        val start = System.nanoTime()
        Thread.sleep(1_000)
        assertEquals(2.0, (engine.positionUs - from) * 1_000.0 / (System.nanoTime() - start), 0.25)
    }

    @Test
    fun brokenTracksAreSkippedAndNamed() {
        engine.play(listOf(QueueEntry("/fehlt/a.mp3", "A"), entry("flac.flac"), QueueEntry("/fehlt/b.mp3", "B"), entry("wav16.wav")), 0)
        waitForEnd()
        assertEquals(2 * 66_150, speaker.left().size)
        assertEquals(listOf("Nicht abspielbar, übersprungen: A", "Nicht abspielbar, übersprungen: B"), messages)
    }

    @Test
    fun onlyBrokenTracksStopInsteadOfRunningForever() {
        engine.setRepeatMode(Player.REPEAT_MODE_ALL)
        engine.play(listOf(QueueEntry("/fehlt/a.mp3", "A"), QueueEntry("/fehlt/b.mp3", "B")), 0)
        waitForEnd()
        assertEquals(2, messages.size)
    }

    @Test
    fun repeatingAndStartingOver() {
        engine.setRepeatMode(Player.REPEAT_MODE_ONE)
        engine.play(listOf(entry("flac.flac"), entry("wav16.wav")), 0)
        waitUntil("dritte Runde") { speaker.left().size > 2.2 * 66_150 }
        assertEquals(0, engine.state.index)
        engine.setRepeatMode(Player.REPEAT_MODE_ALL)
        waitUntil("zweiter Titel") { engine.state.index == 1 }
        waitUntil("wieder der erste") { engine.state.index == 0 }
        engine.setRepeatMode(Player.REPEAT_MODE_OFF)
        waitForEnd()
        assertEquals(1, engine.state.index)
        engine.resume()
        assertEquals(0, engine.state.index)
        waitForEnd()
    }

    @Test
    fun shufflePlaysEveryTrackOnce() {
        val names = listOf("flac.flac", "wav16.wav", "alac.m4a", "aiff16.aiff")
        engine.setShuffle(true)
        engine.play(names.map(::entry), 2)
        waitForEnd()
        assertEquals(4 * 66_150, speaker.left().size)
    }

    @Test
    fun queueChangesKeepTheRunningTrack() {
        slow()
        engine.play(listOf("youtube.m4a", "flac.flac", "wav16.wav").map(::entry), 0)
        waitUntil("Start") { engine.positionUs > 100_000 }
        engine.move(0, 2)
        assertEquals(2, engine.state.index)
        engine.add(0, listOf(entry("alac.m4a")))
        assertEquals(3, engine.state.index)
        engine.remove(setOf(0, 1))
        assertEquals(1, engine.state.index)
        assertTrue(engine.positionUs > 100_000)
        // Der laufende Titel verschwindet: Es gibt keinen danach, also Halt beim ersten.
        engine.remove(setOf(1))
        assertEquals(0, engine.state.index)
        assertFalse(engine.state.playing)
        engine.clear()
        assertEquals(-1, engine.state.index)
        engine.next(); engine.previous(); engine.seekTo(500); engine.resume()
        assertFalse(engine.state.playing)
    }

    @Test
    fun volumeActsOnTheOutputOnly() {
        engine.volume = 0f
        assertTrue(playToEnd("flac.flac").drop(3_000).all { it.toInt() == 0 })
    }

    @Test
    fun missingSpeakerIsReportedAndTheTrackStays() {
        engine.close()
        engine = PlayerEngine(SpectrumTap(), { _, _ -> throw java.io.IOException() }, { messages += it }, {})
        engine.play(listOf(entry("flac.flac")), 0)
        waitForEnd()
        assertTrue(messages.single().startsWith("Windows meldet keine Tonausgabe"))
        assertEquals(0, engine.state.index)
    }
}
