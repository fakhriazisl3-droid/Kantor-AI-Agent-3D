package com.example.ui

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ai.OfficeAiService
import com.example.data.local.OfficeDatabase
import com.example.data.local.OfficeRepository
import com.example.data.model.AgentActivityStatus
import com.example.data.model.AgentChatUiState
import com.example.data.model.AiAgent
import com.example.data.model.BuiltInAgents
import com.example.data.model.CameraPreset
import com.example.data.model.ChatMessage
import com.example.data.model.MissionExecutionState
import com.example.data.model.MissionReport
import com.example.data.model.OfficeZone
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.random.Random

private const val TAG = "OfficeViewModel"

class OfficeViewModel(application: Application) : AndroidViewModel(application) {

    private val database = OfficeDatabase.getInstance(application)
    private val repository = OfficeRepository(database)
    private val aiService = OfficeAiService()

    private val _agents = MutableStateFlow(BuiltInAgents.defaults())
    val agents: StateFlow<List<AiAgent>> = _agents.asStateFlow()

    private val _selectedAgentId = MutableStateFlow<String?>(null)
    val selectedAgentId: StateFlow<String?> = _selectedAgentId.asStateFlow()

    private val _activePreset = MutableStateFlow(CameraPreset.ISOMETRIC)
    val activePreset: StateFlow<CameraPreset> = _activePreset.asStateFlow()

    private val _presetTrigger = MutableStateFlow(0)
    val presetTrigger: StateFlow<Int> = _presetTrigger.asStateFlow()

    private val _chatUiState = MutableStateFlow<AgentChatUiState>(AgentChatUiState.Idle)
    val chatUiState: StateFlow<AgentChatUiState> = _chatUiState.asStateFlow()

    private val _missionState = MutableStateFlow<MissionExecutionState>(MissionExecutionState.Idle)
    val missionState: StateFlow<MissionExecutionState> = _missionState.asStateFlow()

    private val _isMeetingActive = MutableStateFlow(false)
    val isMeetingActive: StateFlow<Boolean> = _isMeetingActive.asStateFlow()

    private val _builtInTaskCounts = MutableStateFlow<Map<String, Int>>(emptyMap())

