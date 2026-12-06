package com.example.data

import android.content.Context
import com.example.ai.AiKeyboardGateway
import com.example.data.local.AiHistoryEntity
import com.example.data.local.ChatMessageEntity
import com.example.data.local.ChatThreadEntity
import com.example.data.local.CustomToneEntity
import com.example.data.local.KeyCraftDatabase
import com.example.data.local.KeyboardPreferencesRepository
import com.example.data.local.SavedSnippetEntity
import com.example.data.model.BuiltInTones
import com.example.data.model.ChatPersona
import com.example.data.model.ToneOption
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

class KeyCraftRepository(
    private val database: KeyCraftDatabase
) {
    private val toneDao = database.customToneDao()
    private val chatDao = database.chatDao()
    private val snippetDao = database.snippetDao()
    private val historyDao = database.aiHistoryDao()

    val customTones: Flow<List<ToneOption>> = toneDao.observeAll().map { entities ->
        entities.map { entity ->
            ToneOption(
                id = "custom_${entity.id}",
                name = entity.name,
                emoji = entity.emoji.ifBlank { "🎨" },
                description = entity.description.ifBlank { "Custom tone" },
                promptInstruction = entity.promptInstruction,
                isCustom = true,
                customDbId = entity.id
            )
        }
    }

    val allTones: Flow<List<ToneOption>> = customTones.map { custom ->
        BuiltInTones.all + custom
    }

    val chatThreads: Flow<List<ChatThreadEntity>> = chatDao.observeThreads()
    val savedSnippets: Flow<List<SavedSnippetEntity>> = snippetDao.observeAll()
    val recentAiHistory: Flow<List<AiHistoryEntity>> = historyDao.observeRecent()

    fun observeMessages(threadId: Long): Flow<List<ChatMessageEntity>> =
        chatDao.observeMessages(threadId)

    suspend fun getMessagesOnce(threadId: Long): List<ChatMessageEntity> =
        chatDao.getMessagesOnce(threadId)

    suspend fun getAllTonesOnce(): List<ToneOption> {
        val custom = toneDao.getAllOnce().map { entity ->
            ToneOption(
                id = "custom_${entity.id}",
                name = entity.name,
                emoji = entity.emoji.ifBlank { "🎨" },
                description = entity.description.ifBlank { "Custom tone" },
                promptInstruction = entity.promptInstruction,
                isCustom = true,
                customDbId = entity.id
            )
        }
        return BuiltInTones.all + custom
    }

    suspend fun getAllSnippetsOnce(): List<SavedSnippetEntity> = savedSnippets.first()

    suspend fun addCustomTone(
        name: String,
        emoji: String,
        description: String,
        instruction: String
    ): Long = toneDao.upsert(
        CustomToneEntity(
            name = name.trim(),
            emoji = emoji.trim().ifEmpty { "🎨" },
            description = description.trim().ifEmpty { "Custom voice style" },
            promptInstruction = instruction.trim()
        )
    )

    suspend fun deleteCustomTone(dbId: Long) = toneDao.deleteById(dbId)

    suspend fun createChatThread(persona: ChatPersona, title: String = "New ${persona.title}"): Long {
        return chatDao.insertThread(
            ChatThreadEntity(
                title = title,
                personaId = persona.id,
                lastPreview = persona.subtitle,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun addChatMessage(
        threadId: Long,
        isUser: Boolean,
        content: String,
        actionTag: String = ""
    ): Long {
        val now = System.currentTimeMillis()
        val id = chatDao.insertMessage(
            ChatMessageEntity(
                threadId = threadId,
                isUser = isUser,
                content = content,
                actionTag = actionTag,
                timestamp = now
            )
        )
        val preview = content.replace("\n", " ").take(90)
        val existingCount = chatDao.getMessagesOnce(threadId).size
        val title = if (existingCount <= 2 && isUser) {
            content.replace("\n", " ").take(36)
        } else {
            null
        }
        if (title != null) {
            chatDao.updateThreadMeta(threadId, title, preview, now)
        } else {
            val threads = chatDao.getMessagesOnce(threadId)
            val firstUserMsg = threads.firstOrNull { it.isUser }?.content?.replace("\n", " ")?.take(36)
                ?: "AI Chat"
            chatDao.updateThreadMeta(threadId, firstUserMsg, preview, now)
        }
        return id
    }

    suspend fun updateThreadPersona(threadId: Long, persona: ChatPersona) {
        chatDao.updateThreadPersona(threadId, persona.id)
    }

    suspend fun deleteChatThread(threadId: Long) = chatDao.deleteThread(threadId)

    suspend fun saveSnippet(
        title: String,
        content: String,
        category: String = "Quick Reply",
        isPinned: Boolean = false
    ): Long = snippetDao.upsert(
        SavedSnippetEntity(
            title = title.trim(),
            content = content.trim(),
            category = category.trim().ifEmpty { "General" },
            isPinned = isPinned
        )
    )

    suspend fun deleteSnippet(id: Long) = snippetDao.deleteById(id)

    suspend fun seedStarterSnippetsIfEmpty() {
        if (snippetDao.count() == 0) {
            saveSnippet(
                title = "Meeting Follow-Up",
                content = "Thanks for taking the time to connect today! Here are the quick next steps we aligned on:",
                category = "Work",
                isPinned = true
            )
            saveSnippet(
                title = "Running 5 Mins Late",
                content = "Apologies for the slight delay — I'm wrapping up right now and will join in 5 minutes.",
                category = "Quick Reply",
                isPinned = true
            )
            saveSnippet(
                title = "Polite Check-In",
                content = "Hope your week is going smoothly! Just circling back on my previous note whenever you have a moment.",
                category = "Email",
                isPinned = false
            )
        }
    }

    suspend fun logAiHistory(
        actionLabel: String,
        inputText: String,
        outputText: String,
        metaLabel: String = ""
    ) {
        historyDao.insert(
            AiHistoryEntity(
                actionLabel = actionLabel,
                inputText = inputText.take(300),
                outputText = outputText.take(600),
                metaLabel = metaLabel
            )
        )
    }

    suspend fun clearAiHistory() = historyDao.clearAll()
}

class KeyCraftContainer(context: Context) {
    private val appContext = context.applicationContext
    val database: KeyCraftDatabase by lazy { KeyCraftDatabase.getInstance(appContext) }
    val repository: KeyCraftRepository by lazy { KeyCraftRepository(database) }
    val preferences: KeyboardPreferencesRepository by lazy { KeyboardPreferencesRepository(appContext) }
    val backendClient: com.example.api.VjpBackendClient by lazy {
        com.example.api.VjpBackendClient(preferences)
    }
    val aiGateway: AiKeyboardGateway by lazy {
        com.example.ai.PhpServerAiKeyboardGateway(backendClient)
    }

    companion object {
        @Volatile
        private var INSTANCE: KeyCraftContainer? = null

        fun getInstance(context: Context): KeyCraftContainer {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: KeyCraftContainer(context).also { INSTANCE = it }
            }
        }
    }
}
