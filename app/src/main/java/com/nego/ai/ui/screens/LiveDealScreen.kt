package com.nego.ai.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Handshake
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import com.nego.ai.ai.DealCoach
import com.nego.ai.ai.NegoAgents
import com.nego.ai.data.DealRole
import com.nego.ai.data.DealMatch
import com.nego.ai.data.DealMatches
import com.nego.ai.data.LiveDeal
import com.nego.ai.data.LiveDeals
import com.nego.ai.data.NegoAuth
import com.nego.ai.data.SavedDeals
import com.nego.ai.data.fitsDealLimit
import com.nego.ai.ui.components.AiExplanationCard
import com.nego.ai.ui.components.MarketActionRow
import com.nego.ai.ui.components.ShopHero
import com.nego.ai.ui.components.ShopTopBar
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private val dealMoneyPattern = Regex("[0-9]{0,6}(\\.[0-9]{0,2})?")

internal fun dealAmount(raw: String): Int = raw.toBigDecimalOrNull()?.movePointRight(2)?.toInt() ?: 0

@Composable
fun LiveDealScreen(
    onBack: () -> Unit,
    initialItem: String = "",
    listPriceCents: Int? = null,
    postToSellers: Boolean = false,
    initialDealCode: String = "",
    sellerMode: Boolean = false,
    onRequestSellerOffers: (() -> Unit)? = null,
) {
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    var code by rememberSaveable(initialDealCode) { mutableStateOf(initialDealCode) }
    var uid by remember { mutableStateOf(Firebase.auth.currentUser?.uid.orEmpty()) }
    var savedDeals by remember { mutableStateOf(SavedDeals.list(context, uid)) }
    var reconnect by remember { mutableStateOf(0) }
    var invite by remember { mutableStateOf("") }
    var item by remember { mutableStateOf(initialItem) }
    var offer by remember { mutableStateOf("") }
    var limit by remember { mutableStateOf("") }
    var deal by remember { mutableStateOf<LiveDeal?>(null) }
    var match by remember(code) { mutableStateOf<DealMatch?>(null) }
    var matchLoaded by remember(code) { mutableStateOf(false) }
    var matchIssue by remember(code) { mutableStateOf<String?>(null) }
    var working by remember { mutableStateOf(false) }
    var copied by remember { mutableStateOf(false) }
    var issue by remember { mutableStateOf<String?>(null) }
    var showMyOffers by rememberSaveable { mutableStateOf(false) }
    var inbox by remember { mutableStateOf<Result<List<LiveDeal>>?>(null) }
    var inboxRetry by remember { mutableStateOf(0) }
    val entryRole = if (sellerMode) DealRole.SELLER else DealRole.BUYER
    val visibleSavedDeals = savedDeals.filter { it.role == entryRole }

    LaunchedEffect(showMyOffers, inboxRetry, sellerMode) {
        if (!showMyOffers || sellerMode) return@LaunchedEffect
        inbox = null
        try {
            val buyer = NegoAuth.ensureSignedIn()
            LiveDeals.observeBuyerDeals(buyer.uid).collect { inbox = Result.success(it) }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            inbox = Result.failure(error)
        }
    }

    fun runAction(action: suspend () -> Unit) {
        if (working) return
        working = true
        issue = null
        scope.launch {
            try {
                action()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                issue = dealError(error)
            } finally {
                working = false
            }
        }
    }

    LaunchedEffect(code, reconnect) {
        if (code.isBlank()) return@LaunchedEffect
        try {
            uid = NegoAuth.ensureSignedIn().uid
            LiveDeals.observe(code).collect { incoming ->
                deal = incoming
                SavedDeals.save(context, uid, incoming)
                savedDeals = SavedDeals.list(context, uid)
                issue = null
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            issue = dealError(error)
        }
    }

    LaunchedEffect(uid, reconnect) {
        if (uid.isBlank() || code.isNotBlank() || postToSellers) return@LaunchedEffect
        savedDeals.filter { it.role == null }.forEach { saved ->
            try {
                SavedDeals.save(context, uid, LiveDeals.loadSaved(saved.code))
            } catch (_: FirebaseFirestoreException) {
                // Keep older records so they can be recovered after reconnecting.
            } catch (_: IllegalStateException) {
                // The saved room is no longer available.
            }
        }
        savedDeals = SavedDeals.list(context, uid)
    }

    val matchRole = deal?.takeIf { it.code == code && it.sellerUid.isNotEmpty() }?.roleOf(uid)
    LaunchedEffect(code, matchRole, reconnect) {
        if (matchRole == null) return@LaunchedEffect
        try {
            DealMatches.observe(code).collect {
                match = it
                matchLoaded = true
                matchIssue = null
            }
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            matchIssue = "Couldn’t load Deal Match. Reconnect to try again."
        }
    }
    val readyToMatch = match?.let { it.pending && it.buyerVoted && it.sellerVoted } == true
    LaunchedEffect(code, matchRole, readyToMatch, reconnect) {
        if (matchRole != null && readyToMatch) {
            try {
                DealMatches.resolve(code, matchRole)
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                matchIssue = "Couldn’t reveal the result. Tap Check for a match to retry."
            }
        }
    }

    fun closeDeal() {
        code = ""
        deal = null
        issue = null
        offer = ""
        limit = ""
        copied = false
    }

    BackHandler(enabled = code.isNotEmpty() && showMyOffers && initialDealCode.isBlank() && !working) {
        closeDeal()
    }

    Scaffold(topBar = { ShopTopBar("Live deal", onBack) }) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val current = deal
            val role = current?.roleOf(uid)
            if (code.isEmpty() && !sellerMode) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = !showMyOffers, onClick = { showMyOffers = false },
                        label = { Text(if (postToSellers) "Create request" else "Create deal") })
                    FilterChip(selected = showMyOffers, onClick = { showMyOffers = true },
                        label = { Text("My offers") })
                }
            }
            if (code.isEmpty() && showMyOffers && !sellerMode) {
                BuyerLiveOffers(inbox, onRetry = { inboxRetry++ }, onOpen = { code = it })
            } else if (code.isEmpty()) {
                if (postToSellers) {
                    ShopHero("Get offers from sellers", "Approved sellers can see your item and opening offer for 24 hours. Your maximum stays on this phone.", Icons.Filled.Handshake)
                } else if (sellerMode) {
                    ShopHero("Your selling deals", "Reopen a selling deal or join one with the buyer’s invite.", Icons.Filled.Handshake)
                } else {
                    ShopHero("Your buying deals", "Start a private deal with a seller or reopen a deal you started.", Icons.Filled.Handshake)
                    onRequestSellerOffers?.let {
                        OutlinedButton(onClick = it, enabled = !working) { Text("Request offers from sellers") }
                    }
                }
                if (!postToSellers && visibleSavedDeals.isNotEmpty()) {
                    Text("Saved deals on this device", style = MaterialTheme.typography.titleLarge)
                    visibleSavedDeals.forEach { saved ->
                        Card(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(12.dp)) {
                                Text(saved.item, style = MaterialTheme.typography.titleMedium)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    TextButton(onClick = { code = saved.code }, enabled = !working) { Text("Open deal") }
                                    TextButton(onClick = {
                                        SavedDeals.remove(context, uid, saved.code)
                                        savedDeals = SavedDeals.list(context, uid)
                                    }, enabled = !working) { Text("Remove from list") }
                                }
                            }
                        }
                    }
                    HorizontalDivider()
                }
                if (!sellerMode) {
                Text(if (postToSellers) "Your purchase request" else "Start a private deal", style = MaterialTheme.typography.titleLarge)
                OutlinedTextField(
                    value = item,
                    onValueChange = { if (it.length <= 80) item = it },
                    label = { Text("Item name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                listPriceCents?.let { Text("Listed price ${formatCentsCart(it)}") }
                DealMoneyField("Opening offer in USD", offer) { offer = it }
                DealMoneyField("Your maximum (private)", limit) { limit = it }
                val amount = dealAmount(offer)
                Button(
                    onClick = {
                        runAction {
                            code = LiveDeals.create(item.trim(), amount, directRequest = postToSellers)
                            offer = ""
                        }
                    },
                    enabled = !working && item.isNotBlank() && fitsDealLimit(DealRole.BUYER, amount, dealAmount(limit)),
                ) { Text(if (postToSellers) "Post request" else "Create deal") }
                } else {
                    Text("Join with an invite", style = MaterialTheme.typography.titleLarge)
                    OutlinedTextField(
                        value = invite,
                        onValueChange = { if (it.length <= 48) invite = it },
                        label = { Text("Invite code") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedButton(
                        onClick = { runAction { code = LiveDeals.join(invite) } },
                        enabled = invite.isNotBlank() && !working,
                    ) { Text("Join deal") }
                }
            } else if (current == null || role == null) {
                Text(if (issue == null) "Connecting to your deal…" else "Couldn’t open the deal.")
            } else {
                val who = if (current.offeredBy == DealRole.BUYER) "Buyer" else "Seller"
                val currentMatch = match
                val activeMatch = currentMatch?.takeUnless { it.closed }
                val agreed = current.accepted || activeMatch?.agreed == true
                val displayedAmount = activeMatch?.matchedOption?.priceCents ?: current.offerCents
                ShopHero(
                    formatCentsCart(displayedAmount),
                    when {
                        agreed -> "Agreed price · No payment taken"
                        activeMatch?.matchedOption != null -> "Matched offer · ${current.item}"
                        else -> "$who’s offer · ${current.item}"
                    },
                    Icons.Filled.Handshake,
                )
                Text("You’re the ${role.name.lowercase()}.", style = MaterialTheme.typography.titleMedium)
                when {
                    current.accepted -> Text("Both sides agreed to ${formatCentsCart(current.offerCents)} for ${current.item}.")
                    activeMatch != null -> DealMatchRound(current, role, activeMatch, limit, { limit = it }, working, ::runAction)
                    current.sellerUid.isEmpty() && current.directRequest -> {
                        Text("Posted to the seller board", style = MaterialTheme.typography.titleMedium)
                        Text("Open My offers in Live deals to check for a seller’s response.")
                    }
                    current.sellerUid.isEmpty() -> {
                        Card(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Invite a seller", style = MaterialTheme.typography.titleMedium)
                                Text("Share this code with your seller. It expires in 24 hours if unused.")
                                Text(code, style = MaterialTheme.typography.bodySmall)
                                OutlinedButton(onClick = {
                                    clipboard.setText(AnnotatedString(code))
                                    copied = true
                                }) { Text(if (copied) "Copied" else "Copy invite code") }
                            }
                        }
                        Text("Waiting for the seller to join.")
                    }
                    current.canRespond(role) -> {
                        val privateLimit = dealAmount(limit)
                        val counter = dealAmount(offer)
                        val fits = fitsDealLimit(role, current.offerCents, privateLimit)
                        DealMoneyField(if (role == DealRole.BUYER) "Your maximum (private)" else "Your minimum (private)", limit) {
                            limit = it
                        }
                        if (privateLimit > 0) {
                            Text(if (fits) "This offer fits your limit." else "This offer is outside your limit.")
                        }
                        Button(
                            onClick = { runAction { LiveDeals.respond(current, null) } },
                            enabled = fits && !working,
                        ) { Text("Accept ${formatCentsCart(current.offerCents)}") }
                        DealMoneyField("Counteroffer in USD", offer) { offer = it }
                        val counterFits = fitsDealLimit(role, counter, privateLimit)
                        OutlinedButton(
                            onClick = {
                                runAction {
                                    LiveDeals.respond(current, counter)
                                    offer = ""
                                }
                            },
                            enabled = counterFits && !working,
                        ) { Text("Send counteroffer") }
                        if (counterFits) {
                            key(current.revision, counter) {
                                AiExplanationCard(
                                    title = "Draft a message",
                                    detail = "Get a short message you can use to explain your counteroffer.",
                                    action = "Draft counteroffer",
                                    fallbackDisclosure = "the item name and the counteroffer you entered",
                                ) {
                                    NegoAgents.negotiationWriter(
                                        current.item, counter, "Present this counteroffer courteously",
                                        fromSeller = role == DealRole.SELLER,
                                    )
                                }
                            }
                        }
                    }
                    else -> Text("Waiting for the other person to respond.")
                }
                if (matchLoaded && current.sellerUid.isNotEmpty() && !current.accepted) {
                    when {
                        currentMatch == null -> DealMatchDraft(current, working, ::runAction)
                        currentMatch.closed -> DealMatchRound(current, role, currentMatch, limit, { limit = it }, working, ::runAction)
                    }
                }
                if (current.sellerUid.isNotEmpty() && (activeMatch == null || agreed)) {
                    key(current.code, agreed) {
                        AiExplanationCard(
                            title = "Deal Coach",
                            detail = if (agreed) {
                                "Get two item-specific questions to settle before the handoff."
                            } else {
                                "Get two item-specific questions that can help both sides agree."
                            } + " Your private limit stays on this phone.",
                            action = if (agreed) "Prepare for handoff" else "Find questions to ask",
                            fallbackDisclosure = "the item name and whether the price has been agreed",
                        ) { DealCoach.suggestQuestions(current.item, agreed) }
                    }
                }
            }
            if (code.isNotEmpty()) {
                if (issue != null || matchIssue != null) {
                    OutlinedButton(onClick = {
                        issue = null
                        reconnect++
                    }, enabled = !working) { Text("Reconnect") }
                }
                TextButton(
                    onClick = {
                        if (initialDealCode.isNotEmpty() || (postToSellers && !showMyOffers)) onBack()
                        else closeDeal()
                    },
                    enabled = !working,
                ) { Text("Back to deals") }
            }
            if (working) Text("Updating the deal…", style = MaterialTheme.typography.bodySmall)
            issue?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            matchIssue?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }
    }
}

