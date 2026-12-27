package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.repository.CreditBalance
import com.example.data.repository.MimoServer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull

@Composable
internal fun CreditsPage(onBack: () -> Unit, loadBalance: (suspend () -> CreditBalance)? = null) {
    val context = LocalContext.current
    val server = remember(context) { MimoServer(context) }
    var balance by remember { mutableStateOf<CreditBalance?>(null) }
    var refreshing by remember { mutableStateOf(true) }
    var failed by remember { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }
    LaunchedEffect(attempt) {
        refreshing = true
        failed = false
        try {
            val latest = withTimeoutOrNull(15000) { loadBalance?.invoke() ?: server.balance() }
            if (latest == null) failed = true else balance = latest
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            failed = true
        } finally { refreshing = false }
    }
    val accent = Color(0xFF79E1C8)
    val muted = Color(0xFFB4BAC4)
    val current = balance
    val card = Color(0xFF17171A)
    val shape = RoundedCornerShape(22.dp)
    Column(Modifier.fillMaxSize().background(Color(0xFF0B0C0E)).testTag("credits_page")) {
        Row(Modifier.fillMaxWidth().padding(horizontal=6.dp, vertical=6.dp),
            verticalAlignment=Alignment.CenterVertically) {
            IconButton(onClick=onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack,"Voltar",tint=Color.White)
            }
            Box(Modifier.weight(1f),contentAlignment=Alignment.Center) {
                Text("Acesso e créditos",color=Color.White,style=MaterialTheme.typography.titleMedium)
            }
            IconButton(enabled=!refreshing,onClick={ attempt++ }) {
                Icon(Icons.Rounded.Refresh,"Atualizar saldo",tint=if (refreshing) muted else Color.White)
            }
        }
        Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState())
            .padding(horizontal=16.dp).padding(bottom=116.dp),
            verticalArrangement=Arrangement.spacedBy(14.dp)) {
            Surface(shape=shape,color=card,contentColor=Color.White,modifier=Modifier.fillMaxWidth()) {
                Column(Modifier.padding(20.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
                    Text("Mimo · Gemini",color=accent,style=MaterialTheme.typography.labelLarge)
                    if (current!=null) {
                        Text("${current.remaining} de 20 créditos",style=MaterialTheme.typography.headlineSmall,
                            fontWeight=FontWeight.SemiBold)
                        LinearProgressIndicator(progress={ (current.remaining/20f).coerceIn(0f,1f) },
                            color=accent,trackColor=Color(0xFF323438),modifier=Modifier.fillMaxWidth())
                        Text(current.renewal(),color=muted)
                        Text("Imagens restantes: ${current.images} de 1")
                        if (current.sharedRemaining<current.remaining || current.sharedImages<current.images) {
                            Text("Cota compartilhada disponível: ${current.sharedRemaining} créditos e ${current.sharedImages} imagem(ns).",color=muted)
                        }
                    }
                    if (refreshing) Text("Consultando saldo…",color=muted)
                    if (failed) {
                        Text(if (current==null) "Não foi possível carregar o saldo." else "Saldo desatualizado. Confira sua conexão.")
                        OutlinedButton(onClick={ attempt++ }) { Text("Tentar novamente") }
                    }
                }
            }
            Text("CUSTO POR PEDIDO",color=muted,modifier=Modifier.padding(start=10.dp),
                style=MaterialTheme.typography.labelMedium)
            Surface(shape=shape,color=card,contentColor=Color.White,modifier=Modifier.fillMaxWidth()) {
                Column(Modifier.padding(horizontal=18.dp)) {
                    listOf("Flash" to 1,"Pro" to 2,"Thinking" to 3,"Imagem" to 10).forEachIndexed { index,(label,cost) ->
                        if (index>0) HorizontalDivider(color=Color.White.copy(alpha=0.08f))
                        Row(Modifier.fillMaxWidth().padding(vertical=15.dp),horizontalArrangement=Arrangement.SpaceBetween) {
                            Text(label)
                            Text(if (cost==1) "1 crédito" else "$cost créditos",color=muted)
                        }
                    }
                }
            }
            Text("O saldo desta instalação renova 24 horas após o primeiro uso. Sair da conta mantém a contagem.",
                color=muted,style=MaterialTheme.typography.bodyMedium)
            Text("O Mimo compartilha até 40 créditos e 2 imagens em 24 horas. As chaves em Minhas APIs usam a cota do provedor escolhido.",
                color=muted,style=MaterialTheme.typography.bodyMedium)
        }
    }
}
