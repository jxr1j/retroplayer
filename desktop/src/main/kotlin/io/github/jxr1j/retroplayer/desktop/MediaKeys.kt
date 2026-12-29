package io.github.jxr1j.retroplayer.desktop

import com.sun.jna.platform.win32.User32
import com.sun.jna.platform.win32.WinUser
import kotlin.concurrent.thread

/** Die Tasten für Wiedergabe, Weiter, Zurück und Stopp auf Tastatur oder Kopfhörer, auch wenn Yuamp im Hintergrund ist. */
object MediaKeys {
    private const val NEXT = 0xB0
    private const val PREVIOUS = 0xB1
    private const val STOP = 0xB2
    private const val PLAY = 0xB3
    private const val NO_REPEAT = 0x4000

    /** Gibt [onReady] die Zahl der Tasten bekannt, die Windows zugeteilt hat. Hat sie schon ein anderes Programm, bleiben sie dort. */
    fun listen(onPlay: () -> Unit, onNext: () -> Unit, onPrevious: () -> Unit, onStop: () -> Unit, onReady: (Int) -> Unit = {}) {
        if (!isWindows) return
        thread(name = "Medientasten", isDaemon = true) {
            // Windows schickt die Tasten an den Thread, der sie angemeldet hat.
            onReady(listOf(PLAY, NEXT, PREVIOUS, STOP).count { User32.INSTANCE.RegisterHotKey(null, it, NO_REPEAT, it) })
            val message = WinUser.MSG()
            while (User32.INSTANCE.GetMessage(message, null, 0, 0) > 0) {
                if (message.message != WinUser.WM_HOTKEY) continue
                when (message.wParam.toInt()) {
                    PLAY -> onPlay()
                    NEXT -> onNext()
                    PREVIOUS -> onPrevious()
                    STOP -> onStop()
                }
            }
        }
    }
}

val isWindows = System.getProperty("os.name").startsWith("Windows")
