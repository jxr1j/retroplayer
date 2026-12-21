package io.github.jxr1j.retroplayer.playback

import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.Metadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.ParserException
import androidx.media3.common.util.ParsableByteArray
import androidx.media3.extractor.ConstantBitrateSeekMap
import androidx.media3.extractor.Extractor
import androidx.media3.extractor.ExtractorInput
import androidx.media3.extractor.ExtractorOutput
import androidx.media3.extractor.PositionHolder
import androidx.media3.extractor.TrackOutput
import androidx.media3.extractor.metadata.id3.Id3Decoder
import java.io.EOFException
import kotlin.math.min
import kotlin.math.pow

/**
 * Liest AIFF und unkomprimiertes AIFF-C. Media3 und NextLib bringen dafür nichts mit.
 *
 * Geht zuerst alle Abschnitte der Datei durch, weil Tags (ID3) meist hinter den Audiodaten stehen,
 * und springt dann zum Anfang der Audiodaten zurück.
 */
class AiffExtractor : Extractor {
    private lateinit var output: ExtractorOutput
    private lateinit var track: TrackOutput
    private val header = ParsableByteArray(CHUNK_HEADER_SIZE)

    private var chunkPosition = FORM_HEADER_SIZE
    private var sound: Sound? = null
    private var tags: Metadata? = null
    private var dataStart = C.INDEX_UNSET.toLong()
    private var dataEnd = C.INDEX_UNSET.toLong()

    private var seekMap: ConstantBitrateSeekMap? = null
    private var pendingBytes = 0

    private class Sound(val channels: Int, val sampleRate: Int, val encoding: Int, val bytesPerFrame: Int)

    override fun sniff(input: ExtractorInput): Boolean {
        val start = ParsableByteArray(FORM_HEADER_SIZE.toInt())
        if (!input.peekFully(start.data, 0, start.limit(), true)) return false
        if (start.readInt() != FORM) return false
        start.skipBytes(4)
        return start.readInt().let { it == AIFF || it == AIFC }
    }

    override fun init(output: ExtractorOutput) {
        this.output = output
        track = output.track(0, C.TRACK_TYPE_AUDIO)
        output.endTracks()
    }

    override fun read(input: ExtractorInput, seekPosition: PositionHolder): Int =
        if (seekMap != null) readSamples(input) else try {
            readChunk(input, seekPosition)
        } catch (e: EOFException) {
            // Als «defekt» melden. Einen blossen Lesefehler würde der Player erst mehrmals wiederholen.
            throw ParserException.createForMalformedContainer("AIFF: Datei bricht ab", e)
        }

    override fun seek(position: Long, timeUs: Long) {
        pendingBytes = 0
        if (seekMap == null) chunkPosition = FORM_HEADER_SIZE
    }

    override fun release() = Unit

    private fun readChunk(input: ExtractorInput, seekPosition: PositionHolder): Int {
        val atEnd = input.length != C.LENGTH_UNSET.toLong() && chunkPosition + CHUNK_HEADER_SIZE > input.length
        if (atEnd) return startPlayback(input, seekPosition)
        if (input.position != chunkPosition) {
            seekPosition.position = chunkPosition
            return Extractor.RESULT_SEEK
        }
        if (!input.readFully(header.data, 0, CHUNK_HEADER_SIZE, true)) return startPlayback(input, seekPosition)
        header.position = 0
        val id = header.readInt()
        val size = header.readUnsignedInt()
        val bodyStart = chunkPosition + CHUNK_HEADER_SIZE
        when (id) {
            COMM -> sound = parseSound(readBody(input, size, MAX_COMM_SIZE))
            ID3 -> if (size <= MAX_ID3_SIZE && fits(input, bodyStart, size)) {
                val body = readBody(input, size, MAX_ID3_SIZE)
                tags = Id3Decoder().decode(body.data, body.limit())
            }
            SSND -> {
                val intro = readBody(input, SSND_INTRO_SIZE, SSND_INTRO_SIZE)
                dataStart = bodyStart + SSND_INTRO_SIZE + intro.readUnsignedInt()
                dataEnd = bodyStart + size
            }
        }
        // Abschnitte beginnen immer an einer geraden Stelle.
        chunkPosition = bodyStart + size + (size and 1)
        return Extractor.RESULT_CONTINUE
    }

    private fun fits(input: ExtractorInput, start: Long, size: Long) =
        input.length == C.LENGTH_UNSET.toLong() || start + size <= input.length

    private fun readBody(input: ExtractorInput, size: Long, maxSize: Long): ParsableByteArray {
        if (size > maxSize) throw ParserException.createForMalformedContainer("AIFF: Abschnitt zu gross ($size)", null)
        return ParsableByteArray(size.toInt()).also { input.readFully(it.data, 0, it.limit()) }
    }

