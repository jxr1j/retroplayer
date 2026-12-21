package io.github.jxr1j.retroplayer

import android.app.Application
import io.github.jxr1j.retroplayer.library.Library
import io.github.jxr1j.retroplayer.library.Playlists
import io.github.jxr1j.retroplayer.library.TagReader
import io.github.jxr1j.retroplayer.playback.SettingsStore
import io.github.jxr1j.retroplayer.playback.SpectrumTap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow

class App : Application() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val library by lazy { Library(contentResolver, filesDir, scope, readTags = TagReader(this)::read) }
    val playlists by lazy { Playlists(filesDir, scope) }
    val settings by lazy { SettingsStore(filesDir, scope) }

    /** Der Ton, den das Spektrum anzeigt. Der Dienst schreibt hinein, die Oberfläche liest. */
    val spectrum = SpectrumTap()

    /** Titel, die der Player überspringen musste. Die Oberfläche zeigt sie als Meldung. */
    val skippedTracks = MutableSharedFlow<String>(extraBufferCapacity = 8, onBufferOverflow = BufferOverflow.DROP_OLDEST)
}
