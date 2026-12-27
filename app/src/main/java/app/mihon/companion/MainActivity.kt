package app.mihon.companion

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import app.mihon.companion.ui.CompanionApp
import app.mihon.companion.ui.theme.MihonCompanionTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val settingsStore = (application as CompanionApplication).settingsStore
        setContent {
            MihonCompanionTheme {
                CompanionApp(settingsStore = settingsStore)
            }
        }
    }
}
