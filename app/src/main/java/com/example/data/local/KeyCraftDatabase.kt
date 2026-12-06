package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "custom_tones")
data class CustomToneEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val emoji: String,
    val description: String,
    val promptInstruction: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "chat_threads")
data class ChatThreadEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val personaId: String,
    val lastPreview: String,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "chat_messages",
    foreignKeys = [
        ForeignKey(
            entity = ChatThreadEntity::class,
            parentColumns = ["id"],
            childColumns = ["threadId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("threadId")]
)
data class ChatMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val threadId: Long,
    val isUser: Boolean,
    val content: String,
    val actionTag: String = "",
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "saved_snippets")
data class SavedSnippetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val content: String,
    val category: String,
    val isPinned: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "ai_history")
data class AiHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val actionLabel: String,
    val inputText: String,
    val outputText: String,
    val metaLabel: String,
    val timestamp: Long = System.currentTimeMillis()
)

@Dao
interface CustomToneDao {
    @Query("SELECT * FROM custom_tones ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<CustomToneEntity>>

    @Query("SELECT * FROM custom_tones ORDER BY createdAt DESC")
    suspend fun getAllOnce(): List<CustomToneEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(tone: CustomToneEntity): Long

    @Query("DELETE FROM custom_tones WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface ChatDao {
    @Query("SELECT * FROM chat_threads ORDER BY updatedAt DESC")
    fun observeThreads(): Flow<List<ChatThreadEntity>>

    @Query("SELECT * FROM chat_messages WHERE threadId = :threadId ORDER BY timestamp ASC, id ASC")
    fun observeMessages(threadId: Long): Flow<List<ChatMessageEntity>>

    @Query("SELECT * FROM chat_messages WHERE threadId = :threadId ORDER BY timestamp ASC, id ASC")
    suspend fun getMessagesOnce(threadId: Long): List<ChatMessageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertThread(thread: ChatThreadEntity): Long

    @Query("UPDATE chat_threads SET title = :title, lastPreview = :preview, updatedAt = :updatedAt WHERE id = :threadId")
    suspend fun updateThreadMeta(threadId: Long, title: String, preview: String, updatedAt: Long)

    @Query("UPDATE chat_threads SET personaId = :personaId WHERE id = :threadId")
    suspend fun updateThreadPersona(threadId: Long, personaId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessage(message: ChatMessageEntity): Long

    @Query("DELETE FROM chat_threads WHERE id = :threadId")
    suspend fun deleteThread(threadId: Long)
}

@Dao
interface SnippetDao {
    @Query("SELECT * FROM saved_snippets ORDER BY isPinned DESC, createdAt DESC")
    fun observeAll(): Flow<List<SavedSnippetEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(snippet: SavedSnippetEntity): Long

    @Query("DELETE FROM saved_snippets WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("SELECT COUNT(*) FROM saved_snippets")
    suspend fun count(): Int
}

@Dao
interface AiHistoryDao {
    @Query("SELECT * FROM ai_history ORDER BY timestamp DESC LIMIT 50")
    fun observeRecent(): Flow<List<AiHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: AiHistoryEntity): Long

    @Query("DELETE FROM ai_history")
    suspend fun clearAll()
}

@Database(
    entities = [
        CustomToneEntity::class,
        ChatThreadEntity::class,
        ChatMessageEntity::class,
        SavedSnippetEntity::class,
        AiHistoryEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class KeyCraftDatabase : RoomDatabase() {
    abstract fun customToneDao(): CustomToneDao
    abstract fun chatDao(): ChatDao
    abstract fun snippetDao(): SnippetDao
    abstract fun aiHistoryDao(): AiHistoryDao

    companion object {
        @Volatile
        private var INSTANCE: KeyCraftDatabase? = null

        fun getInstance(context: Context): KeyCraftDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    KeyCraftDatabase::class.java,
                    "keycraft_ai.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
