package com.relay.assistant.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.relay.assistant.ui.components.IncomingCallerOverlay
import com.relay.assistant.ui.screens.CallSummaryScreen
import com.relay.assistant.ui.screens.CallsScreen
import com.relay.assistant.ui.screens.HealthCheckScreen
import com.relay.assistant.ui.screens.HomeScreen
import com.relay.assistant.ui.screens.InstructionsScreen
import com.relay.assistant.ui.screens.LiveCallScreen
import com.relay.assistant.ui.screens.OnboardingScreen
import com.relay.assistant.ui.screens.SettingsScreen
import com.relay.assistant.ui.theme.RelayColors

private data class BottomTab(val route: String, val label: String, val icon: ImageVector)

private val TABS = listOf(
    BottomTab("home", "Home", Icons.Rounded.Home),
    BottomTab("calls", "Calls", Icons.Rounded.Call),
    BottomTab("instructions", "Instructions", Icons.Rounded.Info),
    BottomTab("settings", "Settings", Icons.Rounded.Settings)
)

@Composable
fun RelayApp(
    openLiveInitially: Boolean = false,
    vm: MainViewModel = hiltViewModel()
) {
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }

    val calls by vm.calls.collectAsStateWithLifecycle()
    val stats by vm.stats.collectAsStateWithLifecycle()
    val config by vm.config.collectAsStateWithLifecycle()
    val instructions by vm.instructions.collectAsStateWithLifecycle()
    val liveCall by vm.liveCall.collectAsStateWithLifecycle()
    val liveIntentReason by vm.liveIntentReason.collectAsStateWithLifecycle()
    val showIncomingCard by vm.showIncomingCard.collectAsStateWithLifecycle()
    val wsConnected by vm.wsConnected.collectAsStateWithLifecycle()
    val selectedCall by vm.selectedCall.collectAsStateWithLifecycle()
    val serverUrl by vm.serverUrl.collectAsStateWithLifecycle()
    val userId by vm.userId.collectAsStateWithLifecycle()
    val onboardingDone by vm.onboardingDone.collectAsStateWithLifecycle()
    val healthStatus by vm.healthStatus.collectAsStateWithLifecycle()
    val signedInEmail by vm.signedInEmail.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        vm.messages.collect { msg -> snackbarHostState.showSnackbar(msg) }
    }

    LaunchedEffect(openLiveInitially) {
        if (openLiveInitially) {
            navController.navigate("live")
        }
    }

    val navBackStack by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStack?.destination?.route
    val showBottomBar = currentRoute in TABS.map { it.route }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (showBottomBar) {
                    NavigationBar(containerColor = RelayColors.Surface) {
                        TABS.forEach { tab ->
                            val selected = navBackStack?.destination?.hierarchy?.any { it.route == tab.route } == true
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(tab.route) {
                                        popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = { Icon(tab.icon, contentDescription = tab.label) },
                                label = { Text(tab.label) }
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            val startDest = when {
                signedInEmail == null && !onboardingDone -> "signin"
                onboardingDone -> "home"
                else -> "onboarding"
            }
            NavHost(
                navController = navController,
                startDestination = startDest,
                modifier = Modifier.padding(innerPadding)
            ) {
                composable("signin") {
                    com.relay.assistant.ui.screens.SignInScreen(
                        onSignedIn = {
                            vm.onSignedIn()
                            val next = if (onboardingDone) "home" else "onboarding"
                            navController.navigate(next) {
                                popUpTo("signin") { inclusive = true }
                            }
                        },
                        onContinueDemo = {
                            val next = if (onboardingDone) "home" else "onboarding"
                            navController.navigate(next) {
                                popUpTo("signin") { inclusive = true }
                            }
                        }
                    )
                }
                composable("onboarding") {
                    OnboardingScreen(
                        config = config,
                        onSaveConfig = { vm.saveConfig(it) },
                        onTestCall = {
                            vm.simulateCall("delivery")
                            navController.navigate("live")
                        },
                        onFinish = {
                            vm.completeOnboarding()
                            navController.navigate("home") {
                                popUpTo("onboarding") { inclusive = true }
                            }
                        }
                    )
                }
                composable("home") {
                    HomeScreen(
                        config = config,
                        stats = stats,
                        calls = calls,
                        liveCall = liveCall,
                        wsConnected = wsConnected,
                        onToggleAssistant = { vm.toggleScreenUnknown(it) },
                        onSimulateCall = { scenario -> vm.simulateCall(scenario) },
                        onAnalyzeCall = { from, label, text ->
                            vm.analyzeCall(from, label, text) { callId ->
                                navController.navigate("summary/$callId")
                            }
                        },
                        onOpenCall = { call ->
                            vm.loadCall(call.id)
                            navController.navigate("summary/${call.id}")
                        },
                        onOpenLive = { navController.navigate("live") },
                        onSeeAllCalls = { navController.navigate("calls") },
                        onRefresh = { vm.refresh() }
                    )
                }
                composable("calls") {
                    CallsScreen(
                        calls = calls,
                        onOpenCall = { call ->
                            vm.loadCall(call.id)
                            navController.navigate("summary/${call.id}")
                        }
                    )
                }
                composable("summary/{callId}") { backStackEntry ->
                    val callId = backStackEntry.arguments?.getString("callId")
                    LaunchedEffect(callId) { if (callId != null) vm.loadCall(callId) }
                    val displayCall = selectedCall?.takeIf { it.id == callId }
                        ?: calls.firstOrNull { it.id == callId }
                    CallSummaryScreen(
                        call = displayCall,
                        onBack = { navController.popBackStack() },
                        onToggleSpam = { id, spam -> vm.setCallSpam(id, spam) },
                        onDelete = { id -> vm.deleteCall(id) { navController.popBackStack() } }
                    )
                }
                composable("live") {
                    LiveCallScreen(
                        call = liveCall,
                        onBack = { navController.popBackStack() },
                        onSendReply = { vm.replyToLiveCall(it) },
                        onJoinCall = { vm.joinLiveCall() },
                        onEndCall = { vm.endLiveCall() },
                        onViewSummary = { callId ->
                            vm.loadCall(callId)
                            navController.navigate("summary/$callId")
                        }
                    )
                }
                composable("instructions") {
                    InstructionsScreen(
                        instructions = instructions,
                        onToggle = { ins, en -> vm.toggleInstruction(ins, en) },
                        onAdd = { cat, txt -> vm.addInstruction(cat, txt) },
                        onDelete = { vm.deleteInstruction(it) }
                    )
                }
                composable("settings") {
                    SettingsScreen(
                        config = config,
                        serverUrl = serverUrl,
                        userId = userId,
                        signedInEmail = signedInEmail,
                        onSignIn = { navController.navigate("signin") },
                        onSignOut = { vm.signOut() },
                        onSaveConnection = { u, id -> vm.updateConnectionSettings(u, id) },
                        onSaveConfig = { vm.saveConfig(it) },
                        onOpenHealthCheck = { navController.navigate("health") },
                        onOpenOnboarding = {
                            vm.resetOnboarding()
                            navController.navigate("onboarding")
                        }
                    )
                }
                composable("health") {
                    HealthCheckScreen(
                        serverHealth = healthStatus,
                        onCheckServer = { vm.checkServerHealth() },
                        onBack = { navController.popBackStack() }
                    )
                }
            }
        }

        val activeIncoming = liveCall
        if (showIncomingCard && activeIncoming != null) {
            IncomingCallerOverlay(
                call = activeIncoming,
                intentReason = liveIntentReason,
                onTakeOver = {
                    vm.dismissIncomingCard()
                    vm.joinLiveCall()
                    navController.navigate("live")
                },
                onLetRelayHandle = {
                    vm.dismissIncomingCard()
                    navController.navigate("live")
                },
                onDecline = {
                    vm.dismissIncomingCard()
                    vm.endLiveCall()
                }
            )
        }
    }
}
