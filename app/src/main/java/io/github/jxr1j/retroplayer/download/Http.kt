package io.github.jxr1j.retroplayer.download

import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.GZIPInputStream
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException

private const val TOO_MANY_REQUESTS = 429

/** YouTube hat eine Anfrage mit [code] abgelehnt. */
class RejectedException(val code: Int) : IOException("HTTP $code") {
    val tooMany get() = code == TOO_MANY_REQUESTS
}

/** Die einzige Stelle, an der Yuamp ins Netz geht: für Suche und Download bei YouTube, sonst nie. */
class Http(private val connect: (String) -> HttpURLConnection = { URL(it).openConnection() as HttpURLConnection }) : Downloader() {

    /** Einzelne Anfragen der NewPipe-Bibliothek. */
    override fun execute(request: Request): Response {
        val connection = open(request.url())
        try {
            connection.requestMethod = request.httpMethod()
            for ((name, values) in request.headers()) {
                values.forEachIndexed { i, value -> if (i == 0) connection.setRequestProperty(name, value) else connection.addRequestProperty(name, value) }
            }
            request.dataToSend()?.let { data ->
                connection.doOutput = true
                connection.setFixedLengthStreamingMode(data.size)
                connection.outputStream.use { it.write(data) }
            }
            val code = connection.responseCode
            if (code == TOO_MANY_REQUESTS) throw ReCaptchaException("Zu viele Anfragen", request.url())
            val body = connection.run { if (code >= 400) errorStream else inputStream }?.use { stream ->
                val plain = if (connection.contentEncoding.equals("gzip", ignoreCase = true)) GZIPInputStream(stream) else stream
                plain.readBytes().decodeToString()
            }
            val headers = connection.headerFields.filterKeys { it != null }.mapKeys { it.key.lowercase() }
            return Response(code, connection.responseMessage, headers, body, connection.url.toString())
        } finally {
            connection.disconnect()
        }
    }

    /**
     * Lädt [url] in [target], Stück für Stück, weil YouTube grosse Anfragen ausbremst.
     * Reisst die Verbindung ab, geht es an derselben Stelle weiter. [onProgress] bekommt den Anteil von 0 bis 1.
     */
    suspend fun download(url: String, target: File, onProgress: (Float) -> Unit) = RandomAccessFile(target, "rw").use { file ->
        file.setLength(0)
        var total = Long.MAX_VALUE
        var failures = 0
        while (file.length() < total) {
            val before = file.length()
            try {
                total = downloadPart(url, file, onProgress)
                if (file.length() == before) throw IOException("Leere Antwort")
                failures = 0
            } catch (e: IOException) {
                if (e is RejectedException && e.code < 500) throw e
                failures = if (file.length() > before) 1 else failures + 1
                if (failures > RETRIES) throw e
                delay(failures.seconds)
            }
        }
    }

    /** Hängt das nächste Stück an [file] an und gibt die Grösse des Ganzen zurück. */
    private suspend fun downloadPart(url: String, file: RandomAccessFile, onProgress: (Float) -> Unit): Long {
        val start = file.length()
        val connection = open(url)
        try {
            connection.setRequestProperty("Range", "bytes=$start-${start + PART - 1}")
            connection.setRequestProperty("Accept-Encoding", "identity")
            val code = connection.responseCode
            if (code != HttpURLConnection.HTTP_PARTIAL && !(code == HttpURLConnection.HTTP_OK && start == 0L)) throw RejectedException(code)
            val total = connection.getHeaderField("Content-Range")?.substringAfterLast('/')?.toLongOrNull()
                ?: connection.contentLengthLong.takeIf { code == HttpURLConnection.HTTP_OK && it > 0 }
                ?: throw IOException("Unbekannte Grösse")
            file.seek(start)
            connection.inputStream.use { stream ->
                val buffer = ByteArray(32 * 1024)
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val read = stream.read(buffer)
                    if (read < 0) break
                    file.write(buffer, 0, read)
                    onProgress((file.filePointer.toFloat() / total).coerceAtMost(1f))
                }
            }
            return total
        } finally {
            connection.disconnect()
        }
    }

    private fun open(url: String) = connect(url).apply {
        connectTimeout = 15_000
        readTimeout = 30_000
        // Dieselbe Kennung wie NewPipe: ein gewöhnlicher Browser, nichts über die App oder das Handy.
        setRequestProperty("User-Agent", USER_AGENT)
    }

    private companion object {
        const val USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:153.0) Gecko/20100101 Firefox/153.0"
        const val PART = 1024 * 1024
        const val RETRIES = 3
    }
}
