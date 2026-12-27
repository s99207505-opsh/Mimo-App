package com.example.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.repository.MemoryItem
import com.example.ui.components.IosToggleSwitch
import com.example.ui.theme.ErrorSoftRed
import com.example.ui.theme.MimoTextMuted
import com.example.ui.theme.MimoTextPrimary
import com.example.ui.theme.MimoTextSecondary

private val MemBg = Color(0xFF0B0C0E)
private val MemCard = Color(0xFF17171A)

@Composable
fun MemoryManagerSubPage(
    memories: List<MemoryItem>,
    memoryEnabled: Boolean,
    referenceChatHistory: Boolean,
    onToggleMemory: (Boolean) -> Unit,
    onToggleReferenceHistory: (Boolean) -> Unit,
    onAddMemory: (fact: String, category: String) -> Unit,
    onDeleteMemory: (id: String) -> Unit,
    onClearMemories: () -> Unit,
    onBack: () -> Unit
) {
    var draftFact by remember { mutableStateOf("") }
    var search by remember { mutableStateOf("") }

    val filtered = remember(memories, search) {
        val q = search.trim().lowercase()
        if (q.isEmpty()) memories else memories.filter {
            it.fact.lowercase().contains(q) || it.category.lowercase().contains(q)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MemBg)
            .testTag("settings_memory_subpage"),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 620.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 110.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp, bottom = 14.dp)
            ) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("settings_subpage_back")) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Voltar", tint = MimoTextPrimary)
                }
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "Memória do Mimo",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold, fontSize = 18.sp),
                    color = MimoTextPrimary,
                    modifier = Modifier.weight(1f)
                )
                if (memories.isNotEmpty()) {
                    TextButton(onClick = onClearMemories) {
                        Text("Limpar tudo", color = ErrorSoftRed)
                    }
                }
            }

            Surface(shape = RoundedCornerShape(22.dp), color = MemCard, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Memória persistente", color = MimoTextPrimary, fontWeight = FontWeight.Medium)
                            Text(
                                "Permite que o Mimo lembre preferências, projetos e contexto entre conversas.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MimoTextSecondary
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        IosToggleSwitch(
                            checked = memoryEnabled,
                            onCheckedChange = onToggleMemory,
                            modifier = Modifier.testTag("memory_enabled_switch")
                        )
                    }
                    HorizontalDivider(color = Color.White.copy(alpha = 0.06f))
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Referenciar histórico de chats", color = MimoTextPrimary, fontWeight = FontWeight.Medium)
                            Text(
                                "Usa resumos recentes de conversas anteriores para respostas mais relevantes.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MimoTextSecondary
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        IosToggleSwitch(
                            checked = referenceChatHistory,
                            onCheckedChange = onToggleReferenceHistory,
                            modifier = Modifier.testTag("reference_history_switch")
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Manual memory entry
            Surface(shape = RoundedCornerShape(22.dp), color = MemCard, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Adicionar memória manualmente", color = MimoTextPrimary, fontWeight = FontWeight.SemiBold)
                    OutlinedTextField(
                        value = draftFact,
                        onValueChange = { draftFact = it },
                        placeholder = { Text("Ex: Prefiro código em Kotlin com Jetpack Compose", color = MimoTextMuted) },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = MimoTextPrimary,
                            unfocusedTextColor = MimoTextPrimary,
                            focusedBorderColor = Color.White,
                            unfocusedBorderColor = Color.White.copy(alpha = 0.14f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("memory_add_input")
                    )
                    Button(
                        onClick = {
                            if (draftFact.isNotBlank()) {
                                onAddMemory(draftFact.trim(), "preferencia")
                                draftFact = ""
                            }
                        },
                        enabled = draftFact.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.testTag("memory_add_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Salvar memória", fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            if (memories.isNotEmpty()) {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    singleLine = true,
                    placeholder = { Text("Filtrar memórias salvas...", color = MimoTextMuted) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = MimoTextPrimary,
                        unfocusedTextColor = MimoTextPrimary,
                        focusedBorderColor = Color.White.copy(alpha = 0.4f),
                        unfocusedBorderColor = Color.White.copy(alpha = 0.12f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(12.dp))
            }

            if (filtered.isEmpty()) {
                Surface(shape = RoundedCornerShape(20.dp), color = MemCard, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = if (memories.isEmpty()) {
                            "Nenhuma memória salva ainda. Diga \"lembre que...\" no chat ou adicione acima."
                        } else {
                            "Nenhuma memória encontrada para \"$search\"."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MimoTextSecondary,
                        modifier = Modifier.padding(18.dp)
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    filtered.forEach { item ->
                        Surface(shape = RoundedCornerShape(18.dp), color = MemCard, modifier = Modifier.fillMaxWidth()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(item.fact, color = MimoTextPrimary, style = MaterialTheme.typography.bodyMedium)
                                    Spacer(modifier = Modifier.height(3.dp))
                                    Text(
                                        text = "${item.category} · ${if (item.source == "auto") "aprendida no chat" else "manual"}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MimoTextMuted
                                    )
                                }
                                IconButton(onClick = { onDeleteMemory(item.id) }) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remover memória", tint = MimoTextSecondary)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
