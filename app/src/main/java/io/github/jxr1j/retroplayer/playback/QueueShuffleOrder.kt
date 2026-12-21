package io.github.jxr1j.retroplayer.playback

import androidx.media3.common.C
import androidx.media3.exoplayer.source.ShuffleOrder
import io.github.jxr1j.retroplayer.library.moved
import kotlin.random.Random

/**
 * Zufällige Reihenfolge, die Rücksicht auf die Warteschlange nimmt.
 *
 * Der angetippte Titel kommt zuerst, danach alle übrigen. «Als nächstes» folgt wirklich als Nächstes, und
 * hinten Angehängtes kommt nach allem anderen. Die Reihenfolge von Media3 würde neue Titel beliebig einstreuen.
 * @param order die Stellen in der Warteschlange, in Abspielreihenfolge.
 */
class QueueShuffleOrder private constructor(private val order: List<Int>, private val random: Random) : ShuffleOrder {
    private val placeOf = IntArray(order.size).also { places -> order.forEachIndexed { place, index -> places[index] = place } }

    override fun getLength() = order.size

    override fun getNextIndex(index: Int) = order.getOrElse(placeOf[index] + 1) { C.INDEX_UNSET }

    override fun getPreviousIndex(index: Int) = order.getOrElse(placeOf[index] - 1) { C.INDEX_UNSET }

    override fun getFirstIndex() = order.firstOrNull() ?: C.INDEX_UNSET

    override fun getLastIndex() = order.lastOrNull() ?: C.INDEX_UNSET

    override fun cloneAndSet(insertionCount: Int, startIndex: Int): ShuffleOrder = create(insertionCount, startIndex, random)

    override fun cloneAndInsert(insertionIndex: Int, insertionCount: Int): ShuffleOrder {
        val added = List(insertionCount) { insertionIndex + it }
        val shifted = order.map { if (it >= insertionIndex) it + insertionCount else it }
        // Mitten in der Liste eingefügt heisst: direkt nach dem Titel davor spielen, in der gegebenen Reihenfolge.
        val place = if (insertionIndex in 1 until order.size) placeOf[insertionIndex - 1] + 1 else order.size
        val inserted = if (insertionIndex in 1 until order.size) added else added.shuffled(random)
        return QueueShuffleOrder(shifted.take(place) + inserted + shifted.drop(place), random)
    }

    override fun cloneAndRemove(indexFrom: Int, indexToExclusive: Int): ShuffleOrder {
        val removed = indexFrom until indexToExclusive
        val gap = indexToExclusive - indexFrom
        return QueueShuffleOrder(order.filter { it !in removed }.map { if (it >= indexToExclusive) it - gap else it }, random)
    }

    /** Verschieben ändert nur die Liste. Was wann gespielt wird, bleibt gleich. */
    override fun cloneAndMove(indexFrom: Int, indexToExclusive: Int, newIndexFrom: Int): ShuffleOrder {
        var before = List(order.size) { it }
        val count = indexToExclusive - indexFrom
        repeat(count) { step ->
            before = if (newIndexFrom > indexFrom) before.moved(indexFrom, newIndexFrom + count - 1) else before.moved(indexFrom + step, newIndexFrom + step)
        }
        val newIndexOf = IntArray(order.size).also { target -> before.forEachIndexed { new, old -> target[old] = new } }
        return QueueShuffleOrder(order.map { newIndexOf[it] }, random)
    }

    override fun cloneAndClear(): ShuffleOrder = QueueShuffleOrder(emptyList(), random)

    companion object {
        /** Beginnt bei [first], oder irgendwo, wenn [first] keine gültige Stelle ist. */
        fun create(count: Int, first: Int = C.INDEX_UNSET, random: Random = Random.Default): ShuffleOrder {
            val mixed = (0 until count).shuffled(random)
            return QueueShuffleOrder(if (first in 0 until count) listOf(first) + (mixed - first) else mixed, random)
        }
    }
}
