package io.github.jxr1j.retroplayer.library

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.shadows.ShadowLooper

@RunWith(AndroidJUnit4::class)
class LibraryTest {
    @get:Rule val storage = TemporaryFolder()
    private val resolver = ApplicationProvider.getApplicationContext<android.app.Application>().contentResolver
    private val music: Uri = DocumentsContract.buildTreeDocumentUri(AUTHORITY, "musik")

    /** Ein Dateianbieter mit einem Ordner «Musik», einem Titel darin und einem Unterordner mit zwei Titeln. */
    class FakeProvider : ContentProvider() {
        override fun onCreate() = true
        override fun query(uri: Uri, projection: Array<String>?, s: String?, a: Array<String>?, o: String?): Cursor {
            if (gone) throw SecurityException("entzogen")
            val rows = when (uri.lastPathSegment to DocumentsContract.getDocumentId(uri)) {
                "children" to "musik" -> listOf(arrayOf("cd", "CD", Document.MIME_TYPE_DIR), arrayOf("a", "a.mp3", "audio/mpeg"))
                "children" to "cd" -> listOf(arrayOf("c", "2.flac", "audio/flac"), arrayOf("b", "1.flac", "audio/flac"), arrayOf("x", "x.ape", null))
                else -> listOf(arrayOf("musik", "Musik", Document.MIME_TYPE_DIR))
            }
            return MatrixCursor(projection).apply {
                rows.forEach { (id, name, mime) ->
                    addRow(
                        columnNames.map {
                            when (it) {
                                Document.COLUMN_DOCUMENT_ID -> id
                                Document.COLUMN_DISPLAY_NAME -> name
                                Document.COLUMN_MIME_TYPE -> mime
                                else -> null
                            }
                        },
                    )
                }
            }
        }
        override fun getType(uri: Uri) = null
        override fun insert(uri: Uri, values: ContentValues?) = null
        override fun delete(uri: Uri, s: String?, a: Array<String>?) = 0
        override fun update(uri: Uri, v: ContentValues?, s: String?, a: Array<String>?) = 0
    }

    private val tagsRead = java.util.concurrent.ConcurrentLinkedQueue<String>()

    private fun library() = Library(
        resolver, storage.root, CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
        readTags = { track -> tagsRead += track.name; Tags(title = "Tag ${track.name}") },
    )

    private fun Library.await(condition: (LibraryState) -> Boolean): LibraryState {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10)
        while (System.nanoTime() < deadline) {
            ShadowLooper.idleMainLooper()
            if (condition(state.value)) return state.value
            Thread.sleep(5)
        }
        fail("Zeit abgelaufen: ${state.value}")
        error("unerreichbar")
    }

    private fun Library.awaitIdle() = await { state -> state.loaded && state.scanning.isEmpty() && state.folders.all { f -> f.tracks.all { it.tags != null } } }

    private fun awaitSaved(text: String) {
        val file = java.io.File(storage.root, "library.json")
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10)
        while (!(file.exists() && file.readText().contains(text)) && System.nanoTime() < deadline) Thread.sleep(5)
    }

    init {
        gone = false
        Robolectric.setupContentProvider(FakeProvider::class.java, AUTHORITY)
    }

    @Test
    fun `Ordner wird samt Unterordnern eingelesen und übersteht einen Neustart`() {
        library().apply { add(music) }.awaitIdle()
        awaitSaved("Tag 2.flac")

        val folder = library().awaitIdle().folders.single()
        assertEquals("Musik", folder.name)
        assertEquals(listOf("a.mp3", "1.flac", "2.flac"), folder.tracks.map { it.name })
        assertEquals(1, folder.unsupported)
        assertTrue(resolver.persistedUriPermissions.any { it.uri == music && it.isReadPermission })
    }

    @Test
    fun `Tags unveränderter Dateien werden nicht nochmals gelesen`() {
        val library = library()
        library.add(music)
        assertEquals("Tag a.mp3", library.awaitIdle().folders.single().tracks.first().title)
        library.rescanAll()
        library.awaitIdle()
        assertEquals(3, tagsRead.size)
    }

    @Test
    fun `derselbe Ordner erscheint nur einmal`() {
        val library = library()
        library.add(music)
        library.add(music)
        assertEquals(1, library.awaitIdle().folders.size)
    }

    @Test
    fun `nicht erreichbarer Ordner behält seine Titel und erholt sich beim Neu einlesen`() {
        val library = library()
        library.add(music)
        library.awaitIdle()

        gone = true
        library.rescanAll()
        val broken = library.awaitIdle()
        assertTrue(music.toString() in broken.unreachable)
        assertEquals(3, broken.folders.single().tracks.size)

        gone = false
        library.rescanAll()
        assertTrue(library.awaitIdle().unreachable.isEmpty())
    }

    @Test
    fun `Entfernen gibt den Zugriff zurück`() {
        val library = library()
        library.add(music)
        library.remove(library.awaitIdle().folders.single())
        assertTrue(library.state.value.folders.isEmpty())
        assertFalse(resolver.persistedUriPermissions.any { it.uri == music })
    }

    private companion object {
        const val AUTHORITY = "test.dateien"
        @Volatile var gone = false
    }
}
