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
                        "${tone.name}: ${tone.promptInstruction}".take(100)
                    } else {
                        tone.name.lowercase()
                    }
                } ?: "friendly"
                api.aiTone(text = text, tone = toneArg, language = "en")
            }

            AiAction.REPLY -> {
                val contextMsg = request.incomingContext?.takeIf { it.isNotBlank() } ?: text
                api.aiReply(message = contextMsg, language = "en")
            }

            AiAction.ENHANCE_WORD -> api.aiRephrase(text = text)

            AiAction.ASK_AI -> {
                val query = request.customPrompt?.takeIf { it.isNotBlank() } ?: text
                val prompt = if (text.isNotBlank() && !request.customPrompt.isNullOrBlank()) {
                    "Question: $query\n\nContext draft: $text"
                } else {
                    query
                }
                api.aiChat(
                    message = prompt,
                    assistantType = "general_assistant",
                    systemPrompt = "You are KeyCraft AI inside a mobile keyboard. Return a concise, directly usable response.",
                    history = emptyList()
                )
            }

            AiAction.CONTINUE_WRITING -> {
                api.aiChat(
                    message = "Continue writing seamlessly from the end of this text (return the full original text followed by 2-3 matching sentences):\n\n$text",
                    assistantType = "writing_assistant",
                    systemPrompt = "You are a writing continuation assistant. Return only the continued text with no commentary.",
                    history = emptyList()
                )
            }

            AiAction.MAKE_LONGER -> api.aiExpand(text = text)

            AiAction.SUMMARIZE -> api.aiSummarize(text = text, style = "short")

            AiAction.EMAIL_WRITING -> {
                api.aiChat(
                    message = "Write a complete, polished email with Subject line, greeting, body, and sign-off based on:\n\n$text",
                    assistantType = "email_assistant",
                    systemPrompt = "You are an email writing assistant. Draft concise, professional emails ready to send.",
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
            "$incomingMessage\n(My intent: $draftHint)"
        } else {
            incomingMessage
        }

        // Primary reply via /api/reply.php
        val primaryReply = api.aiReply(message = messagePayload, language = "en").trim()
        val options = mutableListOf<SmartReplyOption>()
        if (primaryReply.isNotBlank()) {
            options.add(SmartReplyOption(styleLabel = "Smart Reply", replyText = primaryReply))
        }

        // Also provide a Polite & a Short/Direct variation in parallel if primary succeeded
        if (primaryReply.isNotBlank()) {
            val extras = coroutineScope {
                val politeJob = async {
                    runCatching { api.aiTone(primaryReply, "polite", "en").trim() }.getOrNull()
                }
                val shortJob = async {
                    runCatching { api.aiShorten(primaryReply).trim() }.getOrNull()
                }
                listOfNotNull(
                    politeJob.await()?.takeIf { it.isNotBlank() && it != primaryReply }
                        ?.let { SmartReplyOption("Polite", it) },
                    shortJob.await()?.takeIf { it.isNotBlank() && it != primaryReply }
                        ?.let { SmartReplyOption("Brief", it) }
                )
            }
            options.addAll(extras)
        }

        return options.ifEmpty {
            throw IllegalStateException("No reply suggestions returned by server.")
        }
    }

    override suspend fun multiTranslate(
        request: AiMultiTranslateRequestDto
    ): MultiTranslateResponse = coroutineScope {
        val items = request.targetLanguages.map { lang ->
            async {
                val targetName = "${lang.languageName} (${lang.countryName})"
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
        val mappedAssistantType = when (persona) {
            ChatPersona.EMAIL_PRO -> "email_assistant"
            ChatPersona.WRITING_COACH -> "english_teacher"
            ChatPersona.LANGUAGE_TUTOR -> "english_teacher"
            ChatPersona.CODE_HELPER -> "coding_assistant"
            ChatPersona.ASSISTANT, ChatPersona.SOCIAL_CREATOR -> ""
        }
        val reply = api.aiChat(
            message = userMessage,
            assistantType = mappedAssistantType,
            systemPrompt = persona.systemPrompt,
            history = history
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
            systemPrompt = systemPrompt,
            history = history
        ).trim()
        if (reply.isEmpty()) {
            throw IllegalStateException("Server returned an empty chat reply.")
        }
        return reply
    }
}
