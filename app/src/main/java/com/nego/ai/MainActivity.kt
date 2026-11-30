package com.nego.ai

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.nego.ai.navigation.NegoNavGraph
import com.nego.ai.ui.theme.NegoTheme
import com.nego.ai.ui.theme.NegoThemeMode
import com.nego.ai.ui.theme.negoThemeMode

class MainActivity : ComponentActivity() {
    private var sellerInboxVisit by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        openSellerInbox(intent)
        enableEdgeToEdge()
        setContent {
            NegoTheme {
                val view = LocalView.current
                val isLightTheme = negoThemeMode == NegoThemeMode.LIGHT
                SideEffect {
                    WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = isLightTheme
                }
                Surface(modifier = Modifier.fillMaxSize()) {
                    NegoNavGraph(sellerInboxVisit = sellerInboxVisit)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        openSellerInbox(intent)
    }

    private fun openSellerInbox(intent: Intent?) {
        if (intent?.getBooleanExtra(EXTRA_SELLER_INBOX, false) == true) {
            intent.removeExtra(EXTRA_SELLER_INBOX)
            sellerInboxVisit++
        }
    }

    companion object {
        internal const val EXTRA_SELLER_INBOX = "com.nego.ai.OPEN_SELLER_INBOX"
    }
}
