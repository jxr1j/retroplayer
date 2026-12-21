package io.github.jxr1j.retroplayer.playback

import androidx.media3.common.C
import androidx.media3.exoplayer.source.ShuffleOrder
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Test

class QueueShuffleOrderTest {
    private fun order(count: Int, first: Int = C.INDEX_UNSET) = QueueShuffleOrder.create(count, first, Random(7))

    private fun ShuffleOrder.played(): List<Int> =
        generateSequence(firstIndex.takeIf { it != C.INDEX_UNSET }) { getNextIndex(it).takeIf { next -> next != C.INDEX_UNSET } }.toList()

    private fun ShuffleOrder.assertConsistent(count: Int) {
        val played = played()
        assertEquals(count, length)
        assertEquals((0 until count).toList(), played.sorted())
        assertEquals(played.reversed(), generateSequence(lastIndex.takeIf { it >= 0 }) { getPreviousIndex(it).takeIf { p -> p >= 0 } }.toList())
    }

    @Test fun `der angetippte Titel kommt zuerst und alle anderen folgen`() {
        val order = QueueShuffleOrder.create(0).cloneAndSet(50, 31)
        order.assertConsistent(50)
        assertEquals(31, order.firstIndex)
    }

    @Test fun `ohne Startstelle ist alles gemischt`() = QueueShuffleOrder.create(0).cloneAndSet(50, C.INDEX_UNSET).assertConsistent(50)

    @Test fun `als nächstes folgt direkt auf den laufenden Titel`() {
        val before = order(10, first = 4)
        val after = before.cloneAndInsert(5, 2)
        after.assertConsistent(12)
        assertEquals(listOf(4, 5, 6), after.played().take(3))
    }

    @Test fun `angehängte Titel kommen am Schluss`() {
        val after = order(10, first = 4).cloneAndInsert(10, 3)
        after.assertConsistent(13)
        assertEquals(setOf(10, 11, 12), after.played().takeLast(3).toSet())
    }

    @Test fun `entfernen und verschieben behalten die Reihenfolge der übrigen`() {
        val names = ('a'..'h').toList()
        val before = order(8, first = 2)
        val heard = before.played().map { names[it] }

        val removed = before.cloneAndRemove(1, 3)
        removed.assertConsistent(6)
        val rest = names - 'b' - 'c'
        assertEquals(heard - 'b' - 'c', removed.played().map { rest[it] })

        for ((from, to) in listOf(1 to 5, 6 to 0, 3 to 3, 0 to 7)) {
            val moved = before.cloneAndMove(from, from + 1, to)
            moved.assertConsistent(8)
            val list = names.toMutableList().apply { add(to, removeAt(from)) }
            assertEquals("$from nach $to", heard, moved.played().map { list[it] })
        }
    }

    @Test fun `mehrere auf einmal verschieben stimmt auch`() {
        val names = ('a'..'h').toList()
        val before = order(8)
        val heard = before.played().map { names[it] }
        // c, d nach hinten: a b e f g c d h, und f, g nach vorn: a f g b c d e h
        assertEquals(heard, before.cloneAndMove(2, 4, 5).played().map { "abefgcdh"[it] })
        assertEquals(heard, before.cloneAndMove(5, 7, 1).played().map { "afgbcdeh"[it] })
    }
}
