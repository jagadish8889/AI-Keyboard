package com.example.data.model

import androidx.compose.ui.graphics.Color

enum class AiAction(
    val id: String,
    val label: String,
    val shortLabel: String,
    val description: String,
    val apiActionCode: String,
    val accentColor: Color
) {
    GRAMMAR(
        id = "grammar",
        label = "Grammar",
        shortLabel = "Grammar",
        description = "Fix spelling, punctuation & sentence structure",
        apiActionCode = "FIX_GRAMMAR",
        accentColor = Color(0xFF34D399)
    ),
    TONE_CHANGE(
        id = "tone_change",
        label = "Tone Change",
        shortLabel = "Tone",
        description = "Rewrite in 13+ built-in or custom tones",
        apiActionCode = "CHANGE_TONE",
        accentColor = Color(0xFF818CF8)
    ),
    REPLY(
        id = "reply",
        label = "Reply",
        shortLabel = "Reply",
        description = "Generate 3 smart contextual replies",
        apiActionCode = "SMART_REPLY",
        accentColor = Color(0xFF38BDF8)
    ),
    TRANSLATE(
        id = "translate",
        label = "Translate",
        shortLabel = "Translate",
        description = "Multi-language country-wise translation",
        apiActionCode = "MULTI_TRANSLATE",
        accentColor = Color(0xFF22D3EE)
    ),
    ENHANCE_WORD(
        id = "enhance_word",
        label = "Enhance Word",
        shortLabel = "Enhance",
        description = "Upgrade vocabulary, clarity & elegance",
        apiActionCode = "ENHANCE_WORD",
        accentColor = Color(0xFFFBBF24)
    ),
    ASK_AI(
        id = "ask_ai",
        label = "Ask AI",
        shortLabel = "Ask AI",
        description = "Ask anything right inside the keyboard",
        apiActionCode = "ASK_AI",
        accentColor = Color(0xFFA78BFA)
    ),
    CONTINUE_WRITING(
        id = "continue_writing",
        label = "Continue Writing",
        shortLabel = "Continue",
        description = "Seamlessly extend your current thought",
        apiActionCode = "CONTINUE_WRITING",
        accentColor = Color(0xFF60A5FA)
    ),
    MAKE_LONGER(
        id = "make_longer",
        label = "Make Longer",
        shortLabel = "Longer",
        description = "Expand with richer detail and context",
        apiActionCode = "MAKE_LONGER",
        accentColor = Color(0xFF2DD4BF)
    ),
    SUMMARIZE(
        id = "summarize",
        label = "Summarize",
        shortLabel = "Summarize",
        description = "Distill long text into crisp takeaways",
        apiActionCode = "SUMMARIZE",
        accentColor = Color(0xFFF472B6)
    ),
    EMAIL_WRITING(
        id = "email_writing",
        label = "Email Writing",
        shortLabel = "Email",
        description = "Craft a polished email with subject & sign-off",
        apiActionCode = "EMAIL_WRITING",
        accentColor = Color(0xFFFB923C)
    ),
    MAKE_SHORTER(
        id = "make_shorter",
        label = "Make Shorter",
        shortLabel = "Shorter",
        description = "Tighten phrasing for crisp impact",
        apiActionCode = "MAKE_SHORTER",
        accentColor = Color(0xFF4ADE80)
    )
}

data class ToneOption(
    val id: String,
    val name: String,
    val emoji: String,
    val description: String,
    val promptInstruction: String,
    val isCustom: Boolean = false,
    val customDbId: Long = 0L
)

