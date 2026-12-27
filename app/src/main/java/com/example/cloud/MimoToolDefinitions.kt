package com.example.cloud

import org.json.JSONArray
import org.json.JSONObject

/**
 * Unified tool schemas exposed to both Gemini (functionDeclarations) and NVIDIA NIM (OpenAI tools)
 * covering all ChatGPT Android cloud capabilities:
 * - Web Search (Browserbase / Browserless)
 * - Smart Web Browsing & Actions (Browserless / Browserbase)
 * - Webpage Screenshot capture (Browserless)
 * - Live Cloud Browser Session with Live View (Browserbase)
 * - Code Interpreter & Data Analysis in microVM (E2B)
 * - Codex Cloud Linux Workspace & Shell (Daytona)
 * - Native Image Generation & Editing (Gemini)
 * - Canvas / Interactive Site Creation
 * - Persistent Memory Saving
 * - Scheduled Task / Mimo Dot Creation
 */
object MimoToolDefinitions {

    data class ToolSpec(
        val name: String,
        val description: String,
        val properties: Map<String, Pair<String, String>>, // key -> (type, description)
        val required: List<String>
    )

    fun availableSpecs(
        config: CloudSuiteConfig,
        allowMemory: Boolean = true,
        allowImageGen: Boolean = true
    ): List<ToolSpec> = buildList {
        if (config.hasCloudBrowser()) {
            add(
                ToolSpec(
                    name = "web_search",
                    description = "Pesquisa em tempo real na web para notícias, fatos atuais, preços, documentação e pesquisa profunda.",
                    properties = mapOf(
                        "query" to ("string" to "Consulta de busca clara e objetiva"),
                        "num_results" to ("integer" to "Quantidade de resultados (1 a 8)"),
                        "deep_scrape" to ("boolean" to "Se true, extrai também o conteúdo Markdown das páginas principais")
                    ),
                    required = listOf("query")
                )
            )
            add(
                ToolSpec(
                    name = "browse_webpage",
                    description = "Abre e lê o conteúdo completo em Markdown e links de uma URL usando navegador stealth em nuvem (Browserless/Browserbase).",
                    properties = mapOf(
                        "url" to ("string" to "URL completa começando com https://"),
                        "take_screenshot" to ("boolean" to "Se true, captura uma imagem PNG da página para mostrar ao usuário")
                    ),
                    required = listOf("url")
                )
            )
        }
        if (config.browserlessKey.isNotBlank()) {
            add(
                ToolSpec(
                    name = "capture_webpage_screenshot",
                    description = "Captura uma foto (screenshot PNG) de um site ao vivo usando Browserless para exibir direto no chat.",
                    properties = mapOf(
                        "url" to ("string" to "URL completa do site"),
                        "full_page" to ("boolean" to "Capturar página inteira (true) ou tela visível (false)")
                    ),
                    required = listOf("url")
                )
            )
        }
        if (config.browserbaseKey.isNotBlank()) {
            add(
                ToolSpec(
                    name = "open_cloud_browser_session",
                    description = "Inicia uma sessão de navegador Chromium em nuvem no Browserbase e retorna um link de Live View interativo para o usuário acompanhar no app.",
                    properties = mapOf(
                        "purpose" to ("string" to "Descrição breve do que será feito no navegador em nuvem")
                    ),
                    required = listOf("purpose")
                )
            )
        }
        if (config.e2bKey.isNotBlank()) {
            add(
                ToolSpec(
                    name = "run_python_e2b",
                    description = "Executa código real (Python, JavaScript, Bash ou R) em uma microVM Firecracker isolada (E2B Code Interpreter). Suporta cálculos exatos, pandas, numpy, matplotlib (gera gráficos PNG exibidos no chat) e leitura de arquivos anexados em /home/user/.",
                    properties = mapOf(
                        "code" to ("string" to "Código completo e autocontido para executar"),
                        "language" to ("string" to "Linguagem: python, javascript, bash ou r (padrão: python)")
                    ),
                    required = listOf("code")
                )
            )
        }
        if (config.daytonaKey.isNotBlank()) {
            add(
                ToolSpec(
                    name = "run_daytona_workspace",
                    description = "Executa código ou comandos shell Linux em um workspace de desenvolvimento persistente na nuvem (Daytona Codex Cloud). Ideal para projetos multi-arquivo, scripts, Node/Python, git e testes.",
                    properties = mapOf(
                        "mode" to ("string" to "'code' para executar script ou 'shell' para comando bash"),
                        "content" to ("string" to "Código ou comando shell a executar"),
                        "language" to ("string" to "Linguagem quando mode='code': python, javascript, typescript, bash")
                    ),
                    required = listOf("mode", "content")
                )
            )
        }
        if (allowImageGen && (config.geminiKey.isNotBlank() || config.geminiBackupKey.isNotBlank())) {
            add(
                ToolSpec(
                    name = "generate_image",
                    description = "Gera ou edita uma imagem em alta qualidade usando Gemini Image e exibe o resultado no chat e no Espaço.",
                    properties = mapOf(
                        "prompt" to ("string" to "Descrição visual detalhada em inglês da imagem desejada")
                    ),
                    required = listOf("prompt")
                )
            )
        }
        add(
            ToolSpec(
                name = "create_canvas_page",
                description = "Cria ou atualiza um artefato editável no Canvas/Espaço do Mimo (documento Markdown, código, slides ou site HTML/CSS/JS interativo com preview ao vivo).",
                properties = mapOf(
                    "title" to ("string" to "Título curto do documento, código ou site"),
                    "kind" to ("string" to "Tipo: document, code, site ou slides"),
                    "content" to ("string" to "Conteúdo completo (Markdown, código ou HTML completo)"),
                    "language" to ("string" to "Linguagem quando kind='code' (ex: kotlin, python, html)")
                ),
                required = listOf("title", "kind", "content")
            )
        )
        if (allowMemory) {
            add(
                ToolSpec(
                    name = "save_memory",
                    description = "Salva um fato ou preferência duradoura do usuário na Memória Persistente do Mimo (ex: profissão, projetos, preferências de estilo, nome). Só use quando o usuário compartilhar algo útil para futuras conversas ou pedir para lembrar.",
                    properties = mapOf(
                        "fact" to ("string" to "Fato conciso e claro sobre o usuário em terceira pessoa"),
                        "category" to ("string" to "Categoria: perfil, preferencia, projeto ou contexto")
                    ),
                    required = listOf("fact")
                )
            )
        }
        add(
            ToolSpec(
                name = "schedule_task",
                description = "Agenda uma tarefa ou lembrete recorrente/único no Mimo Dot para ser executada automaticamente em segundo plano.",
                properties = mapOf(
                    "title" to ("string" to "Título curto da tarefa"),
                    "prompt" to ("string" to "Instrução que o Mimo executará quando disparar"),
                    "interval_minutes" to ("integer" to "Intervalo em minutos (0 = execução única em 15min, 60 = por hora, 1440 = diário)")
                ),
                required = listOf("title", "prompt")
            )
        )
    }

