package io.github.jxr1j.retroplayer.playback

import io.github.jxr1j.retroplayer.JsonFile
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SettingsFileTest {
    @Test
    fun `alte Einstellungen bleiben gültig, ein unbekanntes Design wird zum Original`() {
        val file = File.createTempFile("settings", ".json")
        val store = JsonFile(file, Settings.serializer())
        file.writeText("""{"speed":125}""")
        assertEquals(Settings(speed = 125), store.read())
        file.writeText("""{"speed":125,"design":"GIBT_ES_NICHT"}""")
        assertEquals(Settings(speed = 125), store.read())
        store.write(Settings(design = Design.KPOP))
        assertEquals(Design.KPOP, store.read()?.design)
        file.delete()
    }
}
