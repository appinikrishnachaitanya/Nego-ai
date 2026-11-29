package com.nego.ai.ui.components

import android.app.Activity.RESULT_OK
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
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
import com.nego.ai.ui.theme.NegoTextSecondary
import com.nego.ai.ui.theme.NegoViolet
import kotlinx.coroutines.launch

/**
 * The small branded identity touch every top bar carries. Tapping it opens
 * this device's account status — guest or Google — and offers the same
 * sign-in flow as the Welcome screen, so account access isn't stranded on
 * one screen only.
 */
@Composable
fun BuyerAvatar(modifier: Modifier = Modifier, initials: String = "B") {
    var showDialog by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val user = Firebase.auth.currentUser

    val googleSignInLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode != RESULT_OK) return@rememberLauncherForActivityResult
        val task = GoogleSignIn.getSignedInAccountFromIntent(result.data)
        try {
            val account = task.getResult(ApiException::class.java)
            val idToken = account.idToken
            if (idToken == null) {
                error = "Google didn't return a sign-in token."
                return@rememberLauncherForActivityResult
            }
            scope.launch {
                runCatching { NegoAuth.signInWithGoogleIdToken(idToken) }
                    .onSuccess { showDialog = false }
                    .onFailure { error = it.message ?: "Google sign-in failed." }
            }
        } catch (e: ApiException) {
            error = "Google sign-in was cancelled or failed."
        }
    }

    Box(
        modifier = modifier
            .padding(end = 4.dp)
            .size(36.dp)
            .clickable { showDialog = true }
            .background(NegoViolet, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(initials, color = Color.White, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
    }

    if (showDialog) {
        AlertDialog(
            onDismissRequest = { showDialog = false },
            title = { Text(if (user?.isAnonymous == false) "Your account" else "Browsing as a guest") },
            text = {
                Text(
                    when {
                        user?.isAnonymous == false -> "Signed in as ${user.email ?: user.displayName ?: "your Google account"}."
                        else -> "Your orders stay on this device. Sign in with Google to keep them tied to your account."
                    } + (error?.let { "\n\n$it" } ?: ""),
                    color = NegoTextSecondary,
                )
            },
            confirmButton = {
                if (user?.isAnonymous != false) {
                    Button(onClick = { googleSignInLauncher.launch(NegoAuth.googleSignInClient(context).signInIntent) }) {
                        Text("Sign in with Google")
                    }
                } else {
                    TextButton(onClick = { showDialog = false }) { Text("Done") }
                }
            },
            dismissButton = {
                TextButton(onClick = { showDialog = false }) { Text("Close", color = NegoRose) }
            },
        )
    }
}
