package app.gigastt.demo

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.gigastt.demo.presentation.AppViewModelFactory
import app.gigastt.demo.presentation.MainViewModel
import app.gigastt.demo.ui.navigation.Call2SummaryApp
import app.gigastt.demo.ui.theme.Call2SummaryTheme
import app.gigastt.demo.ui.theme.HarmonyCanvas

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels {
        AppViewModelFactory(application as App)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        )
        viewModel.start()
        setContent {
            Call2SummaryTheme {
                Root(viewModel)
            }
        }
    }

    @Composable
    private fun Root(viewModel: MainViewModel) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(HarmonyCanvas)
        ) {
            Call2SummaryApp(viewModel)
        }
    }
}