@Composable
private fun BuyerLiveOffers(
    inbox: Result<List<LiveDeal>>?,
    onRetry: () -> Unit,
    onOpen: (String) -> Unit,
) {
    Text("Offers from sellers", style = MaterialTheme.typography.titleLarge)
    if (inbox == null) {
        LinearProgressIndicator(Modifier.fillMaxWidth())
        return
    }
    if (inbox.isFailure) {
        Text("Couldn’t load your seller offers.", color = MaterialTheme.colorScheme.error)
        OutlinedButton(onClick = onRetry) { Text("Try again") }
        return
    }
    val deals = inbox.getOrThrow()
    val responses = deals.filter { it.sellerUid.isNotBlank() }.sortedBy {
        when {
            it.accepted -> 2
            it.offeredBy == DealRole.SELLER -> 0
            else -> 1
        }
    }
    val requests = deals.filter { it.directRequest && it.sellerUid.isBlank() }
    if (responses.isEmpty()) Text("Seller replies to your requests and Live Deals will appear here.")
    responses.forEach { deal ->
        val status = when {
            deal.accepted -> "Agreed price"
            deal.offeredBy == DealRole.SELLER -> "Seller offer"
            else -> "Waiting for seller · your offer"
        }
        MarketActionRow(deal.item, "$status · ${formatCentsCart(deal.offerCents)}", Icons.Filled.Handshake,
            onClick = { onOpen(deal.code) })
    }
    if (requests.isNotEmpty()) Text("Requests waiting for a seller", style = MaterialTheme.typography.titleMedium)
    requests.forEach { deal ->
        MarketActionRow(deal.item, "Opening offer · ${formatCentsCart(deal.offerCents)}", Icons.Filled.Handshake,
            onClick = { onOpen(deal.code) })
    }
}

@Composable
internal fun DealMoneyField(label: String, value: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = { if (dealMoneyPattern.matches(it)) onChange(it) },
        label = { Text(label) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
}

private fun dealError(error: Exception): String =
    when {
        error is IllegalArgumentException -> error.message ?: "Check the invite code and try again."
        error is FirebaseFirestoreException && error.code == FirebaseFirestoreException.Code.PERMISSION_DENIED ->
            "This invite is unavailable or live deals haven’t been enabled."
        error is IllegalStateException -> error.message ?: "Review the latest offer."
        else -> "Couldn’t connect. Check your network and try again."
    }
