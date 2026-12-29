package io.github.jxr1j.retroplayer.desktop

import java.io.File
import java.io.IOException
import java.nio.channels.FileChannel
import java.nio.channels.FileLock
import java.nio.channels.OverlappingFileLockException
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardOpenOption.CREATE
import java.nio.file.StandardOpenOption.WRITE
import kotlin.concurrent.thread

/**
 * Sorgt dafür, dass Yuamp nur einmal läuft. Öffnet man im Explorer weitere Dateien, startet Windows das Programm
 * erneut; dieses reicht die Dateien über einen kleinen Zettel im Ordner [storage] weiter und beendet sich.
 */
class SingleInstance(private val storage: File) {
    private val inbox = File(storage, "oeffnen")
    private var lock: FileLock? = null

    /** `false`, wenn Yuamp schon läuft. Dann sind [files] dort abgegeben. */
    fun start(files: List<File>): Boolean {
        inbox.mkdirs()
        lock = try {
            FileChannel.open(File(storage, "laeuft").toPath(), CREATE, WRITE).tryLock()
        } catch (_: OverlappingFileLockException) {
            null
        }
        if (lock != null) {
            inbox.listFiles()?.forEach(File::delete) // Reste von einem früheren Lauf.
            return true
        }
        val note = File(inbox, "${System.currentTimeMillis()}-${ProcessHandle.current().pid()}")
        val draft = File(storage, note.name)
        draft.writeText(files.joinToString("\n") { it.absolutePath })
        Files.move(draft.toPath(), note.toPath(), ATOMIC_MOVE)
        return false
    }

    /** Ruft [onFiles] auf, wenn ein zweiter Start etwas abgibt. Eine leere Liste heisst: nur das Fenster zeigen. */
    fun listen(onFiles: (List<File>) -> Unit) = thread(name = "Weitere Dateien", isDaemon = true) {
        while (true) {
            Thread.sleep(300)
            for (note in inbox.listFiles().orEmpty().sortedBy { it.name }) {
                try {
                    val files = note.readLines().filter { it.isNotEmpty() }.map(::File)
                    if (note.delete()) onFiles(files)
                } catch (_: IOException) {
                    // Gerade noch belegt, beim nächsten Mal.
                }
            }
        }
    }

    fun release() {
        lock?.channel()?.close()
    }
}
