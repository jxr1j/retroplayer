package io.github.jxr1j.retroplayer

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import io.github.jxr1j.retroplayer.ui.MainScreen
import io.github.jxr1j.retroplayer.ui.PlayerViewModel

class MainActivity : ComponentActivity() {
    private val player: PlayerViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        setContent { MainScreen(application as App, player, onLeave = { moveTaskToBack(true) }) }
        // Nach dem Drehen oder aus der Liste der letzten Apps soll dieselbe Datei nicht nochmals starten.
        val again = savedInstanceState != null || intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0
        if (!again) openFile(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        openFile(intent)
    }

    /** «Öffnen mit» in der Dateien-App. */
    private fun openFile(intent: Intent) {
        if (intent.action == Intent.ACTION_VIEW) intent.data?.let(player::open)
    }

    override fun onStart() {
        super.onStart()
        player.connect()
    }
}
