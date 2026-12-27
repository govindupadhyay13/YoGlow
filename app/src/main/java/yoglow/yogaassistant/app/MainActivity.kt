package yoglow.yogaassistant.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import yoglow.yogaassistant.app.theme.YogaAssistantTheme
import yoglow.yogaassistant.feature.session.YogaSessionViewModel

class MainActivity : ComponentActivity() {

    private val sessionViewModel: YogaSessionViewModel by viewModels {
        YogaSessionViewModel.Factory((application as YogaAssistantApp).container)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            YogaAssistantTheme {
                YogaNavHost(viewModel = sessionViewModel)
            }
        }
    }

    override fun onStop() {
        super.onStop()
        // Enforce strict foreground camera/vitals lifecycle per Section 12 & 14.
        sessionViewModel.onAppBackgrounded()
    }
}
