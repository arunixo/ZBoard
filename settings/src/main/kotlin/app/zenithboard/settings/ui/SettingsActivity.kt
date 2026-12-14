package app.zenithboard.settings.ui

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import dagger.hilt.android.AndroidEntryPoint

/**
 * Hosts the settings screen. The screen shows API keys and a proxy address, so the window
 * is marked secure: no screenshots, no preview in the recent-apps switcher.
 */
@AndroidEntryPoint
class SettingsActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        setContent {
            MaterialTheme(colorScheme = lightColorScheme()) {
                SettingsScreen(onClose = ::finish)
            }
        }
    }
}
