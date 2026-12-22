package io.github.jxr1j.retroplayer

import android.app.Application
import androidx.annotation.VisibleForTesting
import io.github.jxr1j.retroplayer.download.DownloadService
import io.github.jxr1j.retroplayer.download.Downloads
import io.github.jxr1j.retroplayer.download.Http
import io.github.jxr1j.retroplayer.download.MusicSource
import io.github.jxr1j.retroplayer.download.SaveFolder
import io.github.jxr1j.retroplayer.download.SongFile
import io.github.jxr1j.retroplayer.download.YouTube
import io.github.jxr1j.retroplayer.download.YouTubeSearch
import io.github.jxr1j.retroplayer.library.Library
import io.github.jxr1j.retroplayer.library.Playlists
import io.github.jxr1j.retroplayer.library.TagReader
import io.github.jxr1j.retroplayer.playback.SettingsStore
import io.github.jxr1j.retroplayer.playback.SpectrumTap
import java.io.File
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

    // Tests setzen hier etwas ein, das ohne Netz auskommt.
    @VisibleForTesting var http = Http()
    @VisibleForTesting var musicSource: MusicSource = YouTube(http)
    val youTubeSearch by lazy { YouTubeSearch(scope, musicSource) }
    val saveFolder by lazy { SaveFolder(contentResolver, library, settings) }
    val downloads by lazy {
        Downloads(
            scope, musicSource, http, File(cacheDir, "download"),
            write = { source, target, hit -> SongFile.write(this, source, target, hit) },
            save = saveFolder::save, find = saveFolder::find, onStart = { DownloadService.start(this) }, onSaved = saveFolder::refreshLibrary,
        )
    }

    /** Der Ton, den das Spektrum anzeigt. Der Dienst schreibt hinein, die Oberfläche liest. */
    val spectrum = SpectrumTap()

    /** Titel, die der Player überspringen musste. Die Oberfläche zeigt sie als Meldung. */
    val skippedTracks = MutableSharedFlow<String>(extraBufferCapacity = 8, onBufferOverflow = BufferOverflow.DROP_OLDEST)
}
