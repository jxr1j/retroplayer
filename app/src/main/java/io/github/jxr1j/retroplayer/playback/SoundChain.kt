package io.github.jxr1j.retroplayer.playback

import androidx.media3.common.PlaybackParameters
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.AudioProcessorChain
import androidx.media3.common.audio.SonicAudioProcessor

/** Der Weg des Tons: Equalizer, dann Geschwindigkeit und Tonhöhe, zuletzt der Abgriff für das Spektrum. */
class SoundChain(val equalizer: Equalizer, spectrum: SpectrumTap, vararg last: AudioProcessor) : AudioProcessorChain {
    private val sonic = SonicAudioProcessor()
    private val processors = arrayOf(equalizer, sonic, spectrum, *last)

    override fun getAudioProcessors(): Array<AudioProcessor> = processors

    override fun applyPlaybackParameters(playbackParameters: PlaybackParameters): PlaybackParameters {
        sonic.setSpeed(playbackParameters.speed)
        sonic.setPitch(playbackParameters.pitch)
        return playbackParameters
    }

    override fun applySkipSilenceEnabled(skipSilenceEnabled: Boolean) = false

    override fun getMediaDuration(playoutDuration: Long): Long =
        if (sonic.isActive) sonic.getMediaDuration(playoutDuration) else playoutDuration

    override fun getSkippedOutputFrameCount() = 0L
}
