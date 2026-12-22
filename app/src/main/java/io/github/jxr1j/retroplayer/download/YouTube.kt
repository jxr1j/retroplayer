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
import org.schabi.newpipe.extractor.search.SearchExtractor
import org.schabi.newpipe.extractor.search.SearchExtractor.NothingFoundException
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.AudioTrackType
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.stream.StreamType

/** Ein Treffer der Suche. [title] und [artist] landen auch in der gespeicherten Datei. */
data class Hit(val url: String, val title: String, val artist: String, val channel: String, val durationMs: Long)

/** Ein Teil der Treffer. [more] holt den nächsten, falls es einen gibt. */
class HitPage(val hits: List<Hit>, val more: (() -> HitPage)?)

/** Wonach gesucht wird: Lieder aus YouTube Music oder alle Videos, etwa für Live-Aufnahmen und Mixe. */
enum class SearchKind(val filter: String) {
    SONGS(YoutubeSearchQueryHandlerFactory.MUSIC_SONGS),
    VIDEOS(YoutubeSearchQueryHandlerFactory.VIDEOS),
}

/** Woher die Musik kommt. Alle Aufrufe gehen ins Netz und dürfen nicht im Haupt-Thread laufen. */
interface MusicSource {
    fun search(text: String, kind: SearchKind): HitPage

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
            // Laufende Übertragungen haben kein Ende und lassen sich nicht speichern.
            .filter { it.streamType == StreamType.VIDEO_STREAM || it.streamType == StreamType.AUDIO_STREAM }
            .map { hitOf(it.url, it.name, it.uploaderName.orEmpty(), it.duration, kind) }
        val next = items.nextPage
        return HitPage(hits, if (Page.isValid(next)) ({ page(extractor, kind, extractor.getPage(next)) }) else null)
    }

    override fun audioUrl(hit: Hit): String {
        val extractor = service.getStreamExtractor(hit.url)
        extractor.fetchPage()
        return bestOf(extractor.audioStreams)?.content ?: throw IOException("Keine ladbare Audiospur")
    }

    companion object {
        /** Bei Videos steht der Interpret meist im Titel: «Interpret - Titel». */
        fun hitOf(url: String, name: String, channel: String, seconds: Long, kind: SearchKind): Hit {
            val cleanChannel = channel.removeSuffix(" - Topic").trim()
            val parts = if (kind == SearchKind.VIDEOS) name.split(Regex("\\s+[-–—]\\s+"), limit = 2).map(String::trim) else emptyList()
            val named = parts.size == 2 && parts.all(String::isNotEmpty)
            return Hit(
                url, if (named) parts[1] else name.trim(), if (named) parts[0] else cleanChannel, cleanChannel,
                if (seconds > 0) seconds * 1000 else 0,
            )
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

        private val FORMATS = setOf(MediaFormat.M4A, MediaFormat.WEBMA_OPUS)

        /** Was schiefging, in Worten für den Bildschirm. */
        fun explain(error: Exception): String = when (error) {
            is SignInConfirmNotBotException, is ReCaptchaException -> "YouTube blockiert gerade Anfragen von diesem Anschluss. Versuche es später noch einmal oder in einem anderen Netz."
            is AgeRestrictedContentException -> "Hat eine Altersbeschränkung und geht nur mit Anmeldung."
            is PrivateContentException -> "Dieses Video ist privat."
            is PaidContentException, is YoutubeMusicPremiumContentException -> "Gibt es nur für zahlende Mitglieder."
            is GeographicRestrictionException -> "Ist in deinem Land gesperrt."
            is AccountTerminatedException, is ContentNotAvailableException -> "Ist bei YouTube nicht mehr verfügbar."
            is SaveException -> error.message.orEmpty()
            is RejectedException -> "YouTube hat den Download abgelehnt. Bleibt es dabei, braucht Yuamp ein Update."
            is java.net.UnknownHostException, is java.net.ConnectException, is java.net.NoRouteToHostException -> "Keine Verbindung zu YouTube. Bist du online?"
            is IOException -> "Die Verbindung zu YouTube ist abgebrochen. Versuche es noch einmal."
            else -> "YouTube antwortet anders als erwartet. Bleibt es dabei, braucht Yuamp ein Update."
        }
    }
}

/** Die Datei liess sich nicht im gewählten Ordner ablegen. Die Meldung ist für den Bildschirm gedacht. */
class SaveException(message: String, cause: Throwable? = null) : IOException(message, cause)
