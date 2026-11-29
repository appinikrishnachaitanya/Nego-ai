package com.nego.ai

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import com.nego.ai.navigation.NegoNavGraph
import com.nego.ai.ui.theme.NegoTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            NegoTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    NegoNavGraph()
                }
            }
        }
    }
}
