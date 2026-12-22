package io.github.jxr1j.retroplayer.playback

import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class QueueStoreTest {
    @get:Rule val folder = TemporaryFolder()
    private val store by lazy { QueueStore(folder.root) }
    private val entries = List(3) { QueueEntry("content://t/$it", "Titel $it", if (it == 1) "audio/x-ms-wma" else null, durationMs = 60_000L * it) }

    @Test
    fun `Liste und Stelle überstehen einen Neustart`() {
        store.saveEntries(entries)
        store.savePlace(QueueStore.Place(2, 12_345, "content://t/2"))
        assertEquals(QueueStore.Saved(entries, 2, 12_345), QueueStore(folder.root).load())
    }

    @Test
    fun `Stelle aus einer anderen Liste wird verworfen`() {
        store.saveEntries(entries)
        store.savePlace(QueueStore.Place(1, 9_000, "content://andere"))
        assertEquals(QueueStore.Saved(entries, 0, 0), store.load())
    }

    @Test
    fun `ohne gespeicherte oder mit leerer Liste gibt es nichts`() {
        assertNull(store.load())
        store.saveEntries(emptyList())
        assertNull(store.load())
    }

    @Test
    fun `beschädigte Datei führt nicht zum Absturz`() {
        File(folder.root, "queue.json").writeText("[{\"uri\":")
        assertNull(store.load())
    }

    @Test
    fun `Titel übersteht den Weg zum Dienst`() {
        // MediaController überträgt die Adresse nicht, sie muss aus den Anfragedaten kommen.
        val sent = entries[1].toMediaItem().buildUpon().setUri(null as android.net.Uri?).build()
        assertNull(sent.localConfiguration)
        assertEquals(entries[1], QueueEntry.of(sent))
    }
}
