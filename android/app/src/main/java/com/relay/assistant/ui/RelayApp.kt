package com.relay.assistant.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.FamilyRestroom
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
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
import com.relay.assistant.ui.screens.AutoPayScreen
import com.relay.assistant.ui.screens.CallSummaryScreen
import com.relay.assistant.ui.screens.CallsScreen
import com.relay.assistant.ui.screens.FamilyScreen
import com.relay.assistant.ui.screens.HealthCheckScreen
import com.relay.assistant.ui.screens.LiveCallScreen
import com.relay.assistant.ui.screens.OnboardingScreen
import com.relay.assistant.ui.screens.SettingsScreen
import com.relay.assistant.ui.screens.SpendScreen
import com.relay.assistant.ui.screens.TransactionsScreen
import com.relay.assistant.ui.theme.RelayColors

private data class BottomTab(val route: String, val label: String, val icon: ImageVector)

private val TABS = listOf(
    BottomTab("home", "Spend", Icons.Rounded.AccountBalanceWallet),
    BottomTab("autopay", "AutoPay", Icons.Rounded.Autorenew),
    BottomTab("calls", "Shield", Icons.Rounded.Shield),
    BottomTab("family", "Family", Icons.Rounded.FamilyRestroom),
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
    val guardians by vm.guardians.collectAsStateWithLifecycle()
    val scamFeed by vm.scamFeed.collectAsStateWithLifecycle()
    val transactions by vm.transactions.collectAsStateWithLifecycle()
    val monthlyBudget by vm.monthlyBudget.collectAsStateWithLifecycle()
    val mandates by vm.mandates.collectAsStateWithLifecycle()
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
                    androidx.compose.foundation.layout.Column {
                        androidx.compose.material3.HorizontalDivider(color = RelayColors.Border, thickness = androidx.compose.ui.unit.Dp(1f))
                        NavigationBar(
                            containerColor = RelayColors.Surface,
                            tonalElevation = androidx.compose.ui.unit.Dp(0f)
                        ) {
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
                                    label = { Text(tab.label) },
                                    colors = androidx.compose.material3.NavigationBarItemDefaults.colors(
                                        selectedIconColor = RelayColors.Indigo,
                                        selectedTextColor = RelayColors.Ink,
                                        indicatorColor = RelayColors.IndigoSoft,
                                        unselectedIconColor = RelayColors.Muted,
                                        unselectedTextColor = RelayColors.Muted
                                    )
                                )
                            }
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
                    val ctx = androidx.compose.ui.platform.LocalContext.current
                    SpendScreen(
                        userName = config?.userName ?: "User",
                        transactions = transactions,
                        monthlyBudget = monthlyBudget,
                        onAddTransaction = { amt, type, merchant, cat, app, raw ->
                            vm.addTransaction(amt, type, merchant, cat, app, raw)
                        },
                        onDeleteTransaction = { vm.deleteTransaction(it) },
                        onUpdateBudget = { vm.updateBudget(it) },
                        onSyncBankSms = { vm.syncBankSms(ctx) },
                        onSeeHistory = { navController.navigate("history") },
                        onRefresh = { vm.refresh() }
                    )
                }
                composable("history") {
                    TransactionsScreen(
                        transactions = transactions,
                        onDeleteTransaction = { vm.deleteTransaction(it) }
                    )
                }
                composable("autopay") {
                    val ctx = androidx.compose.ui.platform.LocalContext.current
                    AutoPayScreen(
                        mandates = mandates,
                        onAddMandate = { svc, amt, app, cycle -> vm.addMandate(svc, amt, app, cycle) },
                        onToggleMandate = { id, active -> vm.toggleMandateStatus(id, active) },
                        onDeleteMandate = { vm.deleteMandate(it) },
                        onSyncSms = { vm.syncBankSms(ctx) }
                    )
                }
                composable("calls") {
                    CallsScreen(
                        calls = calls,
                        scamFeed = scamFeed,
                        onOpenCall = { call ->
                            vm.loadCall(call.id)
                            navController.navigate("summary/${call.id}")
                        },
                        onReportScam = { num, label -> vm.reportScam(num, label) }
                    )
                }
                composable("summary/{callId}") { backStackEntry ->
                    val callId = backStackEntry.arguments?.getString("callId")
                    LaunchedEffect(callId) { if (callId != null) vm.loadCall(callId) }
                    val displayCall = selectedCall?.takeIf { it.id == callId }
                        ?: calls.firstOrNull { it.id == callId }
                    CallSummaryScreen(
                        call = displayCall,
                        guardians = guardians,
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
                composable("family") {
                    FamilyScreen(
                        guardians = guardians,
                        instructions = instructions,
                        onAddGuardian = { name, phone, rel -> vm.addGuardian(name, phone, rel) },
                        onDeleteGuardian = { vm.deleteGuardian(it) },
                        onToggleInstruction = { ins, en -> vm.toggleInstruction(ins, en) },
                        onAddInstruction = { cat, txt -> vm.addInstruction(cat, txt) },
                        onDeleteInstruction = { vm.deleteInstruction(it) }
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
