@file:Suppress("PackageDirectoryMismatch")

package androidx.activity.compose

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState

/** «Zurück» ist am Computer die Taste Esc. Der zuletzt erschienene Empfänger ist zuerst dran. */
object BackStack {
    private val handlers = mutableListOf<() -> Unit>()

    /** `false`, wenn es nichts zu schliessen gibt. Der unterste Empfänger minimiert auf dem Handy die App, das wäre hier unerwartet. */
    fun back(): Boolean {
        if (handlers.size < 2) return false
        handlers.last()()
        return true
    }

    internal fun add(handler: () -> Unit) = handlers.add(handler)

    internal fun remove(handler: () -> Unit) = handlers.remove(handler)
}

@Composable
fun BackHandler(enabled: Boolean = true, onBack: () -> Unit) {
    val current by rememberUpdatedState(onBack)
    DisposableEffect(enabled) {
        val handler = { current() }
        if (enabled) BackStack.add(handler)
        onDispose { BackStack.remove(handler) }
    }
}
