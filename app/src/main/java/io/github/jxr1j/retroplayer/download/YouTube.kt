package io.github.jxr1j.retroplayer.download

import java.io.IOException
import java.util.Locale
import org.schabi.newpipe.extractor.InfoItem
import org.schabi.newpipe.extractor.ListExtractor.InfoItemsPage
import org.schabi.newpipe.extractor.MediaFormat
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.Page
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.exceptions.AccountTerminatedException
import org.schabi.newpipe.extractor.exceptions.AgeRestrictedContentException
import org.schabi.newpipe.extractor.exceptions.ContentNotAvailableException
import org.schabi.newpipe.extractor.exceptions.GeographicRestrictionException
import org.schabi.newpipe.extractor.exceptions.PaidContentException
import org.schabi.newpipe.extractor.exceptions.PrivateContentException
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import org.schabi.newpipe.extractor.exceptions.SignInConfirmNotBotException
import org.schabi.newpipe.extractor.exceptions.YoutubeMusicPremiumContentException
import org.schabi.newpipe.extractor.localization.ContentCountry
import org.schabi.newpipe.extractor.localization.Localization
import org.schabi.newpipe.extractor.playlist.PlaylistExtractor
import org.schabi.newpipe.extractor.playlist.PlaylistInfoItem
import org.schabi.newpipe.extractor.search.SearchExtractor
import org.schabi.newpipe.extractor.search.SearchExtractor.NothingFoundException
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.AudioTrackType
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.stream.StreamType

/** Ein Treffer der Suche. [title] und [artist] landen auch in der gespeicherten Datei. */
data class Hit(
    val url: String, val title: String, val artist: String, val channel: String, val durationMs: Long,
    /** Das Album, aus dessen Titelliste er stammt, und seine Nummer darin. */
    val album: Album? = null, val number: Int = 0,
) {
    /** Einzeln und als Teil eines Albums geladen, sind es zwei Dateien. */
    val key: String get() = if (album == null) url else "$url ${album.url}"
}

/** Ein Album. Auf Samplern ([various]) hat jeder Titel seinen eigenen Interpreten. */
data class Album(
    val url: String, val title: String, val artist: String, val various: Boolean = false,
    /** Über einen Link geöffnet. Bei gemischten Playlists ist [artist] leer. */
    val playlist: Boolean = false,
)

/** Ein Teil der Treffer. [more] holt den nächsten, falls es einen gibt. */
class HitPage(
    val hits: List<Hit>, val more: (() -> HitPage)?, val albums: List<Album> = emptyList(),
    /** Eine Titelliste, die sich gleich öffnen soll. */
    val open: OpenAlbum? = null,
)

/** Wonach gesucht wird: Lieder und Alben aus YouTube Music oder alle Videos, etwa für Live-Aufnahmen und Mixe. */
enum class SearchKind(val filter: String) {
    SONGS(YoutubeSearchQueryHandlerFactory.MUSIC_SONGS),
    ALBUMS(YoutubeSearchQueryHandlerFactory.MUSIC_ALBUMS),
    VIDEOS(YoutubeSearchQueryHandlerFactory.VIDEOS),
}

/** Woher die Musik kommt. Alle Aufrufe gehen ins Netz und dürfen nicht im Haupt-Thread laufen. */
interface MusicSource {
    fun search(text: String, kind: SearchKind): HitPage

    /** Was hinter einem eingefügten Link steckt. */
    fun follow(link: YouTubeLink): HitPage = throw UnsupportedOperationException()

    /** Alle Titel eines Albums in ihrer Reihenfolge. */
    fun tracks(album: Album): List<Hit>

    /** Die Adresse der Audiospur. Sie gilt nur kurze Zeit. */
    fun audioUrl(hit: Hit): String
}

/** YouTube, ausgelesen mit der Technik von NewPipe. */
class YouTube(private val http: Http) : MusicSource {
    private val service by lazy {
        val here = Locale.getDefault()
        NewPipe.init(http, Localization.fromLocale(here), if (here.country.length == 2) ContentCountry(here.country) else ContentCountry.DEFAULT)
        ServiceList.YouTube
    }

    override fun search(text: String, kind: SearchKind): HitPage {
        val extractor = service.getSearchExtractor(text, listOf(kind.filter), "")
        return try {
            extractor.fetchPage()
            page(extractor, kind, extractor.initialPage)
        } catch (_: NothingFoundException) {
            HitPage(emptyList(), null)
        }
    }

    private fun page(extractor: SearchExtractor, kind: SearchKind, items: InfoItemsPage<InfoItem>): HitPage {
        val hits = items.items.filterIsInstance<StreamInfoItem>()
            .filter(::isFinished)
            .map { hitOf(it.url, it.name, it.uploaderName.orEmpty(), it.duration, kind) }
        // Ohne eigene Seite des Interpreten ist es ein Sampler.
        val albums = items.items.filterIsInstance<PlaylistInfoItem>().map { Album(it.url, it.name.trim(), it.uploaderName.orEmpty().trim(), it.uploaderUrl == null) }
        val next = items.nextPage
        return HitPage(hits, if (Page.isValid(next)) ({ page(extractor, kind, extractor.getPage(next)) }) else null, albums)
    }

