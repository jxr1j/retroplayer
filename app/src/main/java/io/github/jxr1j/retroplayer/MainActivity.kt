package io.github.jxr1j.retroplayer

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jxr1j.retroplayer.ui.AppWindow
import io.github.jxr1j.retroplayer.ui.MainScreen
import io.github.jxr1j.retroplayer.ui.PlayerViewModel
import io.github.jxr1j.retroplayer.ui.lookOf

class MainActivity : ComponentActivity() {
    private val player: PlayerViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val version = packageManager.getPackageInfo(packageName, 0).versionName.orEmpty().substringBefore('-')
        val app = application as App
        setSystemBars(light = lookOf(app.settings.state.value.design).light)
        setContent {
            val settings by app.settings.state.collectAsStateWithLifecycle()
            val light = lookOf(settings.design).light
            LaunchedEffect(light) { setSystemBars(light) }
            MainScreen(app, player, version, window = AppControls())
        }
        // Nach dem Drehen oder aus der Liste der letzten Apps soll dieselbe Datei nicht nochmals starten.
        val again = savedInstanceState != null || intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0
        if (!again) openFile(intent)
    }

    /** Auf hellen Designs sind Uhr und Symbole von Android dunkel. */
    private fun setSystemBars(light: Boolean) {
        val style = if (light) SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT) else SystemBarStyle.dark(Color.TRANSPARENT)
        enableEdgeToEdge(style, style)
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

    private inner class AppControls : AppWindow {
        override fun minimize() {
            moveTaskToBack(true)
        }

        override fun setFullscreen(on: Boolean) {
            val bars = WindowCompat.getInsetsController(window, window.decorView)
            bars.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if (on) bars.hide(WindowInsetsCompat.Type.systemBars()) else bars.show(WindowInsetsCompat.Type.systemBars())
        }

        override fun close() = finishAndRemoveTask()
    }
}
