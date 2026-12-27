package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.cloud.CloudProvider
import com.example.cloud.CloudSuiteConfig
import com.example.cloud.CloudSuiteKeysStore
import com.example.cloud.MimoAgentOrchestrator
import com.example.cloud.MimoModelCatalog
import com.example.cloud.ModelRoutingEngine
import com.example.cloud.ProviderHealthStatus
import com.example.data.model.AssistantMode
import com.example.ui.theme.MimoTextMuted
import com.example.ui.theme.MimoTextPrimary
import com.example.ui.theme.MimoTextSecondary
import kotlinx.coroutines.launch

private val CloudBg = Color(0xFF0B0C0E)
private val CloudCard = Color(0xFF17171A)
private val CloudGreen = Color(0xFF47E5B0)
private val CloudRed = Color(0xFFFF6B7A)

@Composable
fun CloudSuiteSettingsSubPage(
    onBack: () -> Unit,
    initialConfig: CloudSuiteConfig? = null,
    onSaveConfig: ((CloudSuiteConfig) -> Unit)? = null,
    onRunHealthCheck: (suspend (CloudSuiteConfig) -> List<ProviderHealthStatus>)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val store = remember(context) { CloudSuiteKeysStore(context) }
    var draft by remember(initialConfig) { mutableStateOf(initialConfig ?: store.load()) }
    var testing by remember { mutableStateOf(false) }
    var healthResults by remember { mutableStateOf<Map<CloudProvider, ProviderHealthStatus>>(emptyMap()) }
    var statusBanner by remember { mutableStateOf<String?>(null) }
    var revealedProvider by remember { mutableStateOf<CloudProvider?>(null) }

    fun persistDraft(next: CloudSuiteConfig) {
        draft = next
        if (onSaveConfig != null) onSaveConfig(next) else store.save(next)
        statusBanner = "Configurações de nuvem salvas com criptografia AES-256."
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(CloudBg)
            .testTag("settings_cloud_apis_subpage"),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 620.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 112.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp, bottom = 14.dp)
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("settings_subpage_back")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Voltar", tint = MimoTextPrimary)
                }
                Spacer(modifier = Modifier.width(4.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Cloud & APIs (6 provedores)",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold, fontSize = 18.sp),
                        color = MimoTextPrimary
                    )
                    Text(
                        text = "${draft.configuredCount()}/${CloudProvider.entries.size} chaves ativas · AES-256 local",
                        style = MaterialTheme.typography.labelSmall,
                        color = MimoTextSecondary
                    )
                }
            }

            // Action bar: Test all APIs + Save
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Button(
                    onClick = { persistDraft(draft) },
                    colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("cloud_save_keys_button")
                ) {
                    Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Salvar chaves", fontWeight = FontWeight.SemiBold)
                }
                OutlinedButton(
                    onClick = {
                        if (testing) return@OutlinedButton
                        testing = true
                        statusBanner = null
                        scope.launch {
                            val list = if (onRunHealthCheck != null) {
                                onRunHealthCheck(draft)
                            } else {
                                MimoAgentOrchestrator().testAllConnections(draft)
                            }
                            healthResults = list.associateBy { it.provider }
                            val okCount = list.count { it.ok }
                            statusBanner = "Diagnóstico concluído: $okCount/${list.count { it.configured }} APIs responderam OK."
                            testing = false
                        }
                    },
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("cloud_test_all_button")
                ) {
                    if (testing) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = CloudGreen)
                    } else {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = CloudGreen, modifier = Modifier.size(18.dp))
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Testar todas", color = MimoTextPrimary)
                }
            }

            if (statusBanner != null) {
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = CloudGreen.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, CloudGreen.copy(alpha = 0.3f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = statusBanner.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = CloudGreen,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            // Routing Engine Selector
            Text(
                text = "MOTOR DOS 3 MODELOS (FLASH / PRO / THINKING)",
                style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 0.6.sp),
                color = MimoTextSecondary,
                modifier = Modifier.padding(start = 6.dp, bottom = 8.dp)
            )
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = CloudCard,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(vertical = 6.dp)) {
                    ModelRoutingEngine.entries.forEachIndexed { idx, engine ->
                        if (idx > 0) {
                            HorizontalDivider(color = Color.White.copy(alpha = 0.06f), modifier = Modifier.padding(horizontal = 16.dp))
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { persistDraft(draft.copy(routingEngine = engine)) }
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                                .testTag("cloud_engine_${engine.id}")
                        ) {
                            RadioButton(
                                selected = draft.routingEngine == engine,
                                onClick = { persistDraft(draft.copy(routingEngine = engine)) }
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(engine.label, color = MimoTextPrimary, fontWeight = FontWeight.Medium)
                                Text(engine.description, style = MaterialTheme.typography.bodySmall, color = MimoTextSecondary)
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // 3-Model Mapping Card
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = CloudCard,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Cloud, contentDescription = null, tint = CloudGreen, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Roteamento por descrição do modelo", color = MimoTextPrimary, fontWeight = FontWeight.SemiBold)
                    }
                    AssistantMode.primaryModels.forEach { mode ->
                        val profile = MimoModelCatalog.profileFor(mode)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color.White.copy(alpha = 0.04f), RoundedCornerShape(14.dp))
                                .padding(12.dp)
                        ) {
                            Text("${mode.label} — ${mode.shortDescription}", color = MimoTextPrimary, style = MaterialTheme.typography.labelLarge)
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = "Gemini: ${profile.geminiCandidates.take(2).joinToString(" → ")}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MimoTextSecondary
                            )
                            Text(
                                text = "NVIDIA NIM: ${profile.nimCandidates.take(2).joinToString(" → ")}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MimoTextSecondary
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            Text(
                text = "CHAVES DE API EM NUVEM",
                style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 0.6.sp),
                color = MimoTextSecondary,
                modifier = Modifier.padding(start = 6.dp, bottom = 8.dp)
            )

            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                CloudProvider.entries.forEach { provider ->
                    val currentValue = draft.keyFor(provider)
                    val health = healthResults[provider]
                    val isRevealed = revealedProvider == provider

                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = CloudCard,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("cloud_provider_card_${provider.id}")
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(9.dp)
                                        .background(
                                            when {
                                                health != null && health.ok -> CloudGreen
                                                health != null && !health.ok -> CloudRed
                                                currentValue.isNotBlank() -> CloudGreen.copy(alpha = 0.8f)
                                                else -> MimoTextMuted
                                            },
                                            CircleShape
                                        )
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(provider.displayName, color = MimoTextPrimary, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                                Text(
                                    text = if (currentValue.isNotBlank()) "Ativa" else "Vazia",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (currentValue.isNotBlank()) CloudGreen else MimoTextMuted
                                )
                            }
                            Text(provider.roleLabel, style = MaterialTheme.typography.bodySmall, color = MimoTextSecondary)

                            OutlinedTextField(
                                value = currentValue,
                                onValueChange = { draft = draft.withKey(provider, it) },
                                singleLine = true,
                                placeholder = { Text("Cole a chave de ${provider.displayName}", color = MimoTextMuted) },
                                visualTransformation = if (isRevealed) VisualTransformation.None else PasswordVisualTransformation(),
                                trailingIcon = {
                                    IconButton(onClick = { revealedProvider = if (isRevealed) null else provider }) {
                                        Icon(
                                            imageVector = if (isRevealed) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                            contentDescription = "Mostrar/ocultar chave",
                                            tint = MimoTextSecondary
                                        )
                                    }
                                },
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = MimoTextPrimary,
                                    unfocusedTextColor = MimoTextPrimary,
                                    focusedBorderColor = CloudGreen,
                                    unfocusedBorderColor = Color.White.copy(alpha = 0.14f)
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("cloud_key_input_${provider.id}")
                            )

                            if (health != null) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = if (health.ok) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                                        contentDescription = null,
                                        tint = if (health.ok) CloudGreen else CloudRed,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = health.detail,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (health.ok) CloudGreen else CloudRed
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
