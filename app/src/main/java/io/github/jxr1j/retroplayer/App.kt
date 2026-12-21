package io.github.jxr1j.retroplayer

import android.app.Application
import io.github.jxr1j.retroplayer.library.Library
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow

class App : Application() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val library by lazy { Library(contentResolver, filesDir, scope) }

    /** Titel, die der Player überspringen musste. Die Oberfläche zeigt sie als Meldung. */
    val skippedTracks = MutableSharedFlow<String>(extraBufferCapacity = 8, onBufferOverflow = BufferOverflow.DROP_OLDEST)
}
