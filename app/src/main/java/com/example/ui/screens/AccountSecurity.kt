package com.example.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

internal fun isAuthenticatorCode(value: String) = value.length == 6 && value.all { it in '0'..'9' }

private fun securityError(e: Exception) = when (e) {
    is FirebaseAuthRecentLoginRequiredException -> "Por segurança, saia da conta e entre novamente antes de continuar."
    is FirebaseNetworkException -> "Sem conexão. Verifique a internet e tente novamente."
    is FirebaseTooManyRequestsException -> "Muitas tentativas. Aguarde antes de tentar de novo."
    is FirebaseAuthInvalidCredentialsException -> "Código inválido ou expirado. Confira a hora do celular e use um novo código."
    else -> "Não foi possível concluir a verificação. Entre novamente ou tente mais tarde."
}

@Composable
private fun SecurityDialog(title: String, busy: Boolean, message: String?, onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit) {
    Dialog(onDismissRequest = { if (!busy) onDismiss() },
        properties = DialogProperties(securePolicy = SecureFlagPolicy.SecureOn)) {
        Surface(shape = MaterialTheme.shapes.extraLarge) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(title, style = MaterialTheme.typography.titleLarge)
                content()
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (message != null) Text(message, style = MaterialTheme.typography.bodyMedium)
                TextButton(onClick = onDismiss, enabled = !busy) { Text("Fechar") }
            }
        }
    }
}

@Composable
internal fun AuthenticatorCode(busy: Boolean, submit: (String) -> Unit) {
    // Never put a code or enrollment secret in saved instance state.
    var code by remember { mutableStateOf("") }
    OutlinedTextField(value = code, onValueChange = { input ->
        code = input.filter { it in '0'..'9' }.take(6)
    }, label = { Text("Código de 6 dígitos") }, singleLine = true, enabled = !busy,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword))
    Button(onClick = { submit(code); code = "" }, enabled = !busy && isAuthenticatorCode(code)) {
        Text("Verificar código")
    }
}