    fun toGeminiFunctionDeclarations(specs: List<ToolSpec>): JSONArray {
        val arr = JSONArray()
        specs.forEach { spec ->
            val propsObj = JSONObject()
            spec.properties.forEach { (k, pair) ->
                propsObj.put(
                    k,
                    JSONObject()
                        .put("type", pair.first.uppercase())
                        .put("description", pair.second)
                )
            }
            val reqArr = JSONArray().also { r -> spec.required.forEach { r.put(it) } }
            val params = JSONObject()
                .put("type", "OBJECT")
                .put("properties", propsObj)
                .put("required", reqArr)
            arr.put(
                JSONObject()
                    .put("name", spec.name)
                    .put("description", spec.description)
                    .put("parameters", params)
            )
        }
        return arr
    }

    fun toOpenAiTools(specs: List<ToolSpec>): JSONArray {
        val arr = JSONArray()
        specs.forEach { spec ->
            val propsObj = JSONObject()
            spec.properties.forEach { (k, pair) ->
                propsObj.put(
                    k,
                    JSONObject()
                        .put("type", pair.first.lowercase())
                        .put("description", pair.second)
                )
            }
            val reqArr = JSONArray().also { r -> spec.required.forEach { r.put(it) } }
            val params = JSONObject()
                .put("type", "object")
                .put("properties", propsObj)
                .put("required", reqArr)
            arr.put(
                JSONObject()
                    .put("type", "function")
                    .put(
                        "function",
                        JSONObject()
                            .put("name", spec.name)
                            .put("description", spec.description)
                            .put("parameters", params)
                    )
            )
        }
        return arr
    }
}
