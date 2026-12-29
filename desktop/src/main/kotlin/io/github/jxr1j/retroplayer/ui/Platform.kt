package io.github.jxr1j.retroplayer.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import io.github.jxr1j.retroplayer.App
import io.github.jxr1j.retroplayer.desktop.FolderDialog
import io.github.jxr1j.retroplayer.library.address
import kotlinx.coroutines.launch

// Was an der Oberfläche nur für den Computer gilt, passend zur gleichnamigen Datei der Android-App.

internal const val ON_DEVICE = "auf dem Computer"

internal const val EMPTY_LIBRARY = "Noch kein Ordner gewählt.\n\nKlicke unter «Ordner» auf «Ordner wählen» und nimm den Ordner mit deiner Musik."

/** Öffnet die Ordnerauswahl von Windows. */
@Composable
fun rememberFolderPicker(app: App, @Suppress("UNUSED_PARAMETER") player: PlayerViewModel): () -> Unit {
    val scope = rememberCoroutineScope()
    return { scope.launch { FolderDialog.choose(near = null)?.let { app.library.add(it.address) } } }
}

/** Fragt nach dem Ordner für Downloads. [onDone] erfährt, ob einer gewählt wurde. */
@Composable
fun rememberSaveFolderPicker(app: App, @Suppress("UNUSED_PARAMETER") player: PlayerViewModel, onDone: (Boolean) -> Unit): () -> Unit {
    val scope = rememberCoroutineScope()
    return {
        scope.launch {
            val near = app.settings.state.value.downloadFolder ?: app.library.state.value.folders.firstOrNull()?.treeUri
            val folder = FolderDialog.choose(near)
            if (folder != null) app.saveFolder.choose(folder)
            onDone(folder != null)
        }
    }
}
