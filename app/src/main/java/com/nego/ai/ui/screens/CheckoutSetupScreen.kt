@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.nego.ai.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.nego.ai.ui.theme.NegoTextSecondary

/**
 * The backend only lets a room check out once a real seller offer has been
 * accepted there (`POST /api/rooms/{r}/seller-offers/{offerId}/checkout`) —
 * a negotiation that finished *in this app* doesn't create that server-side
 * state by itself yet. Rather than fake a room/offer id and have the
 * backend correctly reject it mid-demo, this screen asks for the real ones:
 * run `scripts/seed_showcase_room.py` (or accept a real merchant offer
 * through `/merchant`) against the deployed backend first, then paste its
 * room id and offer id here.
 */
@Composable
fun CheckoutSetupScreen(onContinue: (roomId: String, offerId: String) -> Unit) {
    var roomId by remember { mutableStateOf("") }
    var offerId by remember { mutableStateOf("") }

    Scaffold(topBar = { TopAppBar(title = { Text("Checkout setup", color = Color.White) }) }) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                "Paste the room and seller-offer IDs from a real accepted offer on the " +
                    "deployed backend. Get them by running " +
                    "scripts/seed_showcase_room.py against it, or by accepting a Deal " +
                    "Rescue offer as a merchant at /merchant.",
                style = MaterialTheme.typography.bodyMedium,
                color = NegoTextSecondary,
            )
            OutlinedTextField(
                value = roomId,
                onValueChange = { roomId = it },
                label = { Text("Room ID") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = offerId,
                onValueChange = { offerId = it },
                label = { Text("Seller offer ID") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Button(
                onClick = { onContinue(roomId.trim(), offerId.trim()) },
                enabled = roomId.isNotBlank() && offerId.isNotBlank(),
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Continue to checkout") }
        }
    }
}
