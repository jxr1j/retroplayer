package io.github.jxr1j.retroplayer

import android.content.Context
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.TeeAudioProcessor
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.jxr1j.retroplayer.library.Track
import io.github.jxr1j.retroplayer.playback.PlayerFactory
import io.github.jxr1j.retroplayer.playback.QueueEntry
import io.github.jxr1j.retroplayer.playback.SkipBrokenTracks
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Spielt pro Format eine Datei durch den echten Player der App und misst, was hinten herauskommt.
 * Alle Dateien enthalten 1,5 Sekunden eines 440-Hz-Tons. Erzeugt mit `tools/make-test-audio.sh`.
 */
@RunWith(AndroidJUnit4::class)
class PlaybackTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val app: Context = instrumentation.targetContext

    @Test fun mp3() = assertPlays("mp3.mp3")
    @Test fun aacInM4a() = assertPlays("aac.m4a")
    @Test fun aacAdts() = assertPlays("aac-adts.aac")
    @Test fun alac() = assertPlays("alac.m4a", exact = true)
    @Test fun flac() = assertPlays("flac.flac", exact = true)
    @Test fun oggVorbis() = assertPlays("vorbis.ogg")
    @Test fun opus() = assertPlays("opus.opus")
    @Test fun wav16() = assertPlays("wav16.wav", exact = true)
    @Test fun wav24() = assertPlays("wav24.wav", exact = true)
    @Test fun aiff16() = assertPlays("aiff16.aiff", exact = true)
    @Test fun aiff24() = assertPlays("aiff24.aif", exact = true)
    @Test fun aiffC() = assertPlays("aiff-sowt.aifc", exact = true)
    @Test fun wma2() = assertPlays("wma2.wma")
    @Test fun ac3() = assertPlays("ac3.ac3")
    @Test fun eac3() = assertPlays("eac3.eac3")

    @Test
    fun gaplessMp3HasNoMissingOrExtraSamples() {
        val heard = play("gapless-1.mp3", "gapless-2.mp3")
        assertNull(heard.error)
        assertEquals(2 * 44_100, heard.frames)
        assertEquals(440.0, heard.frequency(), 1.0)
    }

    @Test
    fun unsupportedFileIsSkippedAndTheNextOnePlays() {
        val heard = play("wavpack.wv", "flac.flac")
        assertEquals(listOf("wavpack"), heard.skipped)
        assertEquals(66_150, heard.frames)
    }

    private fun assertPlays(name: String, exact: Boolean = false) {
        val heard = play(name)
        assertNull("$name: ${heard.error?.errorCodeName} ${heard.error?.cause}", heard.error)
        assertEquals("$name: Tonhöhe", 440.0, heard.frequency(), 1.0)
        assertTrue("$name: Lautstärke ${heard.peak}", heard.peak > 3_000)
        val seconds = heard.frames.toDouble() / heard.sampleRate
        if (exact) assertEquals("$name: Samples", 66_150, heard.frames) else assertEquals("$name: Länge", 1.5, seconds, 0.12)
    }

    private class Heard : TeeAudioProcessor.AudioBufferSink {
        var error: PlaybackException? = null
        val skipped = mutableListOf<String>()
        var sampleRate = 0
        var frames = 0
        var peak = 0
        private var channels = 0
        private var wasLow = false
        private var cycles = 0
        private var firstCycleAt = 0
        private var lastCycleAt = 0

        override fun flush(sampleRateHz: Int, channelCount: Int, encoding: Int) {
            check(encoding == C.ENCODING_PCM_16BIT)
            sampleRate = sampleRateHz
            channels = channelCount
        }

        override fun handleBuffer(buffer: ByteBuffer) {
            val samples = buffer.order(ByteOrder.nativeOrder()).asShortBuffer()
            for (i in 0 until samples.remaining() step channels) {
                val value = samples.get(i).toInt()
                if (value < -AUDIBLE) wasLow = true
                if (value > AUDIBLE && wasLow) {
                    wasLow = false
                    if (cycles++ == 0) firstCycleAt = frames
                    lastCycleAt = frames
                }
                peak = maxOf(peak, kotlin.math.abs(value))
                frames++
            }
        }

        /** Schwingungen pro Sekunde, gemessen vom ersten bis zum letzten hörbaren Durchgang. */
        fun frequency() = (cycles - 1) * sampleRate.toDouble() / (lastCycleAt - firstCycleAt)
    }

    private fun play(vararg names: String): Heard {
        val heard = Heard()
        val done = CountDownLatch(1)
        lateinit var player: ExoPlayer
        instrumentation.runOnMainSync {
            player = PlayerFactory.create(app, TeeAudioProcessor(heard))
            player.addListener(SkipBrokenTracks(player) { heard.skipped += it })
            player.addListener(
                object : Player.Listener {
                    override fun onPlaybackStateChanged(state: Int) {
                        if (state == Player.STATE_ENDED) done.countDown()
                    }

                    override fun onPlayerError(error: PlaybackException) {
                        if (player.playbackState == Player.STATE_IDLE && names.size == 1) {
                            heard.error = error
                            done.countDown()
                        }
                    }
                },
            )
            player.setMediaItems(names.map { QueueEntry.of(Track(copyToStorage(it), it)).toMediaItem() })
            player.prepare()
            player.play()
        }
        val finished = done.await(60, TimeUnit.SECONDS)
        instrumentation.runOnMainSync { player.release() }
        assertTrue("${names.toList()}: nach 60 s nicht fertig", finished)
        return heard
    }

    private fun copyToStorage(name: String): String {
        val file = File(app.cacheDir, name)
        instrumentation.context.assets.open(name).use { input -> file.outputStream().use(input::copyTo) }
        return file.toURI().toString()
    }

    private companion object {
        /** Darunter liegt das Rauschen der Encoder, das nicht als Schwingung zählen darf. */
        const val AUDIBLE = 500
    }
}
