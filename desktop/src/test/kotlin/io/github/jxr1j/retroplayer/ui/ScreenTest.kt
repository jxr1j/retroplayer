package io.github.jxr1j.retroplayer.ui

import androidx.activity.compose.BackStack
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SkikoComposeUiTest
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runSkikoComposeUiTest
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.unit.Density
import io.github.jxr1j.retroplayer.App
import io.github.jxr1j.retroplayer.FakeSpeaker
import io.github.jxr1j.retroplayer.library.address
import io.github.jxr1j.retroplayer.playback.Design
import io.github.jxr1j.retroplayer.sample
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import javax.imageio.ImageIO

/** Bedient die echte Oberfläche mit echten Dateien, nur ohne Fenster und Lautsprecher. Bilder landen in build/bilder. */
@OptIn(ExperimentalTestApi::class, InternalComposeUiApi::class)
class ScreenTest {
    @get:Rule val folder = TemporaryFolder()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default.limitedParallelism(1))
    private lateinit var app: App
    private lateinit var player: PlayerViewModel

    private val window = object : AppWindow {
        override fun minimize() = Unit
        override fun setFullscreen(on: Boolean) = Unit
        override fun close() = Unit
    }

    @Before
    fun start() {
        val music = folder.newFolder("Musik")
        for ((from, to) in listOf("flac.flac" to "Nordwand/01 Aufbruch.flac", "youtube.m4a" to "Nordwand/02 Gipfel.m4a", "wavpack.wv" to "Skizze.wv", "mp3.mp3" to "Probe.mp3")) {
            sample(from).copyTo(File(music, to).apply { parentFile.mkdirs() })
        }
        app = App(folder.newFolder("app"), scope)
        player = PlayerViewModel(app, FakeSpeaker(1)::open)
        app.library.add(music.address)
    }

    @After
    fun stop() {
        player.close()
        scope.cancel()
    }

    private fun screen(width: Int, height: Int, wide: Boolean, test: SkikoComposeUiTest.() -> Unit) =
        runSkikoComposeUiTest(Size(width * 2f, height * 2f), Density(2f)) {
            mainClock.autoAdvance = false
            setContent { MainScreen(app, player, "0.1.1", window, listOf(Design.ORIGINAL), wide) }
            test()
        }

    private fun SkikoComposeUiTest.eventually(what: String, condition: () -> Boolean) {
        val end = System.nanoTime() + 10_000_000_000L
        while (!condition()) {
            check(System.nanoTime() < end) { "Nicht eingetreten: $what" }
            mainClock.advanceTimeBy(50)
            Thread.sleep(10)
        }
    }

    private fun SkikoComposeUiTest.settle() = repeat(5) { mainClock.advanceTimeBy(100); Thread.sleep(20) }

    private fun SkikoComposeUiTest.picture(name: String) {
        settle()
        val target = File("build/bilder/$name.png").apply { parentFile.mkdirs() }
        ImageIO.write(onRoot().captureToImage().toAwtImage(), "png", target)
    }

    private fun SkikoComposeUiTest.shows(text: String) = eventually(text) { onAllNodesWithText(text, substring = true, ignoreCase = true).fetchSemanticsNodes().isNotEmpty() }

    @Test
    fun uprightLikeOnThePhone() = screen(430, 880, wide = false) {
        shows("MUSIK")
        onAllNodesWithContentDescription("Design wählen").assertCountEquals(0)
        onNodeWithText("MUSIK").performClick()
        eventually("spielt") { player.ui.value.run { isPlaying && count == 4 } }
        onNodeWithText("LISTE").performClick()
        picture("hochformat-liste")
        shows("02 Gipfel")
        eventually("Ton") { player.position.value > 300 }
        picture("hochformat")
        onNodeWithContentDescription("Erweiterte Funktionen").performClick()
        eventually("ADV") { app.settings.state.value.advanced }
        picture("hochformat-adv")
    }

    @Test
    fun wideWithTheListBeside() = screen(1000, 700, wide = true) {
        shows("MUSIK")
        app.settings.update { it.copy(advanced = true) }
        onNodeWithText("MUSIK").performClick()
        eventually("spielt") { player.ui.value.isPlaying }
        onNodeWithText("TITEL").performClick()
        picture("breit")
        onNodeWithContentDescription("Datei suchen").performClick()
        settle()
        onNode(hasSetTextAction()).performTextInput("gipf")
        shows("02 Gipfel.m4a")
        picture("breit-suche")
        // Esc schliesst die Suche wieder.
        check(BackStack.back())
        eventually("Suche zu") { onAllNodesWithText("02 Gipfel.m4a", substring = true, ignoreCase = true).fetchSemanticsNodes().isEmpty() }
        check(!BackStack.back())
    }

    @Test
    fun youTubeTabAppears() = screen(430, 880, wide = false) {
        onNodeWithText("YOUTUBE").performClick()
        picture("youtube")
        onNode(hasText("LIEDER")).assertExists()
    }
}
