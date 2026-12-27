package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.auth.MultiFactorResolver
import androidx.credentials.CredentialManager
import com.example.R
import com.example.core.attemptAutoSignIn
import com.example.core.onGoogleSignInClicked
import com.example.ui.components.MimoBrandLogo
import com.example.ui.theme.ErrorSoftRed
import com.example.ui.theme.MimoCardSurface
import com.example.ui.theme.MimoTextMuted
import com.example.ui.theme.MimoTextPrimary
import com.example.ui.theme.MimoTextSecondary

private val AuthMatteSurface = Color(0xFF141416)
private val AuthDarkPillSurface = Color(0xFF1C1C1F)

@Composable
fun AuthScreen(
    onAuthSuccess: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    var challenge by remember { mutableStateOf<MultiFactorResolver?>(null) }
    challenge?.let { resolver ->
        SecondFactorDialog(resolver, onDismiss = { challenge = null }, onSuccess = {
            challenge = null
            onAuthSuccess()
        })
    }

    var isLoading by remember { mutableStateOf(false) }
    var isCheckingSession by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var showLegalDialog by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        attemptAutoSignIn(
            context = context,
            credentialManager = credentialManager,
            onAuthSuccess = {
                isCheckingSession = false
                onAuthSuccess()
            },
            onSecondFactor = {
                isCheckingSession = false
                challenge = it
            },
            onUnauthenticated = {
                isCheckingSession = false
            },
            scope = scope
        )
    }

    fun triggerGoogleSignIn() {
        errorMessage = null
        isLoading = true
        onGoogleSignInClicked(
            context = context,
            credentialManager = credentialManager,
            onAuthSuccess = {
                isLoading = false
                onAuthSuccess()
            },
            onSecondFactor = {
                isLoading = false
                challenge = it
            },
            onAuthError = { msg ->
                isLoading = false
                errorMessage = msg
            },
            scope = scope,
            onAuthCancelled = {
                isLoading = false
            },
            forceAccountPicker = false
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(AuthMatteSurface)
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 520.dp)
                .padding(horizontal = 24.dp, vertical = 18.dp)
        ) {
            // Centered Mimo brand emblem + bold app title (ChatGPT-inspired minimalist layout matching IMG_4588)
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                MimoBrandLogo(
                    size = 76.dp,
                    modifier = Modifier.testTag("mimo_brand_logo")
                )

                Spacer(modifier = Modifier.height(18.dp))

                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.headlineLarge.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 32.sp,
                        letterSpacing = (-0.5).sp
                    ),
                    color = MimoTextPrimary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.testTag("auth_brand_title")
                )
            }

            // Bottom pill button stack matching IMG_4588
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp)
            ) {
                if (errorMessage != null) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0x2EF87171),
                        border = BorderStroke(1.dp, ErrorSoftRed.copy(alpha = 0.4f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 14.dp)
                    ) {
                        Text(
                            text = errorMessage!!,
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color(0xFFFECACA),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                        )
                    }
                }

                // Primary solid white pill button with official 4-color Google "G"
                Button(
                    onClick = { triggerGoogleSignIn() },
                    enabled = !isLoading,
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.White,
                        contentColor = Color(0xFF0E0E10),
                        disabledContainerColor = Color.White.copy(alpha = 0.72f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("google_sign_in_button")
                ) {
                    if (isLoading || isCheckingSession) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            color = Color(0xFF0E0E10),
                            strokeWidth = 2.4.dp
                        )
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            GoogleGLogoIcon(size = 19.dp)
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = stringResource(R.string.sign_in_google),
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 15.5.sp
                                ),
                                color = Color(0xFF0E0E10)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                // Subtle legal links footer
                Text(
                    text = stringResource(R.string.sign_in_legal_prefix),
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp),
                    color = MimoTextMuted,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(2.dp))
                Row(
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.terms_of_service),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 11.5.sp,
                            textDecoration = TextDecoration.Underline
                        ),
                        color = MimoTextSecondary,
                        modifier = Modifier.clickable { showLegalDialog = "terms" }
                    )
                    Text(
                        text = "  •  ",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp),
                        color = MimoTextMuted
                    )
                    Text(
                        text = stringResource(R.string.privacy_policy),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 11.5.sp,
                            textDecoration = TextDecoration.Underline
                        ),
                        color = MimoTextSecondary,
                        modifier = Modifier.clickable { showLegalDialog = "privacy" }
                    )
                }
            }
        }
    }

    if (showLegalDialog != null) {
        val isTerms = showLegalDialog == "terms"
        AlertDialog(
            onDismissRequest = { showLegalDialog = null },
            containerColor = MimoCardSurface,
            titleContentColor = MimoTextPrimary,
            textContentColor = MimoTextSecondary,
            title = {
                Text(
                    text = if (isTerms) stringResource(R.string.terms_of_service)
                    else stringResource(R.string.privacy_policy)
                )
            },
            text = {
                Text(
                    text = if (isTerms) {
                        "Ao utilizar o Mimo, você concorda em usar o assistente de IA de maneira responsável. As respostas são geradas automaticamente e podem precisar de verificação para decisões críticas."
                    } else {
                        "Suas conversas e preferências são associadas exclusivamente à sua conta Google e armazenadas de forma segura no Cloud Firestore com regras de acesso privadas. Você pode excluir seu histórico a qualquer momento em Configurações."
                    },
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                TextButton(onClick = { showLegalDialog = null }) {
                    Text("Entendi", color = Color.White)
                }
            }
        )
    }
}

/**
 * Clean vector Google "G" mark (official 4-color palette or monochrome white).
 */
@Composable
fun GoogleGLogoIcon(
    size: Dp = 20.dp,
    monochromeTint: Color? = null,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(size)) {
        val strokeWidth = this.size.minDimension * 0.21f
        val inset = strokeWidth / 2f
        val arcSize = Size(this.size.width - strokeWidth, this.size.height - strokeWidth)
        val topLeft = Offset(inset, inset)
        val style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)

        val blue = monochromeTint ?: Color(0xFF4285F4)
        val red = monochromeTint ?: Color(0xFFEA4335)
        val yellow = monochromeTint ?: Color(0xFFFBBC05)
        val green = monochromeTint ?: Color(0xFF34A853)

        // Top red arc
        drawArc(
            color = red,
            startAngle = 215f,
            sweepAngle = 105f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = style
        )
        // Left yellow arc
        drawArc(
            color = yellow,
            startAngle = 135f,
            sweepAngle = 82f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = style
        )
        // Bottom green arc
        drawArc(
            color = green,
            startAngle = 35f,
            sweepAngle = 102f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = style
        )
        // Right blue arc
        drawArc(
            color = blue,
            startAngle = -10f,
            sweepAngle = 48f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = style
        )
        // Horizontal blue crossbar
        val midY = this.size.height / 2f
        drawLine(
            color = blue,
            start = Offset(this.size.width * 0.50f, midY),
            end = Offset(this.size.width - inset * 0.1f, midY),
            strokeWidth = strokeWidth * 0.92f,
            cap = StrokeCap.Butt
        )
    }
}
