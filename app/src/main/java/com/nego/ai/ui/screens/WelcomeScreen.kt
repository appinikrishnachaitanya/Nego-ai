package com.nego.ai.ui.screens

import android.app.Activity.RESULT_OK
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Handshake
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.common.api.ApiException
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.nego.ai.R
import com.nego.ai.data.NegoAuth
import com.nego.ai.ui.components.EntryHero
import com.nego.ai.ui.components.EntryHeroFeature
import com.nego.ai.ui.theme.NegoBorder
import com.nego.ai.ui.theme.NegoInk
import com.nego.ai.ui.theme.NegoRose
import com.nego.ai.ui.theme.NegoSurface
import com.nego.ai.ui.theme.NegoTextPrimary
import com.nego.ai.ui.theme.NegoTextSecondary
import com.nego.ai.ui.theme.NegoViolet
import com.nego.ai.ui.theme.NegoVioletGlow
import kotlinx.coroutines.launch

@Composable
fun WelcomeScreen(onBuy: () -> Unit, onSell: () -> Unit, onJoinPrivateDeal: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val auth = Firebase.auth
    var user by remember(auth) { mutableStateOf(auth.currentUser) }
    DisposableEffect(auth) {
        val listener = com.google.firebase.auth.FirebaseAuth.AuthStateListener { user = it.currentUser }
        auth.addAuthStateListener(listener)
        onDispose { auth.removeAuthStateListener(listener) }
    }
    val sellerSession = NegoAuth.isSellerSession(context, user)
    val canOpenSeller = user == null || sellerSession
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
                        signInError = null
                        signingIn = false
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

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(NegoInk)
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState()),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier.widthIn(max = 520.dp).fillMaxWidth()
                .padding(horizontal = 22.dp, vertical = 22.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(11.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier.size(38.dp)
                        .background(NegoViolet, RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Filled.Handshake, contentDescription = null, tint = Color.White)
                }
                Text("Nego", style = MaterialTheme.typography.headlineLarge, color = NegoTextPrimary)
            }

            EntryHero(
                title = "Find a price\nthat works.",
                detail = "Compare sellers and draft offers with AI that tries your phone first.",
            ) {
                EntryHeroFeature(
                    Icons.Filled.PhoneAndroid,
                    "Your limit stays on this phone",
                    "In a private deal, Nego shares only the terms you choose.",
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (!sellerSession) {
                    Button(
                        onClick = onBuy,
                        enabled = !signingIn,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                        shape = RoundedCornerShape(18.dp),
                    ) {
                        Icon(Icons.Filled.ShoppingBag, contentDescription = null, modifier = Modifier.size(20.dp))
                        Text(
                            "Continue as buyer",
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                        )
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (canOpenSeller) {
                        WelcomeAction(
                            if (sellerSession) "Open seller workspace" else "Sign in as seller",
                            Icons.Filled.Storefront, !signingIn, onSell, Modifier.weight(1f),
                        )
                    }
                    if (!sellerSession) {
                        WelcomeAction(
                            "Join a private deal", Icons.Filled.Lock, !signingIn, onJoinPrivateDeal,
                            Modifier.weight(1f),
                        )
                    }
                }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                val currentUser = user
                if (currentUser != null) {
                    Text(
                        currentUser.email?.let { "Signed in as $it" } ?: "Browsing as a guest",
                        color = NegoTextSecondary,
                        style = MaterialTheme.typography.bodySmall,
                    )
                    if (!canOpenSeller) {
                        Text("Sign out to use a seller account.",
                            color = NegoTextSecondary, style = MaterialTheme.typography.bodySmall)
                    }
                    TextButton(enabled = !signingIn, onClick = {
                        signingIn = true
                        scope.launch {
                            try {
                                NegoAuth.signOut(context)
                            } finally {
                                signingIn = false
                            }
                        }
                    }) { Text("Sign out") }
                } else {
                    Box(
                        modifier = Modifier.heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(50))
                            .clickable(enabled = !signingIn, role = Role.Button) {
                                signInError = null
                                signingIn = true
                                googleSignInLauncher.launch(NegoAuth.googleSignInClient(context).signInIntent)
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (signingIn) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                Text("Signing in with Google…", color = NegoTextSecondary)
                            }
                        } else {
                            Image(
                                painter = painterResource(R.drawable.google_sign_in_light),
                                contentDescription = "Sign in with Google",
                            )
                        }
                    }
                }
                signInError?.let {
                    Text(it, color = NegoRose, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
private fun WelcomeAction(
    label: String,
    icon: ImageVector,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.heightIn(min = 76.dp),
        shape = RoundedCornerShape(18.dp),
        color = NegoSurface,
        contentColor = NegoTextPrimary,
        border = BorderStroke(1.dp, NegoBorder),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier.size(32.dp)
                    .background(NegoVioletGlow, RoundedCornerShape(9.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(17.dp))
            }
            Text(label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
        }
    }
}
