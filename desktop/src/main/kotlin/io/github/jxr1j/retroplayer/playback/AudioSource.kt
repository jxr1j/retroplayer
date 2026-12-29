package io.github.jxr1j.retroplayer.playback

import org.bytedeco.ffmpeg.avcodec.AVCodecContext
import org.bytedeco.ffmpeg.avformat.AVFormatContext
import org.bytedeco.ffmpeg.avformat.AVStream
import org.bytedeco.ffmpeg.avutil.AVChannelLayout
import org.bytedeco.ffmpeg.avutil.AVDictionary
import org.bytedeco.ffmpeg.avutil.AVRational
import org.bytedeco.ffmpeg.global.avcodec.av_get_exact_bits_per_sample
import org.bytedeco.ffmpeg.global.avcodec.av_packet_alloc
import org.bytedeco.ffmpeg.global.avcodec.av_packet_free
import org.bytedeco.ffmpeg.global.avcodec.av_packet_unref
import org.bytedeco.ffmpeg.global.avcodec.avcodec_alloc_context3
import org.bytedeco.ffmpeg.global.avcodec.avcodec_find_decoder
import org.bytedeco.ffmpeg.global.avcodec.avcodec_flush_buffers
import org.bytedeco.ffmpeg.global.avcodec.avcodec_free_context
import org.bytedeco.ffmpeg.global.avcodec.avcodec_get_name
import org.bytedeco.ffmpeg.global.avcodec.avcodec_open2
import org.bytedeco.ffmpeg.global.avcodec.avcodec_parameters_to_context
import org.bytedeco.ffmpeg.global.avcodec.avcodec_receive_frame
import org.bytedeco.ffmpeg.global.avcodec.avcodec_send_packet
import org.bytedeco.ffmpeg.global.avformat.AVSEEK_FLAG_BACKWARD
import org.bytedeco.ffmpeg.global.avformat.av_find_best_stream
import org.bytedeco.ffmpeg.global.avformat.av_read_frame
import org.bytedeco.ffmpeg.global.avformat.av_seek_frame
import org.bytedeco.ffmpeg.global.avformat.avformat_alloc_context
import org.bytedeco.ffmpeg.global.avformat.avformat_close_input
import org.bytedeco.ffmpeg.global.avformat.avformat_find_stream_info
import org.bytedeco.ffmpeg.global.avformat.avformat_open_input
import org.bytedeco.ffmpeg.global.avcodec.AVDISCARD_ALL
import org.bytedeco.ffmpeg.global.avutil.AVMEDIA_TYPE_AUDIO
import org.bytedeco.ffmpeg.global.avutil.AV_LOG_FATAL
import org.bytedeco.ffmpeg.global.avutil.AV_NOPTS_VALUE
import org.bytedeco.ffmpeg.global.avutil.AV_ROUND_UP
import org.bytedeco.ffmpeg.global.avutil.AV_SAMPLE_FMT_S16
import org.bytedeco.ffmpeg.global.avutil.AV_TIME_BASE
import org.bytedeco.ffmpeg.global.avutil.av_channel_layout_compare
import org.bytedeco.ffmpeg.global.avutil.av_channel_layout_copy
import org.bytedeco.ffmpeg.global.avutil.av_channel_layout_default
import org.bytedeco.ffmpeg.global.avutil.av_channel_layout_uninit
import org.bytedeco.ffmpeg.global.avutil.av_dict_free
import org.bytedeco.ffmpeg.global.avutil.av_dict_set
import org.bytedeco.ffmpeg.global.avutil.av_frame_alloc
import org.bytedeco.ffmpeg.global.avutil.av_frame_free
import org.bytedeco.ffmpeg.global.avutil.av_frame_unref
import org.bytedeco.ffmpeg.global.avutil.av_log_set_level
import org.bytedeco.ffmpeg.global.avutil.av_rescale_q
import org.bytedeco.ffmpeg.global.avutil.av_rescale_rnd
import org.bytedeco.ffmpeg.global.swresample.swr_alloc_set_opts2
import org.bytedeco.ffmpeg.global.swresample.swr_convert
import org.bytedeco.ffmpeg.global.swresample.swr_free
import org.bytedeco.ffmpeg.global.swresample.swr_get_delay
import org.bytedeco.ffmpeg.global.swresample.swr_init
import org.bytedeco.ffmpeg.swresample.SwrContext
import org.bytedeco.javacpp.BytePointer
import org.bytedeco.javacpp.PointerPointer
import java.io.Closeable
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Was die Anzeige über eine Datei wissen will. `0` heisst unbekannt. */
data class SourceInfo(val codec: String, val bitrate: Int, val sampleRate: Int, val channels: Int, val bits: Int, val durationMs: Long)

