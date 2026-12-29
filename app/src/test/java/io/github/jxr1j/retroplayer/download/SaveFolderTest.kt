package io.github.jxr1j.retroplayer.download

import android.app.Application
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.ProviderInfo
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import android.provider.DocumentsProvider
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.jxr1j.retroplayer.library.Library
import io.github.jxr1j.retroplayer.library.add
import io.github.jxr1j.retroplayer.library.Tags
import io.github.jxr1j.retroplayer.playback.SettingsStore
import java.io.File
import java.io.FileNotFoundException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.shadows.ShadowLooper

@RunWith(AndroidJUnit4::class)
class SaveFolderTest {
    /** Ein echter Dateianbieter über einem Ordner. Die Kennung eines Dokuments ist sein Pfad darin. */
    class FolderProvider : DocumentsProvider() {
        override fun onCreate() = true
        override fun queryRoots(projection: Array<String>?) = MatrixCursor(projection ?: emptyArray())
        override fun isChildDocument(parent: String, id: String) = id.startsWith("$parent/") || id == parent
        private fun file(id: String) = File(root, id)
        private fun cursor(projection: Array<String>?, ids: List<String>): Cursor = MatrixCursor(projection ?: arrayOf(Document.COLUMN_DOCUMENT_ID)).apply {
            for (id in ids) addRow(
                columnNames.map {
                    when (it) {
                        Document.COLUMN_DOCUMENT_ID -> id
                        Document.COLUMN_DISPLAY_NAME -> file(id).name
                        Document.COLUMN_MIME_TYPE -> if (file(id).isDirectory) Document.MIME_TYPE_DIR else "audio/mp4"
                        Document.COLUMN_SIZE -> file(id).length()
                        else -> null
                    }
                },
            )
        }
        override fun queryDocument(id: String, projection: Array<String>?) = cursor(projection, listOf(id))
        override fun queryChildDocuments(parent: String, projection: Array<String>?, order: String?) = cursor(projection, file(parent).list().orEmpty().map { "$parent/$it" })
        override fun createDocument(parent: String, mime: String, name: String): String {
            if (readOnly) throw FileNotFoundException("nur lesen")
            return "$parent/$name".also { if (mime == Document.MIME_TYPE_DIR) file(it).mkdir() else file(it).createNewFile() }
        }
        override fun openDocument(id: String, mode: String, signal: CancellationSignal?): ParcelFileDescriptor {
            if (full && "w" in mode) throw FileNotFoundException("voll")
            return ParcelFileDescriptor.open(file(id), ParcelFileDescriptor.parseMode(mode))
        }
        override fun deleteDocument(id: String) { file(id).delete() }
    }

    /** Reicht alles weiter. Robolectric fragt noch auf eine Art ab, die Dateianbieter seit Android 8 ablehnen. */
    class Front : ContentProvider() {
        private val provider = FolderProvider()
        override fun attachInfo(context: Context, info: ProviderInfo) {
            super.attachInfo(context, info)
            provider.attachInfo(context, info)
        }
        override fun onCreate() = true
        override fun query(uri: Uri, projection: Array<String>?, s: String?, a: Array<String>?, o: String?) = provider.query(uri, projection, Bundle.EMPTY, null)
        override fun call(method: String, arg: String?, extras: Bundle?) = provider.call(method, arg, extras)
        override fun openFile(uri: Uri, mode: String) = provider.openFile(uri, mode)
        override fun getType(uri: Uri) = provider.getType(uri)
        override fun insert(uri: Uri, values: ContentValues?) = null
        override fun delete(uri: Uri, s: String?, a: Array<String>?) = 0
        override fun update(uri: Uri, v: ContentValues?, s: String?, a: Array<String>?) = 0
    }

    @get:Rule val storage = TemporaryFolder()
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val library by lazy { Library(app.contentResolver, storage.newFolder("app"), scope, readTags = { Tags(title = it.name) }) }
    private val settings by lazy { SettingsStore(storage.newFolder("settings"), scope) }
    private val folder by lazy { SaveFolder(app.contentResolver, library, settings) }
    private val song by lazy { storage.newFile("fertig.m4a").apply { writeText("Musik") } }
    private fun tree(id: String): Uri = DocumentsContract.buildTreeDocumentUri(AUTHORITY, id)