object BuiltInTones {
    val all: List<ToneOption> = listOf(
        ToneOption(
            id = "polite",
            name = "Polite",
            emoji = "🙏",
            description = "Courteous & respectful",
            promptInstruction = "Rewrite politely like a real human typing."
        ),
        ToneOption(
            id = "professional",
            name = "Professional",
            emoji = "💼",
            description = "Clear & workplace-ready",
            promptInstruction = "Rewrite professionally like a real human typing."
        ),
        ToneOption(
            id = "business",
            name = "Business",
            emoji = "📊",
            description = "Concise & action-focused",
            promptInstruction = "Rewrite in brief business style like a human typing."
        ),
        ToneOption(
            id = "academic",
            name = "Academic",
            emoji = "🎓",
            description = "Clear & formal",
            promptInstruction = "Rewrite formally and clearly like a human typing."
        ),
        ToneOption(
            id = "confident",
            name = "Confident",
            emoji = "⚡",
            description = "Direct & self-assured",
            promptInstruction = "Rewrite confidently like a real human typing."
        ),
        ToneOption(
            id = "friendly",
            name = "Friendly",
            emoji = "😊",
            description = "Warm & conversational",
            promptInstruction = "Rewrite in a warm, casual human-typing tone."
        ),
        ToneOption(
            id = "happy",
            name = "Happy",
            emoji = "🌟",
            description = "Upbeat & cheerful",
            promptInstruction = "Rewrite cheerfully like a real human typing."
        ),
        ToneOption(
            id = "flirt",
            name = "Flirt",
            emoji = "😉",
            description = "Playful & light",
            promptInstruction = "Rewrite playfully and lightly like a human typing."
        ),
        ToneOption(
            id = "romantic",
            name = "Romantic",
            emoji = "❤️",
            description = "Warm & heartfelt",
            promptInstruction = "Rewrite warmly and affectionately like a human typing."
        ),
        ToneOption(
            id = "sad",
            name = "Sad",
            emoji = "🌧️",
            description = "Gentle & reflective",
            promptInstruction = "Rewrite gently and thoughtfully like a human typing."
        ),
        ToneOption(
            id = "angry",
            name = "Angry",
            emoji = "🔥",
            description = "Firm & direct",
            promptInstruction = "Rewrite firmly and directly like a human typing, no profanity."
        ),
        ToneOption(
            id = "sarcastic",
            name = "Sarcastic",
            emoji = "😏",
            description = "Dry & ironic",
            promptInstruction = "Rewrite with dry sarcasm like a real human typing."
        ),
        ToneOption(
            id = "witty",
            name = "Witty",
            emoji = "✨",
            description = "Clever & playful",
            promptInstruction = "Rewrite cleverly and naturally like a human typing."
        )
    )
}

data class CountryLanguage(
    val code: String,
    val languageName: String,
    val countryName: String,
    val nativeName: String,
    val flag: String,
    val region: String
)

