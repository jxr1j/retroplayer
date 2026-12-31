package io.github.jxr1j.retroplayer.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.viewModels
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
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
import io.github.jxr1j.retroplayer.download.Album
import io.github.jxr1j.retroplayer.download.Download
import io.github.jxr1j.retroplayer.download.DownloadState
import io.github.jxr1j.retroplayer.download.Hit
import io.github.jxr1j.retroplayer.download.HitPage
import io.github.jxr1j.retroplayer.download.MusicSource
import io.github.jxr1j.retroplayer.download.OpenAlbum
import io.github.jxr1j.retroplayer.download.RejectedException
import io.github.jxr1j.retroplayer.download.SearchKind
import io.github.jxr1j.retroplayer.download.YouTubeLink
import io.github.jxr1j.retroplayer.library.MusicFolder
import io.github.jxr1j.retroplayer.library.Tags
import io.github.jxr1j.retroplayer.library.Track
import io.github.jxr1j.retroplayer.playback.Design
import io.github.jxr1j.retroplayer.playback.EqCurve
import io.github.jxr1j.retroplayer.playback.EqPreset
import io.github.jxr1j.retroplayer.playback.Loop
import io.github.jxr1j.retroplayer.playback.QueueEntry
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.random.Random
import kotlinx.coroutines.flow.update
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
import org.schabi.newpipe.extractor.exceptions.SignInConfirmNotBotException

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
            queue[index].uri, queue[index].title, queue[index].artist, isPlaying, 215_000, 2_412_000, 96_000, 2, 24, "FLAC", queue, index, true, Player.REPEAT_MODE_ALL, volume = 11, maxVolume = 15,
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
        tab("Liste")
        compose.mainClock.advanceTimeBy(300)
        val image = picture("12-spektrum")
        // Links unter der Zeit müssen Balken leuchten.
        val bright = (70 until 400 step 4).sumOf { x -> (310 until 410 step 4).count { y -> android.graphics.Color.green(image.getPixel(x, y)) > 150 } }
        assertTrue("Leuchtende Punkte: $bright", bright > 200)
    }

    private fun picture(name: String): android.graphics.Bitmap {
        if (compose.mainClock.autoAdvance) compose.waitForIdle()
        val target = File("build/bilder").apply { mkdirs() }.resolve("$name.png")
        val image = compose.onRoot().captureToImage().asAndroidBitmap()
        target.outputStream().use { image.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        return image
    }

    /** Hält einen Titel gedrückt und zieht ihn, Schritt für Schritt wie ein Finger. */
    private fun drag(title: String, rows: Float) {
        compose.onNodeWithTag("Zeile $title").performTouchInput {
            down(center)
            advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100)
            moveBy(Offset(0f, 1f))
        }
        compose.waitForIdle()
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
        compose.onNodeWithText("FÖHNSTURM").assertIsDisplayed()
        picture("2-unterordner")
        tab("Titel")
        compose.onNodeWithText("FÖHNSTURM — AUFBRUCH VOR SONNENAUFGANG").assertIsDisplayed()
        picture("3-titel")
        tab("Alben")
        compose.onNodeWithText("NORDWAND").performClick()
        compose.onNodeWithText("SEILSCHAFT").assertIsDisplayed()
        picture("4-album")
        tab("Interpreten")
        compose.onNodeWithText("KASSETTE 90").assertIsDisplayed()
        tab("Liste")
        compose.onNodeWithText("09 TRACKS — 32:15").assertIsDisplayed()
        picture("5-liste")
        tab("Playlists")
        compose.onNodeWithText("Noch keine Playlist gespeichert.").assertIsDisplayed()
    }

    @Test fun `die Suche findet Titel ohne Akzente`() {
        tab("Titel")
        compose.onNode(hasSetTextAction()).performTextReplacement("eclair")
        compose.onNodeWithText("ZOË & ÇELIK — ÉCLAIR").assertIsDisplayed()
        compose.onNodeWithText("SEILSCHAFT", substring = true).assertDoesNotExist()
        picture("6-suche")
        compose.onNode(hasSetTextAction()).performTextReplacement("gibtsnicht")
        compose.onNodeWithText("Nichts gefunden zu «gibtsnicht».").assertIsDisplayed()
    }

    @Test fun `ADV blendet die erweiterten Funktionen ein und aus und behält ihre Werte`() {
        compose.onNodeWithText("TONHÖHE BEIBEHALTEN").assertDoesNotExist()
        tap("Erweiterte Funktionen")
        tap("TON")
        tap("Einen Halbton höher")
        tap("Einen Halbton höher")
        compose.onNodeWithContentDescription("Tonhöhe beibehalten").performClick()
        picture("7-adv-ton")
        assertEquals(2, app.settings.state.value.semitones)
        assertFalse(app.settings.state.value.keepPitch)

        tap("EQ")
        compose.onNodeWithText("PRESETS").performClick()
        compose.onNodeWithText("Rock").performClick()
        assertEquals(EqPreset.ROCK.gains, app.settings.state.value.equalizer)
        tap("Lautstärke ausgleichen")
        assertEquals(EqCurve(EqPreset.ROCK.gains, auto = false), app.settings.state.value.audibleEqualizer())
        tap("Equalizer")
        assertEquals("ON ausgeschaltet", EqCurve.NEUTRAL, app.settings.state.value.audibleEqualizer())
        tap("Equalizer")
        picture("8-adv-eq")

        app.settings.update { it.copy(loop = Loop(tracks[2].uri, 40_000, 81_500)) }
        tap("A-B, aktiv")
        picture("9-adv-ab")

        tap("Erweiterte Funktionen")
        compose.onNodeWithText("LÖSCHEN").assertDoesNotExist()
        val off = app.settings.state.value
        assertEquals(1f, off.playbackParameters().pitch)
        assertEquals(EqCurve.NEUTRAL, off.audibleEqualizer())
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
        tap("Weiteres")
        compose.onNodeWithText("Als Playlist speichern").performClick()
        compose.onNode(hasSetTextAction()).performTextReplacement("Für unterwegs")
        compose.onNodeWithText("SPEICHERN").performClick()
        compose.waitForIdle()
        assertEquals(tracks.map { it.uri }, app.playlists.all.value.single().entries.map { it.uri })

        tab("Playlists")
        tap("Aktionen für Für unterwegs")
        picture("11-menue")
        compose.onNodeWithText("Umbenennen").performClick()
        compose.onNode(hasSetTextAction() and hasContentDescription("Umbenennen")).performTextReplacement("Zug")
        compose.onNodeWithText("SPEICHERN").performClick()
        compose.waitForIdle()
        assertEquals("Zug", app.playlists.all.value.single().name)

        compose.onNodeWithText("ZUG").performClick()
        fun order() = app.playlists.all.value.single().entries.take(4).map { it.title.substringBefore(' ') }
        drag("Aufbruch vor Sonnenaufgang", rows = 2f)
        assertEquals(listOf("Seilschaft", "Der", "Aufbruch", "Gletschermilch"), order())
        // Nochmals derselbe Griff: Er darf nicht von der alten Stelle ausgehen.
        drag("Aufbruch vor Sonnenaufgang", rows = -1f)
        assertEquals(listOf("Seilschaft", "Aufbruch", "Der", "Gletschermilch"), order())
        tap("Auswählen")
        compose.onNodeWithTag("Zeile Seilschaft").performClick()
        compose.onNodeWithTag("Zeile Gletschermilch").performClick()
        picture("13-auswahl")
        tap("Entfernen")
        assertEquals(listOf("Aufbruch", "Der", "Hinterhof", "Kaugummiautomat"), order())
        assertEquals(tracks.size - 2, app.playlists.all.value.single().entries.size)
        tap("Zurück zur Übersicht")
        tap("Aktionen für Zug")
        compose.onNodeWithText("Löschen").performClick()
        compose.onNodeWithText("LÖSCHEN").performClick()
        compose.waitForIdle()
        assertTrue(app.playlists.all.value.isEmpty())
    }

    @Test fun `die Lupe oben findet Dateien nach ihrem Namen`() {
        tap("Datei suchen")
        compose.onNodeWithText("YUAMP SUCHE").assertIsDisplayed()
        compose.onNode(hasSetTextAction()).assertIsFocused()
        picture("19-dateisuche-leer")
        compose.onNode(hasSetTextAction()).performTextReplacement("01")
        compose.onAllNodesWithText("01.mp3").assertCountEquals(2)
        compose.onNodeWithText("Musik / Föhnsturm / Nordwand • 3:35").assertIsDisplayed()
        picture("20-dateisuche")
        compose.onNode(hasSetTextAction()).performTextReplacement("eclair")
        compose.onNodeWithText("Éclair.mp3").assertIsDisplayed()
        compose.onNodeWithText("Musik • 3:35").assertIsDisplayed()
        // Der Titel «Seilschaft» heisst als Datei «02.mp3».
        compose.onNode(hasSetTextAction()).performTextReplacement("seilschaft")
        compose.onNodeWithText("Keine Datei gefunden zu «seilschaft».").assertIsDisplayed()

        // Nochmals antippen schliesst die Suche, ein Reiter auch.
        tap("Datei suchen")
        compose.onNodeWithText("YUAMP BIBLIOTHEK").assertIsDisplayed()
        tap("Liste einklappen")
        tap("Datei suchen")
        compose.onNodeWithText("Dateiname").assertIsDisplayed()
        tab("Titel")
        compose.onNodeWithText("YUAMP SUCHE").assertDoesNotExist()
        compose.onNodeWithText("FÖHNSTURM — SEILSCHAFT").assertIsDisplayed()
    }

    @Test fun `Playlists und ihre Titel lassen sich durchsuchen`() {
        val entries = tracks.map(QueueEntry::of)
        app.playlists.create("Für unterwegs", entries)
        app.playlists.create("Ruhig", entries.takeLast(1))
        tab("Playlists")
        picture("21-playlists")
        val field = { compose.onNode(hasSetTextAction()) }
        field().performTextReplacement("ruhig")
        compose.onNodeWithText("RUHIG").assertIsDisplayed()
        compose.onNodeWithText("FÜR UNTERWEGS").assertDoesNotExist()
        field().performTextReplacement("gibtsnicht")
        compose.onNodeWithText("Nichts gefunden zu «gibtsnicht».").assertIsDisplayed()

        // Auch ein Titel führt zu seiner Playlist, und dort steht er schon herausgesucht.
        field().performTextReplacement("hinterhof")
        compose.onNodeWithText("9 Titel · 1 Treffer").assertIsDisplayed()
        compose.onNodeWithText("FÜR UNTERWEGS").performClick()
        compose.onNodeWithTag("Zeile Hinterhof").assertIsDisplayed()
        compose.onNodeWithTag("Zeile Seilschaft").assertDoesNotExist()
        compose.onNodeWithText("05").assertIsDisplayed()
        picture("22-playlist-suche")

        // Auswählen und Entfernen treffen auch in der gefilterten Liste den richtigen Titel.
        field().performTextReplacement("föhnsturm")
        tap("Auswählen")
        compose.onNodeWithTag("Zeile Gletschermilch").performClick()
        tap("Entfernen")
        compose.waitForIdle()
        val left = app.playlists.all.value.first { it.name == "Für unterwegs" }.entries.map { it.title }
        assertEquals(tracks.map { it.title } - "Gletschermilch", left)
        tap("Suche löschen")
        compose.onNodeWithTag("Zeile Hinterhof").assertIsDisplayed()

        // Beim Namen gefundene Playlists öffnen sich ganz.
        tap("Zurück zur Übersicht")
        field().performTextReplacement("unterwegs")
        compose.onNodeWithText("FÜR UNTERWEGS").performClick()
        compose.onNodeWithTag("Zeile Seilschaft").assertIsDisplayed()
    }

    @Test fun `die Warteschlange lässt sich durchsuchen`() {
        tab("Liste")
        compose.onAllNodes(hasSetTextAction()).assertCountEquals(0)
        tap("Weiteres")
        compose.onNodeWithText("Liste durchsuchen").performClick()
        compose.onNode(hasSetTextAction()).performTextReplacement("kassette telefon")
        compose.onNodeWithTag("Zeile Telefonzelle").assertIsDisplayed()
        compose.onNodeWithTag("Zeile Pausenplatz").assertDoesNotExist()
        tap("Suche löschen")
        compose.onAllNodes(hasSetTextAction()).assertCountEquals(0)
        compose.onNodeWithTag("Zeile Seilschaft").assertIsDisplayed()
    }

    private val hits = listOf(
        Hit("https://y/1", "Aufbruch vor Sonnenaufgang", "Föhnsturm", "Föhnsturm", 215_000),
        Hit("https://y/2", "Seilschaft", "Föhnsturm", "Föhnsturm", 187_000),
        Hit("https://y/3", "Der lange Weg zurück ins Tal bei Nebel und Regen", "Föhnsturm", "Föhnsturm", 402_000),
        Hit("https://y/4", "Gletschermilch (Live am Bergfest)", "Föhnsturm", "Bergfest TV", 3_914_000),
        Hit("https://y/5", "Hinterhof", "Kassette 90", "Kassette 90", 198_000),
        Hit("https://y/6", "Telefonzelle", "Kassette 90", "Kassette 90", 0),
    )

    private val album = Album("https://y/a", "Nordwand", "Föhnsturm")
    private val albumTracks = listOf("Aufbruch vor Sonnenaufgang", "Seilschaft", "Der lange Weg zurück ins Tal bei Nebel und Regen", "Biwak", "Gipfelkreuz", "Abstieg", "Hüttenruhe")
        .mapIndexed { i, title -> Hit("https://y/${i + 1}", title, "Föhnsturm", "Föhnsturm", 215_000L + i * 7_000, album, i + 1) }

    @Test fun `ein ganzes Album suchen und herunterladen`() {
        val asked = mutableListOf<String>()
        app.musicSource = object : MusicSource {
            override fun search(text: String, kind: SearchKind): HitPage {
                asked += "$text $kind"
                return HitPage(emptyList(), null, listOf(album, Album("https://y/b", "Gletschermilch", "Föhnsturm"), Album("https://y/c", "Hits 99", "Various Artists", true)) + List(30) { Album("https://y/m$it", "Band $it", "Föhnsturm") })
            }
            override fun tracks(album: Album) = albumTracks
            override fun audioUrl(hit: Hit): String = throw SignInConfirmNotBotException("x")
        }
        fun await(text: String) = compose.waitUntil(5_000) { compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty() }
        tab("YouTube")
        compose.onNode(hasSetTextAction()).performTextReplacement("föhnsturm")
        tap("Alben auf YouTube")
        await("NORDWAND")
        assertEquals(listOf("föhnsturm ALBUMS"), asked)
        picture("23-alben")
        compose.onNodeWithText("NORDWAND").performClick()
        await("ALBUM LADEN — 7 TITEL")
        compose.onNodeWithText("02 • SEILSCHAFT").assertIsDisplayed()
        picture("24-album")

        // Ordner wählen, dann läuft alles von selbst. YouTube sperrt gleich beim ersten Titel, also warten auch die anderen nicht.
        tap("Album laden")
        compose.onNodeWithText("ORDNER WÄHLEN").performClick()
        compose.waitForIdle()
        scenario.onActivity { activity ->
            val request = shadowOf(activity).nextStartedActivityForResult
            shadowOf(activity).receiveResult(request.intent, android.app.Activity.RESULT_OK, Intent().setData(Uri.parse(tree)))
        }
        await("NOCHMAL")
        assertEquals(albumTracks.map { it.key }.toSet(), app.downloads.all.value.keys)
        assertTrue(app.downloads.all.value.values.all { it.state is DownloadState.Failed })

        fun show(vararg states: DownloadState) {
            app.downloads.mutableAll.value = albumTracks.zip(states.toList()).associate { (hit, state) -> hit.key to Download(hit, state) }
            compose.waitForIdle()
        }
        val done = Array<DownloadState>(7) { DownloadState.Done("content://neu/$it") }
        show(done[0], done[1], DownloadState.Loading(42), *Array(4) { DownloadState.Waiting })
        compose.onNodeWithText("2 VON 7 GELADEN — ABBRECHEN").assertIsDisplayed()
        picture("25-album-laedt")
        // Zurück bei den Treffern steht das Album nur mit einer Zeile da, auch wenn man etwas anderes sucht.
        tap("Zurück zur Übersicht")
        compose.onNodeWithText("Lädt • 2 von 7").assertIsDisplayed()
        compose.onNodeWithText("WARTET").assertDoesNotExist()
        picture("26-alben-laden")
        compose.onNodeWithText("NORDWAND").performClick()
        await("2 VON 7 GELADEN — ABBRECHEN")
        tap("Album abbrechen")
        compose.onNodeWithText("REST LADEN — 5 TITEL").assertIsDisplayed()
        show(*done)
        compose.onNodeWithText("ALBUM ABSPIELEN").assertIsDisplayed()
        tap("Zurück zur Übersicht")
        compose.onNodeWithText("7 Titel gespeichert").assertIsDisplayed()

        // Zurück aus einem Album steht die Trefferliste noch an derselben Stelle.
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("BAND 25"))
        compose.onNodeWithText("BAND 25").performClick()
        tap("Zurück zur Übersicht")
        compose.onNodeWithText("BAND 25").assertIsDisplayed()
    }

    @Test fun `ein eingefügter Link öffnet die Playlist`() {
        val list = Album("https://y/p", "Zum Üben", "", playlist = true)
        val tracks = hits.mapIndexed { i, hit -> hit.copy(album = list, number = i + 1) }
        app.musicSource = object : MusicSource {
            override fun search(text: String, kind: SearchKind) = throw AssertionError()
            override fun follow(link: YouTubeLink) = HitPage(emptyList(), null, listOf(list), OpenAlbum(list, tracks))
            override fun tracks(album: Album) = tracks
            override fun audioUrl(hit: Hit) = throw AssertionError()
        }
        tab("YouTube")
        compose.onNode(hasSetTextAction()).performTextReplacement("https://www.youtube.com/playlist?list=PL0123456789")
        tap("Suchen")
        compose.waitUntil(5_000) { compose.onAllNodes(hasText("PLAYLIST LADEN — ${hits.size} TITEL")).fetchSemanticsNodes().isNotEmpty() }
        picture("27-playlist-link")
        tap("Zurück zur Übersicht")
        compose.onNodeWithText("ZUM ÜBEN").assertIsDisplayed()
        compose.onNodeWithText("Playlist").assertIsDisplayed()
        compose.onNodeWithText("ZUM ÜBEN").performClick()
        compose.waitUntil(5_000) { compose.onAllNodes(hasText("PLAYLIST LADEN — ${hits.size} TITEL")).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test fun `YouTube suchen Ordner wählen und herunterladen`() {
        val asked = mutableListOf<String>()
        app.musicSource = object : MusicSource {
            override fun search(text: String, kind: SearchKind): HitPage {
                asked += "$text $kind"
                return HitPage(hits, { throw java.net.UnknownHostException() })
            }
            override fun tracks(album: Album) = albumTracks
            override fun audioUrl(hit: Hit): String = throw RejectedException(403)
        }
        fun await(text: String) = compose.waitUntil(5_000) { compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty() }
        tab("YouTube")
        picture("15-youtube-leer")
        assertTrue(asked.isEmpty())
        compose.onNode(hasSetTextAction()).performTextReplacement("föhnsturm")
        assertTrue("Beim Tippen darf nichts ins Netz gehen", asked.isEmpty())
        tap("Suchen")
        await("FÖHNSTURM — SEILSCHAFT")
        assertEquals(listOf("föhnsturm SONGS"), asked)

        // Beim ersten Download fragt die App nach dem Ordner und beginnt danach von selbst.
        tap("Seilschaft herunterladen")
        picture("16-youtube-ordner")
        assertTrue(app.downloads.all.value.isEmpty())
        compose.onNodeWithText("ORDNER WÄHLEN").performClick()
        compose.waitForIdle()
        scenario.onActivity { activity ->
            val request = shadowOf(activity).nextStartedActivityForResult
            assertEquals(Intent.ACTION_OPEN_DOCUMENT_TREE, request.intent.action)
            shadowOf(activity).receiveResult(request.intent, android.app.Activity.RESULT_OK, Intent().setData(Uri.parse(tree)))
        }
        await("NOCHMAL")
        assertEquals(tree, app.settings.state.value.downloadFolder)
        compose.onNodeWithText("SPEICHERT IN: MUSIC").assertIsDisplayed()
        assertEquals("io.github.jxr1j.retroplayer.download.DownloadService", shadowOf(app).nextStartedService.component?.className)

        val states = listOf(DownloadState.Done("content://neu"), DownloadState.Loading(42), DownloadState.Waiting)
        app.downloads.mutableAll.update { all -> all + hits.filterIndexed { i, _ -> i != 1 }.zip(states).associate { (hit, state) -> hit.url to Download(hit, state) } }
        compose.onNodeWithText("42 %").assertIsDisplayed()
        picture("17-youtube-treffer")
        tap("Liste vergrössern")
        picture("18-youtube-gross")

        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("WEITERE TREFFER"))
        compose.onNodeWithText("WEITERE TREFFER").performClick()
        await("Keine Verbindung zu YouTube. Bist du online?")
        assertEquals(hits, app.youTubeSearch.state.value.hits)
        tap("Seilschaft nochmals versuchen")

        // «Videos» sucht dasselbe noch einmal.
        compose.onNodeWithText("VIDEOS").performClick()
        compose.waitUntil(5_000) { asked.size == 2 }
        assertEquals("föhnsturm VIDEOS", asked.last())
    }

    @Test fun `die Fenster lassen sich einklappen vergrössern und schliessen`() {
        tap("Erweiterte Funktionen")
        compose.onNodeWithText("PRESETS").assertIsDisplayed()
        tap("Erweitertes Fenster einklappen")
        compose.onNodeWithText("PRESETS").assertDoesNotExist()
        compose.onNodeWithText("YUAMP EQUALIZER").assertIsDisplayed()
        tap("EQ")
        compose.onNodeWithText("PRESETS").assertIsDisplayed()

        tap("Liste vergrössern")
        compose.onNodeWithContentDescription("Position").assertDoesNotExist()
        tap("Wiedergabe")
        picture("14-liste-gross")
        tap("Liste verkleinern")
        compose.onNodeWithContentDescription("Position").assertIsDisplayed()

        compose.onNodeWithText("YUAMP BIBLIOTHEK").assertIsDisplayed()
        tap("Liste schliessen")
        compose.onNodeWithText("YUAMP PLAYLIST").assertIsDisplayed()
        tap("Liste schliessen")
        compose.onNodeWithText("LISTE").assertDoesNotExist()
        tap("Liste ausklappen")
        compose.onNodeWithText("LISTE").assertIsDisplayed()

        tap("Erweitertes Fenster schliessen")
        assertFalse(app.settings.state.value.advanced)
    }

    @Test fun `der Knopf neben der Lupe wechselt das Design`() {
        tap("Design wählen")
        for (design in Design.entries) compose.onNodeWithText(design.label).assertIsDisplayed()
        compose.onNodeWithText("Anime").performClick()
        assertEquals(Design.ANIME, app.settings.state.value.design)
        compose.waitForIdle()
        assertTrue(lookOf(Design.ANIME) === Skin.look)
        compose.onAllNodesWithText("Bello Winter").assertCountEquals(0)

        tap("Design wählen")
        compose.onNodeWithText("Original").performClick()
        compose.waitForIdle()
        assertTrue(lookOf(Design.ORIGINAL) === Skin.look)
    }

    @Test fun `ein Wechsel des Designs ändert sonst nichts`() {
        app.settings.update { it.copy(speed = 125, advanced = true, semitones = 3, shuffle = true) }
        val before = app.settings.state.value
        for (design in Design.entries) {
            tap("Design wählen")
            compose.onNodeWithText(design.label).performClick()
            assertEquals(before.copy(design = design), app.settings.state.value)
        }
    }

    private val controls = listOf(
        "Datei suchen", "Design wählen", "Erweiterte Funktionen", "In den Hintergrund", "Vollbild", "Beenden", "Position", "Lautstärke", "Tempo", "Langsamer um 0.01", "Schneller um 0.01",
        "0.75", "1.00", "1.25", "1.50", "Zurück", "Wiedergabe", "Pause", "Stopp", "Weiter", "Ordner wählen", "Zufall", "Wiederholen", "TON", "A-B", "EQ",
        "LISTE", "ORDNER", "TITEL", "ALBEN", "INTERPRETEN", "PLAYLISTS", "YOUTUBE", "Auf YouTube suchen", "LIEDER", "Alben auf YouTube", "VIDEOS", "Ordner für Downloads wählen",
    )

    private fun allDesigns(check: (Design) -> Unit) {
        app.settings.update { it.copy(advanced = true) }
        for (design in Design.entries) {
            app.settings.update { it.copy(design = design) }
            compose.waitForIdle()
            check(design)
        }
    }

    @Test fun `in jedem Design ist jedes Bedienelement da`() {
        tab("YOUTUBE")
        app.settings.update { it.copy(advanced = true) }
        tap("Erweitertes Fenster einklappen")
        scenario.onActivity { activity ->
            val player: PlayerViewModel by activity.viewModels()
            player.mutableUi.value = player.mutableUi.value.copy(title = "Seven Nation Army", artist = "The White Stripe", index = 0, codec = null, bitrate = 0, sampleRate = 0, bits = 0, channels = 0)
        }
        allDesigns { design ->
            for (control in controls) compose.onNodeWithContentDescription(control).assertIsDisplayed()
            picture("30-${design.name.lowercase()}")
        }
    }

    @Test fun `in jedem Design gehen Auswahl, Eingabe, Tonhöhe und A-B-Schleife`() {
        scenario.onActivity { activity ->
            val player: PlayerViewModel by activity.viewModels()
            player.mutableUi.value = player.mutableUi.value.copy(shuffle = false)
        }
        allDesigns { design ->
            tap("Design wählen")
            for (other in Design.entries) compose.onNodeWithText(other.label).assertIsDisplayed()
            picture("32-${design.name.lowercase()}")
            compose.onNodeWithText(design.label).performClick()

            tap("TON")
            tap("Einen Halbton höher")
            tap("Tempo 1.00 fach")
            compose.mainClock.advanceTimeBy(1_000)
            compose.onNode(hasSetTextAction()).performTextReplacement("1,00")
            picture("33-${design.name.lowercase()}")
            compose.onNodeWithText("SETZEN").performClick()
            tap("A-B")
            picture("34-${design.name.lowercase()}")
            assertEquals(1, app.settings.state.value.semitones)
            app.settings.update { it.copy(semitones = 0) }
        }
    }

    @Test fun `jedes Design zeigt laufende Musik, Equalizer und Listen`() {
        feedSpectrum()
        tab("LISTE")
        compose.mainClock.autoAdvance = false
        playing(index = 0, isPlaying = true)
        for (design in Design.entries) {
            app.settings.update { it.copy(advanced = true, design = design, equalizer = EqPreset.ROCK.gains) }
            compose.mainClock.advanceTimeBy(400)
            picture("31-${design.name.lowercase()}")
        }
    }
}
