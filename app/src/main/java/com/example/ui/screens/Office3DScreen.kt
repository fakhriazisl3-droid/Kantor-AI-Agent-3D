package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AgentChatUiState
import com.example.data.model.AiAgent
import com.example.data.model.CameraPreset
import com.example.data.model.ChatMessage
import com.example.data.model.MissionExecutionState
import com.example.data.model.OfficeZone
import com.example.engine3d.Office3DViewport
import com.example.ui.components.AgentWorkspaceSheet
import com.example.ui.components.HireAgentDialog
import com.example.ui.components.MissionProgressBanner
import com.example.ui.theme.EmeraldOnline

@Composable
fun Office3DScreen(
    agents: List<AiAgent>,
    selectedAgentId: String?,
    selectedAgentMessages: List<ChatMessage>,
    chatUiState: AgentChatUiState,
    activePreset: CameraPreset,
    presetTrigger: Int,
    isMeetingActive: Boolean,
    missionState: MissionExecutionState,
    onSelectAgent: (String?) -> Unit,
    onSelectCameraPreset: (CameraPreset) -> Unit,
    onToggleStandup: () -> Unit,
    onSendAgentMessage: (String) -> Unit,
    onClearAgentChat: () -> Unit,
    onStartTeamMission: (String) -> Unit,
    onDismissMissionOverlay: () -> Unit,
    onHireAgent: (String, String, String, String, OfficeZone, Long) -> Unit,
    modifier: Modifier = Modifier
) {
    var missionBrief by rememberSaveable { mutableStateOf("") }
    var showHireDialog by remember { mutableStateOf(false) }

    val selectedAgent = agents.firstOrNull { it.id == selectedAgentId }
    val isMissionBusy = missionState is MissionExecutionState.Planning ||
        missionState is MissionExecutionState.Running

    val quickMissionIdeas = listOf(
        "Strategi peluncuran aplikasi AI Edukasi",
        "Arsitektur backend & UI aplikasi Fintech",
        "Rencana kampanye konten Ramadan"
    )

    Box(modifier = modifier.fillMaxSize()) {
        // 1. Real-time Interactive 3D Office Canvas
        Office3DViewport(
            agents = agents,
            selectedAgentId = selectedAgentId,
            activePreset = activePreset,
            presetTrigger = presetTrigger,
            isMeetingActive = isMeetingActive,
            onAgentTapped = { agent -> onSelectAgent(agent.id) },
            onBackgroundTapped = { onSelectAgent(null) },
            modifier = Modifier.fillMaxSize()
        )

        // 2. Top Floating Architectural HUD
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(top = 8.dp)
                .align(Alignment.TopCenter),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Surface(
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                shape = RoundedCornerShape(20.dp),
                tonalElevation = 6.dp,
                modifier = Modifier
                    .padding(horizontal = 14.dp)
                    .widthIn(max = 720.dp)
                    .fillMaxWidth()
                    .border(
                        1.dp,
                        MaterialTheme.colorScheme.outline.copy(alpha = 0.65f),
                        RoundedCornerShape(20.dp)
                    )
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.ViewInAr,
                            contentDescription = "Ikon Kantor 3D",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }

                    Spacer(modifier = Modifier.width(10.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Kantor AI 3D",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(if (isMeetingActive) MaterialTheme.colorScheme.primary else EmeraldOnline)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isMeetingActive) {
                                    "Rapat AI Aktif • ${agents.size} Agent"
                                } else {
                                    "${agents.size} Agent Online • Geser 3D"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    // Standup Meeting toggle button
                    Surface(
                        onClick = onToggleStandup,
                        color = if (isMeetingActive) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.testTag("toggle_meeting_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Groups,
                                contentDescription = "Kumpulkan Rapat AI",
                                tint = if (isMeetingActive) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (isMeetingActive) "Bubarkan" else "Rapat",
                                style = MaterialTheme.typography.labelLarge,
                                color = if (isMeetingActive) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(6.dp))

                    // Hire custom agent button
                    Surface(
                        onClick = { showHireDialog = true },
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.testTag("open_hire_dialog_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = "Rekrut Agent Baru",
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(2.dp))
                            Text(
                                text = "Rekrut",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                }
            }

            // Camera Presets Row
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.widthIn(max = 720.dp)
            ) {
                items(CameraPreset.entries) { preset ->
                    val selected = activePreset == preset
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectCameraPreset(preset) },
                        label = {
                            Text(
                                text = preset.label,
                                style = MaterialTheme.typography.labelMedium
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.CameraAlt,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp)
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                        ),
                        modifier = Modifier.testTag("camera_preset_${preset.name.lowercase()}")
                    )
                }
            }

            // Live Mission Progress Banner
            if (missionState !is MissionExecutionState.Idle) {
                MissionProgressBanner(
                    missionState = missionState,
                    onDismiss = onDismissMissionOverlay,
                    modifier = Modifier
                        .padding(horizontal = 14.dp, vertical = 4.dp)
                        .widthIn(max = 720.dp)
                )
            }
        }

        // 3. Bottom Command Dock (Agent Quick Strip + Multi-Agent Mission Bar)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .imePadding()
                .padding(bottom = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Quick Agent Avatars Strip
            LazyRow(
                contentPadding = PaddingValues(horizontal = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.widthIn(max = 720.dp)
            ) {
                items(agents, key = { it.id }) { agent ->
                    val isSelected = agent.id == selectedAgentId
                    Surface(
                        onClick = { onSelectAgent(agent.id) },
                        color = if (isSelected) {
                            agent.accentColor.copy(alpha = 0.28f)
                        } else {
                            MaterialTheme.colorScheme.surface.copy(alpha = 0.88f)
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .border(
                                1.2.dp,
                                if (isSelected) agent.accentColor else MaterialTheme.colorScheme.outline.copy(alpha = 0.6f),
                                RoundedCornerShape(14.dp)
                            )
                            .testTag("agent_pill_${agent.id}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(agent.accentColor),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = agent.name.take(1),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color(0xFF090F1D),
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Column {
                                Text(
                                    text = agent.name,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = agent.status.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = agent.accentColor
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Quick Mission Idea Chips
            LazyRow(
                contentPadding = PaddingValues(horizontal = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.widthIn(max = 720.dp)
            ) {
                items(quickMissionIdeas) { idea ->
                    AssistChip(
                        onClick = {
                            if (!isMissionBusy) {
                                onStartTeamMission(idea)
                            }
                        },
                        label = {
                            Text(
                                text = idea,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(14.dp)
                            )
                        },
                        colors = AssistChipDefaults.assistChipColors(
                            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Team Mission Input Card
            Surface(
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.93f),
                shape = RoundedCornerShape(20.dp),
                tonalElevation = 8.dp,
                modifier = Modifier
                    .padding(horizontal = 14.dp)
                    .widthIn(max = 720.dp)
                    .fillMaxWidth()
                    .border(
                        1.dp,
                        MaterialTheme.colorScheme.outline.copy(alpha = 0.7f),
                        RoundedCornerShape(20.dp)
                    )
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = missionBrief,
                        onValueChange = { missionBrief = it },
                        placeholder = {
                            Text(
                                text = "Beri misi kolaborasi tim AI...",
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(
                            onSend = {
                                if (missionBrief.isNotBlank() && !isMissionBusy) {
                                    onStartTeamMission(missionBrief)
                                    missionBrief = ""
                                }
                            }
                        ),
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = Color.Transparent,
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("mission_brief_input")
                    )

                    Spacer(modifier = Modifier.width(8.dp))

                    FilledIconButton(
                        onClick = {
                            if (missionBrief.isNotBlank()) {
                                onStartTeamMission(missionBrief)
                                missionBrief = ""
                            }
                        },
                        enabled = missionBrief.isNotBlank() && !isMissionBusy,
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("launch_mission_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = "Mulai misi tim AI"
                        )
                    }
                }
            }
        }
    }

    // Selected Agent Bottom Sheet
    if (selectedAgent != null) {
        AgentWorkspaceSheet(
            agent = selectedAgent,
            messages = selectedAgentMessages,
            chatUiState = chatUiState,
            onSendMessage = onSendAgentMessage,
            onClearChat = onClearAgentChat,
            onDismiss = { onSelectAgent(null) }
        )
    }

    // Hire New Agent Dialog
    if (showHireDialog) {
        HireAgentDialog(
            onDismiss = { showHireDialog = false },
            onConfirmHire = onHireAgent
        )
    }
}
