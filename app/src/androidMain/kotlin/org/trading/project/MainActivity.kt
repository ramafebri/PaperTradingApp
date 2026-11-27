package org.trading.project

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.view.WindowCompat
import org.trading.project.service.TradeStreamService

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // App always uses a dark background, so system bar icons must be light (white)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }
        setContent {
            PaperTradingApp()
        }
    }

    override fun onStart() {
        super.onStart()
        // Android 12+ only allows foreground services to be started while the app is
        // visible, so background streaming is started here and not in Application.onCreate.
        TradeStreamService.start(this)
    }
}
