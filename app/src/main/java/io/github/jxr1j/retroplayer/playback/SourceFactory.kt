package io.github.jxr1j.retroplayer.playback

import android.content.Context
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.exoplayer.drm.DrmSessionManagerProvider
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.Extractor
import androidx.media3.extractor.ExtractorsFactory
import io.github.anilbeesetti.nextlib.media3ext.ffdecoder.FfmpegMediaSourceFactory
import io.github.jxr1j.retroplayer.library.AudioFormats

/** Wählt pro Datei den passenden Leser: WMA über FFmpeg, alles andere über Media3 samt eigenem AIFF-Leser. */
class SourceFactory(context: Context) : MediaSource.Factory {
    private val dataSources = DefaultDataSource.Factory(context)
    private val media3 = DefaultMediaSourceFactory(dataSources, AudioExtractors())
    private val ffmpeg = FfmpegMediaSourceFactory(dataSources)

    override fun createMediaSource(mediaItem: MediaItem): MediaSource =
        if (mediaItem.localConfiguration?.mimeType == AudioFormats.MIME_WMA) ffmpeg.createMediaSource(mediaItem)
        else media3.createMediaSource(mediaItem)

    override fun getSupportedTypes(): IntArray = media3.supportedTypes

    override fun setDrmSessionManagerProvider(provider: DrmSessionManagerProvider) = apply {
        media3.setDrmSessionManagerProvider(provider)
    }

    override fun setLoadErrorHandlingPolicy(policy: LoadErrorHandlingPolicy) = apply {
        media3.setLoadErrorHandlingPolicy(policy)
    }

    private class AudioExtractors : ExtractorsFactory {
        // Ohne diese Option kann man in manchen MP3- und AAC-Dateien nicht springen.
        private val default = DefaultExtractorsFactory().setConstantBitrateSeekingEnabled(true)

        override fun createExtractors(): Array<Extractor> = arrayOf(AiffExtractor(), *default.createExtractors())

        override fun createExtractors(uri: Uri, headers: Map<String, List<String>>): Array<Extractor> =
            arrayOf(AiffExtractor(), *default.createExtractors(uri, headers))
    }
}
