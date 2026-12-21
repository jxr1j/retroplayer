package io.github.jxr1j.retroplayer.playback

import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.SimpleBasePlayer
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
    /** Spielt nur die Titel in [playable], alle anderen scheitern beim Vorbereiten. */
    private class FakePlayer(count: Int, private val playable: Set<Int>, private val repeat: Int) : SimpleBasePlayer(Looper.getMainLooper()) {
        private val items = List(count) { i ->
            MediaItemData.Builder(i).setMediaItem(QueueEntry("content://t/$i", "Titel $i").toMediaItem()).build()
        }
        private var index = 0
        private var playbackState = STATE_IDLE
        private var error: PlaybackException? = null

        override fun getState(): State = State.Builder()
            .setAvailableCommands(Player.Commands.Builder().addAllCommands().build())
            .setPlaylist(items).setCurrentMediaItemIndex(index).setRepeatMode(repeat)
            .setPlayWhenReady(true, PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST)
            .setPlaybackState(playbackState).setPlayerError(error).build()

        override fun handlePrepare(): ListenableFuture<*> {
            val works = index in playable
            error = if (works) null else PlaybackException("defekt", null, PlaybackException.ERROR_CODE_DECODING_FAILED)
            playbackState = if (works) STATE_READY else STATE_IDLE
            return Futures.immediateVoidFuture()
        }

        override fun handleSeek(mediaItemIndex: Int, positionMs: Long, seekCommand: Int): ListenableFuture<*> {
            index = mediaItemIndex
            error = null
            return Futures.immediateVoidFuture()
        }
    }

    private val skipped = mutableListOf<String>()

    private fun start(count: Int, playable: Set<Int>, repeat: Int = Player.REPEAT_MODE_OFF): Player {
        val player = FakePlayer(count, playable, repeat)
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
}
