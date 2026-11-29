@file:OptIn(ExperimentalMaterial3Api::class)

package com.nego.ai.ui.screens

import androidx.compose.material3.ExperimentalMaterial3Api

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.nego.ai.ai.BuyerDecisionKind
import com.nego.ai.ai.RoutingLog
import com.nego.ai.ui.components.AgentLaneBadge
import com.nego.ai.ui.theme.NegoGold
import com.nego.ai.ui.theme.NegoMint
import com.nego.ai.ui.theme.NegoRose
import com.nego.ai.ui.theme.NegoSurface
import com.nego.ai.ui.theme.NegoTextMuted
import com.nego.ai.ui.theme.NegoTextPrimary
import com.nego.ai.ui.theme.NegoTextSecondary
import com.nego.ai.ui.theme.NegoViolet

/**
 * The centerpiece screen for the hackathon demo: a Buyer Agent and a Seller
 * Agent, each reasoning with a private number that never leaves this device
 * and never enters a prompt (see [com.nego.ai.ai.NegoAgents]), with every
 * call routed through [com.nego.ai.ai.HybridAgent] and labelled by the real
 * lane it ran on.
 */
@Composable
fun NegotiationScreen(
    onOpenRoutingInspector: () -> Unit,
    onProceedToCheckout: () -> Unit,
    viewModel: NegotiationViewModel = viewModel(),
) {
    val state by viewModel.state.collectAsState()
    val routingCount by RoutingLog.entries.collectAsState()
    var showSellerSide by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Negotiation", color = NegoTextPrimary) },
                actions = {
                    TextButton(onClick = onOpenRoutingInspector) {
                        Text("Routing (${routingCount.size})", color = NegoViolet)
                    }
                    com.nego.ai.ui.components.BuyerAvatar()
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(androidx.compose.foundation.rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            com.nego.ai.ui.components.OfflineBanner(online = state.online)

            Text(
                state.productName,
                color = NegoTextPrimary,
                style = MaterialTheme.typography.headlineSmall,
            )

            com.nego.ai.ui.components.OnDeviceCard()

            com.nego.ai.ui.components.NegotiationGapMeter(
                buyerOfferCents = state.offerCents,
                sellerCounterCents = state.sellerCounter?.counterPriceCents,
            )

            AutopilotCard(
                running = state.autopilotRunning,
                openMandate = state.openMandate,
                rounds = state.autopilotRounds,
                summary = state.autopilotSummary,
                onRun = viewModel::runAutopilot,
            )

            BuyerAgentCard(
                offerCents = state.offerCents,
                limitCents = state.buyerLimitCents,
                busy = state.buyerBusy,
                decisionKind = state.buyerDecision?.kind,
                explanation = state.buyerDecision?.explanation,
                lane = state.buyerDecision?.lane,
                personalizationHint = state.personalizationHint,
                deliveryFeeCents = state.deliveryFeeCents,
                preferredFulfillment = state.preferredFulfillment,
                onOfferChange = viewModel::setOffer,
                onLimitChange = viewModel::setBuyerLimit,
                onFulfillmentChange = viewModel::setPreferredFulfillment,
                onRun = viewModel::runBuyerAgent,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
            ) {
                Text(
                    "On a real deal, the seller's agent runs on their own phone — this is simulated here so you can see both sides.",
                    color = NegoTextMuted,
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                )
                TextButton(onClick = { showSellerSide = !showSellerSide }) {
                    Text(if (showSellerSide) "Hide seller" else "View seller side", color = NegoViolet)
                }
            }

            if (showSellerSide) {
                SellerAgentCard(
                    requestedCents = state.requestedPriceCents,
                    floorCents = state.floorPriceCents,
                    busy = state.sellerBusy,
                    counterCents = state.sellerCounter?.counterPriceCents,
                    message = state.sellerCounter?.message,
                    lane = state.sellerCounter?.lane,
                    onRequestedChange = viewModel::setRequestedPrice,
                    onFloorChange = viewModel::setFloorPrice,
                    onRun = viewModel::runSellerAgent,
                )
            }

            if (state.mediatorBusy || state.mediatorOutcome != null) {
                MediatorCard(busy = state.mediatorBusy, outcome = state.mediatorOutcome)
            }

            state.signedMandate?.let { signed ->
                MandateCard(signed = signed, verified = state.mandateVerified)
            }

            state.checkoutVerification?.let { verification ->
                CheckoutVerificationCard(verification, state.deliveryFeeCents)
            }

            if (state.checkoutVerification?.chosen != null) {
                state.simulatedOfferCode?.let { code ->
                    SimulatedOfferCodeCard(code)
                }
                Button(
                    onClick = onProceedToCheckout,
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Proceed to checkout →") }
            }
        }
    }
}

@Composable
private fun BuyerAgentCard(
    offerCents: Int,
    limitCents: Int,
    busy: Boolean,
    decisionKind: BuyerDecisionKind?,
    explanation: String?,
    lane: com.nego.ai.ai.Lane?,
    personalizationHint: String?,
    deliveryFeeCents: Int,
    preferredFulfillment: Fulfillment,
    onOfferChange: (Int) -> Unit,
    onLimitChange: (Int) -> Unit,
    onFulfillmentChange: (Fulfillment) -> Unit,
    onRun: () -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = NegoSurface),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
        shape = RoundedCornerShape(20.dp),
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Buyer Agent", style = MaterialTheme.typography.titleLarge, color = NegoTextPrimary)
            Text(
                "Your walk-away limit never leaves this phone.",
                style = MaterialTheme.typography.bodyMedium,
                color = NegoTextSecondary,
            )
            if (personalizationHint != null) {
                Text(
                    "🧠 Learned on this device: $personalizationHint",
                    style = MaterialTheme.typography.labelMedium,
                    color = NegoMint,
                )
            }

            MoneyField("Incoming offer", offerCents, onOfferChange)
            PrivateMoneyField("Your limit", limitCents, onLimitChange, allowVoice = true)

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    "At checkout, how do you want it?",
                    style = MaterialTheme.typography.labelMedium,
                    color = NegoTextMuted,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FulfillmentChip(
                        label = "Pickup — no fee",
                        selected = preferredFulfillment == Fulfillment.PICKUP,
                        onClick = { onFulfillmentChange(Fulfillment.PICKUP) },
                    )
                    FulfillmentChip(
                        label = "Delivery — +${formatCents(deliveryFeeCents)}",
                        selected = preferredFulfillment == Fulfillment.DELIVERY,
                        onClick = { onFulfillmentChange(Fulfillment.DELIVERY) },
                    )
                }
            }

            Row(
                modifier = Modifier.background(NegoMint.copy(alpha = 0.08f), RoundedCornerShape(14.dp)).padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier.size(26.dp).background(NegoMint.copy(alpha = 0.18f), androidx.compose.foundation.shape.CircleShape),
                    contentAlignment = androidx.compose.ui.Alignment.Center,
                ) {
                    Icon(Icons.Filled.Lock, contentDescription = null, tint = NegoMint, modifier = Modifier.height(13.dp))
                }
                Text(
                    "Say it instead of typing it — speech recognition runs on-device where " +
                        "supported, and the number never touches an AI prompt either way.",
                    style = MaterialTheme.typography.labelMedium,
                    color = NegoMint,
                )
            }

            Button(onClick = onRun, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                if (busy) CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                else Text("Ask Buyer Agent")
            }

            if (decisionKind != null && explanation != null && lane != null) {
                DecisionResult(kind = decisionKind, explanation = explanation, lane = lane)
            }
        }
    }
}