    @Before fun provider() {
        root = storage.newFolder("handy")
        readOnly = false
        full = false
        File(root, "Musik/Neu").mkdirs()
        val info = ProviderInfo().apply {
            authority = AUTHORITY
            exported = true
            grantUriPermissions = true
            readPermission = android.Manifest.permission.MANAGE_DOCUMENTS
            writePermission = android.Manifest.permission.MANAGE_DOCUMENTS
        }
        Robolectric.buildContentProvider(Front::class.java).create(info)
    }

    private fun await(condition: () -> Boolean) {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10)
        while (!condition()) {
            check(System.nanoTime() < deadline) { "Zeit abgelaufen: ${library.state.value}" }
            ShadowLooper.idleMainLooper()
            Thread.sleep(5)
        }
    }

    @Test fun `ein gespeicherter Titel erscheint in der Bibliothek`() {
        assertFalse(folder.isReady)
        assertThrows(SaveException::class.java) { folder.save(song, "Blur - Song.m4a") }
        folder.choose(tree("Musik"))
        assertTrue(folder.isReady)
        await { library.state.value.run { folders.isNotEmpty() && scanning.isEmpty() } }

        val uri = folder.save(song, "Blur - Song.m4a")
        assertEquals("Musik", File(root, "Musik/Blur - Song.m4a").readText())
        folder.refreshLibrary()
        await { library.state.value.folders.single().tracks.any { it.uri == uri && it.tags != null } }
    }

    @Test fun `ein Unterordner eines gewählten Ordners wird nicht doppelt eingelesen`() {
        library.add(tree("Musik"))
        folder.choose(tree("Musik/Neu"))
        assertTrue(folder.isReady)
        assertEquals("Neu", SaveFolder.nameOf(settings.state.value.downloadFolder!!))
        folder.save(song, "Song.m4a")
        folder.refreshLibrary()
        await { library.state.value.folders.singleOrNull()?.tracks?.map { it.path to it.name } == listOf("Neu" to "Song.m4a") }
        // «Musik 2» fängt nur gleich an.
        assertEquals(null, library.containing(tree("Musik 2").toString()))
        library.remove(library.state.value.folders.single())
        assertFalse(folder.isReady)
    }

    @Test fun `ein Album bekommt genau einen Unterordner`() {
        folder.choose(tree("Musik"))
        await { library.state.value.run { folders.isNotEmpty() && scanning.isEmpty() } }
        assertEquals(null, folder.find("01 Eins.m4a", "Blur - Leisure"))
        val uri = folder.save(song, "01 Eins.m4a", "Blur - Leisure")
        folder.save(song, "02 Zwei.m4a", "blur - leisure")
        assertEquals(listOf("01 Eins.m4a", "02 Zwei.m4a"), File(root, "Musik/Blur - Leisure").list()!!.sorted())
        assertEquals(setOf("Neu", "Blur - Leisure"), File(root, "Musik").list()!!.toSet())
        assertEquals(uri, folder.find("01 Eins.m4a", "Blur - Leisure"))
        assertEquals(null, folder.find("03 Drei.m4a", "Blur - Leisure"))
        folder.refreshLibrary()
        await { library.state.value.folders.single().tracks.map { it.path to it.name } == listOf("Blur - Leisure" to "01 Eins.m4a", "Blur - Leisure" to "02 Zwei.m4a") }
        assertTrue(library.state.value.folders.single().tracks.any { it.uri == uri })
    }

    @Test fun `ein bisher nur lesbarer Ordner braucht einmal eine neue Erlaubnis`() {
        app.contentResolver.takePersistableUriPermission(tree("Musik"), Intent.FLAG_GRANT_READ_URI_PERMISSION)
        assertFalse(library.canSaveTo(tree("Musik").toString()))
        folder.choose(tree("Musik"))
        assertTrue(folder.isReady)
    }

    @Test fun `ohne Platz oder Schreibrecht bleibt kein Rest und die Meldung ist klar`() {
        folder.choose(tree("Musik"))
        full = true
        val noSpace = assertThrows(SaveException::class.java) { folder.save(song, "Song.m4a") }
        assertTrue("Speicherplatz" in noSpace.message!!)
        assertFalse(File(root, "Musik/Song.m4a").exists())
        readOnly = true
        val refused = assertThrows(SaveException::class.java) { folder.save(song, "Song.m4a") }
        assertTrue("anderen" in refused.message!!)
    }

    private companion object {
        const val AUTHORITY = "test.ordner"
        lateinit var root: File
        var readOnly = false
        var full = false
    }
}
