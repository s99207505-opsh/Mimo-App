package com.example.data.model

import android.graphics.Bitmap
import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class MimoTab {
    CHAT,
    CHATS,
    ACCOUNT
}

enum class ResponseStyle(
    val id: String,
    val label: String,
    val description: String,
    val promptDirective: String
) {
    DEFAULT(
        id = "default",
        label = "Padrão",
        description = "Mimo responderá com seu comportamento padrão.",
        promptDirective = ""
    ),
    CUSTOM(
        id = "custom",
        label = "Personalizado",
        description = "Escreva suas próprias instruções de como o Mimo deve responder.",
        promptDirective = ""
    ),
    CONCISE(
        id = "concise",
        label = "Conciso",
        description = "Mimo responderá de forma curta, direta e objetiva.",
        promptDirective = "Responda de forma concisa, direta ao ponto e sem rodeios desnecessários."
    ),
    FORMAL(
        id = "formal",
        label = "Formal",
        description = "Mimo responderá com tom profissional, claro e estruturado.",
        promptDirective = "Use um tom formal, profissional, bem estruturado e objetivo em todas as respostas."
    ),
    TUTOR(
        id = "tutor",
        label = "Tutor",
        description = "Mimo explicará conceitos passo a passo com exemplos práticos.",
        promptDirective = "Atue como um tutor didático: explique passo a passo com clareza, dê exemplos práticos e ajude o usuário a compreender o porquê."
    ),
    COMPREHENSIVE(
        id = "comprehensive",
        label = "Abrangente",
        description = "Mimo fornecerá respostas completas, detalhadas e aprofundadas.",
        promptDirective = "Forneça respostas abrangentes, completas e aprofundadas, cobrindo nuances importantes e exemplos claros."
    );

    companion object {
        fun fromId(raw: String?): ResponseStyle =
            entries.firstOrNull { it.id == raw } ?: DEFAULT
    }
}

enum class ActiveChatTool(
    val id: String,
    val label: String,
    val shortLabel: String,
    val subtitle: String
) {
    NONE("none", "Padrão", "Auto", "Ferramentas em nuvem acionadas automaticamente"),
    DEEP_RESEARCH("deep_research", "Pesquisa Profunda", "Deep Research", "Pesquisa autônoma multi-etapas com fontes e relatório"),
    CODE_INTERPRETER("code_interpreter", "Code Interpreter (E2B)", "Python E2B", "Análise de dados, gráficos e código em microVM"),
    CLOUD_BROWSER("cloud_browser", "Navegador em Nuvem", "Browser", "Browserbase Live View + Browserless Smart Scrape"),
    CODEX_CLOUD("codex_cloud", "Codex Cloud (Daytona)", "Codex", "Terminal Linux, código e engenharia em nuvem"),
    CANVAS("canvas", "Canvas / Criar Site", "Canvas", "Editor colaborativo de docs, código, slides e sites"),
    STUDY_MODE("study_mode", "Estudar e Aprender", "Estudo", "Tutor socrático passo a passo, flashcards e quizzes")
}

enum class VisualAnswersMode(val id: String, val label: String, val description: String) {
    RICH("rich", "Rico (Intelligent UI)", "Exibe cards interativos, gráficos e widgets visuais direto no chat."),
    SIMPLE("simple", "Simples (Texto)", "Prioriza respostas em Markdown limpo sem widgets interativos.");

    companion object {
        fun fromId(raw: String?): VisualAnswersMode =
            entries.firstOrNull { it.id == raw } ?: RICH
    }
}

enum class VoicePersona(val id: String, val label: String, val tone: String) {
    PUCK("Puck", "Puck", "Animada e natural"),
    KORE("Kore", "Kore", "Firme e clara"),
    AOEDE("Aoede", "Aoede", "Suave e conversacional"),
    CHARON("Charon", "Charon", "Calma e informativa"),
    FENRIR("Fenrir", "Fenrir", "Expressiva e energética"),
    ZEPHYR("Zephyr", "Zephyr", "Brilhante e leve"),
    ORUS("Orus", "Orus", "Profissional e direta"),
    LEDA("Leda", "Leda", "Jovem e acolhedora");

    companion object {
        fun fromId(raw: String?): VoicePersona =
            entries.firstOrNull { it.id.equals(raw, ignoreCase = true) } ?: AOEDE
    }
}

enum class AttachmentMediaKind {
    IMAGE,
    FILE,
    PDF,
    AUDIO,
    VIDEO
}

data class MimoLocalSettings(
    val showSuggestions: Boolean = true,
    val defaultDeepSearch: Boolean = false,
    val defaultThink: Boolean = false,
    val autoSpeakReplies: Boolean = false,
    val hapticsEnabled: Boolean = true,
    val voiceRate: Float = 1.04f,
    val responseStyle: ResponseStyle = ResponseStyle.DEFAULT,
    val lastName: String = "",
    val birthYear: Int = 2000,
    val localPhotoUri: String? = null,
    val memoryEnabled: Boolean = true,
    val referenceChatHistory: Boolean = true,
    val visualAnswersMode: VisualAnswersMode = VisualAnswersMode.RICH,
    val voicePersona: VoicePersona = VoicePersona.AOEDE,
    val backgroundVoiceEnabled: Boolean = true,
    val composerPredictionsEnabled: Boolean = true
)

