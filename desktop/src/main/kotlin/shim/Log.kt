@file:Suppress("PackageDirectoryMismatch")

package android.util

/** Meldungen für die Fehlersuche. Sie erscheinen nur, wenn man Yuamp aus einem Terminal startet. */
object Log {
    fun w(tag: String, text: String, error: Throwable? = null) {
        System.err.println("$tag: $text")
        error?.printStackTrace()
    }

    fun e(tag: String, text: String, error: Throwable? = null) = w(tag, text, error)
}
