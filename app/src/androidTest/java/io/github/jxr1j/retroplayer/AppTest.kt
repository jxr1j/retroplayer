package io.github.jxr1j.retroplayer

import android.content.ComponentName
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.media.AudioManager
import android.net.Uri
import android.provider.MediaStore
import android.view.WindowInsets
import android.view.WindowManager
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.Configurator
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import io.github.jxr1j.retroplayer.download.Album
import io.github.jxr1j.retroplayer.download.Hit
import io.github.jxr1j.retroplayer.download.HitPage
import io.github.jxr1j.retroplayer.download.Http
import io.github.jxr1j.retroplayer.download.MusicSource
import io.github.jxr1j.retroplayer.download.SearchKind
import io.github.jxr1j.retroplayer.library.LibraryIndex
import io.github.jxr1j.retroplayer.playback.PlaybackService
import java.net.HttpURLConnection
import java.net.URL
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.TimeUnit
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Bedient die App wie ein Mensch, samt der Dateiauswahl von Android. */
@RunWith(AndroidJUnit4::class)
class AppTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val app: Context = instrumentation.targetContext
    private val device = UiDevice.getInstance(instrumentation)

    @Before fun prepare() {
        // Die Laufschrift bewegt sich immer, auf Ruhe zu warten hätte keinen Zweck.
        Configurator.getInstance().waitForIdleTimeout = 500
        device.wakeUp()
        device.executeShellCommand("wm dismiss-keyguard")
        device.executeShellCommand("cmd statusbar collapse")
    }

    @Test
    fun pickFolderPlayInBackgroundAndOpenWith() {
        val first = addMusic("Blechtest", "01 Morgenrot.wav", tenMinuteTone(), "audio/x-wav")
        addMusic("Blechtest", "02 Mittag.flac", asset("flac.flac"), "audio/flac")
        addMusic("Blechtest/Abend", "03 Abendrot.mp3", asset("mp3.mp3"), "audio/mpeg")

        app.startActivity(app.packageManager.getLaunchIntentForPackage(app.packageName)!!.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK))
        find(By.text("ORDNER WÄHLEN")).click()
        find(By.text("Music")).click()
        find(By.text("Blechtest")).click()
        find(By.text("Abend"))
        find(By.res("android:id/button1")).click() // «Diesen Ordner verwenden»
        find(By.res("android:id/button1").enabled(true).pkg(DOCUMENTS)).click() // «Zulassen»

        find(By.pkg(app.packageName).text("3 Titel"))
        assertEquals("Der Zugriff muss einen Neustart überstehen", 1, app.contentResolver.persistedUriPermissions.count { it.isReadPermission })

        find(By.desc("Datei suchen")).click()
        find(By.clazz("android.widget.EditText")).text = "abendr"
        find(By.text("03 Abendrot.mp3"))
        find(By.textContains("Blechtest / Abend"))
        find(By.desc("Datei suchen")).click()

        find(By.pkg(app.packageName).text("BLECHTEST")).click()
        find(By.desc("Läuft"))
        find(By.text("WAV"))
        find(By.textContains("16-BIT / 8KHZ  •  128 KBPS  •  MONO"))
        withController { assertEquals(3, mediaItemCount) }

        assertScreenIsDrawnBetweenSystemBars()

        // Ein anderes Design sieht nur anders aus, die Musik läuft dabei weiter.
        for (design in listOf("Bello Winter", "ACDC", "Original")) {
            find(By.desc("Design wählen")).click()
            find(By.text(design)).click()
            waitFor("Die Auswahl des Designs schliesst sich") { !device.hasObject(By.text("Stubentiger")) }
            find(By.desc("Läuft"))
            find(By.textContains("16-BIT / 8KHZ"))
        }

        // Mit der Bildschirmtastatur: Das Fenster darf nicht verschwinden, wenn sie erscheint.
        find(By.desc("Tempo 1.00 fach")).click()
        find(By.text("SETZEN"))
        waitFor("Die Tastatur erscheint") { "mInputShown=true" in device.executeShellCommand("dumpsys input_method") }
        find(By.clazz("android.widget.EditText")).text = "0.87"
        find(By.text("SETZEN")).click()
        find(By.desc("Tempo 0.87 fach"))
        withController { assertEquals(0.87f, playbackParameters.speed, 0.001f) }

        find(By.desc("Stopp")).click()
        waitUntil("Stopp hält an und springt an den Anfang") { !isPlaying && currentPosition == 0L }
        find(By.desc("Gestoppt"))
        find(By.desc("Wiedergabe")).click()
        waitUntil("Wiedergabe spielt weiter") { isPlaying }
        assertVolumeSliderMovesThePhonesVolume()

        device.pressHome()
        assertKeepsPlaying("im Hintergrund")
        device.openNotification()
        find(By.textContains("Morgenrot").pkg("com.android.systemui"))
        device.executeShellCommand("cmd statusbar collapse")

        device.executeShellCommand("input keyevent KEYCODE_HEADSETHOOK")
        waitUntil("Kopfhörertaste pausiert") { !isPlaying }

        app.startActivity(
            Intent(Intent.ACTION_VIEW).setDataAndType(first, "audio/x-wav").setPackage(app.packageName)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION),
        )
        waitUntil("«Öffnen mit» spielt nur diese Datei") { isPlaying && mediaItemCount == 1 && currentMediaItem?.mediaId == first.toString() }
        // Zurück beendet die App nicht, sonst ginge der Zugriff auf die Datei verloren.
        device.pressBack()
        assertKeepsPlaying("nach Zurück")
        withController { stop(); clearMediaItems() }

        assertDownloadLandsInLibrary()
    }

    /** Suchen, Ordner wählen, laden und abspielen. Nur YouTube selbst ist dabei ersetzt. */
    private fun assertDownloadLandsInLibrary() {
        val hit = Hit("https://beispiel/1", "Süsser Föhn", "Zoë & Çelik", "Zoë & Çelik", 6_000)
        val album = Album("https://beispiel/album", "Föhnalbum", "Zoë & Çelik")
        val own = app.applicationContext as App
        own.http = Http { url -> SongConnection(url, asset("youtube.m4a")) }
        own.musicSource = object : MusicSource {
            override fun search(text: String, kind: SearchKind) = when {
                text != "föhn" -> HitPage(emptyList(), null)
                kind == SearchKind.ALBUMS -> HitPage(emptyList(), null, listOf(album))
                else -> HitPage(listOf(hit), null)
            }
            override fun tracks(album: Album) = listOf("Morgenföhn", "Abendföhn").mapIndexed { i, title -> hit.copy(url = "https://beispiel/a$i", title = title, album = album, number = i + 1) }
            override fun audioUrl(hit: Hit) = "https://beispiel/ton"
        }
        app.startActivity(app.packageManager.getLaunchIntentForPackage(app.packageName)!!)
        find(By.text("YOUTUBE")).click()
        find(By.clazz("android.widget.EditText")).text = "föhn"
        find(By.desc("Suchen")).click()
        find(By.text("DOWNLOAD")).click()
        find(By.pkg(app.packageName).text("ORDNER WÄHLEN")).click()
        // Die Dateiauswahl öffnet sich im schon gewählten Ordner «Blechtest».
        find(By.res("android:id/button1").enabled(true).pkg(DOCUMENTS)).click()
        find(By.res("android:id/button1").enabled(true).pkg(DOCUMENTS).text(java.util.regex.Pattern.compile("(?i)allow|zulassen"))).click()

        val play = find(By.pkg(app.packageName).text("ABSPIELEN"))
        val folders = own.library.state
        waitFor("Der Titel erscheint in der Bibliothek") { folders.value.folders.single().tracks.any { it.tags?.title == hit.title } }
        val track = folders.value.folders.single().tracks.single { it.tags?.title == hit.title }
        assertTrue(track.name, track.name.startsWith("Zoë & Çelik - Süsser Föhn") && track.name.endsWith(".m4a") && track.name.count { it == '.' } == 1)
        assertEquals("Blechtest", folders.value.folders.single().name)
        assertEquals(hit.artist, track.tags?.artist)
        assertEquals(6_037.0, track.tags?.durationMs?.toDouble() ?: 0.0, 60.0)

        play.click()
        waitUntil("Der geladene Titel spielt") { isPlaying && currentMediaItem?.mediaId == track.uri }

        // Ein ganzes Album landet in einem eigenen Ordner und steht in der Bibliothek in der richtigen Reihenfolge.
        find(By.desc("Alben auf YouTube")).click()
        find(By.text("FÖHNALBUM")).click()
        find(By.desc("Album laden")).click()
        val playAlbum = find(By.text("ALBUM ABSPIELEN"))
        fun loaded() = LibraryIndex(folders.value.folders).albums.singleOrNull { it.name == "Föhnalbum" }?.takeIf { it.tracks.size == 2 }
        waitFor("Das Album erscheint in der Bibliothek") { loaded() != null }
        val tracks = loaded()!!.tracks
        assertEquals(listOf("01 Morgenföhn.m4a", "02 Abendföhn.m4a"), tracks.map { it.name })
        assertEquals(listOf(1, 2), tracks.map { it.tags?.number })
        assertEquals(setOf("Zoë & Çelik - Föhnalbum"), tracks.map { it.path }.toSet())
        assertEquals(setOf("Zoë & Çelik"), tracks.map { it.tags?.albumArtist }.toSet())
        playAlbum.click()
        waitUntil("Das Album spielt") { isPlaying && mediaItemCount == 2 && currentMediaItem?.mediaId in tracks.map { it.uri } }
        withController { stop(); clearMediaItems() }
    }

    /** Antwortet wie YouTube auf Anfragen nach einem Stück. */
    private class SongConnection(url: String, private val song: ByteArray) : HttpURLConnection(URL(url)) {
        private val from get() = getRequestProperty("Range").removePrefix("bytes=").substringBefore('-').toInt()
        override fun connect() = Unit
        override fun disconnect() = Unit
        override fun usingProxy() = false
        override fun getResponseCode() = HTTP_PARTIAL
        override fun getHeaderField(name: String?) = "bytes $from-${song.lastIndex}/${song.size}".takeIf { name == "Content-Range" }
        override fun getInputStream() = song.inputStream(from, song.size - from)
    }

    @Test
    fun isOfferedForEveryKindOfAudioFile() {
        for (mime in listOf("audio/mpeg", "audio/mp4", "audio/flac", "audio/ogg", "audio/opus", "audio/x-wav", "audio/x-aiff", "audio/x-ms-wma", "audio/ac3", "application/ogg")) {
            val intent = Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse("content://beispiel/1"), mime)
            val offered = app.packageManager.queryIntentActivities(intent, 0).map { it.activityInfo.packageName }
            assertTrue("$mime: $offered", app.packageName in offered)
        }
    }

    private fun asset(name: String): ByteArray = instrumentation.context.assets.open(name).use { it.readBytes() }

    /** Lang genug, dass während des ganzen Tests derselbe Titel läuft, auch auf einem langsamen Emulator. */
    private fun tenMinuteTone(): ByteArray {
        val rate = 8_000
        val samples = rate * 600
        val wav = ByteBuffer.allocate(44 + samples * 2).order(ByteOrder.LITTLE_ENDIAN)
        wav.put("RIFF".toByteArray()).putInt(36 + samples * 2).put("WAVEfmt ".toByteArray()).putInt(16)
        wav.putShort(1).putShort(1).putInt(rate).putInt(rate * 2).putShort(2).putShort(16)
        wav.put("data".toByteArray()).putInt(samples * 2)
        repeat(samples) { wav.putShort((sin(it * 2 * PI * 440 / rate) * 8_000).toInt().toShort()) }
        return wav.array()
    }

    /** Legt eine Testdatei unter `Music/` ab. */
    private fun addMusic(folder: String, name: String, content: ByteArray, mime: String): Uri {
        val collection = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val path = "Music/$folder/"
        app.contentResolver.query(
            collection, arrayOf(MediaStore.Audio.Media._ID), "${MediaStore.Audio.Media.RELATIVE_PATH}=? AND ${MediaStore.Audio.Media.DISPLAY_NAME}=?", arrayOf(path, name), null,
        )?.use { if (it.moveToFirst()) return ContentUris.withAppendedId(collection, it.getLong(0)) }
        val values = ContentValues().apply {
            put(MediaStore.Audio.Media.DISPLAY_NAME, name)
            put(MediaStore.Audio.Media.MIME_TYPE, mime)
            put(MediaStore.Audio.Media.RELATIVE_PATH, path)
        }
        val uri = app.contentResolver.insert(collection, values)!!
        app.contentResolver.openOutputStream(uri)!!.use { it.write(content) }
        return uri
    }

    /** Sucht ein Element. Fehlt es, nennt der Fehler, was stattdessen auf dem Bildschirm steht. */
    private fun find(selector: BySelector): UiObject2 = device.wait(Until.findObject(selector), 20_000) ?: throw AssertionError(
        "$selector fehlt. Zu sehen: " + device.findObjects(By.textContains("")).mapNotNull { runCatching { it.text }.getOrNull() }.filter { it.isNotBlank() }.take(40),
    )

    private fun assertKeepsPlaying(where: String) {
        var before = 0L
        waitUntil("Spielt $where") { before = currentPosition; isPlaying }
        waitUntil("Läuft $where weiter") { isPlaying && currentPosition > before + 1_000 }
    }

    private fun assertVolumeSliderMovesThePhonesVolume() {
        val audio = app.getSystemService(AudioManager::class.java)
        val slider = find(By.desc("Lautstärke")).visibleBounds
        // Weit auseinander, damit die Stufe von vorher nie zufällig schon passt.
        for (place in listOf(0.9f, 0.2f, 0.6f)) {
            val before = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
            val expected = Math.round(audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC) * place)
            assertTrue("Die Probe muss etwas ändern", abs(before - expected) > 1)
            device.click(slider.left + (slider.width() * place).toInt(), slider.centerY())
            waitFor("Lautstärke $expected statt $before") { abs(audio.getStreamVolume(AudioManager.STREAM_MUSIC) - expected) <= 1 }
        }
    }

    private fun assertScreenIsDrawnBetweenSystemBars() {
        val bars = app.getSystemService(WindowManager::class.java).maximumWindowMetrics.windowInsets.getInsetsIgnoringVisibility(WindowInsets.Type.systemBars())
        val title = find(By.textStartsWith("YUAMP v")).visibleBounds
        val play = find(By.desc("Pause")).visibleBounds
        assertTrue("Titelzeile $title unter der Statusleiste $bars", title.top >= bars.top)
        assertTrue("Bedienung $play über der Navigationsleiste $bars", play.bottom <= device.displayHeight - bars.bottom)
        val screen = instrumentation.uiAutomation.takeScreenshot().copy(Bitmap.Config.ARGB_8888, false)
        // Leuchtendes Grün gibt es im oberen Drittel nur auf dem Display.
        val points = (0 until screen.width step 3).flatMap { x -> (0 until screen.height / 3 step 3).map { y -> screen.getPixel(x, y) } }
        val glowing = points.count { Color.green(it) > 200 && Color.blue(it) < 60 }
        assertTrue("Leuchtende Punkte: $glowing von ${points.size}", glowing > points.size / 200)
    }

    private fun waitFor(what: String, condition: () -> Boolean) {
        repeat(40) {
            if (condition()) return
            Thread.sleep(250)
        }
        throw AssertionError(what)
    }

    private fun waitUntil(what: String, condition: MediaController.() -> Boolean) {
        val end = System.currentTimeMillis() + 20_000
        var state = ""
        while (System.currentTimeMillis() < end) {
            var met = false
            withController {
                met = condition()
                state = "playing=$isPlaying state=$playbackState items=$mediaItemCount position=$currentPosition error=$playerError"
            }
            if (met) return
            Thread.sleep(250)
        }
        throw AssertionError("$what: $state")
    }

    private fun withController(action: MediaController.() -> Unit) {
        val token = SessionToken(app, ComponentName(app, PlaybackService::class.java))
        lateinit var future: com.google.common.util.concurrent.ListenableFuture<MediaController>
        instrumentation.runOnMainSync { future = MediaController.Builder(app, token).buildAsync() }
        val controller = future.get(20, TimeUnit.SECONDS)
        var failure: Throwable? = null
        instrumentation.runOnMainSync {
            failure = runCatching { controller.action() }.exceptionOrNull()
            controller.release()
        }
        failure?.let { throw it }
    }

    private companion object {
        val DOCUMENTS: java.util.regex.Pattern = java.util.regex.Pattern.compile(".*documentsui")
    }
}
