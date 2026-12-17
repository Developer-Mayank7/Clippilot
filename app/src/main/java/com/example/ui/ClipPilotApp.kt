package com.example.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AttachMoney
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ui.screens.AchievementsScreen
import com.example.ui.screens.AiAssistantScreen
import com.example.ui.screens.AiHubScreen
import com.example.ui.screens.ChannelAnalystScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.EarningsScreen
import com.example.ui.screens.SettingsBackupScreen
import com.example.ui.screens.StatsCalendarScreen
import com.example.ui.screens.TrackClipsScreen
import com.example.ui.screens.WeeklyReportScreen
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ElectricCyanContainer
import com.example.ui.theme.StudioObsidian
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary

object ClipPilotRoutes {
    const val DASHBOARD = "dashboard"
    const val TRACK = "track"
    const val EARNINGS = "earnings"
    const val STATS = "stats"
    const val AI_HUB = "ai_hub"
    const val AI_ASSISTANT = "ai_assistant"
    const val CHANNEL_ANALYST = "channel_analyst"
    const val WEEKLY_REPORTS = "weekly_reports"
    const val ACHIEVEMENTS = "achievements"
    const val SETTINGS = "settings"
}

private data class TopLevelNavItem(
    val route: String,
    val label: String,
    val icon: ImageVector,
    val testTag: String
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ClipPilotApp(vm: MainViewModel = viewModel()) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: ClipPilotRoutes.DASHBOARD

    val uiState by vm.uiState.collectAsStateWithLifecycle()
    val chatMessages by vm.chatMessages.collectAsStateWithLifecycle()
    val assistantState by vm.assistantState.collectAsStateWithLifecycle()
    val channelProfile by vm.channelProfile.collectAsStateWithLifecycle()
    val channelVideos by vm.channelVideos.collectAsStateWithLifecycle()
    val latestAnalysis by vm.latestAnalysis.collectAsStateWithLifecycle()
    val analystState by vm.analystState.collectAsStateWithLifecycle()
    val weeklyReports by vm.weeklyReports.collectAsStateWithLifecycle()
    val weeklyReportState by vm.weeklyReportState.collectAsStateWithLifecycle()
    val snackbarMessage by vm.snackbarMessage.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(snackbarMessage) {
        val msg = snackbarMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            vm.clearSnackbar()
        }
    }

    val topLevelItems = remember {
        listOf(
            TopLevelNavItem(ClipPilotRoutes.DASHBOARD, "Home", Icons.Filled.Dashboard, "nav_dashboard"),
            TopLevelNavItem(ClipPilotRoutes.TRACK, "Clips", Icons.Filled.Movie, "nav_track"),
            TopLevelNavItem(ClipPilotRoutes.EARNINGS, "Income", Icons.Filled.AttachMoney, "nav_earnings"),
            TopLevelNavItem(ClipPilotRoutes.STATS, "Stats", Icons.Filled.BarChart, "nav_stats"),
            TopLevelNavItem(ClipPilotRoutes.AI_HUB, "AI Hub", Icons.Filled.AutoAwesome, "nav_ai_hub")
        )
    }

    val isTopLevel = topLevelItems.any { it.route == currentRoute }
    val screenTitle = when (currentRoute) {
        ClipPilotRoutes.DASHBOARD -> "ClipPilot"
        ClipPilotRoutes.TRACK -> "Track Clips"
        ClipPilotRoutes.EARNINGS -> "Earnings"
        ClipPilotRoutes.STATS -> "Stats & Calendar"
        ClipPilotRoutes.AI_HUB -> "AI Hub"
        ClipPilotRoutes.AI_ASSISTANT -> "ClipPilot AI"
        ClipPilotRoutes.CHANNEL_ANALYST -> "Channel Analyst"
        ClipPilotRoutes.WEEKLY_REPORTS -> "Weekly AI Reports"
        ClipPilotRoutes.ACHIEVEMENTS -> "Achievements"
        ClipPilotRoutes.SETTINGS -> "Settings & Backup"
        else -> "ClipPilot"
    }

    fun navigateTopLevel(route: String) {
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

        Scaffold(
            containerColor = StudioObsidian,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                CenterAlignedTopAppBar(
                    colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                        containerColor = StudioSurface,
                        titleContentColor = TextPrimary
                    ),
                    navigationIcon = {
                        if (!isTopLevel) {
                            IconButton(onClick = { navController.popBackStack() }) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "Back",
                                    tint = TextPrimary
                                )
                            }
                        }
                    },
                    title = {
                        Text(
                            text = screenTitle,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                    },
                    actions = {
                        if (currentRoute != ClipPilotRoutes.SETTINGS) {
                            IconButton(
                                onClick = { navController.navigate(ClipPilotRoutes.SETTINGS) },
                                modifier = Modifier.testTag("open_settings_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Settings,
                                    contentDescription = "Settings and Backup",
                                    tint = TextPrimary
                                )
                            }
                        }
                    }
                )
            },
            bottomBar = {
                if (!useRail && isTopLevel) {
                    NavigationBar(containerColor = StudioSurface) {
                        topLevelItems.forEach { item ->
                            val selected = currentRoute == item.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTopLevel(item.route) },
                                icon = { Icon(item.icon, contentDescription = item.label) },
                                label = { Text(item.label) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = ElectricCyan,
                                    selectedTextColor = ElectricCyan,
                                    indicatorColor = ElectricCyanContainer,
                                    unselectedIconColor = TextMuted,
                                    unselectedTextColor = TextMuted
                                ),
                                modifier = Modifier.testTag(item.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail && isTopLevel) {
                    NavigationRail(containerColor = StudioSurface) {
                        topLevelItems.forEach { item ->
                            NavigationRailItem(
                                selected = currentRoute == item.route,
                                onClick = { navigateTopLevel(item.route) },
                                icon = { Icon(item.icon, contentDescription = item.label) },
                                label = { Text(item.label) }
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 680.dp)
                    ) {
                        NavHost(
                            navController = navController,
                            startDestination = ClipPilotRoutes.DASHBOARD
                        ) {
                            composable(ClipPilotRoutes.DASHBOARD) {
                                DashboardScreen(
                                    uiState = uiState,
                                    onAdjustEdited = vm::adjustTodayEdited,
                                    onAdjustUploaded = vm::adjustTodayUploaded,
                                    onAddClipEntry = vm::addClipEntry,
                                    onRefreshMotivation = vm::refreshAiMotivation,
                                    onOpenAiAssistant = { navController.navigate(ClipPilotRoutes.AI_ASSISTANT) },
                                    onOpenChannelAnalyst = { navController.navigate(ClipPilotRoutes.CHANNEL_ANALYST) },
                                    onOpenTrackClips = { navigateTopLevel(ClipPilotRoutes.TRACK) },
                                    onOpenEarnings = { navigateTopLevel(ClipPilotRoutes.EARNINGS) },
                                    onOpenWeeklyReport = { navController.navigate(ClipPilotRoutes.WEEKLY_REPORTS) }
                                )
                            }
                            composable(ClipPilotRoutes.TRACK) {
                                TrackClipsScreen(
                                    uiState = uiState,
                                    onAdjustEdited = vm::adjustTodayEdited,
                                    onAdjustUploaded = vm::adjustTodayUploaded,
                                    onAddClipEntry = vm::addClipEntry,
                                    onToggleStatus = vm::toggleClipStatus,
                                    onDeleteEntry = vm::deleteClipEntry
                                )
                            }
                            composable(ClipPilotRoutes.EARNINGS) {
                                EarningsScreen(
                                    uiState = uiState,
                                    onSaveEarning = vm::saveEarning,
                                    onToggleStatus = vm::toggleEarningStatus,
                                    onDeleteEarning = vm::deleteEarning,
                                    onUpdateGoal = vm::updateTargets
                                )
                            }
                            composable(ClipPilotRoutes.STATS) {
                                StatsCalendarScreen(
                                    uiState = uiState,
                                    onOpenAchievements = { navController.navigate(ClipPilotRoutes.ACHIEVEMENTS) }
                                )
                            }
                            composable(ClipPilotRoutes.AI_HUB) {
                                AiHubScreen(
                                    channelProfile = channelProfile,
                                    weeklyReportCount = weeklyReports.size,
                                    unlockedAchievements = uiState.achievements.count { it.unlocked },
                                    totalAchievements = uiState.achievements.size,
                                    onOpenChannelAnalyst = { navController.navigate(ClipPilotRoutes.CHANNEL_ANALYST) },
                                    onOpenAiAssistant = { navController.navigate(ClipPilotRoutes.AI_ASSISTANT) },
                                    onOpenWeeklyReport = { navController.navigate(ClipPilotRoutes.WEEKLY_REPORTS) },
                                    onOpenAchievements = { navController.navigate(ClipPilotRoutes.ACHIEVEMENTS) }
                                )
                            }
                            composable(ClipPilotRoutes.AI_ASSISTANT) {
                                AiAssistantScreen(
                                    messages = chatMessages,
                                    assistantState = assistantState,
                                    onSendMessage = vm::sendAssistantMessage,
                                    onClearChat = vm::clearAssistantChat
                                )
                            }
                            composable(ClipPilotRoutes.CHANNEL_ANALYST) {
                                ChannelAnalystScreen(
                                    consentGranted = uiState.prefs.youtubeConsentGranted,
                                    savedApiKey = uiState.prefs.youtubeApiKey,
                                    channelProfile = channelProfile,
                                    videos = channelVideos,
                                    latestAnalysis = latestAnalysis,
                                    actionState = analystState,
                                    onToggleConsent = vm::setYoutubeConsent,
                                    onSaveApiKey = vm::saveYoutubeApiKey,
                                    onSyncAndAnalyze = { input -> vm.syncAndAnalyzeChannel(input, true) },
                                    onReanalyze = { vm.analyzeConnectedChannel() },
                                    onDisconnect = vm::disconnectChannel
                                )
                            }
                            composable(ClipPilotRoutes.WEEKLY_REPORTS) {
                                WeeklyReportScreen(
                                    reports = weeklyReports,
                                    currencySymbol = uiState.prefs.currencySymbol,
                                    actionState = weeklyReportState,
                                    onGenerateReport = vm::generateWeeklyReport
                                )
                            }
                            composable(ClipPilotRoutes.ACHIEVEMENTS) {
                                AchievementsScreen(uiState = uiState)
                            }
                            composable(ClipPilotRoutes.SETTINGS) {
                                SettingsBackupScreen(
                                    prefs = uiState.prefs,
                                    onUpdateTargets = vm::updateTargets,
                                    onUpdateReminderSettings = vm::updateReminderSettings,
                                    onBuildExportJson = vm::buildExportJson,
                                    onImportBackupJson = vm::importBackupJson,
                                    onNotify = vm::postMessage
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
