package com.nego.ai.ui.components

import android.app.Activity.RESULT_OK
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.common.api.ApiException
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.nego.ai.data.NegoAuth
import com.nego.ai.ui.theme.NegoRose
import com.nego.ai.ui.theme.NegoTextMuted
import com.nego.ai.ui.theme.NegoTextSecondary
import com.nego.ai.ui.theme.NegoViolet
import kotlinx.coroutines.launch

/**
 * The small branded identity touch every top bar carries. Tapping it opens
 * this device's account status — guest or Google — with sign-in, display
 * name editing, and sign-out, so account access isn't stranded on one
 * screen only.
 */
@Composable
fun BuyerAvatar(modifier: Modifier = Modifier, onSignedOut: () -> Unit = {}) {
    var showDialog by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var signingIn by remember { mutableStateOf(false) }
    var editingName by remember { mutableStateOf(false) }
    var nameDraft by remember { mutableStateOf("") }
    var refreshKey by remember { mutableStateOf(0) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val user = Firebase.auth.currentUser
    // Recomputed each time refreshKey changes, so sign-out/name edits are reflected immediately.
    @Suppress("UNUSED_EXPRESSION") refreshKey
    val initials = (user?.displayName?.takeIf { it.isNotBlank() } ?: user?.email)
        ?.trim()?.firstOrNull()?.uppercaseChar()?.toString() ?: "G"

    val googleSignInLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode != RESULT_OK) {
            signingIn = false
            return@rememberLauncherForActivityResult
        }
        val task = GoogleSignIn.getSignedInAccountFromIntent(result.data)
        try {
            val account = task.getResult(ApiException::class.java)
            val idToken = account.idToken
            if (idToken == null) {
                signingIn = false
                error = "Google didn't return a sign-in token."
                return@rememberLauncherForActivityResult
            }
            scope.launch {
                runCatching { NegoAuth.signInWithGoogleIdToken(idToken) }
                    .onSuccess {
                        signingIn = false
                        error = null
                        refreshKey++
                    }
                    .onFailure {
                        signingIn = false
                        error = it.message ?: "Google sign-in failed."
                    }
            }
        } catch (e: ApiException) {
            signingIn = false
            error = "Google sign-in was cancelled or failed."
        }
    }

    Box(
        modifier = modifier
            .padding(end = 4.dp)
            .size(36.dp)
            .clickable { showDialog = true; editingName = false }
            .background(NegoViolet, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(initials, color = Color.White, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
    }

    if (showDialog) {
        AlertDialog(
            onDismissRequest = { showDialog = false },
            title = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(if (user?.isAnonymous == false) "Your account" else "Browsing as a guest")
                    IconButton(onClick = { showDialog = false }, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Filled.Close, contentDescription = "Close", tint = NegoTextSecondary)
                    }
                }
            },
            text = {
                Column {
                    Text(
                        when {
                            user?.isAnonymous == false -> "Signed in as ${user.email ?: user.displayName ?: "your Google account"}."
                            else -> "Your orders stay on this device. Sign in with Google to keep them tied to your account."
                        },
                        color = NegoTextSecondary,
                    )
                    user?.displayName?.let {
                        Text("Name: $it", color = NegoTextSecondary, modifier = Modifier.padding(top = 6.dp))
                    }
                    if (editingName) {
                        OutlinedTextField(
                            value = nameDraft,
                            onValueChange = { nameDraft = it },
                            placeholder = { Text("Your name", color = NegoTextMuted) },
                            singleLine = true,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                    error?.let { Text(it, color = NegoRose, modifier = Modifier.padding(top = 8.dp)) }
                    if (signingIn) {
                        Row(modifier = Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Text(" Signing in with Google...", color = NegoTextSecondary, modifier = Modifier.padding(start = 8.dp))
                        }
                    }
                }
            },
            confirmButton = {
                when {
                    editingName -> Button(onClick = {
                        scope.launch {
                            runCatching { NegoAuth.updateDisplayName(nameDraft) }
                            editingName = false
                            refreshKey++
                        }
                    }) { Text("Save") }
                    user?.isAnonymous == false -> {}
                    else -> Button(
                        enabled = !signingIn,
                        onClick = {
                            error = null
                            signingIn = true
                            googleSignInLauncher.launch(NegoAuth.googleSignInClient(context).signInIntent)
                        },
                    ) { Text(if (signingIn) "Signing in..." else "Sign in with Google") }
                }
            },
            dismissButton = {
                Row {
                    if (!editingName) {
                        TextButton(onClick = { nameDraft = user?.displayName.orEmpty(); editingName = true }) {
                            Text("Edit name", color = NegoViolet)
                        }
                    }
                    if (user?.isAnonymous == false) {
                        TextButton(onClick = {
                            scope.launch {
                                NegoAuth.signOut(context)
                                showDialog = false
                                onSignedOut()
                            }
                        }) { Text("Sign out", color = NegoRose) }
                    }
                }
            },
        )
    }
}
