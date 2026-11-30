package com.nego.ai.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.nego.ai.ai.DealCoach
import com.nego.ai.data.DealMatch
import com.nego.ai.data.DealMatches
import com.nego.ai.data.DealOption
import com.nego.ai.data.DealRole
import com.nego.ai.data.LiveDeal
import com.nego.ai.data.MAX_LIVE_DEAL_CENTS
import com.nego.ai.data.fitsDealLimit
import com.nego.ai.ui.components.AiExplanationCard

@Composable
internal fun DealMatchDraft(deal: LiveDeal, working: Boolean, runAction: (suspend () -> Unit) -> Unit) {
    var expanded by remember(deal.code) { mutableStateOf(false) }
    var firstPrice by remember(deal.code) { mutableStateOf("") }
    var secondPrice by remember(deal.code) { mutableStateOf("") }
    var firstTerms by remember(deal.code) { mutableStateOf("") }
    var secondTerms by remember(deal.code) { mutableStateOf("") }
    val first = DealOption(dealAmount(firstPrice), firstTerms.trim())
    val second = DealOption(dealAmount(secondPrice), secondTerms.trim())

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Deal Match", style = MaterialTheme.typography.titleLarge)
            Text("Stuck on price? Try two different offers and see which one you both accept.")
            if (!expanded) {
                OutlinedButton(onClick = { expanded = true }, enabled = !working) { Text("Build two options") }
            } else {
                AiExplanationCard(
                    title = "Deal Coach",
                    detail = "Find two terms you can include in your offers.",
                    action = "Suggest trade-offs",
                    fallbackDisclosure = "the shared item name",
                    applySuggestion = {
                        val terms = it.text.lines()
                        firstTerms = terms.first()
                        secondTerms = terms.last()
                    },
                ) { DealCoach.suggestTradeOffs(deal.item) }
                DealMoneyField("Option A price in USD", firstPrice) { firstPrice = it }
                MatchTermsField("Option A terms", firstTerms) { firstTerms = it }
                DealMoneyField("Option B price in USD", secondPrice) { secondPrice = it }
                MatchTermsField("Option B terms", secondTerms) { secondTerms = it }
                Button(
                    onClick = { runAction { DealMatches.publish(deal, first, second) } },
                    enabled = !working && listOf(first, second).all {
                        it.priceCents in 1..MAX_LIVE_DEAL_CENTS && it.terms.isNotBlank()
                    } && !first.terms.equals(second.terms, ignoreCase = true),
                ) { Text("Share both options") }
                TextButton(onClick = { expanded = false }, enabled = !working) { Text("Close draft") }
            }
        }
    }
}

@Composable
internal fun DealMatchRound(
    deal: LiveDeal,
    role: DealRole,
    round: DealMatch,
    limit: String,
    onLimitChange: (String) -> Unit,
    working: Boolean,
    runAction: (suspend () -> Unit) -> Unit,
) {
    var selected by remember(deal.code) { mutableStateOf(emptySet<Int>()) }
    val limitCents = dealAmount(limit)
    val matched = round.matchedOption
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            when {
                round.closed -> {
                    Text("Deal Match ended", style = MaterialTheme.typography.titleMedium)
                    Text(if (round.result == -1) "There was no shared option. You can continue negotiating."
                        else "You can continue negotiating.")
                }
                round.agreed && matched != null -> {
                    Text("Deal Match confirmed", style = MaterialTheme.typography.titleLarge)
                    Text("${formatCentsCart(matched.priceCents)} · ${matched.terms}")
                    Text("Both sides confirmed these terms.")
                }
                matched != null -> {
                    Text("You found a match", style = MaterialTheme.typography.titleLarge)
                    Text("${formatCentsCart(matched.priceCents)} · ${matched.terms}")
                    if (round.confirmed(role)) {
                        Text("Waiting for the other person to confirm the terms.")
                    } else {
                        Text("Confirm these exact terms to finish the agreement.")
                        MatchLimitField(role, limit, onLimitChange)
                        Button(
                            onClick = { runAction { DealMatches.confirm(deal.code, role) } },
                            enabled = !working && fitsDealLimit(role, matched.priceCents, limitCents),
                        ) { Text("Confirm agreement") }
                    }
                    EndMatch(deal, working, runAction)
                }
                else -> {
                    Text("Deal Match", style = MaterialTheme.typography.titleLarge)
                    if (round.voted(role)) {
                        Text(if (round.buyerVoted && round.sellerVoted) "Both choices are in. Checking for a match…"
                            else "Your choices are in. Waiting for the other person.")
                        if (round.buyerVoted && round.sellerVoted) {
                            TextButton(onClick = { runAction { DealMatches.resolve(deal.code, role) } },
                                enabled = !working) { Text("Check for a match") }
                        }
                    } else {
                        Text("Select every option you’d accept. The other person only sees the shared result.")
                        MatchLimitField(role, limit) {
                            val newLimit = dealAmount(it)
                            selected = selected.filterTo(mutableSetOf()) { index ->
                                fitsDealLimit(role, round.options[index].priceCents, newLimit)
                            }
                            onLimitChange(it)
                        }
                        round.options.forEachIndexed { index, option ->
                            val allowed = fitsDealLimit(role, option.priceCents, limitCents)
                            val checked = index in selected
                            Row(
                                Modifier.fillMaxWidth().toggleable(
                                    value = checked,
                                    enabled = allowed && !working,
                                    role = Role.Checkbox,
                                    onValueChange = { selected = if (it) selected + index else selected - index },
                                ).padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Checkbox(checked = checked, onCheckedChange = null, enabled = allowed && !working)
                                Column {
                                    Text("Option ${'A' + index} · ${formatCentsCart(option.priceCents)}")
                                    Text(option.terms)
                                    if (limitCents > 0 && !allowed) Text("Outside your private limit")
                                }
                            }
                        }
                        Button(
                            onClick = { runAction { DealMatches.submit(deal.code, role, selected) } },
                            enabled = !working && selected.isNotEmpty(),
                        ) { Text("Submit private choices") }
                        TextButton(
                            onClick = { runAction { DealMatches.submit(deal.code, role, emptySet()) } },
                            enabled = !working,
                        ) { Text("Neither option works") }
                    }
                    EndMatch(deal, working, runAction)
                }
            }
        }
    }
}

@Composable
private fun MatchTermsField(label: String, value: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = { if (it.length <= 100) onChange(it) },
        label = { Text(label) },
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
    )
}

@Composable
private fun MatchLimitField(role: DealRole, limit: String, onChange: (String) -> Unit) {
    DealMoneyField(if (role == DealRole.BUYER) "Your maximum (private)" else "Your minimum (private)", limit, onChange)
}

@Composable
private fun EndMatch(deal: LiveDeal, working: Boolean, runAction: (suspend () -> Unit) -> Unit) {
    TextButton(onClick = { runAction { DealMatches.close(deal.code) } }, enabled = !working) {
        Text("End Deal Match")
    }
}
