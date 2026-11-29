@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.nego.ai.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.nego.ai.ui.theme.NegoGoldDim
import com.nego.ai.ui.theme.NegoMint
import com.nego.ai.ui.theme.NegoRose
import com.nego.ai.ui.theme.NegoSurface
import com.nego.ai.ui.theme.NegoTextMuted
import com.nego.ai.ui.theme.NegoTextPrimary
import com.nego.ai.ui.theme.NegoTextSecondary
import com.nego.ai.ui.theme.NegoViolet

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
    val clipboard = LocalClipboardManager.current

    Scaffold(topBar = { TopAppBar(title = { Text("Checkout setup", color = NegoTextPrimary, fontWeight = FontWeight.Bold) }) }) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            when (val s = state) {
                is RoomCreationState.Idle -> {
                    Text(
                        "Create a room",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = NegoTextPrimary,
                    )
                    Text(
                        "This makes this app's own session the room's payer, which checkout requires.",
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
                    Box(Modifier.fillMaxWidth().padding(top = 40.dp), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            CircularProgressIndicator(color = NegoViolet)
                            Text("Creating room on the backend…", color = NegoTextSecondary)
                        }
                    }
                }

                is RoomCreationState.Failed -> {
                    Card(colors = CardDefaults.cardColors(containerColor = NegoSurface), elevation = CardDefaults.cardElevation(defaultElevation = 3.dp), shape = RoundedCornerShape(16.dp)) {
                        Text(
                            "Couldn't create the room: ${s.message}",
                            color = NegoRose,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                    Button(
                        onClick = { viewModel.createRoom(shopperName, productGoal) },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Try again") }
                }

                is RoomCreationState.Created -> {
                    Card(colors = CardDefaults.cardColors(containerColor = NegoGoldDim), elevation = CardDefaults.cardElevation(defaultElevation = 3.dp), shape = RoundedCornerShape(16.dp)) {
                        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = NegoMint, modifier = Modifier.size(20.dp))
                            Text(
                                "Room created — you're the payer for it",
                                color = NegoTextPrimary,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(start = 10.dp),
                            )
                        }
                    }

                    Card(colors = CardDefaults.cardColors(containerColor = NegoSurface), elevation = CardDefaults.cardElevation(defaultElevation = 3.dp), shape = RoundedCornerShape(16.dp)) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            CopyableField(label = "Room ID", value = s.roomId, clipboard = clipboard)
                            CopyableField(label = "Invite code", value = s.invite, clipboard = clipboard)
                        }
                    }

                    Card(colors = CardDefaults.cardColors(containerColor = NegoSurface), elevation = CardDefaults.cardElevation(defaultElevation = 3.dp), shape = RoundedCornerShape(16.dp)) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(
                                "Next: have a merchant accept a Deal Rescue offer for this room at " +
                                    "/merchant on the deployed web app, then paste its seller-offer ID below.",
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
                        }
                    }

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

@Composable
private fun CopyableField(label: String, value: String, clipboard: androidx.compose.ui.platform.ClipboardManager) {
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium, color = NegoTextMuted)
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                value,
                color = NegoTextPrimary,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = { clipboard.setText(AnnotatedString(value)) }, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Filled.ContentCopy, contentDescription = "Copy $label", tint = NegoViolet, modifier = Modifier.size(18.dp))
            }
        }
    }
}
