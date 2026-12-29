package io.github.jxr1j.retroplayer

import io.github.jxr1j.retroplayer.download.Downloads
import io.github.jxr1j.retroplayer.download.Http
import io.github.jxr1j.retroplayer.download.MusicSource
import io.github.jxr1j.retroplayer.download.SaveFolder
import io.github.jxr1j.retroplayer.download.SongFile
import io.github.jxr1j.retroplayer.download.YouTube
import io.github.jxr1j.retroplayer.download.YouTubeSearch
import io.github.jxr1j.retroplayer.library.DiskFolders
import io.github.jxr1j.retroplayer.library.Library
import io.github.jxr1j.retroplayer.library.Playlists
import io.github.jxr1j.retroplayer.library.TagReader
import io.github.jxr1j.retroplayer.playback.SettingsStore
import io.github.jxr1j.retroplayer.playback.SpectrumTap
import kotlinx.coroutines.CoroutineScope
import java.io.File

/** Alles, was die Oberfläche braucht. Gleiche Namen wie in der Android-App, darum passt dieselbe Oberfläche. */
class App(
    /** Hier liegen Einstellungen, Bibliothek und Playlists. */
    val storage: File,
    val scope: CoroutineScope,
    http: Http = Http(),
    musicSource: MusicSource = YouTube(http),
) {
    val library = Library(DiskFolders, storage, scope, TagReader::read)
    val playlists = Playlists(storage, scope)
    val settings = SettingsStore(storage, scope)
    val youTubeSearch = YouTubeSearch(scope, musicSource)
    val saveFolder = SaveFolder(library, settings)
    val downloads = Downloads(
        scope, musicSource, http, File(storage, "download"),
        write = SongFile::write, save = saveFolder::save, find = saveFolder::find, onStart = {}, onSaved = saveFolder::refreshLibrary,
    )
    val spectrum = SpectrumTap()
}
