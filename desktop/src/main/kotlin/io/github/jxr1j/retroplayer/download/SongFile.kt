package io.github.jxr1j.retroplayer.download

import org.bytedeco.ffmpeg.avformat.AVFormatContext
import org.bytedeco.ffmpeg.avformat.AVIOContext
import org.bytedeco.ffmpeg.avutil.AVDictionary
import org.bytedeco.ffmpeg.global.avcodec.av_packet_alloc
import org.bytedeco.ffmpeg.global.avcodec.av_packet_free
import org.bytedeco.ffmpeg.global.avcodec.av_packet_rescale_ts
import org.bytedeco.ffmpeg.global.avcodec.av_packet_unref
import org.bytedeco.ffmpeg.global.avcodec.avcodec_parameters_copy
import org.bytedeco.ffmpeg.global.avformat.AVIO_FLAG_WRITE
import org.bytedeco.ffmpeg.global.avformat.av_find_best_stream
import org.bytedeco.ffmpeg.global.avformat.av_interleaved_write_frame
import org.bytedeco.ffmpeg.global.avformat.av_read_frame
import org.bytedeco.ffmpeg.global.avformat.av_write_trailer
import org.bytedeco.ffmpeg.global.avformat.avformat_alloc_output_context2
import org.bytedeco.ffmpeg.global.avformat.avformat_close_input
import org.bytedeco.ffmpeg.global.avformat.avformat_find_stream_info
import org.bytedeco.ffmpeg.global.avformat.avformat_free_context
import org.bytedeco.ffmpeg.global.avformat.avformat_new_stream
import org.bytedeco.ffmpeg.global.avformat.avformat_open_input
import org.bytedeco.ffmpeg.global.avformat.avformat_write_header
import org.bytedeco.ffmpeg.global.avformat.avio_closep
import org.bytedeco.ffmpeg.global.avformat.avio_open
import org.bytedeco.ffmpeg.global.avutil.AVMEDIA_TYPE_AUDIO
import org.bytedeco.ffmpeg.global.avutil.av_dict_set
import org.bytedeco.javacpp.PointerPointer
import java.io.File
import java.io.IOException

/** Macht aus der Audiospur von YouTube eine gewöhnliche M4A-Datei mit Titel, Interpret und Album. Der Ton bleibt unverändert. */
object SongFile {
    @Throws(IOException::class)
    fun write(source: File, target: File, hit: Hit) {
        val input = AVFormatContext(null)
        val output = AVFormatContext(null)
        val packet = av_packet_alloc()
        try {
            ok(avformat_open_input(input, source.path, null, null), "Unlesbare Audiospur")
            ok(avformat_find_stream_info(input, null as PointerPointer<*>?), "Unlesbare Audiospur")
            val index = av_find_best_stream(input, AVMEDIA_TYPE_AUDIO, -1, -1, null as PointerPointer<*>?, 0)
            ok(index, "Keine Audiospur")
            ok(avformat_alloc_output_context2(output, null, "ipod", target.path), "Nicht beschreibbar")
            val from = input.streams(index)
            val to = avformat_new_stream(output, null) ?: throw IOException("Nicht beschreibbar")
            ok(avcodec_parameters_copy(to.codecpar(), from.codecpar()), "Unlesbare Audiospur")
            to.codecpar().codec_tag(0)
            to.time_base(from.time_base())
            output.metadata(tagsOf(hit))
            val file = AVIOContext(null)
            ok(avio_open(file, target.path, AVIO_FLAG_WRITE), "Nicht beschreibbar")
            output.pb(file)
            ok(avformat_write_header(output, null as PointerPointer<*>?), "Nicht beschreibbar")
            var count = 0
            while (av_read_frame(input, packet) >= 0) {
                if (packet.stream_index() == index) {
                    packet.stream_index(0)
                    av_packet_rescale_ts(packet, from.time_base(), to.time_base())
                    packet.pos(-1)
                    ok(av_interleaved_write_frame(output, packet), "Nicht beschreibbar")
                    count++
                }
                av_packet_unref(packet)
            }
            if (count == 0) throw IOException("Leere Audiospur")
            ok(av_write_trailer(output), "Nicht beschreibbar")
        } finally {
            av_packet_free(packet)
            if (!input.isNull) avformat_close_input(input)
            if (!output.isNull) {
                output.pb()?.let(::avio_closep)
                avformat_free_context(output)
            }
        }
    }

    private fun tagsOf(hit: Hit): AVDictionary {
        val tags = AVDictionary(null)
        val album = hit.album
        val values = listOf(
            "title" to hit.title, "artist" to hit.artist, "album" to album?.title, "album_artist" to album?.artist,
            "track" to hit.number.takeIf { album != null && it > 0 }?.toString(),
        )
        for ((name, value) in values) if (!value.isNullOrEmpty()) av_dict_set(tags, name, value, 0)
        return tags
    }

    private fun ok(result: Int, problem: String) {
        if (result < 0) throw IOException("$problem ($result)")
    }
}
