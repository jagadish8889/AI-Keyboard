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
            description = "Courteous, warm & respectful",
            promptInstruction = "Rewrite in a polite, courteous, and respectful tone."
        ),
        ToneOption(
            id = "professional",
            name = "Professional",
            emoji = "💼",
            description = "Polished, clear & workplace-ready",
            promptInstruction = "Rewrite in a polished, clear, and professional workplace tone."
        ),
        ToneOption(
            id = "business",
            name = "Business",
            emoji = "📊",
            description = "Executive, concise & results-driven",
            promptInstruction = "Rewrite in a crisp, executive business tone focused on clarity and action."
        ),
        ToneOption(
            id = "academic",
            name = "Academic",
            emoji = "🎓",
            description = "Scholarly, objective & formal",
            promptInstruction = "Rewrite in a formal, objective, scholarly academic tone with precise vocabulary."
        ),
        ToneOption(
            id = "confident",
            name = "Confident",
            emoji = "⚡",
            description = "Assertive, decisive & self-assured",
            promptInstruction = "Rewrite in a bold, assertive, confident, and decisive tone without being rude."
        ),
        ToneOption(
            id = "friendly",
            name = "Friendly",
            emoji = "😊",
            description = "Approachable, warm & conversational",
            promptInstruction = "Rewrite in a warm, friendly, and naturally conversational tone."
        ),
        ToneOption(
            id = "happy",
            name = "Happy",
            emoji = "🌟",
            description = "Upbeat, cheerful & enthusiastic",
            promptInstruction = "Rewrite in a cheerful, joyful, enthusiastic, and upbeat tone."
        ),
        ToneOption(
            id = "flirt",
            name = "Flirt",
            emoji = "😉",
            description = "Playful, charming & lighthearted",
            promptInstruction = "Rewrite in a playful, charming, tasteful flirty tone."
        ),
        ToneOption(
            id = "romantic",
            name = "Romantic",
            emoji = "❤️",
            description = "Affectionate, heartfelt & tender",
            promptInstruction = "Rewrite in a tender, affectionate, heartfelt romantic tone."
        ),
        ToneOption(
            id = "sad",
            name = "Sad",
            emoji = "🌧️",
            description = "Reflective, somber & empathetic",
            promptInstruction = "Rewrite in a gentle, somber, melancholic, and emotionally reflective tone."
        ),
        ToneOption(
            id = "angry",
            name = "Angry",
            emoji = "🔥",
            description = "Firm, frustrated & forceful",
            promptInstruction = "Rewrite in a firm, stern, strongly frustrated tone while avoiding profanity or slurs."
        ),
        ToneOption(
            id = "sarcastic",
            name = "Sarcastic",
            emoji = "😏",
            description = "Dry irony & deadpan humor",
            promptInstruction = "Rewrite in a sharp, dryly sarcastic and ironic tone."
        ),
        ToneOption(
            id = "witty",
            name = "Witty",
            emoji = "✨",
            description = "Clever, sharp & playful wordplay",
            promptInstruction = "Rewrite in a clever, sharp, and witty tone with smart phrasing."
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
        title = "AI Copilot",
        emoji = "✨",
        subtitle = "Fast everyday writing, answers & brainstorming",
        systemPrompt = "You are KeyCraft AI Copilot, a sharp, concise, helpful writing and productivity assistant integrated inside a smart mobile keyboard app. Give clear, directly usable answers.",
        starterPrompts = listOf(
            "Write a polite decline to a weekend event",
            "Give me 5 punchy LinkedIn post hooks",
            "Summarize how to prepare for a product demo"
        )
    ),
    WRITING_COACH(
        id = "writing_coach",
        title = "Writing Coach",
        emoji = "✍️",
        subtitle = "Style polish, clarity critiques & word upgrades",
        systemPrompt = "You are an elite editor and writing coach. Help the user elevate clarity, rhythm, word choice, and persuasive impact while preserving their voice.",
        starterPrompts = listOf(
            "Rewrite this paragraph to sound more executive",
            "Give me stronger synonyms for 'very good'",
            "Check my message for passive voice"
        )
    ),
    EMAIL_PRO(
        id = "email_pro",
        title = "Email Architect",
        emoji = "📧",
        subtitle = "Cold outreach, follow-ups & client emails",
        systemPrompt = "You are an executive email specialist. Draft crisp, high-response emails with compelling subject lines, clean structure, and clear calls to action.",
        starterPrompts = listOf(
            "Follow-up email after a job interview",
            "Request a deadline extension professionally",
            "Cold outreach to a potential SaaS partner"
        )
    ),
    LANGUAGE_TUTOR(
        id = "language_tutor",
        title = "Polyglot Coach",
        emoji = "🌍",
        subtitle = "Natural idioms, cultural nuances & translations",
        systemPrompt = "You are a multilingual native-level language coach. Translate naturally, explain cultural tone differences, and provide pronunciation tips when helpful.",
        starterPrompts = listOf(
            "How do I greet a client naturally in Arabic?",
            "Translate 'Looking forward to meeting you' into German & Greek",
            "Teach me 5 casual Danish travel phrases"
        )
    ),
    SOCIAL_CREATOR(
        id = "social_creator",
        title = "Social Spark",
        emoji = "🚀",
        subtitle = "Captions, replies, witty comebacks & threads",
        systemPrompt = "You are a witty social media and messaging strategist. Create catchy captions, engaging replies, and smart hooks tailored for mobile messaging.",
        starterPrompts = listOf(
            "Give me 3 witty replies to 'What are you up to?'",
            "Write an Instagram caption for a coffee photo",
            "Draft a fun product launch announcement"
        )
    ),
    CODE_HELPER(
        id = "code_helper",
        title = "Backend Dev",
        emoji = "⚡",
        subtitle = "API design, prompts, JSON contracts & code help",
        systemPrompt = "You are a senior backend & mobile systems architect. Help the user design clean REST APIs, database schemas, prompt engineering templates, and server architecture.",
        starterPrompts = listOf(
            "Design a REST API contract for an AI keyboard backend",
            "Best rate-limiting strategy for an AI rewrite endpoint",
            "Write a JSON schema for multi-language translation responses"
        )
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
        hint = "Type a message or tap AI -> Reply...",
        sampleIncomingMessage = "Hey! Are we still on for the project review tomorrow morning? Let me know if we should push it to Thursday.",
        sampleDraft = "hey sorry i was busy, can we maybe do thursday afternoon instead cuz tomorrow morning is packed for me"
    ),
    EMAIL_DRAFT(
        label = "Email",
        hint = "Draft rough notes, then tap AI -> Email Writing...",
        sampleIncomingMessage = "",
        sampleDraft = "need to tell client sarah the beta app build is ready for testing, ask for feedback by friday and offer a quick call"
    ),
    FREE_NOTE(
        label = "Document",
        hint = "Write anything and try Grammar, Tone, or Translate...",
        sampleIncomingMessage = "",
        sampleDraft = "Our new mobile keyboard brings instant AI assistance directly above your keys so you never have to switch apps while writing."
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