@Composable
private fun SellerAgentCard(
    requestedCents: Int,
    floorCents: Int,
    busy: Boolean,
    counterCents: Int?,
    message: String?,
    lane: com.nego.ai.ai.Lane?,
    onRequestedChange: (Int) -> Unit,
    onFloorChange: (Int) -> Unit,
    onRun: () -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = NegoSurface),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
        shape = RoundedCornerShape(20.dp),
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Seller Agent", style = MaterialTheme.typography.titleLarge, color = NegoTextPrimary)
            Text(
                "Your floor price never leaves this phone.",
                style = MaterialTheme.typography.bodyMedium,
                color = NegoTextSecondary,
            )

            MoneyField("Shopper's ask", requestedCents, onRequestedChange)
            PrivateMoneyField("Your floor", floorCents, onFloorChange)

            Button(onClick = onRun, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                if (busy) CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                else Text("Ask Seller Agent")
            }

            if (counterCents != null && message != null && lane != null) {
                Spacer(Modifier.height(2.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    AgentLaneBadge(lane)
                    Text(
                        "Counter: ${formatCents(counterCents)}",
                        color = NegoGold,
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
                Text(message, color = NegoTextPrimary, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun AutopilotCard(
    running: Boolean,
    openMandate: com.nego.ai.trust.SignedMandate?,
    rounds: List<AutopilotRound>,
    summary: String?,
    onRun: () -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = com.nego.ai.ui.theme.NegoSurfaceRaised),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
        shape = RoundedCornerShape(24.dp),
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Autopilot", style = MaterialTheme.typography.headlineMedium, color = NegoViolet)
            Text(
                "Sign your ceiling once. Your agent haggles round by round on its own — " +
                    "and can never settle above what this phone signed.",
                style = MaterialTheme.typography.bodyMedium,
                color = NegoTextSecondary,
            )
            Button(onClick = onRun, enabled = !running, modifier = Modifier.fillMaxWidth()) {
                if (running) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                } else {
                    Text(if (rounds.isEmpty()) "Sign ceiling & start Autopilot" else "Run Autopilot again")
                }
            }

            if (openMandate != null) {
                Text(
                    "🔏 Open mandate signed on-device · ceiling stays on this phone · " +
                        "sig ${openMandate.signatureBase64.take(12)}…",
                    color = NegoMint,
                    style = MaterialTheme.typography.labelMedium,
                )
            }

            rounds.forEach { r ->
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        "Round ${r.round}: bid ${formatCents(r.buyerBidCents)} → counter ${formatCents(r.sellerCounterCents)}",
                        color = NegoTextPrimary,
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        AgentLaneBadge(r.sellerLane)
                        Text("Seller: ${r.sellerMessage}", color = NegoGold, style = MaterialTheme.typography.bodyMedium)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        AgentLaneBadge(r.buyerLane)
                        val color = when (r.buyerKind) {
                            BuyerDecisionKind.ACCEPT -> NegoMint
                            BuyerDecisionKind.COUNTER -> NegoViolet
                            BuyerDecisionKind.WALK_AWAY -> NegoRose
                        }
                        Text("Buyer (${r.buyerKind}): ${r.buyerLine}", color = color, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }

            summary?.let {
                Text(it, color = NegoGold, style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

@Composable
private fun FulfillmentChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .background(if (selected) NegoViolet else NegoViolet.copy(alpha = 0.10f), RoundedCornerShape(20.dp))
            .then(Modifier.padding(0.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
    ) {
        Text(
            label,
            color = if (selected) Color.White else NegoViolet,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) androidx.compose.ui.text.font.FontWeight.Bold else androidx.compose.ui.text.font.FontWeight.Normal,
        )
    }
}

/**
 * Feature: the item price can be accepted and still fail at checkout once
 * delivery/pickup terms are added — this is where that full total is
 * re-checked against the buyer's signed limit, purely in Kotlin, and where
 * both sides' view of the final terms is shown to match what got signed.
 */
@Composable
private fun CheckoutVerificationCard(verification: com.nego.ai.ui.screens.CheckoutVerification, deliveryFeeCents: Int) {
    val chosen = verification.chosen
    val accentColor = if (chosen != null) NegoMint else NegoRose
    Card(
        colors = CardDefaults.cardColors(containerColor = NegoSurface),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
        shape = RoundedCornerShape(20.dp),
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Checkout total check", style = MaterialTheme.typography.titleLarge, color = NegoTextPrimary)
            Text(
                "Delivery/pickup terms aren't part of the negotiated price — this re-checks the " +
                    "full total against your signed limit before anything is sent to the seller.",
                style = MaterialTheme.typography.bodySmall,
                color = NegoTextSecondary,
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                AgentLaneBadge(verification.lane)
                Text(
                    if (chosen != null) "APPROVED" else "DECLINED",
                    color = accentColor,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                )
            }
            Text(verification.explanation, color = NegoTextPrimary, style = MaterialTheme.typography.bodyMedium)

            if (chosen != null) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(NegoMint.copy(alpha = 0.08f), RoundedCornerShape(14.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text("Final terms", style = MaterialTheme.typography.labelMedium, color = NegoTextMuted)
                    Text("${chosen.label} · total ${formatCents(chosen.totalCents)}", color = NegoTextPrimary, style = MaterialTheme.typography.bodyMedium)
                    Text(
                        if (verification.termsMatchVerified) "✓ Seller-side check: these exact terms match your signed mandate"
                        else "✗ Terms don't match the signed mandate — checkout blocked",
                        color = if (verification.termsMatchVerified) NegoMint else NegoRose,
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
        }
    }
}

@Composable
private fun SimulatedOfferCodeCard(code: String) {
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    Card(
        colors = CardDefaults.cardColors(containerColor = com.nego.ai.ui.theme.NegoGoldDim),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
        shape = RoundedCornerShape(16.dp),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                "Simulated seller offer",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                color = NegoTextPrimary,
            )
            Text(
                "ShopSide's real merchant page isn't deployed, so there's no live Deal Rescue " +
                    "offer to accept. This code stands in for one — copy it into Checkout setup's " +
                    "\"Seller offer ID\" field to complete the order as a simulated checkout.",
                style = MaterialTheme.typography.bodySmall,
                color = NegoTextSecondary,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
            ) {
                Text(
                    code,
                    color = NegoTextPrimary,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                androidx.compose.material3.IconButton(
                    onClick = { clipboard.setText(androidx.compose.ui.text.AnnotatedString(code)) },
                ) {
                    Icon(
                        Icons.Filled.ContentCopy,
                        contentDescription = "Copy offer code",
                        tint = NegoViolet,
                    )
                }
            }
        }
    }
}

@Composable
private fun MandateCard(signed: com.nego.ai.trust.SignedMandate, verified: Boolean) {
    Card(
        colors = CardDefaults.cardColors(containerColor = NegoSurface),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
        shape = RoundedCornerShape(20.dp),
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Icon(Icons.Filled.Lock, contentDescription = null, tint = NegoMint, modifier = Modifier.height(18.dp))
                Text("Signed Payment Mandate", style = MaterialTheme.typography.titleLarge, color = NegoTextPrimary)
            }
            Text(
                "Device-signed cap of ${formatCents(signed.mandate.maxAmountCents)} — inspired by the " +
                    "industry's own early-stage Agent Payments Protocol. Signed by this device's Keystore " +
                    "key, not the AI, so the model can draft but never authorize a payment.",
                style = MaterialTheme.typography.bodyMedium,
                color = NegoTextSecondary,
            )
            Text(
                if (verified) "✓ Signature verified locally" else "✗ Signature failed verification",
                color = if (verified) NegoMint else NegoRose,
                style = MaterialTheme.typography.labelMedium,
            )
            Text(
                "sig: ${signed.signatureBase64.take(24)}…",
                color = NegoTextMuted,
                style = MaterialTheme.typography.labelSmall,
            )
        }
    }
}

@Composable
private fun MediatorCard(busy: Boolean, outcome: com.nego.ai.ai.AgentOutcome?) {
    Card(
        colors = CardDefaults.cardColors(containerColor = NegoSurface),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
        shape = RoundedCornerShape(20.dp),
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Mediator Agent", style = MaterialTheme.typography.titleLarge, color = NegoTextPrimary)
            Text(
                "A third, independent agent — reasons only over the other two agents' public outputs.",
                style = MaterialTheme.typography.bodyMedium,
                color = NegoTextSecondary,
            )
            if (busy) {
                CircularProgressIndicator(modifier = Modifier.height(18.dp))
            } else if (outcome != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AgentLaneBadge(outcome.lane)
                }
                Text(outcome.text, color = NegoTextPrimary, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun DecisionResult(kind: BuyerDecisionKind, explanation: String, lane: com.nego.ai.ai.Lane) {
    val (color, label) = when (kind) {
        BuyerDecisionKind.ACCEPT -> NegoMint to "ACCEPT"
        BuyerDecisionKind.COUNTER -> NegoGold to "COUNTER"
        BuyerDecisionKind.WALK_AWAY -> NegoRose to "WALK AWAY"
    }
    Spacer(Modifier.height(4.dp))
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(color.copy(alpha = 0.10f), RoundedCornerShape(14.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            AgentLaneBadge(lane)
            Text(label, color = color, style = MaterialTheme.typography.titleMedium, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
        }
        Text(explanation, color = NegoTextPrimary, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun MoneyField(label: String, cents: Int, onChange: (Int) -> Unit) {
    OutlinedTextField(
        value = (cents / 100).toString(),
        onValueChange = { raw -> raw.toIntOrNull()?.let { onChange(it * 100) } },
        label = { Text(label, color = NegoTextMuted) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun PrivateMoneyField(label: String, cents: Int, onChange: (Int) -> Unit, allowVoice: Boolean = false) {
    OutlinedTextField(
        value = (cents / 100).toString(),
        onValueChange = { raw -> raw.toIntOrNull()?.let { onChange(it * 100) } },
        label = {
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.height(14.dp), tint = NegoTextMuted)
                Spacer(Modifier.height(0.dp))
                Text(" $label (private)", color = NegoTextMuted)
            }
        },
        trailingIcon = if (allowVoice) {
            { com.nego.ai.ui.components.VoiceAmountButton(onAmountCents = onChange, tint = NegoTextMuted) }
        } else null,
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
}

private fun formatCents(cents: Int): String = "$${cents / 100}.${(cents % 100).toString().padStart(2, '0')}"
