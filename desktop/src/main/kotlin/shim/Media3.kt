// Die wenigen Namen aus Media3, die der gemeinsame Code braucht. Media3 selbst gibt es nur für Android.
// Verhalten und Werte sind gleich, damit Equalizer, Zufall und gespeicherte Einstellungen hier dasselbe tun.
@file:Suppress("PackageDirectoryMismatch")

package androidx.media3.common

object C {
    const val INDEX_UNSET = -1
    const val ENCODING_PCM_16BIT = 2
}

object Player {
    const val REPEAT_MODE_OFF = 0
    const val REPEAT_MODE_ONE = 1
    const val REPEAT_MODE_ALL = 2
}

data class PlaybackParameters(val speed: Float, val pitch: Float = 1f)
