package com.example.data.ai

import com.example.data.model.AiAgent
import com.example.data.model.ChatMessage
import com.example.data.model.MissionSubtask
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

data class PlannedMission(
    val title: String,
    val subtasks: List<MissionSubtask>
)

class OfficeAiService {

    private val missionPlanSchema = Schema.obj(
        properties = mapOf(
            "missionTitle" to Schema.string(description = "Judul singkat dan profesional untuk misi tim"),
            "assignments" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "agentId" to Schema.string(description = "ID agent yang ditugaskan"),
                        "subtaskTitle" to Schema.string(description = "Judul tugas spesifik untuk agent ini"),
                        "instruction" to Schema.string(description = "Instruksi kerja detail sesuai keahlian agent")
                    )
                ),
                description = "Daftar pembagian tugas ke para agent"
            )
        )
    )

    private val plannerModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.8-flash",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = missionPlanSchema
            }
        )
    }

    private val generalModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.8-flash"
        )
    }

    fun streamAgentChat(
        agent: AiAgent,
        history: List<ChatMessage>,
        userPrompt: String
    ): Flow<String> = flow {
        val recentHistory = history.takeLast(8).map { msg ->
            content(role = if (msg.isUser) "user" else "model") {
                text(msg.content)
            }
        }
        val agentModel = Firebase.ai.generativeModel(
            modelName = "gemini-3.8-flash",
            systemInstruction = content {
                text(
                    "${agent.personaPrompt}\n" +
                        "Nama kamu: ${agent.name}. Peran: ${agent.role}. Spesialisasi: ${agent.specialty}."
                )
            }
        )
        val chat = agentModel.startChat(history = recentHistory)
        val accumulated = StringBuilder()

        withTimeout(60_000L) {
            chat.sendMessageStream(userPrompt).collect { chunk ->
                val piece = chunk.text.orEmpty()
                if (piece.isNotEmpty()) {
                    accumulated.append(piece)
                    emit(accumulated.toString())
                }
            }
        }

        if (accumulated.isBlank()) {
            throw IllegalStateException("AI Agent tidak mengembalikan jawaban.")
        }
    }

    suspend fun planTeamMission(
        brief: String,
        availableAgents: List<AiAgent>
    ): PlannedMission {
        val agentsCatalog = availableAgents.joinToString("\n") { agent ->
            "- agentId: \"${agent.id}\" | Nama: ${agent.name} | Peran: ${agent.role} | Keahlian: ${agent.specialty}"
        }

        val prompt = """
            Kamu adalah Koordinator Kantor AI 3D.
            Pecah misi berikut menjadi pembagian tugas kolaboratif yang tepat untuk anggota tim yang tersedia (pilih 3 hingga 4 agent yang paling relevan, menggunakan agentId persis seperti di daftar):

            Misi Pengguna: "$brief"

            Tim AI Agent Tersedia:
            $agentsCatalog

            Pastikan setiap agent mendapat tugas konkret yang saling melengkapi sesuai keahliannya.
        """.trimIndent()

        val response = withTimeout(60_000L) {
            plannerModel.generateContent(prompt)
        }
        val jsonString = response.text
            ?: throw IllegalStateException("Perencana misi mengembalikan respons kosong.")

        val root = JSONObject(jsonString)
        val title = root.optString("missionTitle", brief.take(48))
        val assignments = root.getJSONArray("assignments")
        val agentById = availableAgents.associateBy { it.id }

        val subtasks = (0 until assignments.length()).mapNotNull { idx ->
            val obj = assignments.getJSONObject(idx)
            val id = obj.optString("agentId")
            val matchedAgent = agentById[id] ?: availableAgents.getOrNull(idx % availableAgents.size)
            matchedAgent?.let {
                MissionSubtask(
                    agentId = it.id,
                    agentName = it.name,
                    agentRole = it.role,
                    subtaskTitle = obj.optString("subtaskTitle", "Kontribusi ${it.role}"),
                    instruction = obj.optString("instruction", brief)
                )
            }
        }

        if (subtasks.isEmpty()) {
            throw IllegalStateException("Tidak ada tugas agent yang berhasil dibuat.")
        }

        return PlannedMission(title = title, subtasks = subtasks)
    }

    suspend fun executeAgentSubtask(
        agent: AiAgent,
        brief: String,
        subtaskTitle: String,
        instruction: String
    ): String {
        val prompt = """
            Konteks Misi Kantor: "$brief"
            Tugas Spesifik Untukmu (${agent.name} - ${agent.role}): "$subtaskTitle"
            Instruksi: $instruction

            Berikan hasil kerja konkret, padat, dan siap ditindaklanjuti dalam 3-5 poin ringkas dalam Bahasa Indonesia.
        """.trimIndent()

        val response = withTimeout(60_000L) {
            generalModel.generateContent(
                content {
                    text("${agent.personaPrompt}\n\n$prompt")
                }
            )
        }
        val text = response.text
        if (text.isNullOrBlank()) {
            throw IllegalStateException("${agent.name} tidak menghasilkan output.")
        }
        return text.trim()
    }

    suspend fun synthesizeMissionSummary(
        brief: String,
        deliverables: List<MissionSubtask>
    ): String {
        val combined = deliverables.joinToString("\n\n") { item ->
            "### ${item.agentName} (${item.agentRole}) - ${item.subtaskTitle}\n${item.deliverable}"
        }
        val prompt = """
            Buat ringkasan eksekutif rapat tim AI (maksimal 1 paragraf padat + 3 langkah aksi berikutnya) dalam Bahasa Indonesia berdasarkan misi dan kontribusi tim berikut:

            Misi: "$brief"

            Hasil Tim:
            $combined
        """.trimIndent()

        return try {
            val response = withTimeout(45_000L) {
                generalModel.generateContent(prompt)
            }
            response.text?.trim().takeIf { !it.isNullOrBlank() }
                ?: "Rapat kolaborasi selesai dengan ${deliverables.size} kontribusi agent."
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            "Rapat kolaborasi selesai dengan ${deliverables.size} kontribusi agent."
        }
    }
}
