package io.github.jxr1j.retroplayer.library

import io.github.jxr1j.retroplayer.download.Album
import io.github.jxr1j.retroplayer.download.Hit
import io.github.jxr1j.retroplayer.download.SaveFolder
import io.github.jxr1j.retroplayer.download.SongFile
import io.github.jxr1j.retroplayer.playback.AudioSource
import io.github.jxr1j.retroplayer.playback.SettingsStore
import io.github.jxr1j.retroplayer.sample
import io.github.jxr1j.retroplayer.waitUntil
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class FilesTest {
    @get:Rule val folder = TemporaryFolder()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default.limitedParallelism(1))
    private val storage by lazy { folder.newFolder("app") }
    private val music by lazy { folder.newFolder("Musik") }
    private fun library() = Library(DiskFolders, storage, scope, TagReader::read)

    @Before
    fun files() {
        for (path in listOf("Lose.mp3", "Band/Eins/CD1/01.flac", "Band/Eins/CD2/01.flac", "Band/Zwei/01.flac", "Band/Zwei/notiz.txt", "Extra/x.wv")) {
            val file = File(music, path).apply { parentFile.mkdirs() }
            if (file.extension == "txt") file.writeText("nein") else sample(if (file.extension == "wv") "wavpack.wv" else if (file.extension == "mp3") "mp3.mp3" else "flac.flac").copyTo(file)
        }
    }

    @After fun stop() = scope.cancel()

    private fun Library.ready() = waitUntil("eingelesen") { state.value.run { loaded && scanning.isEmpty() && tagsPending == 0 && folders.all { f -> f.tracks.isNotEmpty() && f.tracks.all { it.tags != null } } } }

    @Test
    fun foldersAreScannedWithTagsAndSurviveARestart() {
        val library = library()
        library.add(music.address)
        library.ready()
        val found = library.state.value.folders.single()
        assertEquals("Musik", found.name)
        assertEquals(listOf("Lose.mp3", "01.flac", "01.flac", "01.flac", "x.wv"), found.tracks.map { it.name })
        assertEquals(listOf("", "Band/Eins/CD1", "Band/Eins/CD2", "Band/Zwei", "Extra"), found.tracks.map { it.path })
        assertTrue(found.tracks.all { it.title == "Testton" })
        waitUntil("gespeichert") { File(storage, "library.json").let { it.exists() && "Testton" in it.readText() } }
        val again = library()
        waitUntil("wieder da") { again.state.value.folders.singleOrNull()?.tracks?.size == 5 }
    }

    /** Gleicher Albumname, kein Albuminterpret: Der Ordner entscheidet, mehrere CDs gehören zusammen. */
    @Test
    fun albumsAreSeparatedByFolder() {
        val tracks = listOf("Band/Eins/CD1", "Band/Eins/CD2", "Band/Zwei").map { Track("C:/Musik/$it/01.flac", "01.flac", it, tags = Tags(album = "Best")) }
        val index = LibraryIndex(listOf(MusicFolder("C:/Musik", "Musik", tracks)))
        assertEquals(listOf(1, 2), index.albums.map { it.tracks.size }.sorted())
    }

    @Test
    fun missingFolderKeepsItsTracks() {
        val library = library()
        library.add(music.address)
        library.ready()
        music.renameTo(File(folder.root, "weg"))
        library.rescanAll()
        waitUntil("Fehler") { library.state.value.run { scanning.isEmpty() && unreachable.isNotEmpty() } }
        assertEquals(5, library.state.value.folders.single().tracks.size)
    }

    @Test
    fun foldersKnowWhatTheyContain() {
        assertTrue(DiskFolders.contains("/a/Musik", "/a/Musik/Neu"))
        assertTrue(DiskFolders.contains("/a/Musik", "/a/Musik"))
        assertFalse(DiskFolders.contains("/a/Musik", "/a/Musik 2"))
    }

    @Test
    fun downloadsAreSavedNumberedAndFoundAgain() {
        val library = library()
        val saving = SaveFolder(library, SettingsStore(storage, scope))
        assertFalse(saving.isReady)
        saving.choose(music)
        assertTrue(saving.isReady)
        assertEquals("Musik", SaveFolder.nameOf(music.address))
        val file = sample("aac.m4a")
        assertEquals(File(music, "Lied.m4a").address, saving.save(file, "Lied.m4a"))
        assertEquals(File(music, "Lied (1).m4a").address, saving.save(file, "Lied.m4a"))
        assertEquals(File(music, "Band - Neu/01 Lied.m4a").address, saving.save(file, "01 Lied.m4a", "Band - Neu"))
        assertEquals(File(music, "Band - Neu/01 Lied.m4a").address, saving.find("01 Lied.m4a", "Band - Neu"))
        assertNull(saving.find("02 Lied.m4a", "Band - Neu"))
        saving.refreshLibrary()
        waitUntil("in der Bibliothek") { library.state.value.folders.single().tracks.size == 8 }
    }

    @Test
    fun songFileKeepsTheSoundAndGetsTags() {
        val album = Album("a", "Das Album", "Die Band")
        val target = File(folder.root, "fertig.m4a")
        SongFile.write(sample("youtube.m4a"), target, Hit("u", "Größe", "Sängerin", "Kanal", 6_000, album, 7))
        assertEquals(Tags("Größe", "Sängerin", "Das Album", "Die Band", 0, 7, 6_023).copy(durationMs = 0), TagReader.read(Track(target.address, target.name)).copy(durationMs = 0))
        fun frames(file: File) = AudioSource(file.path).use { source -> generateSequence { source.read()?.remaining() }.sum() }
        assertEquals(frames(sample("youtube.m4a")).toDouble(), frames(target).toDouble(), 10_000.0)
    }
}
