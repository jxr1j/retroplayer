package io.github.jxr1j.retroplayer.ui

import android.content.ActivityNotFoundException
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jxr1j.retroplayer.R
import io.github.jxr1j.retroplayer.library.Library
import io.github.jxr1j.retroplayer.library.LibraryState
import io.github.jxr1j.retroplayer.library.MusicFolder
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

@Composable
fun MainScreen(library: Library, player: PlayerViewModel, skippedTracks: Flow<String>) {
    val state by library.state.collectAsStateWithLifecycle()
    val playing by player.ui.collectAsStateWithLifecycle()
    val messages = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var toRemove by remember { mutableStateOf<MusicFolder?>(null) }

    val pickFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) library.add(uri)
    }

    LaunchedEffect(skippedTracks) {
        skippedTracks.collect { title ->
            messages.currentSnackbarData?.dismiss()
            launch { messages.showSnackbar("Nicht abspielbar, übersprungen: $title") }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(messages) },
        bottomBar = { PlayerBar(playing, player) },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            Row(
                Modifier.fillMaxWidth().padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Button(
                    onClick = {
                        try {
                            pickFolder.launch(null)
                        } catch (_: ActivityNotFoundException) {
                            scope.launch { messages.showSnackbar("Auf diesem Gerät fehlt die Android-Dateiauswahl.") }
                        }
                    },
                    modifier = Modifier.weight(1f).heightIn(min = 52.dp),
                ) { Text("Ordner wählen") }
                OutlinedButton(
                    onClick = library::rescanAll,
                    enabled = state.folders.isNotEmpty() && state.scanning.isEmpty(),
                    modifier = Modifier.weight(1f).heightIn(min = 52.dp),
                ) { Text("Neu einlesen") }
            }
            if (state.loaded && state.folders.isEmpty()) EmptyHint()
            LazyColumn(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(state.folders, key = { it.treeUri }) { folder ->
                    FolderRow(folder, state, onPlay = { player.play(folder.tracks) }, onRemove = { toRemove = folder })
                }
            }
        }
    }

    toRemove?.let { folder ->
        AlertDialog(
            onDismissRequest = { toRemove = null },
            title = { Text("Ordner entfernen?") },
            text = { Text("«${folder.name}» verschwindet aus der App. Die Dateien selbst bleiben auf dem Handy.") },
            confirmButton = { TextButton(onClick = { library.remove(folder); toRemove = null }) { Text("Entfernen") } },
            dismissButton = { TextButton(onClick = { toRemove = null }) { Text("Abbrechen") } },
        )
    }
}

@Composable
private fun EmptyHint() = Text(
    "Wähle einen Ordner mit Musik.\n\nAndroid erlaubt den Ordner «Download» selbst nicht, " +
        "einen Unterordner davon aber schon.",
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    textAlign = TextAlign.Center,
    modifier = Modifier.fillMaxWidth().padding(32.dp),
)

@Composable
private fun FolderRow(folder: MusicFolder, state: LibraryState, onPlay: () -> Unit, onRemove: () -> Unit) {
    val scanning = folder.treeUri in state.scanning
    val unreachable = folder.treeUri in state.unreachable
    Surface(color = MaterialTheme.colorScheme.surface, shape = MaterialTheme.shapes.small) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(enabled = folder.tracks.isNotEmpty(), onClickLabel = "Ordner abspielen", onClick = onPlay)
                .heightIn(min = 68.dp)
                .padding(start = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f).padding(vertical = 10.dp)) {
                Text(folder.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    statusOf(folder, scanning, unreachable),
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (unreachable && !scanning) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Box(Modifier.size(56.dp), contentAlignment = Alignment.Center) {
                if (scanning) {
                    CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                } else {
                    IconButton(onClick = onRemove) {
                        Icon(painterResource(R.drawable.ic_close), "«${folder.name}» entfernen", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

private fun statusOf(folder: MusicFolder, scanning: Boolean, unreachable: Boolean): String {
    if (scanning) return "Wird eingelesen …"
    if (unreachable) return "Nicht erreichbar. Neu einlesen oder den Ordner nochmals wählen."
    val titles = when (folder.tracks.size) {
        0 -> "Keine Musik gefunden"
        1 -> "1 Titel"
        else -> "${folder.tracks.size} Titel"
    }
    return if (folder.unsupported == 0) titles else "$titles · ${folder.unsupported} nicht abspielbar (z. B. APE)"
}