    val missionReports: StateFlow<List<MissionReport>> = repository.observeMissions()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val selectedAgentMessages: StateFlow<List<ChatMessage>> = _selectedAgentId
        .flatMapLatest { id ->
            if (id == null) flowOf(emptyList()) else repository.observeMessages(id)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private var chatJob: Job? = null
    private var missionJob: Job? = null

    init {
        observeCustomAgents()
        start3DSimulationLoop()
    }

    private fun observeCustomAgents() {
        viewModelScope.launch {
            repository.observeCustomAgents().collect { customList ->
                _agents.update { current ->
                    val currentMap = current.associateBy { it.id }
                    val builtIns = BuiltInAgents.defaults().map { def ->
                        currentMap[def.id] ?: def
                    }
                    val customs = customList.mapIndexed { index, custom ->
                        val existing = currentMap[custom.id]
                        if (existing != null) {
                            existing.copy(
                                name = custom.name,
                                role = custom.role,
                                specialty = custom.specialty,
                                personaPrompt = custom.personaPrompt,
                                accentColorHex = custom.accentColorHex,
                                tasksCompleted = custom.tasksCompleted
                            )
                        } else {
                            // Offset custom agent slightly near their assigned zone so they don't overlap desk occupant
                            val offsetAngle = (index + 1) * 0.9f
                            val spawnX = (custom.zone.deskX + kotlin.math.cos(offsetAngle) * 1.15f).coerceIn(-5.0f, 5.0f)
                            val spawnZ = (custom.zone.deskZ + kotlin.math.sin(offsetAngle) * 1.0f).coerceIn(-5.0f, 5.0f)
                            custom.copy(
                                currentX = spawnX,
                                currentZ = spawnZ,
                                targetX = spawnX,
                                targetZ = spawnZ
                            )
                        }
                    }
                    builtIns + customs
                }
            }
        }
    }

    private fun start3DSimulationLoop() {
        viewModelScope.launch {
            var tickCount = 0
            while (true) {
                delay(33L)
                tickCount++
                val meetingOn = _isMeetingActive.value

                _agents.update { list ->
                    list.mapIndexed { idx, agent ->
                        val dx = agent.targetX - agent.currentX
                        val dz = agent.targetZ - agent.currentZ
                        val dist = hypot(dx, dz)

                        if (dist > 0.06f) {
                            val step = 0.068f
                            val ratio = (step / dist).coerceAtMost(1f)
                            val nx = agent.currentX + dx * ratio
                            val nz = agent.currentZ + dz * ratio
                            val walkYaw = atan2(-dx, -dz)
                            agent.copy(
                                currentX = nx,
                                currentZ = nz,
                                facingYaw = walkYaw,
                                status = if (agent.status == AgentActivityStatus.THINKING) {
                                    AgentActivityStatus.THINKING
                                } else {
                                    AgentActivityStatus.WALKING
                                }
                            )
                        } else {
                            val arrivedStatus = when {
                                agent.status == AgentActivityStatus.THINKING -> AgentActivityStatus.THINKING
                                meetingOn -> AgentActivityStatus.MEETING
                                agent.zone == OfficeZone.LOUNGE || hypot(agent.currentX - 0f, agent.currentZ - 4.5f) < 1.3f ->
                                    AgentActivityStatus.IDLE
                                else -> AgentActivityStatus.TYPING
                            }
                            val targetYaw = if (meetingOn) {
                                atan2(agent.currentX, agent.currentZ)
                            } else {
                                agent.zone.facingYaw
                            }
                            agent.copy(
                                currentX = agent.targetX,
                                currentZ = agent.targetZ,
                                facingYaw = targetYaw,
                                status = arrivedStatus
                            )
                        }
                    }
                }

                // Autonomous ambient office stroll every ~6 seconds when idle
                if (tickCount % 185 == 0 && !meetingOn && _missionState.value is MissionExecutionState.Idle) {
                    val candidates = _agents.value.filter {
                        it.status != AgentActivityStatus.THINKING && it.id != _selectedAgentId.value
                    }
                    if (candidates.isNotEmpty()) {
                        val chosen = candidates[Random.nextInt(candidates.size)]
                        val nearLounge = hypot(chosen.currentX, chosen.currentZ - 4.5f) < 1.3f
                        if (nearLounge) {
                            sendAgentToDesk(chosen.id, "Kembali bekerja")
                        } else {
                            moveAgent(
                                chosen.id,
                                targetX = Random.nextFloat() * 1.8f - 0.9f,
                                targetZ = 4.45f,
                                bubble = "Istirahat kopi"
                            )
                        }
                    }
                }
            }
        }
    }

    fun selectAgent(agentId: String?) {
        _selectedAgentId.value = agentId
        _chatUiState.value = AgentChatUiState.Idle
    }

    fun selectCameraPreset(preset: CameraPreset) {
        _activePreset.value = preset
        _presetTrigger.update { it + 1 }
    }

    fun toggleStandupMeeting() {
        if (_missionState.value is MissionExecutionState.Planning ||
            _missionState.value is MissionExecutionState.Running
        ) {
            return
        }
        val next = !_isMeetingActive.value
        _isMeetingActive.value = next
        if (next) {
            gatherAllAgentsToMeeting("Siap sinkronisasi tim")
            selectCameraPreset(CameraPreset.MEETING)
        } else {
            returnAllAgentsToDesks()
            selectCameraPreset(CameraPreset.ISOMETRIC)
        }
    }

    private fun gatherAllAgentsToMeeting(bubble: String) {
        _agents.update { list ->
            list.mapIndexed { idx, agent ->
                val angle = (idx.toFloat() / list.size.coerceAtLeast(1)) * (2f * Math.PI.toFloat())
                val mx = kotlin.math.cos(angle) * 1.48f
                val mz = kotlin.math.sin(angle) * 1.12f
                agent.copy(
                    targetX = mx,
                    targetZ = mz,
                    currentBubble = bubble
                )
            }
        }
    }

    private fun returnAllAgentsToDesks() {
        _agents.update { list ->
            list.mapIndexed { idx, agent ->
                val dx = if (agent.isCustom) {
                    (agent.zone.deskX + kotlin.math.cos(idx * 0.9f) * 1.1f).coerceIn(-5f, 5f)
                } else {
                    agent.zone.deskX
                }
                val dz = if (agent.isCustom) {
                    (agent.zone.deskZ + kotlin.math.sin(idx * 0.9f) * 0.95f).coerceIn(-5f, 5f)
                } else {
                    agent.zone.deskZ
                }
                agent.copy(
                    targetX = dx,
                    targetZ = dz,
                    currentBubble = "Fokus di meja kerja"
                )
            }
        }
    }

    private fun sendAgentToDesk(agentId: String, bubble: String) {
        _agents.update { list ->
            list.map { agent ->
                if (agent.id == agentId) {
                    agent.copy(targetX = agent.zone.deskX, targetZ = agent.zone.deskZ, currentBubble = bubble)
                } else {
                    agent
                }
            }
        }
    }

    private fun moveAgent(agentId: String, targetX: Float, targetZ: Float, bubble: String) {
        _agents.update { list ->
            list.map { agent ->
                if (agent.id == agentId) {
                    agent.copy(targetX = targetX, targetZ = targetZ, currentBubble = bubble)
                } else {
                    agent
                }
            }
        }
    }

    fun sendMessageToSelectedAgent(promptText: String) {
        val trimmed = promptText.trim()
        val agent = _agents.value.firstOrNull { it.id == _selectedAgentId.value } ?: return
        if (trimmed.isEmpty()) return

        chatJob?.cancel()
        chatJob = viewModelScope.launch {
            val historySnapshot = selectedAgentMessages.value
            val userMsg = ChatMessage(
                id = UUID.randomUUID().toString(),
                agentId = agent.id,
                isUser = true,
                content = trimmed
            )
            repository.saveMessage(userMsg)

            _chatUiState.value = AgentChatUiState.Loading
            updateAgentStatus(agent.id, AgentActivityStatus.THINKING, "Menganalisis tugas...")

            var latestText = ""
            try {
                aiService.streamAgentChat(agent, historySnapshot, trimmed).collect { accumulated ->
                    latestText = accumulated
                    _chatUiState.value = AgentChatUiState.Streaming(accumulated)
                }
                if (latestText.isNotBlank()) {
                    repository.saveMessage(
                        ChatMessage(
                            id = UUID.randomUUID().toString(),
                            agentId = agent.id,
                            isUser = false,
                            content = latestText
                        )
                    )
                    incrementAgentTasks(agent)
                    _chatUiState.value = AgentChatUiState.Idle
                    updateAgentStatus(agent.id, AgentActivityStatus.TYPING, "Selesai menjawab")
                } else {
                    _chatUiState.value = AgentChatUiState.Error("Agent tidak mengembalikan jawaban.")
                    updateAgentStatus(agent.id, AgentActivityStatus.IDLE, "Menunggu instruksi")
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Agent chat timed out", e)
                _chatUiState.value = AgentChatUiState.Error("Waktu koneksi Gemini habis (60 dtk). Coba lagi.")
                updateAgentStatus(agent.id, AgentActivityStatus.IDLE, "Koneksi timeout")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Agent chat failed", e)
                _chatUiState.value = AgentChatUiState.Error(
                    e.localizedMessage ?: "Gagal menghubungi Gemini AI."
                )
                updateAgentStatus(agent.id, AgentActivityStatus.IDLE, "Gangguan AI")
            }
        }
    }

    fun clearSelectedAgentChat() {
        val id = _selectedAgentId.value ?: return
        viewModelScope.launch {
            repository.clearChat(id)
            _chatUiState.value = AgentChatUiState.Idle
        }
    }

    fun startTeamMission(briefText: String) {
        val brief = briefText.trim()
        if (brief.isEmpty()) return

        missionJob?.cancel()
        missionJob = viewModelScope.launch {
            _isMeetingActive.value = true
            gatherAllAgentsToMeeting("Menuju ruang rapat")
            selectCameraPreset(CameraPreset.MEETING)
            _missionState.value = MissionExecutionState.Planning(brief)

            try {
                val allAgents = _agents.value
                val planned = aiService.planTeamMission(brief, allAgents)
                var currentSubtasks = planned.subtasks

                _missionState.value = MissionExecutionState.Running(
                    brief = brief,
                    activeAgentName = currentSubtasks.firstOrNull()?.agentName.orEmpty(),
                    subtasks = currentSubtasks
                )

                for (i in currentSubtasks.indices) {
                    val step = currentSubtasks[i]
                    val agent = _agents.value.firstOrNull { it.id == step.agentId } ?: continue

                    currentSubtasks = currentSubtasks.mapIndexed { idx, s ->
                        if (idx == i) s.copy(isRunning = true) else s
                    }
                    _missionState.value = MissionExecutionState.Running(
                        brief = brief,
                        activeAgentName = agent.name,
                        subtasks = currentSubtasks
                    )
                    updateAgentStatus(agent.id, AgentActivityStatus.THINKING, step.subtaskTitle.take(26))

                    val output = aiService.executeAgentSubtask(
                        agent = agent,
                        brief = brief,
                        subtaskTitle = step.subtaskTitle,
                        instruction = step.instruction
                    )

                    currentSubtasks = currentSubtasks.mapIndexed { idx, s ->
                        if (idx == i) s.copy(deliverable = output, isRunning = false, isCompleted = true) else s
                    }
                    _missionState.value = MissionExecutionState.Running(
                        brief = brief,
                        activeAgentName = agent.name,
                        subtasks = currentSubtasks
                    )
                    incrementAgentTasks(agent)
                    updateAgentStatus(agent.id, AgentActivityStatus.MEETING, "Kontribusi siap")
                }

                val summary = aiService.synthesizeMissionSummary(brief, currentSubtasks)
                val report = MissionReport(
                    title = planned.title,
                    brief = brief,
                    summary = summary,
                    subtasks = currentSubtasks
                )
                val savedId = repository.saveMission(report)
                val savedReport = report.copy(id = savedId)

                _missionState.value = MissionExecutionState.Completed(savedReport)
                _isMeetingActive.value = false
                returnAllAgentsToDesks()
                selectCameraPreset(CameraPreset.ISOMETRIC)
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Team mission timed out", e)
                _missionState.value = MissionExecutionState.Error("Eksekusi misi melebihi batas waktu. Coba brief lebih singkat.")
                _isMeetingActive.value = false
                returnAllAgentsToDesks()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Team mission failed", e)
                _missionState.value = MissionExecutionState.Error(
                    e.localizedMessage ?: "Gagal menjalankan misi tim AI."
                )
                _isMeetingActive.value = false
                returnAllAgentsToDesks()
            }
        }
    }

    fun dismissMissionOverlay() {
        if (_missionState.value !is MissionExecutionState.Planning &&
            _missionState.value !is MissionExecutionState.Running
        ) {
            _missionState.value = MissionExecutionState.Idle
        }
    }

    fun hireCustomAgent(
        name: String,
        role: String,
        specialty: String,
        personaPrompt: String,
        zone: OfficeZone,
        accentColorHex: Long
    ) {
        if (name.isBlank() || role.isBlank()) return
        val newAgent = AiAgent(
            id = "custom_${UUID.randomUUID().toString().take(8)}",
            name = name.trim(),
            role = role.trim(),
            specialty = specialty.trim().ifEmpty { role.trim() },
            personaPrompt = personaPrompt.trim().ifEmpty {
                "Kamu adalah ${name.trim()}, ${role.trim()} di Kantor AI 3D. Jawab solutif dan ringkas dalam Bahasa Indonesia."
            },
            accentColorHex = accentColorHex,
            zone = zone,
            isCustom = true
        )
        viewModelScope.launch {
            repository.saveCustomAgent(newAgent)
        }
    }

    fun deleteCustomAgent(agentId: String) {
        viewModelScope.launch {
            if (_selectedAgentId.value == agentId) {
                _selectedAgentId.value = null
            }
            repository.deleteCustomAgent(agentId)
        }
    }

    fun deleteMissionReport(missionId: Long) {
        viewModelScope.launch {
            repository.deleteMission(missionId)
        }
    }

    private fun updateAgentStatus(agentId: String, status: AgentActivityStatus, bubble: String) {
        _agents.update { list ->
            list.map { agent ->
                if (agent.id == agentId) {
                    agent.copy(status = status, currentBubble = bubble)
                } else {
                    agent
                }
            }
        }
    }

    private suspend fun incrementAgentTasks(agent: AiAgent) {
        if (agent.isCustom) {
            repository.incrementCustomAgentTasks(agent.id)
        } else {
            _builtInTaskCounts.update { map ->
                map + (agent.id to ((map[agent.id] ?: 0) + 1))
            }
        }
        _agents.update { list ->
            list.map {
                if (it.id == agent.id) it.copy(tasksCompleted = it.tasksCompleted + 1) else it
            }
        }
    }
}