    private fun parseSound(body: ParsableByteArray): Sound {
        if (body.limit() < MIN_COMM_SIZE) throw ParserException.createForMalformedContainer("AIFF: COMM zu kurz", null)
        val channels = body.readUnsignedShort()
        body.skipBytes(4) // Anzahl Samples; die Länge ergibt sich zuverlässiger aus den Audiodaten.
        val bits = body.readUnsignedShort()
        val exponent = body.readUnsignedShort() and 0x7FFF
        val mantissa = body.readLong().toULong().toDouble()
        val sampleRate = (mantissa * 2.0.pow(exponent - 16383 - 63)).toInt()
        val compression = if (body.bytesLeft() >= 4) body.readInt() else NONE
        val bytesPerSample = (bits + 7) / 8
        val encoding = when (compression) {
            NONE, TWOS, IN24, IN32 -> when (bytesPerSample) {
                2 -> C.ENCODING_PCM_16BIT_BIG_ENDIAN
                3 -> C.ENCODING_PCM_24BIT_BIG_ENDIAN
                4 -> C.ENCODING_PCM_32BIT_BIG_ENDIAN
                else -> C.ENCODING_INVALID
            }
            SOWT -> when (bytesPerSample) {
                2 -> C.ENCODING_PCM_16BIT
                3 -> C.ENCODING_PCM_24BIT
                4 -> C.ENCODING_PCM_32BIT
                else -> C.ENCODING_INVALID
            }
            FL32, FL32_UPPER -> C.ENCODING_PCM_FLOAT_BIG_ENDIAN
            FL64, FL64_UPPER -> C.ENCODING_PCM_DOUBLE_BIG_ENDIAN
            else -> C.ENCODING_INVALID
        }
        if (encoding == C.ENCODING_INVALID || channels !in 1..8 || sampleRate !in 1_000..768_000) {
            throw ParserException.createForUnsupportedContainerFeature("AIFF: $channels Kanäle, $sampleRate Hz, $bits Bit")
        }
        val sampleSize = when (encoding) {
            C.ENCODING_PCM_FLOAT_BIG_ENDIAN -> 4
            C.ENCODING_PCM_DOUBLE_BIG_ENDIAN -> 8
            else -> bytesPerSample
        }
        return Sound(channels, sampleRate, encoding, sampleSize * channels)
    }

    private fun startPlayback(input: ExtractorInput, seekPosition: PositionHolder): Int {
        val sound = sound
        if (sound == null || dataStart == C.INDEX_UNSET.toLong()) {
            throw ParserException.createForMalformedContainer("AIFF: keine Audiodaten", null)
        }
        // Abgebrochene Aufnahmen melden oft eine falsche Länge.
        if (input.length != C.LENGTH_UNSET.toLong() && (dataEnd > input.length || dataEnd <= dataStart)) dataEnd = input.length
        dataEnd -= (dataEnd - dataStart).coerceAtLeast(0) % sound.bytesPerFrame

        val bitrate = sound.sampleRate * sound.bytesPerFrame * 8
        val map = object : ConstantBitrateSeekMap(dataEnd, dataStart, bitrate, sound.bytesPerFrame) {
            override fun isEstimated() = false // Unkomprimiert, die Rechnung ist genau.
        }
        seekMap = map
        output.seekMap(map)
        track.format(
            Format.Builder()
                .setContainerMimeType(MimeTypes.BASE_TYPE_AUDIO + "/aiff")
                .setSampleMimeType(MimeTypes.AUDIO_RAW)
                .setAverageBitrate(bitrate)
                .setPeakBitrate(bitrate)
                .setMaxInputSize(sampleSize(sound))
                .setChannelCount(sound.channels)
                .setSampleRate(sound.sampleRate)
                .setPcmEncoding(sound.encoding)
                .setMetadata(tags)
                .build(),
        )
        seekPosition.position = dataStart
        return Extractor.RESULT_SEEK
    }

    private fun readSamples(input: ExtractorInput): Int {
        val sound = checkNotNull(sound)
        val wanted = sampleSize(sound)
        while (pendingBytes < wanted) {
            val left = dataEnd - input.position
            if (left <= 0) break
            val read = track.sampleData(input, min((wanted - pendingBytes).toLong(), left).toInt(), true)
            if (read == C.RESULT_END_OF_INPUT) break
            pendingBytes += read
        }
        val size = pendingBytes - pendingBytes % sound.bytesPerFrame
        if (size == 0) return Extractor.RESULT_END_OF_INPUT
        val rest = pendingBytes - size
        val sampleStart = input.position - pendingBytes
        track.sampleMetadata(checkNotNull(seekMap).getTimeUsAtPosition(sampleStart), C.BUFFER_FLAG_KEY_FRAME, size, rest, null)
        pendingBytes = rest
        return Extractor.RESULT_CONTINUE
    }

    /** Rund 100 ms, immer ganze Frames. */
    private fun sampleSize(sound: Sound) = (sound.sampleRate / 10) * sound.bytesPerFrame

    private companion object {
        const val FORM_HEADER_SIZE = 12L
        const val CHUNK_HEADER_SIZE = 8
        const val SSND_INTRO_SIZE = 8L
        const val MIN_COMM_SIZE = 18
        const val MAX_COMM_SIZE = 1_024L
        const val MAX_ID3_SIZE = 32L * 1024 * 1024

        const val FORM = 0x464F524D
        const val AIFF = 0x41494646
        const val AIFC = 0x41494643
        const val COMM = 0x434F4D4D
        const val SSND = 0x53534E44
        const val ID3 = 0x49443320
        const val NONE = 0x4E4F4E45
        const val TWOS = 0x74776F73
        const val SOWT = 0x736F7774
        const val IN24 = 0x696E3234
        const val IN32 = 0x696E3332
        const val FL32 = 0x666C3332
        const val FL32_UPPER = 0x464C3332
        const val FL64 = 0x666C3634
        const val FL64_UPPER = 0x464C3634
    }
}
