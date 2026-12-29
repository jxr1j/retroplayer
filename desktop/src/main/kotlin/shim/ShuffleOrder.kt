@file:Suppress("PackageDirectoryMismatch")

package androidx.media3.exoplayer.source

/** Abspielreihenfolge bei Zufall, wie in Media3. */
interface ShuffleOrder {
    fun getLength(): Int
    fun getNextIndex(index: Int): Int
    fun getPreviousIndex(index: Int): Int
    fun getFirstIndex(): Int
    fun getLastIndex(): Int
    fun cloneAndSet(insertionCount: Int, startIndex: Int): ShuffleOrder
    fun cloneAndInsert(insertionIndex: Int, insertionCount: Int): ShuffleOrder
    fun cloneAndRemove(indexFrom: Int, indexToExclusive: Int): ShuffleOrder
    fun cloneAndMove(indexFrom: Int, indexToExclusive: Int, newIndexFrom: Int): ShuffleOrder
    fun cloneAndClear(): ShuffleOrder
}