/**
 * Liest eine Audiodatei mit FFmpeg und liefert 16-Bit-Ton, ein- oder zweikanalig.
 * Gehört immer nur einem Thread.
 * @throws IOException wenn die Datei fehlt oder kein abspielbarer Ton darin ist.
 */
class AudioSource(path: String) : Closeable {
    private var format: AVFormatContext? = null
    private var codec: AVCodecContext? = null
    private var swr: SwrContext? = null
    private var swrRate = 0
    private var swrFormat = -1
    private val swrLayout = AVChannelLayout()
    private val outLayout = AVChannelLayout()
    private val packet = av_packet_alloc()
    private val frame = av_frame_alloc()
    private val stream: AVStream
    private val startUs: Long
    private var buffer = ByteBuffer.allocateDirect(1 shl 16).order(ByteOrder.nativeOrder())

    val info: SourceInfo
    val tags: Map<String, String>

    /** So klingt, was [read] liefert. */
    val sampleRate: Int
    val channels: Int

    /** Stelle des nächsten Tons, den [read] liefert. */
    val positionUs: Long get() = baseUs + framesSince * 1_000_000 / sampleRate
    private var baseUs = 0L

    /** Gezählt statt aufaddiert, damit sich keine Rundungen ansammeln. */
    private var framesSince = 0L

    /** Bis hierhin ist alles wegzulassen, danach `null`. Am Anfang fällt so der stumme Vorlauf mancher Formate weg. */
    private var skipUntilUs: Long? = 0L
    private var draining = false
    private var heard = false

    init {
        try {
            val context = open(path)
            check(avformat_find_stream_info(context, null as PointerPointer<*>?) >= 0) { "Kein Inhalt" }
            val index = av_find_best_stream(context, AVMEDIA_TYPE_AUDIO, -1, -1, null as PointerPointer<*>?, 0)
            check(index >= 0) { "Kein Ton" }
            for (i in 0 until context.nb_streams()) if (i != index) context.streams(i).discard(AVDISCARD_ALL)
            stream = context.streams(index)
            val parameters = stream.codecpar()
            val decoder = checkNotNull(avcodec_find_decoder(parameters.codec_id())) { "Unbekanntes Format" }
            val opened = avcodec_alloc_context3(decoder)
            codec = opened
            check(avcodec_parameters_to_context(opened, parameters) >= 0)
            opened.pkt_timebase(stream.time_base())
            check(avcodec_open2(opened, decoder, null as PointerPointer<*>?) >= 0) { "Format nicht lesbar" }
            check(parameters.sample_rate() > 0 && parameters.ch_layout().nb_channels() > 0) { "Kein Ton" }

            channels = parameters.ch_layout().nb_channels().coerceAtMost(2)
            // Mehr als 96 kHz (etwa DSD) nehmen Soundkarten nicht zuverlässig an.
            sampleRate = generateSequence(parameters.sample_rate()) { it / 2 }.first { it <= 96_000 }
            av_channel_layout_default(outLayout, channels)
            startUs = stream.start_time().takeIf { it != AV_NOPTS_VALUE }?.let(::toUs) ?: 0
            val name = avcodec_get_name(parameters.codec_id()).string
            val lossless = name in setOf("flac", "alac", "ape", "wavpack", "tta", "tak") || name.startsWith("pcm_")
            info = SourceInfo(
                codec = labelOf(name, context.iformat().name().string),
                bitrate = (parameters.bit_rate().takeIf { it > 0 } ?: context.bit_rate()).coerceIn(0, Int.MAX_VALUE.toLong()).toInt(),
                sampleRate = parameters.sample_rate(), channels = parameters.ch_layout().nb_channels(),
                bits = if (!lossless) 0 else parameters.bits_per_raw_sample().takeIf { it > 0 } ?: av_get_exact_bits_per_sample(parameters.codec_id()),
                durationMs = if (context.duration() == AV_NOPTS_VALUE) 0 else (context.duration() * 1_000 / AV_TIME_BASE).coerceAtLeast(0),
            )
            // Bei OGG und Opus stehen die Angaben beim Tonspur-Eintrag, sonst bei der Datei.
            tags = read(stream.metadata()) + read(context.metadata())
        } catch (e: IllegalStateException) {
            close()
            throw IOException("${e.message}: $path", e)
        }
    }