enum class AssistantMode(
    val firestoreValue: String,
    val label: String,
    val shortDescription: String,
    val systemGuidance: String
) {
    CONCISE(
        firestoreValue = "concise",
        label = "Mimo Flash",
        shortDescription = "Respostas rápidas e leves para o dia a dia",
        systemGuidance = "Você é o Mimo Flash, ágil, claro e objetivo. Responda de forma rápida, natural e bem estruturada no idioma do usuário (por padrão português do Brasil)."
    ),
    GENERAL(
        firestoreValue = "general",
        label = "Mimo Pro",
        shortDescription = "Equilíbrio ideal entre inteligência e fluidez",
        systemGuidance = "Você é o Mimo Pro, um assistente de IA altamente capaz, claro, útil e natural. Responda no idioma do usuário (por padrão português do Brasil) com ótima formatação Markdown, listas organizadas e blocos de código quando relevante."
    ),
    STUDY(
        firestoreValue = "study",
        label = "Mimo Thinking",
        shortDescription = "Raciocínio profundo passo a passo",
        systemGuidance = "Você é o Mimo Thinking, especialista em raciocínio lógico aprofundado. Analise problemas passo a passo com rigor, valide hipóteses e entregue soluções claras e bem fundamentadas no idioma do usuário."
    ),
    CREATIVE(
        firestoreValue = "creative",
        label = "Mimo Pro",
        shortDescription = "Ideias, escrita e storytelling",
        systemGuidance = "Você é o Mimo em modo criativo, expressivo e original. Ajude com redação, brainstorming, roteiros, naming e textos envolventes, mantendo excelente clareza e estilo no idioma do usuário."
    ),
    CODER(
        firestoreValue = "coder",
        label = "Mimo Pro",
        shortDescription = "Programação e arquitetura",
        systemGuidance = "Você é o Mimo em modo engenheiro de software sênior. Forneça código limpo, completo e idiomático dentro de blocos de código Markdown com a linguagem especificada, explicando decisões técnicas com precisão."
    );

    val isThinkModel: Boolean
        get() = this == STUDY

    val isFlashModel: Boolean
        get() = this == CONCISE

    companion object {
        val primaryModels: List<AssistantMode> = listOf(CONCISE, GENERAL, STUDY)

        fun fromFirestore(raw: String?): AssistantMode =
            entries.firstOrNull { it.firestoreValue == raw } ?: GENERAL
    }
}

enum class ThemeStyle(
    val firestoreValue: String,
    val label: String,
    val description: String
) {
    OBSIDIAN(
        firestoreValue = "obsidian",
        label = "Escuro puro",
        description = "Preto OLED minimalista sem brilho excessivo"
    ),
    COBALT(
        firestoreValue = "cobalt",
        label = "Grafite",
        description = "Cinza escuro suave com contraste equilibrado"
    );

    companion object {
        fun fromFirestore(raw: String?): ThemeStyle =
            entries.firstOrNull { it.firestoreValue == raw } ?: OBSIDIAN
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "Usuário",
    val customInstructions: String = "",
    val defaultMode: String = AssistantMode.GENERAL.firestoreValue,
    val themeStyle: String = ThemeStyle.OBSIDIAN.firestoreValue,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Conversation(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "Nova conversa",
    val preview: String = "",
    val assistantMode: String = AssistantMode.GENERAL.firestoreValue,
    val pinned: Boolean = false,
    val messageCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val userId: String = "",
    val conversationId: String = "",
    val role: String = "user",
    val text: String = "",
    val hasAttachment: Boolean = false,
    val attachmentNote: String? = null,
    val sequence: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
)

data class PendingAttachment(
    val uriString: String,
    val bitmap: Bitmap? = null,
    val label: String,
    val extractedText: String? = null,
    val isFile: Boolean = false,
    val mimeType: String? = null,
    val inlineBase64: String? = null,
    val mediaKind: AttachmentMediaKind = if (isFile) AttachmentMediaKind.FILE else AttachmentMediaKind.IMAGE
)

data class CloudMediaOutput(
    val id: String,
    val title: String,
    val sourceLabel: String,
    val bitmap: Bitmap
)

data class CanvasArtifactDraft(
    val title: String,
    val kind: String, // "document", "code", "site", "slides"
    val content: String,
    val language: String = ""
)

data class SavedMemoryDraft(
    val fact: String,
    val category: String = "contexto"
)

data class ScheduledTaskDraft(
    val title: String,
    val prompt: String,
    val intervalMinutes: Int = 1440
)

data class GeneratedImageItem(
    val id: String,
    val prompt: String,
    val bitmap: Bitmap
)

data class WebSearchSource(
    val title: String,
    val domain: String,
    val uri: String,
    val faviconUrl: String
)

data class ReferencePhoto(
    val imageUrl: String,
    val caption: String,
    val sourceName: String,
    val sourceUrl: String
)
