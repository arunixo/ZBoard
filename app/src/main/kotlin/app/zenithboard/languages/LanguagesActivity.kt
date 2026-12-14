package app.zenithboard.languages

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import dagger.hilt.android.AndroidEntryPoint

/** The Language Store: download verified packs, switch the active one, remove them. */
@AndroidEntryPoint
class LanguagesActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme { LanguageStoreScreen(onClose = ::finish) } }
    }
}
