package com.nego.ai.ui.screens

import android.app.Activity.RESULT_OK
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.common.api.ApiException
import com.nego.ai.data.NegoAuth
import com.nego.ai.ui.theme.NegoRose
import com.nego.ai.ui.theme.NegoTextPrimary
import com.nego.ai.ui.theme.NegoTextSecondary
import com.nego.ai.ui.theme.NegoViolet
import kotlinx.coroutines.launch

@Composable
fun WelcomeScreen(onContinue: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var signedInEmail by remember { mutableStateOf<String?>(null) }
    var signInError by remember { mutableStateOf<String?>(null) }
    var signingIn by remember { mutableStateOf(false) }

    val googleSignInLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode != RESULT_OK) {
            signingIn = false
            return@rememberLauncherForActivityResult
        }
        try {
            val task = GoogleSignIn.getSignedInAccountFromIntent(result.data)
            val account = task.getResult(ApiException::class.java)
            val idToken = account.idToken
            if (idToken == null) {
                signingIn = false
                signInError = "Google didn't return a sign-in token."
                return@rememberLauncherForActivityResult
            }
            scope.launch {
                runCatching { NegoAuth.signInWithGoogleIdToken(idToken) }
                    .onSuccess {
                        signingIn = false
                        signedInEmail = account.email
                        signInError = null
                    }
                    .onFailure {
                        signingIn = false
                        signInError = it.message ?: "Google sign-in failed."
                    }
            }
        } catch (e: ApiException) {
            signingIn = false
            signInError = "Google sign-in was cancelled or failed (code ${e.statusCode})."
        }
    }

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
            color = NegoTextPrimary,
        )
        Text(
            "\nThe agent that negotiates for you — without knowing your limit.",
            style = MaterialTheme.typography.headlineMedium,
            color = NegoTextPrimary,
        )
        Text(
            "\n• Your walk-away price never leaves this phone.\n" +
                "• You sign one ceiling; your agent can't spend a cent above it.\n" +
                "• Sellers get their own agent — so they let yours in.",
            style = MaterialTheme.typography.bodyLarge,
            color = NegoTextSecondary,
        )
        androidx.compose.foundation.layout.Spacer(Modifier.padding(12.dp))

        if (signedInEmail != null) {
            Text(
                "Signed in as $signedInEmail",
                color = NegoTextSecondary,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(bottom = 10.dp),
            )
        } else {
            OutlinedButton(
                enabled = !signingIn,
                onClick = {
                    signInError = null
                    signingIn = true
                    googleSignInLauncher.launch(NegoAuth.googleSignInClient(context).signInIntent)
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (signingIn) {
                    androidx.compose.material3.CircularProgressIndicator(
                        modifier = Modifier.padding(end = 8.dp).size(16.dp),
                        strokeWidth = 2.dp,
                    )
                }
                Text(if (signingIn) "Signing in with Google..." else "Sign in with Google")
            }
            signInError?.let {
                Text(it, color = NegoRose, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 6.dp))
            }
            androidx.compose.foundation.layout.Spacer(Modifier.padding(6.dp))
        }

        Button(onClick = onContinue, modifier = Modifier.fillMaxWidth()) {
            Text(if (signedInEmail != null) "Start negotiating" else "Continue as guest")
        }
    }
}