object WorldLanguages {
    val all: List<CountryLanguage> = listOf(
        CountryLanguage("ar", "Arabic", "Saudi Arabia / UAE", "العربية", "🇸🇦", "Middle East"),
        CountryLanguage("cs", "Czech", "Czech Republic", "Čeština", "🇨🇿", "Europe"),
        CountryLanguage("da", "Danish", "Denmark", "Dansk", "🇩🇰", "Europe"),
        CountryLanguage("de", "German", "Germany", "Deutsch", "🇩🇪", "Europe"),
        CountryLanguage("el", "Greek", "Greece", "Ελληνικά", "🇬🇷", "Europe"),
        CountryLanguage("en-US", "English (US)", "United States", "English", "🇺🇸", "Americas"),
        CountryLanguage("en-GB", "English (UK)", "United Kingdom", "English", "🇬🇧", "Europe"),
        CountryLanguage("es-ES", "Spanish", "Spain", "Español", "🇪🇸", "Europe"),
        CountryLanguage("es-MX", "Spanish (MX)", "Mexico", "Español", "🇲🇽", "Americas"),
        CountryLanguage("fr", "French", "France", "Français", "🇫🇷", "Europe"),
        CountryLanguage("it", "Italian", "Italy", "Italiano", "🇮🇹", "Europe"),
        CountryLanguage("pt-BR", "Portuguese", "Brazil", "Português", "🇧🇷", "Americas"),
        CountryLanguage("pt-PT", "Portuguese (PT)", "Portugal", "Português", "🇵🇹", "Europe"),
        CountryLanguage("nl", "Dutch", "Netherlands", "Nederlands", "🇳🇱", "Europe"),
        CountryLanguage("pl", "Polish", "Poland", "Polski", "🇵🇱", "Europe"),
        CountryLanguage("sv", "Swedish", "Sweden", "Svenska", "🇸🇪", "Europe"),
        CountryLanguage("no", "Norwegian", "Norway", "Norsk", "🇳🇴", "Europe"),
        CountryLanguage("fi", "Finnish", "Finland", "Suomi", "🇫🇮", "Europe"),
        CountryLanguage("hu", "Hungarian", "Hungary", "Magyar", "🇭🇺", "Europe"),
        CountryLanguage("ro", "Romanian", "Romania", "Română", "🇷🇴", "Europe"),
        CountryLanguage("hr", "Croatian", "Croatia", "Hrvatski", "🇭🇷", "Europe"),
        CountryLanguage("uk", "Ukrainian", "Ukraine", "Українська", "🇺🇦", "Europe"),
        CountryLanguage("ru", "Russian", "Russia", "Русский", "🇷🇺", "Europe"),
        CountryLanguage("tr", "Turkish", "Turkey", "Türkçe", "🇹🇷", "Middle East"),
        CountryLanguage("he", "Hebrew", "Israel", "עברית", "🇮🇱", "Middle East"),
        CountryLanguage("hi", "Hindi", "India", "हिन्दी", "🇮🇳", "Asia"),
        CountryLanguage("te", "Telugu", "India", "తెలుగు", "🇮🇳", "Asia"),
        CountryLanguage("ta", "Tamil", "India", "தமிழ்", "🇮🇳", "Asia"),
        CountryLanguage("bn", "Bengali", "Bangladesh / India", "বাংলা", "🇧🇩", "Asia"),
        CountryLanguage("zh-CN", "Chinese (Simplified)", "China", "简体中文", "🇨🇳", "Asia"),
        CountryLanguage("zh-TW", "Chinese (Traditional)", "Taiwan", "繁體中文", "🇹🇼", "Asia"),
        CountryLanguage("ja", "Japanese", "Japan", "日本語", "🇯🇵", "Asia"),
        CountryLanguage("ko", "Korean", "South Korea", "한국어", "🇰🇷", "Asia"),
        CountryLanguage("th", "Thai", "Thailand", "ไทย", "🇹🇭", "Asia"),
        CountryLanguage("vi", "Vietnamese", "Vietnam", "Tiếng Việt", "🇻🇳", "Asia"),
        CountryLanguage("id", "Indonesian", "Indonesia", "Bahasa Indonesia", "🇮🇩", "Asia"),
        CountryLanguage("ms", "Malay", "Malaysia", "Bahasa Melayu", "🇲🇾", "Asia")
    )

    fun byCode(code: String): CountryLanguage? = all.firstOrNull { it.code == code }
}

