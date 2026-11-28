package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import com.example.data.model.AgentActivityStatus
import com.example.data.model.AiAgent
import com.example.data.model.ChatMessage
import com.example.data.model.MissionReport
import com.example.data.model.OfficeZone
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@Entity(tableName = "custom_agents")
data class CustomAgentEntity(
    @PrimaryKey val id: String,
    val name: String,
    val role: String,
    val specialty: String,
    val personaPrompt: String,
    val accentColorHex: Long,
    val zoneName: String,
    val tasksCompleted: Int = 0
) {
    fun toDomain(): AiAgent {
        val zone = OfficeZone.entries.firstOrNull { it.name == zoneName } ?: OfficeZone.LOUNGE
        return AiAgent(
            id = id,
            name = name,
            role = role,
            specialty = specialty,
            personaPrompt = personaPrompt,
            accentColorHex = accentColorHex,
            zone = zone,
            status = AgentActivityStatus.IDLE,
            currentBubble = "Siap bertugas",
            isCustom = true,
            tasksCompleted = tasksCompleted
        )
    }
}

@Entity(tableName = "chat_messages")
data class ChatMessageEntity(
    @PrimaryKey val id: String,
    val agentId: String,
    val isUser: Boolean,
    val content: String,
    val timestamp: Long
) {
    fun toDomain() = ChatMessage(
        id = id,
        agentId = agentId,
        isUser = isUser,
        content = content,
        timestamp = timestamp,
        isStreaming = false
    )
}

@Entity(tableName = "mission_reports")
data class MissionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val brief: String,
    val summary: String,
    val subtasksJson: String,
    val createdAt: Long
) {
    fun toDomain() = MissionReport(
        id = id,
        title = title,
        brief = brief,
        summary = summary,
        subtasks = MissionReport.deserializeSubtasks(subtasksJson),
        createdAt = createdAt
    )
}

@Dao
interface CustomAgentDao {
    @Query("SELECT * FROM custom_agents ORDER BY name ASC")
    fun observeCustomAgents(): Flow<List<CustomAgentEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAgent(agent: CustomAgentEntity)

    @Query("DELETE FROM custom_agents WHERE id = :agentId")
    suspend fun deleteAgent(agentId: String)

    @Query("UPDATE custom_agents SET tasksCompleted = tasksCompleted + 1 WHERE id = :agentId")
    suspend fun incrementTasks(agentId: String)
}

@Dao
interface ChatMessageDao {
    @Query("SELECT * FROM chat_messages WHERE agentId = :agentId ORDER BY timestamp ASC")
    fun observeMessagesForAgent(agentId: String): Flow<List<ChatMessageEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessage(message: ChatMessageEntity)

    @Query("DELETE FROM chat_messages WHERE agentId = :agentId")
    suspend fun clearAgentMessages(agentId: String)
}

@Dao
interface MissionDao {
    @Query("SELECT * FROM mission_reports ORDER BY createdAt DESC")
    fun observeMissions(): Flow<List<MissionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMission(mission: MissionEntity): Long

    @Query("DELETE FROM mission_reports WHERE id = :missionId")
    suspend fun deleteMission(missionId: Long)
}

@Database(
    entities = [CustomAgentEntity::class, ChatMessageEntity::class, MissionEntity::class],
    version = 1,
    exportSchema = false
)
abstract class OfficeDatabase : RoomDatabase() {
    abstract fun customAgentDao(): CustomAgentDao
    abstract fun chatMessageDao(): ChatMessageDao
    abstract fun missionDao(): MissionDao

    companion object {
        @Volatile
        private var INSTANCE: OfficeDatabase? = null

        fun getInstance(context: Context): OfficeDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    OfficeDatabase::class.java,
                    "kantor_ai_office.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}

class OfficeRepository(database: OfficeDatabase) {
    private val agentDao = database.customAgentDao()
    private val chatDao = database.chatMessageDao()
    private val missionDao = database.missionDao()

    fun observeCustomAgents(): Flow<List<AiAgent>> =
        agentDao.observeCustomAgents().map { list -> list.map { it.toDomain() } }

    suspend fun saveCustomAgent(agent: AiAgent) {
        agentDao.insertAgent(
            CustomAgentEntity(
                id = agent.id,
                name = agent.name,
                role = agent.role,
                specialty = agent.specialty,
                personaPrompt = agent.personaPrompt,
                accentColorHex = agent.accentColorHex,
                zoneName = agent.zone.name,
                tasksCompleted = agent.tasksCompleted
            )
        )
    }

    suspend fun deleteCustomAgent(agentId: String) {
        agentDao.deleteAgent(agentId)
        chatDao.clearAgentMessages(agentId)
    }

    suspend fun incrementCustomAgentTasks(agentId: String) {
        agentDao.incrementTasks(agentId)
    }

    fun observeMessages(agentId: String): Flow<List<ChatMessage>> =
        chatDao.observeMessagesForAgent(agentId).map { list -> list.map { it.toDomain() } }

    suspend fun saveMessage(message: ChatMessage) {
        chatDao.insertMessage(
            ChatMessageEntity(
                id = message.id,
                agentId = message.agentId,
                isUser = message.isUser,
                content = message.content,
                timestamp = message.timestamp
            )
        )
    }

    suspend fun clearChat(agentId: String) {
        chatDao.clearAgentMessages(agentId)
    }

    fun observeMissions(): Flow<List<MissionReport>> =
        missionDao.observeMissions().map { list -> list.map { it.toDomain() } }

    suspend fun saveMission(report: MissionReport): Long {
        return missionDao.insertMission(
            MissionEntity(
                title = report.title,
                brief = report.brief,
                summary = report.summary,
                subtasksJson = MissionReport.serializeSubtasks(report.subtasks),
                createdAt = report.createdAt
            )
        )
    }

    suspend fun deleteMission(missionId: Long) {
        missionDao.deleteMission(missionId)
    }
}
