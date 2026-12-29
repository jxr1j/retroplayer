package io.github.jxr1j.retroplayer.ui

import android.content.ActivityNotFoundException
import android.net.Uri
import android.provider.DocumentsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import io.github.jxr1j.retroplayer.App
import io.github.jxr1j.retroplayer.library.add

// Was an der Oberfläche nur für Android gilt. Die Windows-Version hat ihre eigene Fassung dieser Datei.

internal const val ON_DEVICE = "auf dem Handy"

internal const val EMPTY_LIBRARY = "Noch kein Ordner gewählt.\n\nTippe unter «Ordner» auf «Ordner wählen». Android erlaubt «Download» selbst nicht, einen Unterordner davon aber schon."

/** Öffnet die Ordnerauswahl von Android. */
@Composable
fun rememberFolderPicker(app: App, player: PlayerViewModel): () -> Unit {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri -> if (uri != null) app.library.add(uri) }
    return {
        try {
            launcher.launch(null)
        } catch (_: ActivityNotFoundException) {
            player.say("Auf diesem Gerät fehlt die Android-Dateiauswahl.")
        }
    }
}

/** Fragt nach dem Ordner für Downloads. [onDone] erfährt, ob einer gewählt wurde. */
@Composable
fun rememberSaveFolderPicker(app: App, player: PlayerViewModel, onDone: (Boolean) -> Unit): () -> Unit {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) app.saveFolder.choose(uri)
        onDone(uri != null)
    }
    return {
        // Die Dateiauswahl öffnet sich gleich im bisherigen Ordner.
        val near = app.settings.state.value.downloadFolder ?: app.library.state.value.folders.firstOrNull()?.treeUri
        try {
            launcher.launch(near?.let(Uri::parse)?.let { DocumentsContract.buildDocumentUriUsingTree(it, DocumentsContract.getTreeDocumentId(it)) })
        } catch (_: ActivityNotFoundException) {
            player.say("Auf diesem Gerät fehlt die Android-Dateiauswahl.")
        }
    }
}
