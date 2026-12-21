package io.github.jxr1j.retroplayer.playback

import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.SimpleBasePlayer
import androidx.media3.common.TrackGroup
import androidx.media3.common.Tracks
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import android.os.Looper
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.shadows.ShadowLooper

@RunWith(AndroidJUnit4::class)
class SkipBrokenTracksTest {
    /** Spielt die Titel in [playable]. Die in [silent] lassen sich nur ohne Ton öffnen, alle anderen scheitern beim Vorbereiten. */
    private class FakePlayer(private val count: Int, private val playable: Set<Int>, private val repeat: Int, private val silent: Set<Int>) : SimpleBasePlayer(Looper.getMainLooper()) {
        private var index = 0
        private var playbackState = STATE_IDLE
        private var error: PlaybackException? = null

        override fun getState(): State = State.Builder()
            .setAvailableCommands(Player.Commands.Builder().addAllCommands().build())
            .setPlaylist(List(count, ::item)).setCurrentMediaItemIndex(index).setRepeatMode(repeat)
            .setPlayWhenReady(true, PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST)
            .setPlaybackState(playbackState).setPlayerError(error).build()

        /** Wie beim echten Player sind die Tonspuren erst bekannt, wenn der Titel geladen ist. */
        private fun item(i: Int): MediaItemData {
            val builder = MediaItemData.Builder(i).setMediaItem(QueueEntry("content://t/$i", "Titel $i").toMediaItem())
            if (i != index || playbackState != STATE_READY) return builder.build()
            val audio = TrackGroup(Format.Builder().setSampleMimeType(MimeTypes.AUDIO_RAW).build())
            val support = if (i in playable) C.FORMAT_HANDLED else C.FORMAT_UNSUPPORTED_SUBTYPE
            return builder.setTracks(Tracks(listOf(Tracks.Group(audio, false, intArrayOf(support), booleanArrayOf(i in playable))))).build()
        }

        override fun handlePrepare(): ListenableFuture<*> {
            val works = index in playable || index in silent
            error = if (works) null else PlaybackException("defekt", null, PlaybackException.ERROR_CODE_DECODING_FAILED)
            playbackState = if (works) STATE_READY else STATE_IDLE
            return Futures.immediateVoidFuture()
        }

        override fun handleStop(): ListenableFuture<*> {
            playbackState = STATE_IDLE
            return Futures.immediateVoidFuture()
        }

        override fun handleSeek(mediaItemIndex: Int, positionMs: Long, seekCommand: Int): ListenableFuture<*> {
            index = mediaItemIndex
            error = null
            playbackState = STATE_IDLE
            return Futures.immediateVoidFuture()
        }
    }

    private val skipped = mutableListOf<String>()

    private fun start(count: Int, playable: Set<Int>, repeat: Int = Player.REPEAT_MODE_OFF, silent: Set<Int> = emptySet()): Player {
        val player = FakePlayer(count, playable, repeat, silent)
        player.addListener(SkipBrokenTracks(player) { skipped += it })
        player.prepare()
        ShadowLooper.idleMainLooper()
        return player
    }

    @Test
    fun `defekte Titel werden übersprungen und gemeldet`() {
        val player = start(5, playable = setOf(2))
        assertEquals(2, player.currentMediaItemIndex)
        assertEquals(true, player.isPlaying)
        assertEquals(listOf("Titel 0", "Titel 1"), skipped)
    }

    @Test
    fun `nur defekte Titel mit Wiederholung hört nach einer Runde auf`() {
        start(3, playable = emptySet(), repeat = Player.REPEAT_MODE_ALL)
        assertEquals(3, skipped.size)
    }

    @Test
    fun `lange Liste nur mit defekten Titeln hört an der Obergrenze auf`() {
        start(500, playable = emptySet())
        assertEquals(SkipBrokenTracks.MAX_IN_A_ROW, skipped.size)
    }

    @Test
    fun `defekter letzter Titel beendet die Wiedergabe`() {
        start(1, playable = emptySet())
        assertEquals(listOf("Titel 0"), skipped)
    }

    @Test
    fun `Titel ohne entschlüsselbaren Ton werden nicht stumm abgespielt`() {
        val player = start(4, playable = setOf(3), silent = setOf(0, 2))
        assertEquals(3, player.currentMediaItemIndex)
        assertEquals(true, player.isPlaying)
        assertEquals(listOf("Titel 0", "Titel 1", "Titel 2"), skipped)
    }

    @Test
    fun `nur Titel ohne Ton mit Wiederholung hört nach einer Runde auf`() {
        val player = start(3, playable = emptySet(), repeat = Player.REPEAT_MODE_ALL, silent = setOf(0, 1, 2))
        assertEquals(3, skipped.size)
        assertEquals(false, player.isPlaying)
    }
}
