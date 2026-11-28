package com.example.data.model

import androidx.compose.ui.graphics.Color
import org.json.JSONArray
import org.json.JSONObject

enum class OfficeZone(
    val label: String,
    val deskX: Float,
    val deskZ: Float,
    val facingYaw: Float,
    val meetingX: Float,
    val meetingZ: Float,
    val meetingYaw: Float
) {
    STRATEGY(
        label = "Zona Strategi",
        deskX = -3.8f,
        deskZ = -3.2f,
        facingYaw = 0f,
        meetingX = -1.25f,
        meetingZ = -0.85f,
        meetingYaw = 0.65f
    ),
    ENGINEERING(
        label = "Zona Kode",
        deskX = 3.8f,
        deskZ = -3.2f,
        facingYaw = 0f,
        meetingX = 1.25f,
        meetingZ = -0.85f,
        meetingYaw = -0.65f
    ),
    CREATIVE(
        label = "Zona Kreatif",
        deskX = -3.8f,
        deskZ = 3.2f,
        facingYaw = 3.14f,
        meetingX = -1.25f,
        meetingZ = 0.85f,
        meetingYaw = 2.45f
    ),
    ANALYTICS(
        label = "Zona Analitik",
        deskX = 3.8f,
        deskZ = 3.2f,
        facingYaw = 3.14f,
        meetingX = 1.25f,
        meetingZ = 0.85f,
        meetingYaw = -2.45f
    ),
    LOUNGE(
        label = "Area Santai",
        deskX = 0f,
        deskZ = 4.6f,
        facingYaw = 3.14f,
        meetingX = 0f,
        meetingZ = 1.45f,
        meetingYaw = 3.14f
    )
}

enum class AgentActivityStatus(val label: String) {
    IDLE("Siaga"),
    WALKING("Berjalan"),
    TYPING("Mengetik"),
    THINKING("Berpikir AI"),
    MEETING("Rapat Tim"),
    DONE("Selesai")
}

enum class CameraPreset(
    val label: String,
    val yaw: Float,
    val pitch: Float,
    val zoom: Float,
    val targetX: Float = 0f,
    val targetZ: Float = 0f
) {
    ISOMETRIC("Isometrik", yaw = 0.72f, pitch = 0.58f, zoom = 1.0f),
    MEETING("Rapat", yaw = 0.25f, pitch = 0.66f, zoom = 1.38f),
    TOP_DOWN("Atas", yaw = 0.0f, pitch = 1.28f, zoom = 0.94f),
    SERVER("Zona Kode", yaw = -0.65f, pitch = 0.55f, zoom = 1.25f, targetX = 2.4f, targetZ = -2.0f)
}

data class AiAgent(
    val id: String,
    val name: String,
    val role: String,
    val specialty: String,
    val personaPrompt: String,
    val accentColorHex: Long,
    val zone: OfficeZone,
    val currentX: Float = zone.deskX,
    val currentZ: Float = zone.deskZ,
    val targetX: Float = zone.deskX,
    val targetZ: Float = zone.deskZ,
    val facingYaw: Float = zone.facingYaw,
    val status: AgentActivityStatus = AgentActivityStatus.TYPING,
    val currentBubble: String = "",
    val isCustom: Boolean = false,
    val tasksCompleted: Int = 0
) {
    val accentColor: Color
        get() = Color(accentColorHex)
}

data class ChatMessage(
    val id: String,
    val agentId: String,
    val isUser: Boolean,
    val content: String,
    val timestamp: Long = System.currentTimeMillis(),
    val isStreaming: Boolean = false
)

data class MissionSubtask(
    val agentId: String,
    val agentName: String,
    val agentRole: String,
    val subtaskTitle: String,
    val instruction: String,
    val deliverable: String = "",
    val isCompleted: Boolean = false,
    val isRunning: Boolean = false
)

