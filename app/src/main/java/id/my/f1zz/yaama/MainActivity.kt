package id.my.f1zz.yaama

import android.media.AudioManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.my.f1zz.yaama.domain.Theme
import id.my.f1zz.yaama.ui.MixerApp
import id.my.f1zz.yaama.ui.MixerViewModel
import id.my.f1zz.yaama.ui.theme.YetAnotherAudioMixerAppTheme

class MainActivity : ComponentActivity() {
    private val model by viewModels<MixerViewModel>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        volumeControlStream = AudioManager.STREAM_MUSIC
        setContent {
            val settings by model.settings.collectAsStateWithLifecycle()
            val dark = when (settings?.theme) {
                Theme.DARK -> true
                Theme.LIGHT -> false
                else -> isSystemInDarkTheme()
            }
            SideEffect {
                val bars = SystemBarStyle.auto(0, 0) { dark }
                enableEdgeToEdge(bars, bars)
            }
            YetAnotherAudioMixerAppTheme(dark, settings?.dynamicColor ?: true) {
                MixerApp(model, settings)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        model.resume()
    }

    override fun onPause() {
        model.pause()
        super.onPause()
    }
}