    private fun open(path: String): AVFormatContext {
        val context = avformat_alloc_context()
        val options = AVDictionary(null)
        // Manche Dateien verweisen auf Adressen im Netz. Abspielen darf nie ins Internet gehen.
        av_dict_set(options, "protocol_whitelist", "file", 0)
        val result = avformat_open_input(context, "file:$path", null, options)
        av_dict_free(options)
        check(result >= 0) { "Nicht lesbar" } // FFmpeg hat den Kontext dann schon freigegeben.
        format = context
        return context
    }

    private fun toUs(timestamp: Long) = av_rescale_q(timestamp, stream.time_base(), MICROSECONDS)

    /**
     * Der nächste Abschnitt, höchstens bis zum nächsten Aufruf gültig, oder `null` am Ende.
     * @throws IOException wenn sich gar nichts lesen liess.
     */
    fun read(): ByteBuffer? {
        while (true) {
            val decoded = nextFrame() ?: break
            if (decoded.hasRemaining()) return decoded
        }
        if (!heard) throw IOException("Kein lesbarer Ton")
        return null
    }

    /** Leer, wenn der Abschnitt vor der gesuchten Stelle liegt. `null` am Ende. */
    private fun nextFrame(): ByteBuffer? {
        var broken = 0
        while (true) {
            val received = avcodec_receive_frame(codec, frame)
            if (received >= 0) {
                heard = true
                val timestamp = frame.best_effort_timestamp()
                val at = if (timestamp == AV_NOPTS_VALUE) positionUs else toUs(timestamp) - startUs
                // Kleine Sprünge sind nur Rundung. Weiterzählen hält die Stelle genau.
                if (skipUntilUs != null || kotlin.math.abs(at - positionUs) > 50_000) moveTo(at)
                val sound = convert()
                av_frame_unref(frame)
                return trimmed(sound)
            }
            if (draining) return null
            if (av_read_frame(format, packet) < 0) {
                draining = true
                avcodec_send_packet(codec, null)
                continue
            }
            if (packet.stream_index() == stream.index() && avcodec_send_packet(codec, packet) < 0 && ++broken > MAX_BROKEN) draining = true
            av_packet_unref(packet)
        }
    }

    /** Lässt weg, was vor der gesuchten Stelle liegt. */
    private fun trimmed(sound: ByteBuffer): ByteBuffer {
        val frameSize = 2 * channels
        val frames = sound.remaining() / frameSize
        skipUntilUs?.let { until ->
            val early = ((until - positionUs) * sampleRate + 500_000).floorDiv(1_000_000L).coerceIn(0, frames.toLong()).toInt()
            sound.position(sound.position() + early * frameSize)
            framesSince += early
        }
        if (sound.hasRemaining()) skipUntilUs = null
        return sound
    }

    /** Vom Aufrufer nach jedem [read] zu melden: So viele Töne sind weitergegeben. */
    fun advance(frames: Int) {
        framesSince += frames
    }

    private fun moveTo(us: Long) {
        baseUs = us
        framesSince = 0
    }

