package com.nego.ai.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nego.ai.ui.theme.NegoTextSecondary
import com.nego.ai.ui.theme.NegoViolet

@Composable
fun WelcomeScreen(onContinue: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(28.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.Start,
    ) {
        Text(
            "Nego",
            style = MaterialTheme.typography.displayLarge,
            color = NegoViolet,
            fontWeight = FontWeight.Bold,
        )
        Text(
            "Nego negotiates. You decide.",
            style = MaterialTheme.typography.titleMedium,
            color = Color.White,
        )
        Text(
            "\nThe agent that negotiates for you — without knowing your limit.",
            style = MaterialTheme.typography.headlineMedium,
            color = Color.White,
        )
        Text(
            "\n• Your walk-away price never leaves this phone.\n" +
                "• You sign one ceiling; your agent can't spend a cent above it.\n" +
                "• Sellers get their own agent — so they let yours in.",
            style = MaterialTheme.typography.bodyLarge,
            color = NegoTextSecondary,
        )
        androidx.compose.foundation.layout.Spacer(Modifier.padding(12.dp))
        Button(onClick = onContinue, modifier = Modifier.fillMaxWidth()) {
            Text("Start negotiating")
        }
    }
}
