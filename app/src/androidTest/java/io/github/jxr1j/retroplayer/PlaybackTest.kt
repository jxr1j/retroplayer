package io.github.jxr1j.retroplayer

import android.content.ComponentName
import android.content.Context
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.TeeAudioProcessor
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.jxr1j.retroplayer.library.TagReader
import io.github.jxr1j.retroplayer.library.Track
import io.github.jxr1j.retroplayer.playback.EqPreset
import io.github.jxr1j.retroplayer.playback.Equalizer
import io.github.jxr1j.retroplayer.playback.Loop
import io.github.jxr1j.retroplayer.playback.LoopController
import io.github.jxr1j.retroplayer.playback.PlaybackService
import io.github.jxr1j.retroplayer.playback.PlayerFactory
import io.github.jxr1j.retroplayer.playback.QueueEntry
import io.github.jxr1j.retroplayer.playback.toMediaItem
import io.github.jxr1j.retroplayer.playback.toQueueEntry
import io.github.jxr1j.retroplayer.playback.Settings
import io.github.jxr1j.retroplayer.playback.SkipBrokenTracks
import io.github.jxr1j.retroplayer.playback.SoundChain
import io.github.jxr1j.retroplayer.playback.SpectrumTap
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
    fun fasterKeepsPitch() {
        val heard = play("flac.flac", settings = Settings(speed = 125))
        assertEquals(440.0, heard.frequency(), 4.0)
        assertEquals(1.2, heard.seconds(), 0.05)
    }

    @Test
    fun slowestAndFastestSpeedKeepPitch() {
        val slow = play("flac.flac", settings = Settings(speed = 25))
        assertEquals(440.0, slow.frequency(), 8.0)
        assertEquals(6.0, slow.seconds(), 0.2)
        val fast = play("flac.flac", settings = Settings(speed = 300))
        assertEquals(440.0, fast.frequency(), 8.0)
        assertEquals(0.5, fast.seconds(), 0.05)
    }

    @Test
    fun cassetteModeRaisesPitchWithSpeed() {
        val heard = play("flac.flac", settings = Settings(speed = 125, advanced = true, keepPitch = false))
        assertEquals(550.0, heard.frequency(), 4.0)
        assertEquals(1.2, heard.seconds(), 0.05)
    }

    @Test
    fun semitonesChangePitchButNotLength() {
        val up = play("flac.flac", settings = Settings(advanced = true, semitones = 12))
        assertEquals(880.0, up.frequency(), 8.0)
        assertEquals(1.5, up.seconds(), 0.05)
        val down = play("flac.flac", settings = Settings(advanced = true, semitones = -12))
        assertEquals(220.0, down.frequency(), 4.0)
    }

    @Test
    fun advancedOffIsSampleExact() {
        val heard = play(
            "flac.flac",
            settings = Settings(advanced = false, keepPitch = false, semitones = 5, equalizer = EqPreset.ROCK.gains),
        )
        assertEquals(66_150, heard.frames)
        assertEquals(440.0, heard.frequency(), 1.0)
    }

    @Test
    fun loopRepeatsUntilAdvancedIsSwitchedOff() {
        val uri = copyToStorage("flac.flac")
        val settings = Settings(advanced = true, loop = Loop(uri, 300, 700))
        lateinit var player: ExoPlayer
        lateinit var loops: LoopController
        val ended = CountDownLatch(1)
        instrumentation.runOnMainSync {
            player = PlayerFactory.create(app, SoundChain(Equalizer(), SpectrumTap()))
            loops = LoopController(player)
            loops.apply(settings)
            player.addListener(
                object : Player.Listener {
                    override fun onPlaybackStateChanged(state: Int) {
                        if (state == Player.STATE_ENDED) ended.countDown()
                    }
                },
            )
            player.setMediaItem(QueueEntry(uri, "Schleife").toMediaItem())
            player.prepare()
            player.play()
        }
        // Ohne Schleife wäre der Titel nach 1,5 Sekunden zu Ende.
        assertFalse(ended.await(5, TimeUnit.SECONDS))
        instrumentation.runOnMainSync {
            assertTrue("${player.currentPosition}", player.currentPosition in 0..900)
            loops.apply(settings.copy(advanced = false))
        }
        assertTrue(ended.await(20, TimeUnit.SECONDS))
        instrumentation.runOnMainSync { player.release() }
    }

    @Test
    fun tagsAreReadFromEveryFormat() {
        val reader = TagReader(app)
        val missing = listOf("mp3.mp3", "aac.m4a", "alac.m4a", "flac.flac", "vorbis.ogg", "opus.opus", "aiff16.aiff", "wma2.wma").mapNotNull { name ->
            val tags = reader.read(Track(copyToStorage(name), name))
            val complete = tags.title == "Testton" && tags.artist == "Blechklang" && tags.durationMs in 1_300..1_700
            if (complete) null else "$name: $tags"
        }
        assertEquals(emptyList<String>(), missing)
    }

    @Test
    fun brokenFileHasNoTagsAndDoesNotCrash() {
        val file = File(app.cacheDir, "kaputt.mp3").apply { writeText("kein Audio") }
        assertEquals(null, TagReader(app).read(Track(file.toURI().toString(), file.name)).title)
    }

    /** Der Weg der Oberfläche: Über den Dienst abspielen, wie im Hintergrund und vom Sperrbildschirm aus. */
    @Test
    fun servicePlaysWhatTheControllerSends() {
        val token = SessionToken(app, ComponentName(app, PlaybackService::class.java))
        val future = MediaController.Builder(app, token).buildAsync()
        val controller = future.get(60, TimeUnit.SECONDS)
        fun <T> onMain(action: () -> T): T {
            var result: T? = null
            instrumentation.runOnMainSync { result = action() }
            @Suppress("UNCHECKED_CAST")
            return result as T
        }
        val items = listOf("wma2.wma", "aiff16.aiff", "flac.flac").map { QueueEntry.of(Track(copyToStorage(it), it, size = 1)).toMediaItem() }
        onMain {
            controller.repeatMode = Player.REPEAT_MODE_ALL
            controller.setMediaItems(items)
            controller.prepare()
            controller.play()
        }
        val seen = mutableSetOf<String?>()
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(60)
        while (seen.size < 3 && System.nanoTime() < deadline) {
            if (onMain { controller.isPlaying }) seen += onMain { controller.mediaMetadata.title?.toString() }
            Thread.sleep(50)
        }
        assertEquals(setOf<String?>("wma2", "aiff16", "flac"), seen)
        assertEquals(1L, onMain { controller.getMediaItemAt(0).toQueueEntry() }?.size)
        onMain {
            controller.stop()
            controller.clearMediaItems()
            controller.repeatMode = Player.REPEAT_MODE_OFF
            MediaController.releaseFuture(future)
        }
    }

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

    /** WMA 1 steht hier für alles, was sich öffnen, aber nicht entschlüsseln lässt, wie WMA Pro. */
    @Test
    fun fileWithoutDecoderIsSkippedInsteadOfPlayedSilently() {
        val heard = play("wma1.wma", "flac.flac")
        assertEquals(listOf("wma1"), heard.skipped)
        assertEquals(66_150, heard.frames)
    }

    private fun assertPlays(name: String, exact: Boolean = false) {
        val heard = play(name)
        assertNull("$name: ${heard.error?.errorCodeName} ${heard.error?.cause}", heard.error)
        assertEquals("$name: Tonhöhe", 440.0, heard.frequency(), 1.0)
        assertTrue("$name: Lautstärke ${heard.peak}", heard.peak > 3_000)
        if (exact) assertEquals("$name: Samples", 66_150, heard.frames) else assertEquals("$name: Länge", 1.5, heard.seconds(), 0.12)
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

        fun seconds() = frames.toDouble() / sampleRate

        /** Schwingungen pro Sekunde, gemessen vom ersten bis zum letzten hörbaren Durchgang. */
        fun frequency() = (cycles - 1) * sampleRate.toDouble() / (lastCycleAt - firstCycleAt)
    }

    private fun play(vararg names: String, settings: Settings = Settings()): Heard {
        val heard = Heard()
        val done = CountDownLatch(1)
        lateinit var player: ExoPlayer
        instrumentation.runOnMainSync {
            val equalizer = Equalizer().apply { curve = settings.audibleEqualizer() }
            player = PlayerFactory.create(app, SoundChain(equalizer, SpectrumTap(), TeeAudioProcessor(heard)))
            player.playbackParameters = settings.playbackParameters()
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
