package io.github.jxr1j.retroplayer.download

/** Ein ins Suchfeld eingefügter Link zu YouTube. Er kann zu einem Video, einer Playlist oder beidem führen. */
data class YouTubeLink(
    val video: String? = null, val list: String? = null,
    /** Eine Liste, die YouTube laufend neu zusammenstellt. Sie hat kein Ende. */
    val mix: Boolean = false,
) {
    companion object {
        private val ADDRESS = Regex("""(?<![\w.-])(?:https?://)?(?:[\w-]+\.)*(youtube\.com|youtube-nocookie\.com|youtu\.be)/(\S*)""", RegexOption.IGNORE_CASE)
        private const val ID = """([\w-]{11})(?![\w-])"""
        private val VIDEO = listOf(Regex("[?&]v=$ID"), Regex("^(?:shorts|live|embed|v)/$ID"))
        private val SHORT = Regex("^$ID")
        private val LIST = listOf(Regex("""[?&]list=([\w-]+)"""), Regex("""^browse/VL([\w-]+)"""))

        /** Der erste Link in [text], auch mitten in einer geteilten Nachricht. `null`, wenn keiner darin steht. */
        fun find(text: String): YouTubeLink? {
            val (host, rest) = ADDRESS.find(text)?.destructured ?: return null
            fun first(patterns: List<Regex>) = patterns.firstNotNullOfOrNull { it.find(rest)?.groupValues?.get(1) }
            val list = first(LIST)
            val mix = list?.startsWith("RD") == true
            return YouTubeLink(first(if (host.equals("youtu.be", ignoreCase = true)) VIDEO + SHORT else VIDEO), list.takeUnless { mix }, mix)
        }
    }
}

/** Mit diesem Link lässt sich nichts anfangen. Die Meldung ist für den Bildschirm gedacht. */
class LinkException(message: String) : Exception(message)
