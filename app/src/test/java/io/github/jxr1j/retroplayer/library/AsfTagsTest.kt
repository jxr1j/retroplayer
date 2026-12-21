package io.github.jxr1j.retroplayer.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AsfTagsTest {
    private val file = checkNotNull(javaClass.classLoader).getResourceAsStream("tags.wma")!!.use { it.readBytes() }

    @Test
    fun `liest alle Angaben`() {
        val tags = checkNotNull(AsfTags.read(file.inputStream()))
        assertEquals("Tönender Titel", tags.title)
        assertEquals("Die Band", tags.artist)
        assertEquals("Das Album", tags.album)
        assertEquals("Alle", tags.albumArtist)
        assertEquals(7, tags.number)
        assertEquals(1_500.0, tags.durationMs.toDouble(), 150.0)
    }

    @Test
    fun `fremde und abgebrochene Dateien ergeben nichts`() {
        assertNull(AsfTags.read("ID3 kein ASF, aber lang genug für den Kopf".byteInputStream()))
        for (length in listOf(0, 10, 29, 40, 200)) assertNull("$length", AsfTags.read(file.copyOf(length).inputStream()))
    }

    @Test
    fun `beschädigter Kopf führt nie zum Absturz`() {
        val random = java.util.Random(1)
        repeat(2_000) {
            val broken = file.copyOf(2_000)
            repeat(8) { broken[24 + random.nextInt(1_900)] = random.nextInt().toByte() }
            AsfTags.read(broken.inputStream())
        }
    }

    @Test
    fun `Titelnummern in allen Schreibweisen`() =
        assertEquals(listOf(3, 3, 3, 0, 0, 0), listOf("3", "3/12", "03", "", null, "A1").map(::leadingNumber))
}
