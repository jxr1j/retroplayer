package io.github.jxr1j.retroplayer.playback

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.text.TextOutput
import androidx.media3.exoplayer.video.VideoRendererEventListener
import io.github.anilbeesetti.nextlib.media3ext.ffdecoder.NextRenderersFactory

object PlayerFactory {
    fun create(context: Context, sound: SoundChain): ExoPlayer =
        ExoPlayer.Builder(context, AudioOnlyRenderers(context, sound), SourceFactory(context))
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(),
                /* handleAudioFocus= */ true,
            )
            .setHandleAudioBecomingNoisy(true) // Pause, wenn der Kopfhörer abgezogen wird.
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .setDeviceVolumeControlEnabled(true) // Der Lautstärkeregler stellt dieselbe Lautstärke wie die Tasten am Handy.
            .build()

    /** Nur Audio. Zuerst der Decoder des Handys, FFmpeg für alles, was dieser nicht kann. */
    private class AudioOnlyRenderers(
        context: Context,
        private val sound: SoundChain,
    ) : NextRenderersFactory(context) {
        init {
            setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)
            setEnableDecoderFallback(true)
        }

        override fun buildAudioSink(context: Context, enableFloatOutput: Boolean, enableAudioOutputPlaybackParams: Boolean): AudioSink =
            DefaultAudioSink.Builder(context)
                .setEnableFloatOutput(false) // Mit Float-Ausgabe würde Media3 die Klangbearbeitung überspringen.
                .setAudioProcessorChain(sound)
                .build()

        override fun buildVideoRenderers(
            context: Context, extensionRendererMode: Int, mediaCodecSelector: MediaCodecSelector,
            enableDecoderFallback: Boolean, eventHandler: Handler, eventListener: VideoRendererEventListener,
            allowedVideoJoiningTimeMs: Long, out: ArrayList<Renderer>,
        ) = Unit

        override fun buildTextRenderers(
            context: Context, output: TextOutput, outputLooper: Looper, extensionRendererMode: Int, out: ArrayList<Renderer>,
        ) = Unit
    }
}