enum class ChatPersona(
    val id: String,
    val title: String,
    val emoji: String,
    val subtitle: String,
    val systemPrompt: String,
    val starterPrompts: List<String>
) {
    ASSISTANT(
        id = "assistant",
        title = "VJP AI",
        emoji = "✨",
        subtitle = "Grammar, tone change & sentence formation",
        systemPrompt = "You are VJP AI, built only for grammar fixes, tone changes, and sentence formation. Reply concisely in natural human typing with no examples. For any unrelated topic, reply only: \"I am VJP AI, here to assist you with grammar, tone change, and sentence formation only.\"",
        starterPrompts = emptyList()
    ),
    WRITING_COACH(
        id = "writing_coach",
        title = "Grammar Fix",
        emoji = "✍️",
        subtitle = "Clean grammar & sentence polish",
        systemPrompt = "You are VJP AI, built only for grammar fixes, tone changes, and sentence formation. Fix grammar concisely like a human typing, no examples. For unrelated topics, reply only: \"I am VJP AI, here to assist you with grammar, tone change, and sentence formation only.\"",
        starterPrompts = emptyList()
    ),
    EMAIL_PRO(
        id = "email_pro",
        title = "Tone Change",
        emoji = "🎯",
        subtitle = "Adjust tone naturally",
        systemPrompt = "You are VJP AI, built only for grammar fixes, tone changes, and sentence formation. Rewrite the user's text in the requested tone like a human typing, no examples. For unrelated topics, reply only: \"I am VJP AI, here to assist you with grammar, tone change, and sentence formation only.\"",
        starterPrompts = emptyList()
    ),
    LANGUAGE_TUTOR(
        id = "language_tutor",
        title = "Sentence Builder",
        emoji = "📝",
        subtitle = "Clear sentence formation",
        systemPrompt = "You are VJP AI, built only for grammar fixes, tone changes, and sentence formation. Form natural, clear human-typed sentences with no examples. For unrelated topics, reply only: \"I am VJP AI, here to assist you with grammar, tone change, and sentence formation only.\"",
        starterPrompts = emptyList()
    ),
    SOCIAL_CREATOR(
        id = "social_creator",
        title = "Polite Tone",
        emoji = "😊",
        subtitle = "Warm & polite rewrites",
        systemPrompt = "You are VJP AI, built only for grammar fixes, tone changes, and sentence formation. Rewrite politely like a human typing, no examples. For unrelated topics, reply only: \"I am VJP AI, here to assist you with grammar, tone change, and sentence formation only.\"",
        starterPrompts = emptyList()
    ),
    CODE_HELPER(
        id = "code_helper",
        title = "Formal Tone",
        emoji = "💼",
        subtitle = "Professional sentence rewrites",
        systemPrompt = "You are VJP AI, built only for grammar fixes, tone changes, and sentence formation. Rewrite formally and clearly like a human typing, no examples. For unrelated topics, reply only: \"I am VJP AI, here to assist you with grammar, tone change, and sentence formation only.\"",
        starterPrompts = emptyList()
    );

    companion object {
        fun fromId(id: String): ChatPersona = entries.firstOrNull { it.id == id } ?: ASSISTANT
    }
}

enum class ComposerMode(
    val label: String,
    val hint: String,
    val sampleIncomingMessage: String,
    val sampleDraft: String
) {
    CHAT_REPLY(
        label = "Chat Reply",
        hint = "Type your message here...",
        sampleIncomingMessage = "",
        sampleDraft = ""
    ),
    EMAIL_DRAFT(
        label = "Email",
        hint = "Type email notes, then tap Email Writing...",
        sampleIncomingMessage = "",
        sampleDraft = ""
    ),
    FREE_NOTE(
        label = "Document",
        hint = "Write anything and try Grammar, Tone, or Translate...",
        sampleIncomingMessage = "",
        sampleDraft = ""
    )
}

// Backend-ready request/response contracts for server-side development
data class AiTransformRequestDto(
    val action: AiAction,
    val text: String,
    val tone: ToneOption? = null,
    val customPrompt: String? = null,
    val incomingContext: String? = null
)

data class AiMultiTranslateRequestDto(
    val text: String,
    val targetLanguages: List<CountryLanguage>,
    val preserveTone: Boolean = true
)

data class TranslationResultItem(
    val languageCode: String,
    val languageName: String,
    val countryName: String,
    val flag: String,
    val translatedText: String,
    val pronunciationHint: String = ""
)

data class SmartReplyOption(
    val styleLabel: String,
    val replyText: String
)

data class MultiTranslateResponse(
    val detectedSourceLanguage: String,
    val items: List<TranslationResultItem>
)

sealed interface KeyboardAiResult {
    data object Idle : KeyboardAiResult
    data class Loading(val actionLabel: String) : KeyboardAiResult
    data class StreamingText(val actionLabel: String, val text: String) : KeyboardAiResult
    data class TextResult(
        val actionLabel: String,
        val resultText: String,
        val metaLabel: String = ""
    ) : KeyboardAiResult
    data class MultiTranslationResult(
        val detectedSource: String,
        val translations: List<TranslationResultItem>
    ) : KeyboardAiResult
    data class SmartRepliesResult(
        val replies: List<SmartReplyOption>
    ) : KeyboardAiResult
    data class Error(val message: String) : KeyboardAiResult
}
