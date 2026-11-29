@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.nego.ai.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.nego.ai.ui.theme.NegoMint
import com.nego.ai.ui.theme.NegoRose
import com.nego.ai.ui.theme.NegoTextPrimary
import com.nego.ai.ui.theme.NegoTextSecondary

/**
 * `payer()` on the backend only lets the room's *creator* check out — so
 * this screen creates the room from inside the app (making this app's own
 * session the payer) rather than accepting a room ID someone else made.
 * The seller offer still comes from the existing Deal Rescue / merchant
 * flow on the deployed web app — once that offer is accepted for *this*
 * room, paste its offer ID below.
 */
@Composable
fun CheckoutSetupScreen(
    onContinue: (roomId: String, offerId: String) -> Unit,
    viewModel: CheckoutSetupViewModel = viewModel(),
) {
    val state by viewModel.state.collectAsState()
    var shopperName by remember { mutableStateOf("Nego shopper") }
    var productGoal by remember { mutableStateOf("Standing Desk + Chair Bundle") }
    var offerId by remember { mutableStateOf("") }

    Scaffold(topBar = { TopAppBar(title = { Text("Checkout setup", color = NegoTextPrimary) }) }) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            when (val s = state) {
                is RoomCreationState.Idle -> {
                    Text(
                        "First, create a real room on the deployed backend — this makes " +
                            "this app's own session the room's payer, which checkout requires.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = NegoTextSecondary,
                    )
                    OutlinedTextField(
                        value = shopperName,
                        onValueChange = { shopperName = it },
                        label = { Text("Your name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = productGoal,
                        onValueChange = { productGoal = it },
                        label = { Text("What you're shopping for") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Button(
                        onClick = { viewModel.createRoom(shopperName, productGoal) },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Create room") }
                }

                is RoomCreationState.Creating -> {
                    CircularProgressIndicator()
                    Text("Creating room on the backend…", color = NegoTextSecondary)
                }

                is RoomCreationState.Failed -> {
                    Text("Couldn't create the room: ${s.message}", color = NegoRose)
                    Button(
                        onClick = { viewModel.createRoom(shopperName, productGoal) },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Try again") }
                }

                is RoomCreationState.Created -> {
                    Text("✓ Room created — you're the payer for it", color = NegoMint)
                    Text("Room ID: ${s.roomId}", color = NegoTextPrimary, style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "Invite code: ${s.invite}",
                        color = NegoTextSecondary,
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Text(
                        "\nNow go accept a Deal Rescue offer for this room as a merchant " +
                            "at /merchant on the deployed web app, then paste its seller-offer ID below.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = NegoTextSecondary,
                    )
                    OutlinedTextField(
                        value = offerId,
                        onValueChange = { offerId = it },
                        label = { Text("Seller offer ID") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Button(
                        onClick = { onContinue(s.roomId, offerId.trim()) },
                        enabled = offerId.isNotBlank(),
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Continue to checkout") }
                }
            }
        }
    }
}
