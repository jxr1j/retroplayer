package io.github.jxr1j.retroplayer.desktop

import io.github.jxr1j.retroplayer.waitUntil
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList

class SingleInstanceTest {
    @get:Rule val folder = TemporaryFolder()

    @Test
    fun secondStartHandsItsFilesToTheFirst() {
        val first = SingleInstance(folder.root)
        assertTrue(first.start(emptyList()))
        val received = CopyOnWriteArrayList<File>()
        first.listen(received::addAll)
        val song = File(folder.root, "Größe 1.mp3")
        assertFalse(SingleInstance(folder.root).start(listOf(song)))
        waitUntil("angekommen") { received.isNotEmpty() }
        assertEquals(listOf(song.absoluteFile), received)
        first.release()
        assertTrue(SingleInstance(folder.root).start(emptyList()))
    }
}
