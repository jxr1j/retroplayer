package io.github.jxr1j.retroplayer.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.viewModels
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.media3.common.Player
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.jxr1j.retroplayer.App
import io.github.jxr1j.retroplayer.MainActivity
import io.github.jxr1j.retroplayer.library.MusicFolder
import io.github.jxr1j.retroplayer.library.Tags
import io.github.jxr1j.retroplayer.library.Track
import io.github.jxr1j.retroplayer.playback.EqPreset
import io.github.jxr1j.retroplayer.playback.Loop
import io.github.jxr1j.retroplayer.playback.QueueEntry
import java.io.File
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Bedient den ganzen Bildschirm in der Grösse des Galaxy A54 und legt Bilder unter `app/build/bilder` ab. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w384dp-h832dp-450dpi")
class MainScreenTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val app: App get() = ApplicationProvider.getApplicationContext()
    private lateinit var scenario: ActivityScenario<MainActivity>

    private val tree = "content://com.android.externalstorage.documents/tree/primary%3AMusic"
    private fun track(path: String, file: String, title: String, artist: String, album: String, number: Int) = Track(
        "$tree/document/primary%3AMusic%2F${Uri.encode("$path/$file")}", file, path, "audio/mpeg", 8_000_000, 1,
        Tags(title, artist, album, artist, 1, number, 215_000),
    )
    private val tracks = listOf(
        track("Föhnsturm/Nordwand", "01.mp3", "Aufbruch vor Sonnenaufgang", "Föhnsturm", "Nordwand", 1),
        track("Föhnsturm/Nordwand", "02.mp3", "Seilschaft", "Föhnsturm", "Nordwand", 2),
        track("Föhnsturm/Nordwand", "03.mp3", "Der lange Weg zurück ins Tal bei Nebel und Regen", "Föhnsturm", "Nordwand", 3),
        track("Föhnsturm/Gletschermilch", "01.mp3", "Gletschermilch", "Föhnsturm", "Gletschermilch", 1),
        track("Kasette 90", "a1.mp3", "Hinterhof", "Kassette 90", "Seite A", 1),
        track("Kasette 90", "a2.mp3", "Kaugummiautomat", "Kassette 90", "Seite A", 2),
        track("Kasette 90", "a3.mp3", "Telefonzelle", "Kassette 90", "Seite A", 3),
        track("Kasette 90", "a4.mp3", "Pausenplatz", "Kassette 90", "Seite A", 4),
        track("", "Éclair.mp3", "Éclair", "Zoë & Çelik", "Süssgebäck", 1),
    )

    @Before fun fill() {
        app.contentResolver.takePersistableUriPermission(Uri.parse(tree), Intent.FLAG_GRANT_READ_URI_PERMISSION)
        File(app.filesDir, "library.json").writeText(
            Json.encodeToString(ListSerializer(MusicFolder.serializer()), listOf(MusicFolder(tree, "Musik", tracks, 2))),
        )
        // Den Wiedergabedienst prüft PlaybackTest auf dem Emulator, hier geht es nur um die Oberfläche.
        shadowOf(app).declareActionUnbindable("androidx.media3.session.MediaSessionService")
        scenario = ActivityScenario.launch(MainActivity::class.java)
        playing(isPlaying = false)
    }

    @After fun close() = scenario.close()

    private fun playing(index: Int = 2, isPlaying: Boolean) = scenario.onActivity { activity ->
        val player: PlayerViewModel by activity.viewModels()
        val queue = tracks.map(QueueEntry::of)
        player.mutableUi.value = PlayerUi(
            queue[index].uri, queue[index].title, queue[index].artist, isPlaying, 215_000, 320_000, 44_100, 2, queue, index, true, Player.REPEAT_MODE_ALL,
        )
    }

    private fun picture(name: String) {
        compose.waitForIdle()
        val target = File("build/bilder").apply { mkdirs() }.resolve("$name.png")
        target.outputStream().use { compose.onRoot().captureToImage().asAndroidBitmap().compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun tap(description: String) = compose.onNodeWithContentDescription(description).performClick()

    private fun tab(name: String) = compose.onNodeWithText(name.uppercase()).performClick()

    @Test fun `alle Ansichten lassen sich öffnen`() {
        picture("1-ordner")
        tap("Musik öffnen")
        compose.onNodeWithText("Föhnsturm").assertIsDisplayed()
        picture("2-unterordner")
        tab("Titel")
        compose.onNodeWithText("Aufbruch vor Sonnenaufgang").assertIsDisplayed()
        picture("3-titel")
        tab("Alben")
        compose.onNodeWithText("Nordwand").performClick()
        compose.onNodeWithText("Seilschaft").assertIsDisplayed()
        picture("4-album")
        tab("Interpreten")
        compose.onNodeWithText("Kassette 90").assertIsDisplayed()
        tab("Liste")
        picture("5-liste")
        tab("Playlists")
        compose.onNodeWithText("Noch keine Playlist gespeichert.").assertIsDisplayed()
    }

    @Test fun `die Suche findet Titel ohne Akzente`() {
        tab("Titel")
        compose.onNode(hasSetTextAction()).performTextReplacement("eclair")
        compose.onNodeWithText("Éclair").assertIsDisplayed()
        compose.onNodeWithText("Seilschaft").assertDoesNotExist()
        picture("6-suche")
        compose.onNode(hasSetTextAction()).performTextReplacement("gibtsnicht")
        compose.onNodeWithText("Nichts gefunden zu «gibtsnicht».").assertIsDisplayed()
    }

    @Test fun `ADV blendet die erweiterten Funktionen ein und aus und behält ihre Werte`() {
        compose.onNodeWithText("TONHÖHE BEIBEHALTEN").assertDoesNotExist()
        tap("Erweiterte Funktionen")
        tap("Einen Halbton höher")
        tap("Einen Halbton höher")
        compose.onNodeWithContentDescription("Tonhöhe beibehalten").performClick()
        picture("7-adv-ton")
        assertEquals(2, app.settings.state.value.semitones)
        assertFalse(app.settings.state.value.keepPitch)

        compose.onNode(hasContentDescription("EQ")).performClick()
        compose.onNodeWithText("ROCK").performClick()
        assertEquals(EqPreset.ROCK.gains, app.settings.state.value.equalizer)
        picture("8-adv-eq")

        app.settings.update { it.copy(loop = Loop(tracks[2].uri, 40_000, 81_500)) }
        compose.onNode(hasContentDescription("A-B, aktiv")).performClick()
        picture("9-adv-ab")

        tap("Erweiterte Funktionen")
        compose.onNodeWithText("LÖSCHEN").assertDoesNotExist()
        val off = app.settings.state.value
        assertEquals(1f, off.playbackParameters().pitch)
        assertEquals(EqPreset.NORMAL.gains, off.audibleEqualizer())
        assertEquals(2, off.semitones)
        assertTrue(off.loop != null)
    }

    @Test fun `das Tempo lässt sich auf jede verlangte Art einstellen`() {
        fun speed() = app.settings.state.value.speed
        tap("Schneller um 0.01")
        assertEquals(101, speed())
        tap("Langsamer um 0.01")
        tap("Langsamer um 0.01")
        assertEquals(99, speed())
        compose.onNodeWithText("1.25").performClick()
        assertEquals(125, speed())

        compose.onNodeWithContentDescription("Tempo 1.25 fach").performClick()
        compose.mainClock.advanceTimeBy(1_000)
        compose.onNode(hasSetTextAction()).performTextReplacement("0,87")
        picture("10-tempo-eingeben")
        compose.onNodeWithText("SETZEN").performClick()
        assertEquals(87, speed())

        compose.onNodeWithContentDescription("Tempo").performTouchInput { doubleClick() }
        compose.waitForIdle()
        assertEquals("Doppeltipp auf den Regler", 100, speed())
        compose.onNodeWithContentDescription("Tempo").performTouchInput { swipeLeft() }
        assertEquals(25, speed())
        compose.onNodeWithContentDescription("Tempo 0.25 fach").performTouchInput { doubleClick() }
        compose.waitForIdle()
        assertEquals("Doppeltipp auf die Zahl", 100, speed())
    }

    @Test fun `Playlist speichern umbenennen und löschen`() {
        tab("Liste")
        compose.onNodeWithText("ALS PLAYLIST SPEICHERN").performClick()
        compose.onNode(hasSetTextAction()).performTextReplacement("Für unterwegs")
        compose.onNodeWithText("SPEICHERN").performClick()
        compose.waitForIdle()
        assertEquals(tracks.map { it.uri }, app.playlists.all.value.single().entries.map { it.uri })

        tab("Playlists")
        tap("Aktionen für Für unterwegs")
        picture("11-menue")
        compose.onNodeWithText("Umbenennen").performClick()
        compose.onNode(hasSetTextAction()).performTextReplacement("Zug")
        compose.onNodeWithText("SPEICHERN").performClick()
        compose.waitForIdle()
        assertEquals("Zug", app.playlists.all.value.single().name)

        compose.onNodeWithText("Zug").performClick()
        tap("Seilschaft entfernen")
        assertEquals(tracks.size - 1, app.playlists.all.value.single().entries.size)
        tap("Zurück zur Übersicht")
        tap("Aktionen für Zug")
        compose.onNodeWithText("Löschen").performClick()
        compose.onNodeWithText("LÖSCHEN").performClick()
        compose.waitForIdle()
        assertTrue(app.playlists.all.value.isEmpty())
    }
}
