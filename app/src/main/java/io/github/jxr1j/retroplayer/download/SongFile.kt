package io.github.jxr1j.retroplayer.download

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.MediaFormatUtil
import androidx.media3.common.util.UnstableApi
import androidx.media3.inspector.MediaExtractorCompat
import androidx.media3.muxer.BufferInfo
import androidx.media3.muxer.Mp4Muxer
import androidx.media3.muxer.SeekableMuxerOutput
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.ByteBuffer

/** Macht aus der Audiospur von YouTube eine gewöhnliche M4A-Datei mit Titel, Interpret und Album. Der Ton bleibt unverändert. */
@OptIn(UnstableApi::class)
object SongFile {
    @Throws(IOException::class)
    fun write(context: Context, source: File, target: File, hit: Hit) {
        try {
            copyAudio(context, source, target)
        } catch (e: RuntimeException) {
            throw IOException("Unlesbare Audiospur", e) // So melden sich die Media3-Klassen bei kaputten Daten.
        }
        addTags(target, hit)
    }

    private fun copyAudio(context: Context, source: File, target: File) {
        val extractor = MediaExtractorCompat(context)
        try {
            extractor.setDataSource(source.path)
            val formats = (0 until extractor.trackCount).map { MediaFormatUtil.createFormatFromMediaFormat(extractor.getTrackFormat(it)) }
            val audio = formats.indexOfFirst { MimeTypes.isAudio(it.sampleMimeType) }
            if (audio < 0) throw IOException("Keine Audiospur")
            extractor.selectTrack(audio)
            // Die Beschreibung muss am Ende der Datei stehen, damit «addTags» sie verlängern kann.
            Mp4Muxer.Builder(SeekableMuxerOutput.of(target.path)).setAttemptStreamableOutputEnabled(false).build().use { muxer ->
                val track = muxer.addTrack(formats[audio])
                var buffer = ByteBuffer.allocateDirect(64 * 1024)
                var samples = 0
                while (extractor.sampleTrackIndex >= 0) {
                    val size = extractor.sampleSize.toInt()
                    if (size > buffer.capacity()) buffer = ByteBuffer.allocateDirect(size)
                    buffer.clear()
                    extractor.readSampleData(buffer, 0)
                    buffer.position(0).limit(size)
                    muxer.writeSampleData(track, buffer, BufferInfo(extractor.sampleTime, size, extractor.sampleFlags))
                    samples++
                    extractor.advance()
                }
                if (samples == 0) throw IOException("Leere Audiospur")
            }
        } finally {
            extractor.release()
        }
    }

    /** Hängt die Angaben so an, wie iTunes es tut. Das liest jeder Player, auch Android selbst. */
    private fun addTags(file: File, hit: Hit) = RandomAccessFile(file, "rw").use { out ->
        var start = 0L
        while (true) {
            if (start + 8 > out.length()) throw IOException("Beschreibung fehlt")
            out.seek(start)
            val size = out.readInt().toLong() and 0xFFFFFFFF
            val type = ByteArray(4).also(out::readFully).decodeToString()
            val length = if (size == 1L) out.readLong() else size
            if (type == "moov" && start + length == out.length()) break
            if (length < 8) throw IOException("Beschädigte Datei")
            start += length
        }
        val handler = box("hdlr", ByteArray(8) + "mdirappl".encodeToByteArray() + ByteArray(9))
        val album = hit.album?.let { entry("\u00A9alb", it.title) + (if (it.artist.isEmpty()) ByteArray(0) else entry("aART", it.artist)) + box("trkn", box("data", int(0) + int(0) + int(hit.number) + int(0))) }
        val list = box("ilst", entry("\u00A9nam", hit.title) + entry("\u00A9ART", hit.artist) + (album ?: ByteArray(0)))
        val tags = box("udta", box("meta", ByteArray(4) + handler + list))
        val length = out.length()
        out.seek(length)
        out.write(tags)
        out.seek(start)
        out.writeInt((length - start + tags.size).toInt())
    }

    private fun entry(name: String, value: String) =
        if (value.isEmpty()) ByteArray(0) else box(name, box("data", int(1) + int(0) + value.encodeToByteArray()))

    private fun box(name: String, content: ByteArray) = int(content.size + 8) + name.toByteArray(Charsets.ISO_8859_1) + content

    private fun int(value: Int): ByteArray = ByteBuffer.allocate(4).putInt(value).array()
}