@Composable
internal fun SecondFactorDialog(resolver: MultiFactorResolver, onDismiss: () -> Unit, onSuccess: () -> Unit) {
    val scope = rememberCoroutineScope()
    val factors = remember(resolver) { resolver.hints.filter { it.factorId == TotpMultiFactorGenerator.FACTOR_ID } }
    var selected by remember(resolver) { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    SecurityDialog("Verificação em duas etapas", busy, error, onDismiss) {
        if (factors.isEmpty()) {
            Text("Esta conta exige outro método de verificação. Use um dispositivo compatível.")
        } else {
            Text("Digite o código atual do seu aplicativo autenticador.")
            if (factors.size > 1) factors.forEachIndexed { i, info ->
                TextButton(onClick = { selected = i }, enabled = !busy && selected != i) {
                    Text(info.displayName ?: "Autenticador ${i + 1}")
                }
            }
            key(selected) {
                AuthenticatorCode(busy) { code ->
                    busy = true
                    error = null
                    scope.launch {
                        try {
                            val assertion = TotpMultiFactorGenerator.getAssertionForSignIn(factors[selected].uid, code)
                            resolver.resolveSignIn(assertion).await()
                            onSuccess()
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            error = securityError(e)
                        } finally {
                            busy = false
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun AccountSecurityDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val user = if (FirebaseApp.getApps(context).isEmpty()) null else FirebaseAuth.getInstance().currentUser
    if (user == null) {
        SecurityDialog("Segurança da conta", false, null, onDismiss) {
            Text("Entre com sua conta Google para gerenciar a verificação em duas etapas.")
        }
        return
    }
    key(user.uid) { SecuritySettings(user, onDismiss) }
}

@Composable
private fun SecuritySettings(user: FirebaseUser, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    var verified by remember { mutableStateOf(user.isEmailVerified) }
    var factors by remember { mutableStateOf(user.multiFactor.enrolledFactors.toList()) }
    var secret by remember { mutableStateOf<TotpSecret?>(null) }
    var removal by remember { mutableStateOf<MultiFactorInfo?>(null) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var cooldown by remember { mutableIntStateOf(0) }
    LaunchedEffect(cooldown) {
        if (cooldown > 0) { delay(1000); cooldown-- }
    }
    fun runAction(action: suspend () -> Unit) {
        if (busy) return
        busy = true
        message = null
        scope.launch {
            try {
                check(FirebaseAuth.getInstance().currentUser?.uid == user.uid)
                action()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                message = securityError(e)
            } finally {
                busy = false
            }
        }
    }
    SecurityDialog("Segurança da conta", busy, message, onDismiss) {
        val email = user.email
        val pending = secret
        val remove = removal
        val enrolled = factors.filter { it.factorId == TotpMultiFactorGenerator.FACTOR_ID }
        if (email != null) Text(email)
        when {
            email.isNullOrBlank() -> Text("É necessário ter um e-mail associado à conta.")
            !verified -> {
                Text("Confirme seu e-mail antes de configurar o autenticador.")
                Button(enabled = !busy && cooldown == 0, onClick = {
                    runAction {
                        user.reload().await()
                        verified = user.isEmailVerified
                        if (!verified) {
                            FirebaseAuth.getInstance().setLanguageCode("pt-BR")
                            user.sendEmailVerification().await()
                            cooldown = 60
                            message = "Link enviado. Abra o e-mail e depois toque em Já confirmei."
                        }
                    }
                }) { Text(if (cooldown == 0) "Enviar link de confirmação" else "Reenviar em ${cooldown}s") }
                TextButton(enabled = !busy, onClick = {
                    runAction {
                        user.reload().await()
                        verified = user.isEmailVerified
                        if (verified) user.getIdToken(true).await() else message = "A confirmação ainda está pendente."
                    }
                }) { Text("Já confirmei") }
            }
            remove != null -> {
                Text("Remover este autenticador? Ele deixará de proteger os próximos logins.")
                Button(enabled = !busy, onClick = {
                    runAction {
                        user.multiFactor.unenroll(remove.uid).await()
                        factors = user.multiFactor.enrolledFactors.toList()
                        removal = null
                        message = "Autenticador removido."
                    }
                }) { Text("Confirmar remoção") }
                TextButton(enabled = !busy, onClick = { removal = null }) { Text("Cancelar") }
            }
            pending != null -> {
                Text("Adicione Mimo ao Google Authenticator ou a outro autenticador de confiança. Guarde a chave em local seguro para recuperar o acesso.")
                Text(pending.sharedSecretKey, style = MaterialTheme.typography.bodyLarge)
                Text("Depois, digite o código gerado pelo autenticador.")
                AuthenticatorCode(busy) { code ->
                    runAction {
                        val assertion = TotpMultiFactorGenerator.getAssertionForEnrollment(pending, code)
                        user.multiFactor.enroll(assertion, "Mimo").await()
                        factors = user.multiFactor.enrolledFactors.toList()
                        secret = null
                        message = "Autenticador confirmado."
                    }
                }
            }
            enrolled.isNotEmpty() -> {
                Text("E-mail confirmado. Verificação em duas etapas ativa.")
                enrolled.forEach { info ->
                    TextButton(enabled = !busy, onClick = { removal = info }) {
                        Text("Remover ${info.displayName ?: "autenticador"}")
                    }
                }
            }
            else -> {
                Text("E-mail confirmado. Adicione uma segunda etapa ao login com um aplicativo autenticador.")
                Button(enabled = !busy, onClick = {
                    runAction {
                        val session = user.multiFactor.session.await()
                        secret = TotpMultiFactorGenerator.generateSecret(session).await()
                    }
                }) { Text("Configurar autenticador") }
            }
        }
    }
}
