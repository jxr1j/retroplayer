package io.github.jxr1j.retroplayer.desktop

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.withContext
import org.lwjgl.system.MemoryStack
import org.lwjgl.util.nfd.NativeFileDialog
import java.io.File
import java.util.concurrent.Executors
import javax.swing.JFileChooser
import javax.swing.UIManager

/** Der gewohnte Dialog von Windows zur Wahl eines Ordners. */
object FolderDialog {
    /** Der Dialog hält seinen Thread an, bis man fertig ist. Mit einem eigenen läuft die Oberfläche weiter. */
    private val thread = Executors.newSingleThreadExecutor { Thread(it, "Ordnerauswahl").apply { isDaemon = true } }.asCoroutineDispatcher()

    /** Beginnt im Ordner [near]. `null`, wenn man abbricht. */
    suspend fun choose(near: String?): File? {
        val start = near?.let(::File)?.takeIf { it.isDirectory }
        return try {
            withContext(thread) { native(start) }
        } catch (e: LinkageError) {
            fallback(start, e)
        } catch (e: IllegalStateException) {
            fallback(start, e)
        }
    }

    /** Ob sich der Windows-Dialog laden lässt. */
    fun isAvailable(): Boolean = NativeFileDialog.NFD_Init() == NativeFileDialog.NFD_OKAY

    private fun native(start: File?): File? {
        check(isAvailable()) { "Kein Dialog" }
        try {
            MemoryStack.stackPush().use { stack ->
                val path = stack.mallocPointer(1)
                val result = NativeFileDialog.NFD_PickFolder(path, start?.path)
                if (result == NativeFileDialog.NFD_CANCEL) return null
                check(result == NativeFileDialog.NFD_OKAY) { "Dialog fehlgeschlagen: ${NativeFileDialog.NFD_GetError()}" }
                return File(path.getStringUTF8(0)).also { NativeFileDialog.NFD_FreePath(path[0]) }
            }
        } finally {
            NativeFileDialog.NFD_Quit()
        }
    }

    /** Schlichter Ersatz von Java, falls der von Windows nicht will. */
    private suspend fun fallback(start: File?, reason: Throwable): File? {
        Log.w("FolderDialog", "Ersatzdialog", reason)
        return withContext(Dispatchers.Main) {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName())
            val chooser = JFileChooser(start).apply { fileSelectionMode = JFileChooser.DIRECTORIES_ONLY; dialogTitle = "Ordner wählen" }
            if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) chooser.selectedFile else null
        }
    }
}
