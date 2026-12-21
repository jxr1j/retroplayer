package io.github.jxr1j.retroplayer.ui

import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import io.github.jxr1j.retroplayer.R

/** Bedienung am unteren Rand, in Reichweite des Daumens. */
@Composable
fun PlayerBar(ui: PlayerUi, player: PlayerViewModel) {
    val hasTrack = ui.count > 0
    // Während des Ziehens zeigt der Regler den Finger, nicht die laufende Stelle.
    var dragged by remember { mutableStateOf<Float?>(null) }
    val shownMs = dragged?.let { (it * ui.durationMs).toLong() } ?: ui.positionMs

    Surface(color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.navigationBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp)) {
            Text(
                ui.title ?: "Kein Titel gewählt",
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE),
            )
            Row(Modifier.fillMaxWidth()) {
                Text(
                    ui.artist.orEmpty(), Modifier.weight(1f), maxLines = 1,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium,
                )
                if (hasTrack) {
                    Text(
                        "${ui.number} / ${ui.count}",
                        color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            Slider(
                value = dragged ?: if (ui.durationMs > 0) (ui.positionMs.toFloat() / ui.durationMs).coerceIn(0f, 1f) else 0f,
                onValueChange = { dragged = it },
                onValueChangeFinished = {
                    dragged?.let { player.seekTo((it * ui.durationMs).toLong()) }
                    dragged = null
                },
                enabled = ui.durationMs > 0,
            )
            Row(Modifier.fillMaxWidth()) {
                Text(formatTime(shownMs), style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.weight(1f))
                Text(if (ui.durationMs > 0) formatTime(ui.durationMs) else "–:––", style = MaterialTheme.typography.bodyMedium)
            }
            Row(
                Modifier.fillMaxWidth().padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilledTonalIconButton(player::previous, Modifier.size(64.dp), enabled = hasTrack) {
                    Icon(painterResource(R.drawable.ic_previous), "Zurück", Modifier.size(32.dp))
                }
                FilledIconButton(player::togglePlay, Modifier.size(80.dp), enabled = hasTrack) {
                    Icon(
                        painterResource(if (ui.isPlaying) R.drawable.ic_pause else R.drawable.ic_play),
                        if (ui.isPlaying) "Pause" else "Abspielen", Modifier.size(40.dp),
                    )
                }
                FilledTonalIconButton(player::next, Modifier.size(64.dp), enabled = hasTrack) {
                    Icon(painterResource(R.drawable.ic_next), "Weiter", Modifier.size(32.dp))
                }
            }
        }
    }
}

/** `3:07`, ab einer Stunde `1:02:03`. */
fun formatTime(ms: Long): String {
    val seconds = ms.coerceAtLeast(0) / 1000
    val tail = "%02d".format(seconds % 60)
    return if (seconds < 3600) "${seconds / 60}:$tail" else "${seconds / 3600}:${"%02d".format(seconds / 60 % 60)}:$tail"
}
