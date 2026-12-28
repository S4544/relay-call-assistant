package com.relay.assistant.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import com.relay.assistant.ui.components.RelayLogoBadge
import com.relay.assistant.ui.theme.RelayColors
import kotlinx.coroutines.launch

private const val WEB_CLIENT_ID = "158694693260-e4sfo1fv1dhn3glc189sufmcrekgk032.apps.googleusercontent.com"

@Composable
fun SignInScreen(
    onSignedIn: () -> Unit,
    onContinueDemo: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var tab by remember { mutableIntStateOf(0) } // 0 = Register, 1 = Sign In
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var infoMsg by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(RelayColors.Background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        RelayLogoBadge(size = 64.dp)
        Spacer(Modifier.height(12.dp))
        Text("Relay Shield", style = MaterialTheme.typography.headlineMedium, color = RelayColors.Indigo)
        Spacer(Modifier.height(4.dp))
        Text(
            "Protect yourself & family from Digital Arrest, KYC & OTP scams",
            style = MaterialTheme.typography.bodyMedium
        )
        Spacer(Modifier.height(20.dp))

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = RelayColors.Surface)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                TabRow(selectedTabIndex = tab) {
                    Tab(selected = tab == 0, onClick = { tab = 0; errorMsg = null }, text = { Text("Create account") })
                    Tab(selected = tab == 1, onClick = { tab = 1; errorMsg = null }, text = { Text("Sign in") })
                }

                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it },
                    label = { Text("Email address") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Password (6+ characters)") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth()
                )

                if (errorMsg != null) {
                    Text(errorMsg!!, color = RelayColors.Danger, style = MaterialTheme.typography.bodyMedium)
                }
                if (infoMsg != null) {
                    Text(infoMsg!!, color = RelayColors.MintDark, style = MaterialTheme.typography.bodyMedium)
                }

                Button(
                    enabled = !loading,
                    onClick = {
                        val cleanEmail = email.trim()
                        if (cleanEmail.isBlank() || password.length < 6) {
                            errorMsg = "Enter a valid email and a password of at least 6 characters."
                            return@Button
                        }
                        loading = true
                        errorMsg = null
                        infoMsg = null
                        val auth = FirebaseAuth.getInstance()
                        if (tab == 0) {
                            auth.createUserWithEmailAndPassword(cleanEmail, password)
                                .addOnSuccessListener { res ->
                                    res.user?.sendEmailVerification()
                                    loading = false
                                    onSignedIn()
                                }
                                .addOnFailureListener { e ->
                                    loading = false
                                    errorMsg = e.localizedMessage ?: "Registration failed"
                                }
                        } else {
                            auth.signInWithEmailAndPassword(cleanEmail, password)
                                .addOnSuccessListener {
                                    loading = false
                                    onSignedIn()
                                }
                                .addOnFailureListener { e ->
                                    loading = false
                                    errorMsg = e.localizedMessage ?: "Sign-in failed"
                                }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                    shape = RoundedCornerShape(25.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = RelayColors.Indigo)
                ) {
                    Text(
                        if (loading) "Please wait…" else if (tab == 0) "Register with Email" else "Sign in with Email",
                        fontWeight = FontWeight.SemiBold
                    )
                }

                if (tab == 1) {
                    TextButton(
                        onClick = {
                            val cleanEmail = email.trim()
                            if (cleanEmail.isBlank()) {
                                errorMsg = "Enter your email first to reset password."
                            } else {
                                FirebaseAuth.getInstance().sendPasswordResetEmail(cleanEmail)
                                    .addOnSuccessListener { infoMsg = "Password reset email sent to $cleanEmail" }
                                    .addOnFailureListener { e -> errorMsg = e.localizedMessage }
                            }
                        },
                        modifier = Modifier.align(Alignment.End)
                    ) {
                        Text("Forgot password?")
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            HorizontalDivider(modifier = Modifier.weight(1f))
            Text("  OR  ", style = MaterialTheme.typography.labelMedium, color = RelayColors.Muted)
            HorizontalDivider(modifier = Modifier.weight(1f))
        }
        Spacer(Modifier.height(16.dp))

        OutlinedButton(
            enabled = !loading,
            onClick = {
                loading = true
                errorMsg = null
                scope.launch {
                    try {
                        val cm = CredentialManager.create(context)
                        val googleIdOption = GetGoogleIdOption.Builder()
                            .setFilterByAuthorizedAccounts(false)
                            .setServerClientId(WEB_CLIENT_ID)
                            .setAutoSelectEnabled(false)
                            .build()
                        val req = GetCredentialRequest.Builder()
                            .addCredentialOption(googleIdOption)
                            .build()
                        val result = cm.getCredential(context, req)
                        val googleCred = GoogleIdTokenCredential.createFrom(result.credential.data)
                        val firebaseCred = GoogleAuthProvider.getCredential(googleCred.idToken, null)
                        FirebaseAuth.getInstance()
                            .signInWithCredential(firebaseCred)
                            .addOnSuccessListener {
                                loading = false
                                onSignedIn()
                            }
                            .addOnFailureListener { e ->
                                loading = false
                                errorMsg = e.localizedMessage ?: "Firebase sign-in failed"
                            }
                    } catch (e: Exception) {
                        loading = false
                        errorMsg = e.localizedMessage ?: "Google sign-in unavailable; use Email above."
                    }
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            shape = RoundedCornerShape(24.dp)
        ) {
            Text("Sign in with Google", fontWeight = FontWeight.SemiBold)
        }

        Spacer(Modifier.height(8.dp))
        TextButton(enabled = !loading, onClick = onContinueDemo) {
            Text("Skip for now")
        }
    }
}
