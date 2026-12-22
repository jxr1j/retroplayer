package io.github.jxr1j.retroplayer.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.viewModels
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.unit.dp
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.audio.AudioProcessor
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
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.random.Random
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
            queue[index].uri, queue[index].title, queue[index].artist, isPlaying, 215_000, 320_000, 44_100, 2, queue, index, true, Player.REPEAT_MODE_ALL, volume = 11, maxVolume = 15,
        )
    }

    /** Rauschen mit weniger Höhen, wie Musik, damit das Spektrum etwas zu zeigen hat. */
    private fun feedSpectrum() {
        val format = AudioProcessor.AudioFormat(44_100, 2, C.ENCODING_PCM_16BIT)
        app.spectrum.configure(format)
        app.spectrum.flush(AudioProcessor.StreamMetadata.DEFAULT)
        val random = Random(4)
        var smooth = 0.0
        val sound = ByteBuffer.allocateDirect(44_100 * 4).order(ByteOrder.nativeOrder())
        repeat(44_100) {
            smooth = smooth * 0.9 + random.nextDouble(-1.0, 1.0) * 0.35
            repeat(2) { sound.putShort((smooth * 14_000).toInt().toShort()) }
        }
        sound.flip()
        app.spectrum.queueInput(sound)
        app.spectrum.latency = 22_050 // Eine halbe Sekunde liegt noch im Puffer, wie auf einem Handy.
    }

    @Test fun `das Spektrum zeigt den Ton und die Zeit läuft`() {
        feedSpectrum()
        compose.mainClock.autoAdvance = false
        playing(index = 0, isPlaying = true)
        scenario.onActivity { activity ->
            val player: PlayerViewModel by activity.viewModels()
            player.mutablePosition.value = 83_000
        }
        app.settings.update { it.copy(advanced = true, equalizer = EqPreset.ROCK.gains, speed = 125) }
        compose.mainClock.advanceTimeBy(700)
        compose.onNodeWithContentDescription("Gespielt 1:23").assertExists()
        compose.onNodeWithContentDescription("EQ, aktiv").performClick()
        compose.mainClock.advanceTimeBy(300)
        tab("Liste")
        compose.mainClock.advanceTimeBy(300)
        val image = picture("12-spektrum")
        // Links unter der Zeit müssen Balken leuchten.
        val bright = (50 until 400 step 4).sumOf { x -> (260 until 370 step 4).count { y -> android.graphics.Color.green(image.getPixel(x, y)) > 150 } }
        assertTrue("Leuchtende Punkte: $bright", bright > 200)
    }

    private fun picture(name: String): android.graphics.Bitmap {
        if (compose.mainClock.autoAdvance) compose.waitForIdle()
        val target = File("build/bilder").apply { mkdirs() }.resolve("$name.png")
        val image = compose.onRoot().captureToImage().asAndroidBitmap()
        target.outputStream().use { image.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        return image
    }

    /** Zieht einen Titel am Griff, Schritt für Schritt wie ein Finger. */
    private fun drag(title: String, rows: Float) {
        val handle = compose.onNodeWithTag("Griff $title", useUnmergedTree = true)
        handle.performTouchInput { down(center) }
        repeat(20) {
            compose.onRoot().performTouchInput { moveBy(Offset(0f, rows * 1.05f * TRACK_ROW.toPx() / 20)) }
            compose.waitForIdle()
        }
        compose.onRoot().performTouchInput { up() }
        compose.waitForIdle()
    }

    private fun tap(description: String) = compose.onNodeWithContentDescription(description).performClick()

    private fun tab(name: String) = compose.onNodeWithText(name.uppercase()).performClick()

    @Test fun `alle Ansichten lassen sich öffnen`() {
        picture("1-ordner")
        tap("Musik öffnen")
        compose.onNodeWithText("Föhnsturm").assertIsDisplayed()
        picture("2-unterordner")
        tab("Titel")
        compose.onNodeWithText("1. Föhnsturm - Aufbruch vor Sonnenaufgang").assertIsDisplayed()
        picture("3-titel")
        tab("Alben")
        compose.onNodeWithText("Nordwand").performClick()
        compose.onNodeWithText("2. Seilschaft").assertIsDisplayed()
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
        compose.onNodeWithText("1. Zoë & Çelik - Éclair").assertIsDisplayed()
        compose.onNodeWithText("Seilschaft", substring = true).assertDoesNotExist()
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
        fun order() = app.playlists.all.value.single().entries.take(4).map { it.title.substringBefore(' ') }
        drag("Aufbruch vor Sonnenaufgang", rows = 2f)
        assertEquals(listOf("Seilschaft", "Der", "Aufbruch", "Gletschermilch"), order())
        // Nochmals derselbe Griff: Er darf nicht von der alten Stelle ausgehen.
        drag("Aufbruch vor Sonnenaufgang", rows = -1f)
        assertEquals(listOf("Seilschaft", "Aufbruch", "Der", "Gletschermilch"), order())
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
