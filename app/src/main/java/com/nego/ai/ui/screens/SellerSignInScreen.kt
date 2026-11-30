package com.nego.ai.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AlternateEmail
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Handshake
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.auth
import com.nego.ai.data.SellerRequests
import com.nego.ai.ui.components.EntryHero
import com.nego.ai.ui.components.EntryHeroFeature
import com.nego.ai.ui.components.MarketPanel
import com.nego.ai.ui.components.ShopTopBar
import com.nego.ai.ui.theme.NegoInk
import com.nego.ai.ui.theme.NegoTextSecondary
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

@Composable
internal fun SellerSignInScreen(onBack: () -> Unit, onApproved: () -> Unit) {
    val scope = rememberCoroutineScope()
    val currentUser = Firebase.auth.currentUser?.takeUnless { it.isAnonymous }
    var email by remember { mutableStateOf(currentUser?.email.orEmpty()) }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }

    fun runAction(action: suspend () -> Unit) {
        if (busy) return
        busy = true
        message = null
        scope.launch {
            try {
                action()
            } catch (error: CancellationException) {
                throw error
            } catch (_: FirebaseAuthException) {
                message = "Couldn’t sign in. Check your email and password."
            } catch (_: Exception) {
                message = "Couldn’t reach Firebase. Check your connection and try again."
            } finally {
                busy = false
            }
        }
    }

    suspend fun checkApproval() {
        if (SellerRequests.isApprovedSeller()) onApproved()
        else message = "This account hasn’t been approved for the Seller Board."
    }

    Scaffold(
        topBar = { ShopTopBar("Seller sign-in", onBack) },
        containerColor = NegoInk,
    ) { padding ->
        Box(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()),
            contentAlignment = Alignment.TopCenter,
        ) {
            SellerSignInContent(
                modifier = Modifier.widthIn(max = 520.dp).fillMaxWidth()
                    .padding(horizontal = 22.dp, vertical = 10.dp),
            ) {
                MarketPanel(Modifier.fillMaxWidth()) {
                    Text("Access your store", style = MaterialTheme.typography.titleLarge)
                    Text("Use your approved seller account.", color = NegoTextSecondary, style = MaterialTheme.typography.bodyMedium)
                    val fieldShape = RoundedCornerShape(14.dp)
                    OutlinedTextField(
                        email, { email = it }, label = { Text("Email") }, enabled = !busy,
                        leadingIcon = { Icon(Icons.Filled.AlternateEmail, contentDescription = null) },
                        singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        modifier = Modifier.fillMaxWidth(), shape = fieldShape,
                    )
                    OutlinedTextField(
                        password, { password = it }, label = { Text("Password") }, enabled = !busy,
                        leadingIcon = { Icon(Icons.Filled.Lock, contentDescription = null) },
                        trailingIcon = {
                            IconButton(onClick = { showPassword = !showPassword }, enabled = !busy) {
                                Icon(if (showPassword) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                    contentDescription = if (showPassword) "Hide password" else "Show password")
                            }
                        },
                        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(), singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth(), shape = fieldShape,
                    )
                    Button(
                        enabled = email.isNotBlank() && password.isNotBlank() && !busy,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                        shape = RoundedCornerShape(16.dp),
                        onClick = {
                            val entered = password
                            password = ""
                            showPassword = false
                            runAction {
                                Firebase.auth.signInWithEmailAndPassword(email.trim(), entered).await()
                                checkApproval()
                            }
                        },
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(if (busy) "Checking account…" else "Sign in")
                            Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null)
                        }
                    }
                    if (currentUser != null) {
                        TextButton(onClick = { runAction { checkApproval() } }, enabled = !busy) {
                            Text("Use my signed-in account")
                        }
                    }
                    TextButton(
                        enabled = email.isNotBlank() && !busy,
                        onClick = {
                            runAction {
                                Firebase.auth.sendPasswordResetEmail(email.trim()).await()
                                message = "If this email can reset its password, Firebase will send a link."
                            }
                        },
                    ) { Text("Reset password") }
                    message?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                }
            }
        }
    }
}

@Composable
private fun SellerSignInContent(modifier: Modifier, form: @Composable () -> Unit) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        EntryHero(title = "List faster.\nSell your way.") {
            EntryHeroFeature(
                Icons.Filled.AutoAwesome,
                "Draft listings with AI",
                "Turn notes, files, or speech into product drafts. Nego tries on-device AI first.",
            )
            EntryHeroFeature(
                Icons.Filled.Handshake,
                "Handle offers on your terms",
                "Review offers yourself, or let Auto confirm ones that meet your price and available stock.",
            )
        }
        form()
    }
}
