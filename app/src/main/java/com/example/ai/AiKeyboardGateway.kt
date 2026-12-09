package com.example.ai

import com.example.api.VjpBackendClient
import com.example.data.model.AiAction
import com.example.data.model.AiMultiTranslateRequestDto
import com.example.data.model.AiTransformRequestDto
import com.example.data.model.ChatPersona
import com.example.data.model.MultiTranslateResponse
import com.example.data.model.SmartReplyOption
import com.example.data.model.TranslationResultItem
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

/**
 * Unified AI Keyboard Gateway backed directly by the user's PHP backend server
 * (generate.php, tone.php, reply.php, translate.php, rephrase.php, expand.php,
 * shorten.php, summarize.php, explain.php, rewrite.php, chat.php).
 */
interface AiKeyboardGateway {
    suspend fun streamTransform(
        request: AiTransformRequestDto,
        onDelta: (accumulated: String) -> Unit
    ): String

    suspend fun generateSmartReplies(
        incomingMessage: String,
        draftHint: String
    ): List<SmartReplyOption>

    suspend fun multiTranslate(
        request: AiMultiTranslateRequestDto
    ): MultiTranslateResponse

    suspend fun streamChat(
        persona: ChatPersona,
        history: List<Pair<Boolean, String>>,
        userMessage: String,
        onDelta: (accumulated: String) -> Unit
    ): String

    suspend fun sendServerAssistantChat(
        assistantId: String,
        systemPrompt: String,
        history: List<Pair<Boolean, String>>,
        userMessage: String
    ): String
}

class PhpServerAiKeyboardGateway(
    private val api: VjpBackendClient
) : AiKeyboardGateway {

    private companion object {
        const val VJP_AI_SCOPE_PROMPT =
            "You are VJP AI, built only for grammar fixes, tone changes, and sentence formation. Reply concisely in natural human typing with no examples. For any unrelated topic, reply only: \"I am VJP AI, here to assist you with grammar, tone change, and sentence formation only.\""
    }

    override suspend fun streamTransform(
        request: AiTransformRequestDto,
        onDelta: (accumulated: String) -> Unit
    ): String {
        val text = request.text.trim()
        val result = when (request.action) {
            AiAction.GRAMMAR -> api.aiGenerate(text = text, language = "en")

            AiAction.TONE_CHANGE -> {
                val toneArg = request.tone?.let { tone ->
                    if (tone.isCustom) {
                        "${tone.name}: ${tone.promptInstruction.trim()}. Human typing.".take(100)
                    } else {
                        "${tone.name.lowercase()}, human typing".take(100)
                    }
                } ?: "friendly, human typing"
                api.aiTone(text = text, tone = toneArg, language = "en")
            }

            AiAction.REPLY -> {
                val contextMsg = request.incomingContext?.takeIf { it.isNotBlank() } ?: text
                api.aiReply(message = contextMsg, language = "en")
            }

            AiAction.ENHANCE_WORD -> api.aiRephrase(text = text)

            AiAction.ASK_AI -> {
                val query = request.customPrompt?.takeIf { it.isNotBlank() } ?: text
                val prompt = if (text.isNotBlank() && !request.customPrompt.isNullOrBlank() && text != query) {
                    "$query\n$text"
                } else {
                    query
                }
                api.aiChat(
                    message = prompt,
                    assistantType = "",
                    systemPrompt = VJP_AI_SCOPE_PROMPT,
                    history = emptyList()
                )
            }

            AiAction.CONTINUE_WRITING -> {
                api.aiChat(
                    message = "Continue naturally (1-2 sentences, human typing):\n$text",
                    assistantType = "writing_assistant",
                    systemPrompt = "Continue like a real human typing. Output only text, no examples.",
                    history = emptyList()
                )
            }

            AiAction.MAKE_LONGER -> api.aiExpand(text = text)

            AiAction.SUMMARIZE -> api.aiSummarize(text = text, style = "short")

            AiAction.EMAIL_WRITING -> {
                api.aiChat(
                    message = "Short human-typed email (Subject + body):\n$text",
                    assistantType = "email_assistant",
                    systemPrompt = "Write a concise human-typed email. No fluff or examples.",
                    history = emptyList()
                )
            }

            AiAction.MAKE_SHORTER -> api.aiShorten(text = text)

            AiAction.TRANSLATE -> api.aiTranslate(text = text, sourceLang = "auto", targetLang = "en")
        }

        val cleaned = result.trim()
        if (cleaned.isEmpty()) {
            throw IllegalStateException("Server returned an empty AI result.")
        }
        onDelta(cleaned)
        return cleaned
    }

    override suspend fun generateSmartReplies(
        incomingMessage: String,
        draftHint: String
    ): List<SmartReplyOption> {
        val messagePayload = if (draftHint.isNotBlank() && incomingMessage != draftHint) {
            "$incomingMessage (intent: $draftHint)"
        } else {
            incomingMessage
        }

        // Single concise server call to keep token usage minimal
        val primaryReply = api.aiReply(message = messagePayload, language = "en").trim()
        if (primaryReply.isBlank()) {
            throw IllegalStateException("No reply suggestions returned by server.")
        }
        return listOf(SmartReplyOption(styleLabel = "Reply", replyText = primaryReply))
    }

    override suspend fun multiTranslate(
        request: AiMultiTranslateRequestDto
    ): MultiTranslateResponse = coroutineScope {
        val items = request.targetLanguages.map { lang ->
            async {
                val targetName = lang.languageName
                val translated = api.aiTranslate(
                    text = request.text,
                    sourceLang = "auto",
                    targetLang = targetName
                ).trim()
                TranslationResultItem(
                    languageCode = lang.code,
                    languageName = lang.languageName,
                    countryName = lang.countryName,
                    flag = lang.flag,
                    translatedText = translated.ifBlank { "(No translation returned)" },
                    pronunciationHint = ""
                )
            }
        }.awaitAll()

        MultiTranslateResponse(
            detectedSourceLanguage = "Auto",
            items = items
        )
    }

    override suspend fun streamChat(
        persona: ChatPersona,
        history: List<Pair<Boolean, String>>,
        userMessage: String,
        onDelta: (accumulated: String) -> Unit
    ): String {
        val reply = api.aiChat(
            message = userMessage,
            assistantType = "",
            systemPrompt = persona.systemPrompt.ifBlank { VJP_AI_SCOPE_PROMPT },
            history = history.takeLast(4)
        ).trim()
        if (reply.isEmpty()) {
            throw IllegalStateException("Server returned an empty chat reply.")
        }
        onDelta(reply)
        return reply
    }

    override suspend fun sendServerAssistantChat(
        assistantId: String,
        systemPrompt: String,
        history: List<Pair<Boolean, String>>,
        userMessage: String
    ): String {
        val reply = api.aiChat(
            message = userMessage,
            assistantType = assistantId,
            systemPrompt = VJP_AI_SCOPE_PROMPT,
            history = history.takeLast(4)
        ).trim()
        if (reply.isEmpty()) {
            throw IllegalStateException("Server returned an empty chat reply.")
        }
        return reply
    }
}
