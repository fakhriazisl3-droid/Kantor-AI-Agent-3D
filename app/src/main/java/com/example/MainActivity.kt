package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Assignment
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material.icons.outlined.Assignment
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.ViewInAr
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.firebase.configureAppCheck
import com.example.ui.OfficeViewModel
import com.example.ui.screens.AgentsDirectoryScreen
import com.example.ui.screens.MissionsBoardScreen
import com.example.ui.screens.Office3DScreen
import com.example.ui.theme.KantorAiTheme

private enum class OfficeDestination(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    OFFICE_3D(
        route = "office_3d",
        label = "Kantor 3D",
        selectedIcon = Icons.Filled.ViewInAr,
        unselectedIcon = Icons.Outlined.ViewInAr
    ),
    AGENTS(
        route = "agents_directory",
        label = "Tim Agent",
        selectedIcon = Icons.Filled.Groups,
        unselectedIcon = Icons.Outlined.Groups
    ),
    MISSIONS(
        route = "missions_board",
        label = "Papan Misi",
        selectedIcon = Icons.Filled.Assignment,
        unselectedIcon = Icons.Outlined.Assignment
    )
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check with launch intent before UI or ViewModels
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            KantorAiTheme {
                KantorAiApp()
            }
        }
    }
}

@Composable
fun KantorAiApp(
    viewModel: OfficeViewModel = viewModel()
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination

    val agents by viewModel.agents.collectAsStateWithLifecycle()
    val selectedAgentId by viewModel.selectedAgentId.collectAsStateWithLifecycle()
    val selectedMessages by viewModel.selectedAgentMessages.collectAsStateWithLifecycle()
    val chatUiState by viewModel.chatUiState.collectAsStateWithLifecycle()
    val activePreset by viewModel.activePreset.collectAsStateWithLifecycle()
    val presetTrigger by viewModel.presetTrigger.collectAsStateWithLifecycle()
    val isMeetingActive by viewModel.isMeetingActive.collectAsStateWithLifecycle()
    val missionState by viewModel.missionState.collectAsStateWithLifecycle()
    val missionReports by viewModel.missionReports.collectAsStateWithLifecycle()

    fun navigateTo(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        if (useRail) {
            Row(modifier = Modifier.fillMaxSize()) {
                NavigationRail(
                    containerColor = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxHeight()
                ) {
                    OfficeDestination.entries.forEach { dest ->
                        val selected = currentDestination?.hierarchy?.any { it.route == dest.route } == true
                        NavigationRailItem(
                            selected = selected,
                            onClick = { navigateTo(dest.route) },
                            icon = {
                                Icon(
                                    imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                    contentDescription = dest.label
                                )
                            },
                            label = { Text(dest.label) },
                            modifier = Modifier.testTag("nav_${dest.route}")
                        )
                    }
                }

                OfficeNavHost(
                    navController = navController,
                    agents = agents,
                    selectedAgentId = selectedAgentId,
                    selectedMessages = selectedMessages,
                    chatUiState = chatUiState,
                    activePreset = activePreset,
                    presetTrigger = presetTrigger,
                    isMeetingActive = isMeetingActive,
                    missionState = missionState,
                    missionReports = missionReports,
                    viewModel = viewModel,
                    onJumpToOffice = { navigateTo(OfficeDestination.OFFICE_3D.route) },
                    modifier = Modifier.weight(1f)
                )
            }
        } else {
            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                bottomBar = {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        windowInsets = WindowInsets.navigationBars
                    ) {
                        OfficeDestination.entries.forEach { dest ->
                            val selected = currentDestination?.hierarchy?.any { it.route == dest.route } == true
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTo(dest.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = dest.label
                                    )
                                },
                                label = { Text(dest.label) },
                                modifier = Modifier.testTag("nav_${dest.route}")
                            )
                        }
                    }
                }
            ) { innerPadding ->
                OfficeNavHost(
                    navController = navController,
                    agents = agents,
                    selectedAgentId = selectedAgentId,
                    selectedMessages = selectedMessages,
                    chatUiState = chatUiState,
                    activePreset = activePreset,
                    presetTrigger = presetTrigger,
                    isMeetingActive = isMeetingActive,
                    missionState = missionState,
                    missionReports = missionReports,
                    viewModel = viewModel,
                    onJumpToOffice = { navigateTo(OfficeDestination.OFFICE_3D.route) },
                    modifier = Modifier.padding(innerPadding)
                )
            }
        }
    }
}

@Composable
private fun OfficeNavHost(
    navController: androidx.navigation.NavHostController,
    agents: List<com.example.data.model.AiAgent>,
    selectedAgentId: String?,
    selectedMessages: List<com.example.data.model.ChatMessage>,
    chatUiState: com.example.data.model.AgentChatUiState,
    activePreset: com.example.data.model.CameraPreset,
    presetTrigger: Int,
    isMeetingActive: Boolean,
    missionState: com.example.data.model.MissionExecutionState,
    missionReports: List<com.example.data.model.MissionReport>,
    viewModel: OfficeViewModel,
    onJumpToOffice: () -> Unit,
    modifier: Modifier = Modifier
) {
    NavHost(
        navController = navController,
        startDestination = OfficeDestination.OFFICE_3D.route,
        modifier = modifier.fillMaxSize()
    ) {
        composable(OfficeDestination.OFFICE_3D.route) {
            Office3DScreen(
                agents = agents,
                selectedAgentId = selectedAgentId,
                selectedAgentMessages = selectedMessages,
                chatUiState = chatUiState,
                activePreset = activePreset,
                presetTrigger = presetTrigger,
                isMeetingActive = isMeetingActive,
                missionState = missionState,
                onSelectAgent = viewModel::selectAgent,
                onSelectCameraPreset = viewModel::selectCameraPreset,
                onToggleStandup = viewModel::toggleStandupMeeting,
                onSendAgentMessage = viewModel::sendMessageToSelectedAgent,
                onClearAgentChat = viewModel::clearSelectedAgentChat,
                onStartTeamMission = viewModel::startTeamMission,
                onDismissMissionOverlay = viewModel::dismissMissionOverlay,
                onHireAgent = viewModel::hireCustomAgent
            )
        }

        composable(OfficeDestination.AGENTS.route) {
            AgentsDirectoryScreen(
                agents = agents,
                onOpenAgentIn3D = { agent ->
                    viewModel.selectAgent(agent.id)
                    onJumpToOffice()
                },
                onHireAgent = viewModel::hireCustomAgent,
                onDeleteCustomAgent = viewModel::deleteCustomAgent
            )
        }

        composable(OfficeDestination.MISSIONS.route) {
            MissionsBoardScreen(
                reports = missionReports,
                onDeleteReport = viewModel::deleteMissionReport
            )
        }
    }
}