    override fun follow(link: YouTubeLink): HitPage {
        if (link.video == null && link.list == null) {
            throw LinkException(
                if (link.mix) "Mixe stellt YouTube laufend neu zusammen, sie lassen sich nicht laden. Nimm den Link zu einem Video oder einer Playlist."
                else "Dieser Link führt zu keinem Video und keiner Playlist.",
            )
        }
        // Führt ein Link zu beidem, genügt es, wenn eines davon geht.
        val list = link.list?.let { runCatching { playlist(it) } }
        val video = link.video?.let { runCatching { video(it) } }
        val answers = listOfNotNull(list, video)
        if (answers.none { it.isSuccess }) throw answers.first().exceptionOrNull()!!
        val open = list?.getOrNull()
        return HitPage(listOfNotNull(video?.getOrNull()), null, listOfNotNull(open?.album), open.takeIf { link.video == null })
    }

    private fun video(id: String): Hit {
        val extractor = service.getStreamExtractor("https://www.youtube.com/watch?v=$id")
        extractor.fetchPage()
        if (extractor.streamType !in FINISHED) throw LinkException("Laufende Übertragungen lassen sich nicht laden.")
        return entryHit(Entry(extractor.url, extractor.name, extractor.uploaderName.orEmpty(), extractor.length))
    }

    private fun playlist(id: String): OpenAlbum {
        if (id in PERSONAL) throw LinkException(PRIVATE_LIST)
        val url = "https://www.youtube.com/playlist?list=$id"
        val extractor = service.getPlaylistExtractor(url)
        try {
            extractor.fetchPage()
        } catch (_: ContentNotAvailableException) {
            throw LinkException(PRIVATE_LIST)
        }
        return playlistOf(url, extractor.name.orEmpty(), entries(extractor))
    }

    override fun tracks(album: Album): List<Hit> {
        if (album.playlist) return playlist(album.url.substringAfter("list=")).tracks
        val extractor = service.getPlaylistExtractor(album.url)
        extractor.fetchPage()
        return tracksOf(album, entries(extractor))
    }

    private fun entries(extractor: PlaylistExtractor): List<Entry> {
        val entries = ArrayList<Entry>()
        var page = extractor.initialPage
        while (true) {
            page.items.filter(::isFinished).mapTo(entries) { Entry(it.url, it.name, it.uploaderName.orEmpty(), it.duration) }
            val next = page.nextPage
            if (!Page.isValid(next) || entries.size >= MAX_TRACKS) return entries.take(MAX_TRACKS)
            page = extractor.getPage(next)
        }
    }

    /** Laufende Übertragungen haben kein Ende und lassen sich nicht speichern. */
    private fun isFinished(item: StreamInfoItem) = item.streamType in FINISHED

    /** Ein Eintrag einer Titelliste, wie YouTube ihn liefert. */
    class Entry(val url: String, val name: String, val channel: String, val seconds: Long)

    override fun audioUrl(hit: Hit): String {
        val extractor = service.getStreamExtractor(hit.url)
        extractor.fetchPage()
        return bestOf(extractor.audioStreams)?.content ?: throw IOException("Keine ladbare Audiospur")
    }

