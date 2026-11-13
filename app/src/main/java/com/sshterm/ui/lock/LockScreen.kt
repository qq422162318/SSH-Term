package com.sshterm.ui.lock

import android.content.Context
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.GppMaybe
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.sshterm.ui.components.ConduitBackdrop
import com.sshterm.ui.components.ConduitWordmark
import com.sshterm.ui.theme.Palette

@Composable
fun LockScreen(
    onOpenAppearance: () -> Unit = {},
) {
    val context = LocalContext.current
    val status = AppLockController.status
    val message = AppLockController.message
    val checking = status == AppLockStatus.checking
    val unavailable = status == AppLockStatus.unavailable

    val prompt = remember {
        buildPrompt(context)
    }

    // Mirror Conduit: trigger unlock once the page is shown.
    LaunchedEffect(Unit) {
        if (status == AppLockStatus.locked) {
            if (canAuthenticate(context)) {
                AppLockController.begin()
                prompt.authenticate(promptInfo())
            } else {
                AppLockController.onUnavailable()
            }
        }
    }

    ConduitBackdrop {
        Column(
            Modifier.fillMaxSize().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            LockHero(checking = checking, unavailable = unavailable)
            Spacer(Modifier.size(32.dp))
            ConduitWordmark(size = 36.dp)
            Spacer(Modifier.size(14.dp))
            Text(
                message ?: "Private SSH workspaces, protected locally.",
                textAlign = TextAlign.Center,
                color = if (unavailable) Palette.danger else Palette.muted,
                style = MaterialTheme.typography.bodyMedium,
            )
            Spacer(Modifier.size(32.dp))
            Button(
                onClick = {
                    if (canAuthenticate(context)) {
                        AppLockController.begin()
                        prompt.authenticate(promptInfo())
                    } else {
                        AppLockController.onUnavailable()
                    }
                },
                enabled = !checking,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Palette.accent,
                    contentColor = Palette.canvas,
                ),
            ) {
                if (checking) {
                    CircularProgressIndicator(
                        color = Palette.canvas,
                        strokeWidth = 2.4.dp,
                        modifier = Modifier.size(18.dp),
                    )
                } else {
                    Icon(Icons.Rounded.LockOpen, null, modifier = Modifier.size(18.dp))
                }
                Spacer(Modifier.size(8.dp))
                Text(if (unavailable) "Retry" else "Unlock")
            }
            if (unavailable) {
                Spacer(Modifier.size(10.dp))
                OutlinedButton(
                    onClick = { AppLockController.continueWithoutAuth() },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Continue without auth")
                }
            }
        }
    }
}

@Composable
private fun LockHero(checking: Boolean, unavailable: Boolean) {
    val ring = if (unavailable) Palette.danger else Palette.accent
    val icon = when {
        unavailable -> Icons.Rounded.GppMaybe
        checking -> Icons.Rounded.HourglassTop
        else -> Icons.Rounded.Fingerprint
    }
    Box(Modifier.size(140.dp), contentAlignment = Alignment.Center) {
        // Sweep ring
        Box(
            Modifier
                .size(140.dp)
                .background(
                    Brush.sweepGradient(
                        listOf(
                            ring.copy(alpha = 0f),
                            ring.copy(alpha = 0.7f),
                            ring.copy(alpha = 0f),
                        ),
                    ),
                    CircleShape,
                ),
        )
        // Inner disc
        Box(
            Modifier
                .size(124.dp)
                .background(Palette.panel, CircleShape)
                .border(1.dp, Palette.hairline, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, null, tint = ring, modifier = Modifier.size(56.dp))
        }
    }
}

private fun canAuthenticate(context: Context): Boolean {
    val bm = BiometricManager.from(context)
    return bm.canAuthenticate(
        BiometricManager.Authenticators.BIOMETRIC_STRONG or
            BiometricManager.Authenticators.DEVICE_CREDENTIAL,
    ) == BiometricManager.BIOMETRIC_SUCCESS
}

private fun promptInfo(): BiometricPrompt.PromptInfo =
    BiometricPrompt.PromptInfo.Builder()
        .setTitle("Unlock sshterm")
        .setSubtitle("Authenticate to access saved SSH machines.")
        .setAllowedAuthenticators(
            BiometricManager.Authenticators.BIOMETRIC_STRONG or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL,
        )
        .build()

private fun buildPrompt(context: Context): BiometricPrompt {
    val activity = context as? FragmentActivity
        ?: error("LockScreen requires a FragmentActivity host")
    val executor = ContextCompat.getMainExecutor(activity)
    return BiometricPrompt(activity, executor, object : BiometricPrompt.AuthenticationCallback() {
        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
            AppLockController.onSuccess()
        }

        override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
            AppLockController.onCancelled(errString.toString())
        }

        override fun onAuthenticationFailed() {
            // Stay locked; the user can retry.
        }
    })
}
