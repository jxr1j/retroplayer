package io.github.jxr1j.retroplayer.library

import java.util.Locale

/** Entscheidet anhand von Dateiendung und gemeldetem Typ, was eine abspielbare Audiodatei ist. */
object AudioFormats {
    const val MIME_WMA = "audio/x-ms-wma"

    private val playable = setOf(
        "mp3", "mp2", "m4a", "m4b", "aac", "adts", "flac", "alac", "ogg", "oga", "opus", "wav", "wave",
        "aif", "aiff", "aifc", "wma", "ac3", "eac3", "ec3", "amr", "mka", "3ga",
    )

    /** Audioformate, für die NextLib keinen Decoder mitbringt. */
    private val unsupported = setOf("ape", "wv", "wvc", "mpc", "tta", "tak", "dsf", "dff", "shn", "ofr", "ra", "mid", "midi")

    private val notAudio = setOf("m3u", "m3u8", "pls", "xspf", "cue", "wpl", "asx")

    enum class Kind { PLAYABLE, UNSUPPORTED, OTHER }

    fun kindOf(fileName: String, mime: String?): Kind {
        // macOS legt neben jeder Datei auf Fremdlaufwerken eine «._»-Datei ohne Ton ab.
        if (fileName.startsWith("._")) return Kind.OTHER
        val extension = extensionOf(fileName)
        return when {
            extension in playable || extension in EXTRA_FORMATS -> Kind.PLAYABLE
            extension in unsupported -> Kind.UNSUPPORTED
            extension in notAudio -> Kind.OTHER
            mime == null || !mime.startsWith("audio/") -> Kind.OTHER
            "mpegurl" in mime || "scpls" in mime || "midi" in mime -> Kind.OTHER
            else -> Kind.PLAYABLE
        }
    }

    fun isWma(fileName: String, mime: String?): Boolean =
        extensionOf(fileName) == "wma" || mime == MIME_WMA

    /** Dateiname ohne Endung, als Titel, solange keine Tags gelesen sind. */
    fun titleOf(fileName: String): String =
        if (extensionOf(fileName).isEmpty()) fileName else fileName.substringBeforeLast('.')

    private fun extensionOf(fileName: String): String {
        val extension = fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
        return if (fileName.startsWith(".") && fileName.count { it == '.' } == 1) "" else extension
    }
}
