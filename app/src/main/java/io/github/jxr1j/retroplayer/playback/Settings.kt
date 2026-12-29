package io.github.jxr1j.retroplayer.playback

import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import io.github.jxr1j.retroplayer.JsonFile
import java.io.File
import kotlin.math.pow
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable

/** Ein Abschnitt, der endlos wiederholt wird. Gilt nur für den Titel mit der Adresse [uri]. */
@Serializable
data class Loop(val uri: String, val startMs: Long, val endMs: Long? = null) {
    val isComplete get() = endMs != null
}

@Serializable
data class Settings(
    /** Geschwindigkeit in Hundertsteln, damit 1.25× genau 1.25× bleibt. */
    val speed: Int = NORMAL_SPEED,
    /** Schalter «ADV». Ist er aus, bleiben die Werte darunter gespeichert, wirken aber nicht. */
    val advanced: Boolean = false,
    val keepPitch: Boolean = true,
    val semitones: Int = 0,
    /** Verstärkung pro Frequenzband in Dezibel, siehe [Equalizer.FREQUENCIES]. */
    val equalizer: List<Int> = EqPreset.NORMAL.gains,
    val equalizerOn: Boolean = true,
    /** Gleicht die Lautstärke aus, damit der Equalizer nicht übersteuert. */
    val equalizerAuto: Boolean = true,
    /** Lautstärke vor dem Equalizer in Dezibel. */
    val preamp: Int = 0,
    val loop: Loop? = null,
    val shuffle: Boolean = false,
    val repeatMode: Int = Player.REPEAT_MODE_OFF,
    /** Ordner für Downloads. Ohne ihn fragt die App beim ersten Download. */
    val downloadFolder: String? = null,
    val design: Design = Design.ORIGINAL,
) {
    fun playbackParameters(): PlaybackParameters {
        val rate = speed / 100f
        if (!advanced) return PlaybackParameters(rate, 1f)
        val cassette = if (keepPitch) 1f else rate
        return PlaybackParameters(rate, cassette * 2f.pow(semitones / 12f))
    }

    fun audibleEqualizer(): EqCurve = if (advanced && equalizerOn) EqCurve(equalizer, preamp, equalizerAuto) else EqCurve.NEUTRAL

    /** Die Schleife, wenn sie für den Titel [uri] gerade wirken soll. */
    fun audibleLoop(uri: String?): Loop? = loop?.takeIf { advanced && it.isComplete && it.uri == uri }

    fun withSpeed(hundredths: Int) = copy(speed = hundredths.coerceIn(MIN_SPEED, MAX_SPEED))

    fun withSemitones(value: Int) = copy(semitones = value.coerceIn(-MAX_SEMITONES, MAX_SEMITONES))

    /** Setzt den Anfang. Ein Ende, das davor läge, fällt weg. */
    fun withLoopStart(uri: String, positionMs: Long): Settings {
        val end = loop?.takeIf { it.uri == uri }?.endMs?.takeIf { it >= positionMs + MIN_LOOP_MS }
        return copy(loop = Loop(uri, positionMs, end))
    }

    /** Setzt das Ende, frühestens [MIN_LOOP_MS] nach dem Anfang. Ohne Anfang beginnt die Schleife am Titelanfang. */
    fun withLoopEnd(uri: String, positionMs: Long, durationMs: Long): Settings {
        val start = loop?.takeIf { it.uri == uri }?.startMs ?: 0
        // Ganz am Titelende würde der Player vorher zum nächsten Titel wechseln.
        val latest = if (durationMs > 0) durationMs - END_MARGIN_MS else Long.MAX_VALUE
        val end = positionMs.coerceAtMost(latest)
        return if (end < start + MIN_LOOP_MS) this else copy(loop = Loop(uri, start, end))
    }

    companion object {
        const val NORMAL_SPEED = 100
        const val MIN_SPEED = 25
        const val MAX_SPEED = 300
        const val MAX_SEMITONES = 12
        const val MIN_LOOP_MS = 200L
        const val END_MARGIN_MS = 100L

        /** Versteht «1.25», «1,25», «1.25x» und «125%». `null` bei allem anderen und ausserhalb von 0.25 bis 3.00. */
        fun parseSpeed(text: String): Int? {
            val cleaned = text.trim().replace(',', '.').removeSuffix("x").removeSuffix("×").trim()
            val value = if (cleaned.endsWith("%")) cleaned.dropLast(1).toBigDecimalOrNull() else cleaned.toBigDecimalOrNull()?.movePointRight(2)
            return value?.setScale(0, java.math.RoundingMode.HALF_UP)?.toInt()?.takeIf { it in MIN_SPEED..MAX_SPEED }
        }

        fun formatSpeed(hundredths: Int) = "${hundredths / 100}.${(hundredths % 100).toString().padStart(2, '0')}"
    }
}

/** Die Einstellungen der App. Änderungen werden gespeichert, sobald kurz Ruhe ist. */
class SettingsStore(storage: File, scope: CoroutineScope) {
    private val file = JsonFile(File(storage, "settings.json"), Settings.serializer())

    // Bewusst sofort gelesen: Die Datei ist winzig, und der erste Ton soll schon richtig klingen.
    private val mutableState = MutableStateFlow(file.read() ?: Settings())
    val state: StateFlow<Settings> = mutableState.asStateFlow()

    init {
        @OptIn(FlowPreview::class)
        state.drop(1).debounce(300.milliseconds)
            .onEach { withContext(Dispatchers.IO) { file.write(it) } }
            .launchIn(scope)
    }

    fun update(change: (Settings) -> Settings) = mutableState.update(change)

    /** Speichert sofort, für den Moment vor dem Beenden. */
    fun save() = file.write(state.value)
}
