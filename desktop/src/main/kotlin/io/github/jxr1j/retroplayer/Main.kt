package io.github.jxr1j.retroplayer

import androidx.activity.compose.BackStack
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.FrameWindowScope
import androidx.compose.ui.window.Window as ComposeWindowOf
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.WindowState
import androidx.compose.ui.window.application
import io.github.jxr1j.retroplayer.desktop.MediaKeys
import io.github.jxr1j.retroplayer.desktop.SelfTest
import io.github.jxr1j.retroplayer.desktop.SingleInstance
import io.github.jxr1j.retroplayer.desktop.isWindows
import io.github.jxr1j.retroplayer.playback.Design
import io.github.jxr1j.retroplayer.ui.AppWindow
import io.github.jxr1j.retroplayer.ui.MainScreen
import io.github.jxr1j.retroplayer.ui.PLAYER_WIDTH
import io.github.jxr1j.retroplayer.ui.PlayerViewModel
import io.github.jxr1j.retroplayer.ui.TITLE_BAR
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.serialization.Serializable
import java.awt.Dimension
import java.awt.GraphicsEnvironment
import java.awt.MouseInfo
import java.awt.Rectangle
import java.awt.Toolkit
import java.awt.Window
import java.io.File
import javax.imageio.ImageIO
import kotlin.system.exitProcess

val VERSION: String = System.getProperty("yuamp.version") ?: "0.1.1"

private val storage: File = when (val data = System.getenv("APPDATA")) {
    null -> File(System.getProperty("user.home"), ".local/share/yuamp")
    else -> File(data, "Yuamp")
}

fun main(args: Array<String>) {
    if (args.firstOrNull() == "--selbsttest") exitProcess(SelfTest.run(File(args[1]), File(args[2])))
    val files = args.map(::File)
    val instance = SingleInstance(storage)
    if (!instance.start(files)) return

    val app = App(storage, CoroutineScope(SupervisorJob() + Dispatchers.Main))
    val player = PlayerViewModel(app)
    MediaKeys.listen(player::togglePause, player::next, player::previous, player::stopPlaying)
    if (files.isNotEmpty()) player.open(files)

    val placement = Placement(storage)
    application(exitProcessOnExit = false) {
        ComposeWindowOf(
            onCloseRequest = ::exitApplication, state = remember { placement.state() }, title = "Yuamp", undecorated = true,
            icon = remember { BitmapPainter(ImageIO.read(App::class.java.getResource("/yuamp.png")).toComposeImageBitmap()) },
            onKeyEvent = {
                when {
                    it.type != KeyEventType.KeyDown -> false
                    it.key == Key.Escape -> BackStack.back()
                    it.key == Key.Spacebar -> { player.togglePause(); true }
                    else -> false
                }
            },
        ) {
            LaunchedEffect(Unit) {
                placement.opened(window)
                instance.listen { opened ->
                    if (opened.isNotEmpty()) player.open(opened)
                    java.awt.EventQueue.invokeLater {
                        window.isMinimized = false
                        window.toFront()
                    }
                }
            }
            DisposableEffect(Unit) { onDispose { placement.save(window) } }
            Content(app, player, placement, ::exitApplication)
        }
    }
    player.close()
    // Einstellungen speichern sich von selbst, aber erst nach kurzer Ruhe. Beim Beenden bleibt dafür keine Zeit.
    app.settings.save()
    instance.release()
    exitProcess(0)
}

@Composable
private fun FrameWindowScope.Content(app: App, player: PlayerViewModel, placement: Placement, close: () -> Unit) {
    val controls = remember {
        object : AppWindow {
            override fun minimize() { window.isMinimized = true }
            override fun setFullscreen(on: Boolean) = placement.toggle(window)
            override fun close() = close()
        }
    }
    BoxWithConstraints(
        Modifier.fillMaxSize().pointerInput(Unit) {
            // Die Titelleiste des Players verschiebt das Fenster. Knöpfe darin haben den Klick dann schon verbraucht.
            awaitEachGesture {
                val down = awaitFirstDown()
                if (down.position.y > (TITLE_BAR + 6.dp).toPx()) return@awaitEachGesture
                val grip = MouseInfo.getPointerInfo().location
                val origin = window.location
                do {
                    val event = awaitPointerEvent()
                    val mouse = MouseInfo.getPointerInfo()?.location ?: break
                    if (mouse != grip) {
                        placement.moved()
                        window.setLocation(origin.x + mouse.x - grip.x, origin.y + mouse.y - grip.y)
                    }
                } while (event.changes.any { it.pressed })
            }
        },
    ) {
        MainScreen(app, player, VERSION, controls, listOf(Design.ORIGINAL), wide = maxWidth >= PLAYER_WIDTH * 1.8f)
    }
}

/** Grösse und Ort des Fensters. Es füllt auf Wunsch den Bildschirm bis an die Taskleiste, wie jedes andere Programm. */
private class Placement(storage: File) {
    @Serializable
    private data class Saved(val x: Int, val y: Int, val width: Int, val height: Int, val filled: Boolean = false)

    private val file = JsonFile(File(storage, "fenster.json"), Saved.serializer())
    private val saved = file.read()

    /** Wo das Fenster war, bevor es den Bildschirm füllte. */
    private var before: Rectangle? = null

    fun state(): WindowState {
        val screen = GraphicsEnvironment.getLocalGraphicsEnvironment()
        // Ein Ort auf einem inzwischen abgesteckten Bildschirm wäre unerreichbar.
        if (saved != null && screen.screenDevices.any { it.defaultConfiguration.bounds.contains(saved.x + 60, saved.y + 20) }) {
            return WindowState(position = WindowPosition(saved.x.dp, saved.y.dp), size = DpSize(saved.width.dp, saved.height.dp))
        }
        // Beim ersten Start wie auf dem Handy. Ist der Bildschirm dafür zu niedrig, steht die Liste daneben.
        val room = screen.maximumWindowBounds
        val size = if (room.height >= UPRIGHT_HEIGHT) DpSize(430.dp, minOf(room.height - 20, 900).dp) else DpSize(minOf(room.width - 20, 940).dp, (room.height - 20).dp)
        return WindowState(position = WindowPosition(Alignment.Center), size = size)
    }

    fun opened(window: Window) {
        window.minimumSize = Dimension(360, 480)
        if (saved?.filled == true) toggle(window)
    }

    fun toggle(window: Window) {
        val old = before
        if (old != null) {
            window.bounds = old
            before = null
        } else {
            before = window.bounds
            val screen = window.graphicsConfiguration
            val edges = Toolkit.getDefaultToolkit().getScreenInsets(screen)
            window.bounds = screen.bounds.run { Rectangle(x + edges.left, y + edges.top, width - edges.left - edges.right, height - edges.top - edges.bottom) }
        }
    }

    /** Von Hand verschoben gilt die jetzige Grösse als gewählt. */
    fun moved() {
        before = null
    }

    fun save(window: Window) = (before ?: window.bounds).let { file.write(Saved(it.x, it.y, it.width, it.height, before != null)) }

    private companion object {
        const val UPRIGHT_HEIGHT = 780
    }
}