    companion object {
        /** Bei Videos steht der Interpret meist im Titel: «Interpret - Titel». */
        fun hitOf(url: String, name: String, channel: String, seconds: Long, kind: SearchKind): Hit {
            val cleanChannel = channel.removeSuffix(TOPIC).trim()
            val parts = if (kind == SearchKind.VIDEOS) name.split(Regex("\\s+[-–—]\\s+"), limit = 2).map(String::trim) else emptyList()
            val named = parts.size == 2 && parts.all(String::isNotEmpty)
            return Hit(
                url, if (named) parts[1] else name.trim(), if (named) parts[0] else cleanChannel, cleanChannel,
                if (seconds > 0) seconds * 1000 else 0,
            )
        }

        fun tracksOf(album: Album, entries: List<Entry>): List<Hit> = entries.distinctBy { it.url }.mapIndexed { place, entry ->
            val channel = entry.channel.removeSuffix(TOPIC).trim()
            // Der Kanal heisst oft anders als der Interpret, etwa «BlurVEVO». Verlass ist auf ihn nur bei Samplern.
            val artist = if (album.various && channel.isNotEmpty() && channel != COLLECTIVE) channel else album.artist
            Hit(entry.url, entry.name.trim().removePrefix("${album.artist} - "), artist, channel, if (entry.seconds > 0) entry.seconds * 1000 else 0, album, place + 1)
        }

        /** Ein Video ohne Zutun der Suche. Die Kanäle «… - Topic» kommen von YouTube Music, dort steht im Titel nur der Titel. */
        fun entryHit(entry: Entry): Hit =
            hitOf(entry.url, entry.name, entry.channel, entry.seconds, if (entry.channel.endsWith(TOPIC)) SearchKind.SONGS else SearchKind.VIDEOS)

        /** Eine Playlist kann jeder anlegen, oft ist es ein Album. Dann gehört sie dem Interpreten, der fast überall vorkommt. */
        fun playlistOf(url: String, name: String, entries: List<Entry>): OpenAlbum {
            val hits = entries.distinctBy { it.url }.map(::entryHit)
            val main = hits.groupingBy { it.artist }.eachCount().entries.find { (artist, count) -> count * 4 >= hits.size * 3 && artist != COLLECTIVE }?.key.orEmpty()
            val title = name.trim().replace(Regex("^(Album|Single|EP)\\s+[-–—]\\s+"), "").removePrefix("$main - ").ifBlank { "Playlist" }
            val album = Album(url, title, main, playlist = true)
            return OpenAlbum(album, hits.mapIndexed { place, hit -> hit.copy(album = album, number = place + 1) })
        }

        /** Die beste M4A-Spur, sonst die beste in Opus. Übersetzte Tonspuren zählen nur, wenn es nichts anderes gibt. */
        fun bestOf(streams: List<AudioStream>): AudioStream? = streams
            .filter { it.isUrl && it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP && it.format in FORMATS }
            .maxWithOrNull(
                compareBy(
                    { it.audioTrackType == null || it.audioTrackType == AudioTrackType.ORIGINAL },
                    { it.format == MediaFormat.M4A },
                    { it.averageBitrate },
                ),
            )

        /** Sammelkanal von YouTube für Titel ohne eigenen Interpreten. */
        private const val COLLECTIVE = "Release"

        /** So endet der Name der Kanäle, die YouTube für Lieder aus YouTube Music anlegt. */
        private const val TOPIC = " - Topic"

        private val FINISHED = setOf(StreamType.VIDEO_STREAM, StreamType.AUDIO_STREAM)

        /** «Später ansehen» und die Listen der markierten Videos und Lieder. Sie sieht nur, wer angemeldet ist. */
        private val PERSONAL = setOf("WL", "LL", "LM")
        private const val PRIVATE_LIST = "Diese Playlist ist privat, oder es gibt sie nicht mehr. Stelle sie bei YouTube auf «Nicht gelistet» oder «Öffentlich»."

        /** Mehr hat kein Album. Schützt vor endlosen Listen. */
        private const val MAX_TRACKS = 500

        private val FORMATS = setOf(MediaFormat.M4A, MediaFormat.WEBMA_OPUS)

        /** Ob gleich danach auch jeder andere Titel daran scheitern würde. */
        fun stopsAll(error: Exception) = when (error) {
            is SignInConfirmNotBotException, is ReCaptchaException, is SaveException -> true
            is java.net.UnknownHostException, is java.net.ConnectException, is java.net.NoRouteToHostException -> true
            is RejectedException -> error.tooMany
            else -> false
        }

        /** Was schiefging, in Worten für den Bildschirm. */
        fun explain(error: Exception): String = when (error) {
            is SignInConfirmNotBotException, is ReCaptchaException -> "YouTube blockiert gerade Anfragen von diesem Anschluss. Versuche es später noch einmal oder in einem anderen Netz."
            is AgeRestrictedContentException -> "Hat eine Altersbeschränkung und geht nur mit Anmeldung."
            is PrivateContentException -> "Dieses Video ist privat."
            is PaidContentException, is YoutubeMusicPremiumContentException -> "Gibt es nur für zahlende Mitglieder."
            is GeographicRestrictionException -> "Ist in deinem Land gesperrt."
            is AccountTerminatedException, is ContentNotAvailableException -> "Ist bei YouTube nicht mehr verfügbar."
            is SaveException, is LinkException -> error.message.orEmpty()
            is RejectedException -> "YouTube hat den Download abgelehnt. Bleibt es dabei, braucht Yuamp ein Update."
            is java.net.UnknownHostException, is java.net.ConnectException, is java.net.NoRouteToHostException -> "Keine Verbindung zu YouTube. Bist du online?"
            is IOException -> "Die Verbindung zu YouTube ist abgebrochen. Versuche es noch einmal."
            else -> "YouTube antwortet anders als erwartet. Bleibt es dabei, braucht Yuamp ein Update."
        }
    }
}

/** Die Datei liess sich nicht im gewählten Ordner ablegen. Die Meldung ist für den Bildschirm gedacht. */
class SaveException(message: String, cause: Throwable? = null) : IOException(message, cause)