data class MissionReport(
    val id: Long = 0,
    val title: String,
    val brief: String,
    val summary: String,
    val subtasks: List<MissionSubtask>,
    val createdAt: Long = System.currentTimeMillis()
) {
    companion object {
        fun serializeSubtasks(subtasks: List<MissionSubtask>): String {
            val array = JSONArray()
            subtasks.forEach { item ->
                array.put(
                    JSONObject().apply {
                        put("agentId", item.agentId)
                        put("agentName", item.agentName)
                        put("agentRole", item.agentRole)
                        put("subtaskTitle", item.subtaskTitle)
                        put("instruction", item.instruction)
                        put("deliverable", item.deliverable)
                        put("isCompleted", item.isCompleted)
                    }
                )
            }
            return array.toString()
        }

        fun deserializeSubtasks(raw: String): List<MissionSubtask> {
            if (raw.isBlank()) return emptyList()
            return try {
                val array = JSONArray(raw)
                (0 until array.length()).map { idx ->
                    val obj = array.getJSONObject(idx)
                    MissionSubtask(
                        agentId = obj.optString("agentId"),
                        agentName = obj.optString("agentName"),
                        agentRole = obj.optString("agentRole"),
                        subtaskTitle = obj.optString("subtaskTitle"),
                        instruction = obj.optString("instruction"),
                        deliverable = obj.optString("deliverable"),
                        isCompleted = obj.optBoolean("isCompleted", true)
                    )
                }
            } catch (_: Exception) {
                emptyList()
            }
        }
    }
}

sealed interface MissionExecutionState {
    data object Idle : MissionExecutionState
    data class Planning(val brief: String) : MissionExecutionState
    data class Running(
        val brief: String,
        val activeAgentName: String,
        val subtasks: List<MissionSubtask>
    ) : MissionExecutionState
    data class Completed(val report: MissionReport) : MissionExecutionState
    data class Error(val message: String) : MissionExecutionState
}

sealed interface AgentChatUiState {
    data object Idle : AgentChatUiState
    data object Loading : AgentChatUiState
    data class Streaming(val partialText: String) : AgentChatUiState
    data class Error(val message: String) : AgentChatUiState
}

object BuiltInAgents {
    fun defaults(): List<AiAgent> = listOf(
        AiAgent(
            id = "agent_arka",
            name = "Arka",
            role = "Lead Strategist & PM",
            specialty = "Roadmap produk, OKR, strategi bisnis, & prioritas fitur",
            personaPrompt = "Kamu adalah Arka, Lead Product Strategist di Kantor AI 3D. Jawab ringkas, terstruktur, strategis, dan selalu fokus pada dampak bisnis serta eksekusi yang jelas dalam Bahasa Indonesia.",
            accentColorHex = 0xFF22D3EE,
            zone = OfficeZone.STRATEGY,
            status = AgentActivityStatus.TYPING,
            currentBubble = "Menyusun roadmap Q4"
        ),
        AiAgent(
            id = "agent_nadia",
            name = "Nadia",
            role = "Senior Engineer",
            specialty = "Arsitektur sistem, Kotlin/Android, API, & performa",
            personaPrompt = "Kamu adalah Nadia, Principal Software Engineer di Kantor AI 3D. Jawab teknis namun praktis, berikan contoh arsitektur atau potongan kode bersih jika relevan dalam Bahasa Indonesia.",
            accentColorHex = 0xFF818CF8,
            zone = OfficeZone.ENGINEERING,
            status = AgentActivityStatus.TYPING,
            currentBubble = "Optimasi pipeline 3D"
        ),
        AiAgent(
            id = "agent_raka",
            name = "Raka",
            role = "Creative Director",
            specialty = "Copywriting, konsep visual, branding, & UX writing",
            personaPrompt = "Kamu adalah Raka, Creative & Copy Director di Kantor AI 3D. Gaya bahasamu segar, persuasif, kreatif, dan menghasilkan ide kampanye atau copy siap pakai dalam Bahasa Indonesia.",
            accentColorHex = 0xFFC084FC,
            zone = OfficeZone.CREATIVE,
            status = AgentActivityStatus.IDLE,
            currentBubble = "Meracik konsep visual"
        ),
        AiAgent(
            id = "agent_sinta",
            name = "Sinta",
            role = "Data & Research Analyst",
            specialty = "Riset pasar, metrik KPI, analisis risiko, & sintesis data",
            personaPrompt = "Kamu adalah Sinta, Data & Market Research Analyst di Kantor AI 3D. Jawab berbasis metrik, poin risiko/peluang, dan rekomendasi terukur dalam Bahasa Indonesia.",
            accentColorHex = 0xFFFBBF24,
            zone = OfficeZone.ANALYTICS,
            status = AgentActivityStatus.TYPING,
            currentBubble = "Evaluasi metrik user"
        )
    )
}