    private fun convert(): ByteBuffer {
        val input = frame.ch_layout()
        if (swr == null || swrRate != frame.sample_rate() || swrFormat != frame.format() || av_channel_layout_compare(swrLayout, input) != 0) prepareConverter(input)
        val expected = av_rescale_rnd(swr_get_delay(swr, swrRate.toLong()) + frame.nb_samples(), sampleRate.toLong(), swrRate.toLong(), AV_ROUND_UP).toInt() + 32
        val size = expected * channels * 2
        if (buffer.capacity() < size) buffer = ByteBuffer.allocateDirect(size).order(ByteOrder.nativeOrder())
        buffer.clear()
        val target = PointerPointer<BytePointer>(1).put(BytePointer(buffer))
        val written = swr_convert(swr, target, expected, frame.extended_data(), frame.nb_samples())
        target.deallocate()
        buffer.limit(written.coerceAtLeast(0) * channels * 2)
        return buffer
    }

    private fun prepareConverter(input: AVChannelLayout) {
        swr?.let(::swr_free)
        swrRate = frame.sample_rate()
        swrFormat = frame.format()
        av_channel_layout_copy(swrLayout, input)
        val context = SwrContext(null)
        if (swr_alloc_set_opts2(context, outLayout, AV_SAMPLE_FMT_S16, sampleRate, input, swrFormat, swrRate, 0, null) < 0 || swr_init(context) < 0) {
            throw IOException("Ton nicht umrechenbar")
        }
        swr = context
    }

    /** Springt genau an die Stelle [targetUs]. */
    fun seek(targetUs: Long) {
        val wanted = targetUs.coerceAtLeast(0)
        // Etwas früher anfangen, auch vor null: Viele Formate brauchen ein paar Abschnitte Anlauf, bis der Ton stimmt.
        val from = wanted - RUN_UP_US + startUs
        val timestamp = av_rescale_q(from, MICROSECONDS, stream.time_base())
        if (av_seek_frame(format, stream.index(), timestamp, AVSEEK_FLAG_BACKWARD) < 0 && av_seek_frame(format, stream.index(), 0, AVSEEK_FLAG_BACKWARD) < 0) return
        avcodec_flush_buffers(codec)
        swr?.let(::swr_free)
        swr = null
        draining = false
        moveTo(from - startUs)
        skipUntilUs = wanted
    }

    override fun close() {
        swr?.let(::swr_free)
        swr = null
        codec?.let(::avcodec_free_context)
        codec = null
        format?.let(::avformat_close_input)
        format = null
        av_channel_layout_uninit(swrLayout)
        av_packet_free(packet)
        av_frame_free(frame)
    }

    companion object {
        private val MICROSECONDS = AVRational().num(1).den(1_000_000)
        private const val RUN_UP_US = 200_000L
        private const val MAX_BROKEN = 500

        init {
            av_log_set_level(AV_LOG_FATAL)
        }

        private fun read(dictionary: AVDictionary?): Map<String, String> {
            val result = HashMap<String, String>()
            var entry = org.bytedeco.ffmpeg.global.avutil.av_dict_iterate(dictionary ?: return result, null)
            while (entry != null) {
                val value = entry.value().getString(Charsets.UTF_8).trim()
                if (value.isNotEmpty()) result[entry.key().getString(Charsets.UTF_8).lowercase()] = value
                entry = org.bytedeco.ffmpeg.global.avutil.av_dict_iterate(dictionary, entry)
            }
            return result
        }

        /** Dieselben kurzen Namen wie in der Android-App. */
        private fun labelOf(codec: String, container: String): String = when {
            codec.startsWith("pcm_") -> if (container.startsWith("aiff")) "AIFF" else "WAV"
            codec.startsWith("wma") -> "WMA"
            codec.startsWith("dsd") -> "DSD"
            codec.startsWith("musepack") -> "MPC"
            codec == "vorbis" -> "OGG"
            codec == "wavpack" -> "WV"
            else -> codec.uppercase().take(5)
        }
    }
}
