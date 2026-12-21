package io.github.jxr1j.retroplayer

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import io.github.jxr1j.retroplayer.ui.BlechklangTheme
import io.github.jxr1j.retroplayer.ui.MainScreen
import io.github.jxr1j.retroplayer.ui.PlayerViewModel

class MainActivity : ComponentActivity() {
    private val player: PlayerViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        val app = application as App
        setContent {
            BlechklangTheme { MainScreen(app.library, player, app.skippedTracks) }
        }
    }

    override fun onStart() {
        super.onStart()
        player.connect()
    }
}
