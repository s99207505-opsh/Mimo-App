package com.example.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import com.example.data.repository.*
import kotlinx.coroutines.*

@Composable
internal fun PersonalApiDialog(close: () -> Unit) {
    val context = LocalContext.current
    val store = remember(context) { PersonalApis(context.applicationContext) }
    val scope = rememberCoroutineScope()
    var state by remember { mutableStateOf<ApiState?>(null) }
    var editing by remember { mutableStateOf<ApiSlot?>(null) }
    var removing by remember { mutableStateOf<ApiSlot?>(null) }
    var busy by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf("") }
    fun save(next: ApiState) {
        if (busy) return
        busy = true
        scope.launch {
            try {
                withContext(Dispatchers.IO) { store.write(next) }
                state = next
                notice = ""
                editing = null
                removing = null
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { notice = "Não foi possível salvar no celular." }
            finally { busy = false }
        }
    }
    LaunchedEffect(store) {
        try { state = withContext(Dispatchers.IO) { store.read() } }
        catch (e: CancellationException) { throw e }
        catch (_: Exception) { notice = "Não foi possível abrir as chaves deste perfil." }
    }
    fun back() {
        if (busy) return
        if (editing == null) close() else { editing = null; notice = "" }
    }
    key(editing) {
        Dialog(onDismissRequest = { back() }, properties = DialogProperties(securePolicy = SecureFlagPolicy.SecureOn)) {
            Surface(shape = MaterialTheme.shapes.extraLarge) {
                val slot = editing
                val current = state

                Column(Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState()).padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(slot?.title ?: "Minhas APIs", style = MaterialTheme.typography.titleLarge)
                    if (current != null && slot != null) {
                        ApiEditor(slot, current.saved[slot], busy) { save(current.save(slot,it)) }
                    } else if (current != null) {
                        Text("Escolha uma API por categoria. A opção Mimo usa os créditos compartilhados.",style=MaterialTheme.typography.bodyMedium)
                        if (store.guest) Text("Na prévia, qualquer pessoa neste perfil local pode usar as APIs salvas.",style=MaterialTheme.typography.bodySmall)
                        for (image in listOf(false,true)) {
                            HorizontalDivider()
                            Text(if (image) "Imagem" else "Texto",style=MaterialTheme.typography.titleMedium)
                            Row(verticalAlignment=Alignment.CenterVertically) {
                                RadioButton(current.selected(image)==null,enabled=!busy,
                                    onClick={ save(current.select(image,null)) })
                                Text("Mimo · Gemini")
                            }
                            ApiSlot.values().filter { it.image==image }.forEach { item ->
                                val api = current.saved[item]
                                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                                    RadioButton(item in current.active, enabled=api!=null && !busy,
                                        onClick={ save(current.select(image,item)) })
                                    Column(Modifier.weight(1f)) {
                                        Text(item.title,style=MaterialTheme.typography.labelLarge)
                                        Text(api?.toString() ?: "Livre",maxLines=2,overflow=TextOverflow.Ellipsis,
                                            style=MaterialTheme.typography.bodySmall)
                                    }
                                    TextButton(enabled=!busy,onClick={ removing=null; editing=item }) {
                                        Text(if (api==null) "Adicionar" else "Editar")
                                    }
                                }
                                if (api!=null) {
                                    if (removing==item) {
                                        Text("Remover ${item.title}? Se estiver ativa, voltará ao Mimo.")
                                        Row {
                                            TextButton(onClick={ removing=null }) { Text("Cancelar") }
                                            TextButton(enabled=!busy,onClick={ save(current.remove(item)) }) { Text("Remover") }
                                        }
                                    } else TextButton(enabled=!busy,onClick={ removing=item }) { Text("Remover ${item.title}") }
                                }
                            }
                        }
                    }
                    if (busy || (state==null && notice.isBlank())) LinearProgressIndicator(Modifier.fillMaxWidth())
                    if (notice.isNotBlank()) Text(notice,color=MaterialTheme.colorScheme.error)
                    TextButton(enabled=!busy,onClick={ back() }) { Text(if (slot==null) "Fechar" else "Voltar") }
                }
            }
        }
    }
}

@Composable
internal fun ApiEditor(slot: ApiSlot, previous: PersonalApi?, saving: Boolean, save: (PersonalApi)->Unit) {
    var provider by remember { mutableStateOf(previous?.provider ?: AiProvider.GEMINI) }
    var secret by remember { mutableStateOf("") }
    var models by remember { mutableStateOf(emptyList<String>()) }
    var model by remember { mutableStateOf(previous?.model.orEmpty()) }
    var query by remember { mutableStateOf("") }
    var checking by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val busy = checking || saving
    val keep = previous != null && previous.provider==provider && secret.isEmpty()
    val candidate = if (keep) previous.key else secret.trim()
    Text("A chave fica criptografada neste celular. O pedido vai direto ao provedor escolhido, que pode cobrar pelo uso.",
        style=MaterialTheme.typography.bodyMedium)
    var expanded by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(enabled=!busy,onClick={ expanded=true }) { Text(provider.title+"  ▾") }
        DropdownMenu(expanded=expanded,onDismissRequest={ expanded=false }) {
            AiProvider.values().filter { !slot.image || it.images }.forEach { option ->
                DropdownMenuItem(text={ Text(option.title) },onClick={
                    if (provider!=option) {
                        provider=option; secret=""; models=emptyList(); model=""; query=""; error=""
                    }
                    expanded=false
                })
            }
        }
    }
    Text(provider.base,style=MaterialTheme.typography.bodySmall)
    OutlinedTextField(value=secret,onValueChange={ secret=it.trim(); models=emptyList(); error="" },
        modifier=Modifier.fillMaxWidth(),enabled=!busy,singleLine=true,
        label={ Text(if (keep) "Chave salva · substituir" else "Chave da API") },
        keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Password),
        visualTransformation=PasswordVisualTransformation())
    Button(enabled=!busy && candidate.isNotEmpty(),onClick={
        checking=true
        error=""
        scope.launch {
            try {
                models=PersonalClient.models(provider,candidate,slot.image)
                if (model !in models) model=""
                query=""
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                error=if (e is IllegalStateException)
                    e.message.orEmpty() else "Não foi possível listar os modelos. Confira a chave."
            } finally { checking=false }
        }
    }) { Text(if (checking) "Consultando…" else "Buscar modelos") }
    if (error.isNotEmpty()) Text(error,color=MaterialTheme.colorScheme.error)
    if (models.isNotEmpty()) {
        OutlinedTextField(value=query,onValueChange={query=it},singleLine=true,
            label={ Text("Filtrar modelos") },modifier=Modifier.fillMaxWidth())
        Column(Modifier.fillMaxWidth().heightIn(max=190.dp).verticalScroll(rememberScrollState())) {
            models.filter { it.contains(query.trim(),ignoreCase=true) }.forEach { id ->
                TextButton(onClick={ model=id },enabled=!busy) { Text(if (id==model) "✓ $id" else id) }
            }
        }
        if (model.isNotBlank()) Text("Selecionado · $model",style=MaterialTheme.typography.bodySmall)
        Text("Confira o preço e o acesso no provedor antes de usar.",style=MaterialTheme.typography.bodySmall)
        Button(enabled=!busy && model in models,onClick={ save(PersonalApi(provider,candidate,model)) }) {
            Text("Salvar e usar")
        }
    }
}
