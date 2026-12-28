package com.relay.assistant.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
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
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(RelayColors.Background)
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("Relay", style = MaterialTheme.typography.headlineMedium, color = RelayColors.Indigo)
        Spacer(Modifier.height(8.dp))
        Text(
            "Sign in with Google to save your calls, instructions, and receive live background alerts.",
            style = MaterialTheme.typography.bodyMedium
        )
        Spacer(Modifier.height(28.dp))

        if (errorMsg != null) {
            Text(errorMsg!!, color = RelayColors.Danger, style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(12.dp))
        }

        Button(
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
                        errorMsg = e.localizedMessage ?: "Google sign-in failed"
                    }
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
            shape = RoundedCornerShape(26.dp),
            colors = ButtonDefaults.buttonColors(containerColor = RelayColors.Indigo)
        ) {
            Text(if (loading) "Signing in…" else "Sign in with Google", fontWeight = FontWeight.SemiBold)
        }

        Spacer(Modifier.height(12.dp))
        OutlinedButton(
            enabled = !loading,
            onClick = onContinueDemo,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            shape = RoundedCornerShape(24.dp)
        ) {
            Text("Continue in Demo Mode")
        }
    }
}
