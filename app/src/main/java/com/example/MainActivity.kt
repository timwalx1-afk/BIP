package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ai.BipAiEngine
import com.example.auth.GoogleAuthHelper
import com.example.data.model.UiState
import com.example.data.model.UserSettings
import com.example.data.remote.LiveFeedsClient
import com.example.data.repository.BipRepository
import com.example.device.AndroidDeviceBridge
import com.example.firebase.configureAppCheck
import com.example.service.BipVoiceInteractionSession
import com.example.service.BipWakeWordService
import com.example.ui.BipAssistantViewModel
import com.example.ui.screens.AuthGateScreen
import com.example.ui.screens.ConversationHistoryScreen
import com.example.ui.screens.MainAssistantScreen
import com.example.ui.screens.MemoryManagementScreen
import com.example.ui.screens.PermissionsSetupScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SplashScreen
import com.example.ui.screens.TextChatScreen
import com.example.ui.screens.VoiceConversationScreen
import com.example.ui.theme.BipTheme
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.MidnightSurface
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.voice.BipVoiceEngine
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

object BipRoutes {
    const val HOME = "home"
    const val VOICE = "voice"
    const val CHAT = "chat"
    const val HISTORY = "history"
    const val MEMORY = "memory"
    const val SETTINGS = "settings"
    const val PERMISSIONS = "permissions"
}

private data class BipNavItem(
    val route: String,
    val label: String,
    val icon: ImageVector
)

private val TOP_NAV_ITEMS = listOf(
    BipNavItem(BipRoutes.HOME, "BIP", Icons.Filled.AutoAwesome),
    BipNavItem(BipRoutes.VOICE, "Voice", Icons.Filled.GraphicEq),
    BipNavItem(BipRoutes.CHAT, "Chat", Icons.AutoMirrored.Filled.Chat),
    BipNavItem(BipRoutes.MEMORY, "Memory", Icons.Filled.Psychology),
    BipNavItem(BipRoutes.HISTORY, "History", Icons.Filled.History),
    BipNavItem(BipRoutes.SETTINGS, "Settings", Icons.Filled.Settings)
)

class MainActivity : ComponentActivity() {
    private var wakeTriggerCommand = mutableStateOf<Pair<Boolean, String?>>(false to null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure App Check with launch intent before any UI or Firebase operations
        configureAppCheck(this, intent)

        handleWakeIntent(intent)
        enableEdgeToEdge()

        setContent {
            BipTheme {
                BipAppEntry(
                    wakeTrigger = wakeTriggerCommand.value,
                    onConsumeWakeTrigger = { wakeTriggerCommand.value = false to null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleWakeIntent(intent)
    }

    private fun handleWakeIntent(intent: Intent?) {
        val action = intent?.action
        val triggered = intent?.getBooleanExtra(BipWakeWordService.EXTRA_WAKE_TRIGGERED, false) == true ||
            intent?.getBooleanExtra(BipVoiceInteractionSession.EXTRA_ASSIST_LAUNCHED, false) == true ||
            action == Intent.ACTION_ASSIST ||
            action == Intent.ACTION_VOICE_COMMAND
        if (triggered) {
            val cmd = intent?.getStringExtra(BipWakeWordService.EXTRA_WAKE_COMMAND)
            wakeTriggerCommand.value = true to cmd
        }
    }
}

@Composable
private fun BipAppEntry(
    wakeTrigger: Pair<Boolean, String?>,
    onConsumeWakeTrigger: () -> Unit
) {
    var splashDone by remember { mutableStateOf(false) }
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    if (!splashDone) {
        SplashScreen(onSplashComplete = { splashDone = true })
        return
    }

    val user = currentUser
    if (user == null) {
        AuthGateScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
    } else {
        key(user.uid) {
            AuthenticatedBipShell(
                currentUserId = user.uid,
                userDisplayName = user.displayName.orEmpty(),
                userEmail = user.email.orEmpty(),
                wakeTrigger = wakeTrigger,
                onConsumeWakeTrigger = onConsumeWakeTrigger
            )
        }
    }
}

@Composable
private fun AuthenticatedBipShell(
    currentUserId: String,
    userDisplayName: String,
    userEmail: String,
    wakeTrigger: Pair<Boolean, String?>,
    onConsumeWakeTrigger: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }

    val viewModel: BipAssistantViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val dbId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(dbId)
                val repo = BipRepository(db)
                BipAssistantViewModel(
                    repository = repo,
                    currentUserId = currentUserId,
                    currentUserDisplayName = userDisplayName,
                    aiEngine = BipAiEngine(),
                    liveFeeds = LiveFeedsClient(),
                    deviceBridge = AndroidDeviceBridge(app),
                    voiceEngine = BipVoiceEngine(app),
                    appContext = app
                )
            }
        }
    )

    val navController = rememberNavController()
    val navBackStack by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStack?.destination?.route ?: BipRoutes.HOME

    val settingsUi by viewModel.settingsState.collectAsStateWithLifecycle()
    val settings = (settingsUi as? UiState.Success)?.data ?: UserSettings(
        userId = currentUserId,
        displayName = userDisplayName
    )
    val orbPhase by viewModel.orbPhase.collectAsStateWithLifecycle()
    val voiceState by viewModel.voiceState.collectAsStateWithLifecycle()
    val dailyBrief by viewModel.dailyBrief.collectAsStateWithLifecycle()
    val pendingAction by viewModel.pendingAction.collectAsStateWithLifecycle()
    val suggestedMemory by viewModel.suggestedMemory.collectAsStateWithLifecycle()
    val streamingReply by viewModel.streamingReply.collectAsStateWithLifecycle()
    val isThinking by viewModel.isThinking.collectAsStateWithLifecycle()
    val aiError by viewModel.aiError.collectAsStateWithLifecycle()
    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()
    val wakeServiceRunning by viewModel.wakeServiceRunning.collectAsStateWithLifecycle()
    val permissions by viewModel.permissions.collectAsStateWithLifecycle()
    val conversationsState by viewModel.conversationsState.collectAsStateWithLifecycle()
    val activeConversationId by viewModel.activeConversationId.collectAsStateWithLifecycle()
    val activeMessagesState by viewModel.activeMessagesState.collectAsStateWithLifecycle()
    val memoriesState by viewModel.memoriesState.collectAsStateWithLifecycle()
    val tasksState by viewModel.tasksState.collectAsStateWithLifecycle()
    val availableVoices by viewModel.availableVoices.collectAsStateWithLifecycle()
    val liveNotifications by viewModel.liveNotifications.collectAsStateWithLifecycle()
    val activeWeather by viewModel.activeWeather.collectAsStateWithLifecycle()
    val activeNews by viewModel.activeNews.collectAsStateWithLifecycle()
    val typingFootsteps by viewModel.typingFootsteps.collectAsStateWithLifecycle()

    val deviceBridge = remember { AndroidDeviceBridge(context) }
    val defaultAssistantLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        viewModel.refreshPermissions()
    }
    val requestDefaultAssistant = {
        runCatching {
            defaultAssistantLauncher.launch(deviceBridge.createDefaultAssistantIntent())
        }
        Unit
    }

    val messagesList = (activeMessagesState as? UiState.Success)?.data.orEmpty()
    val latestAssistantMessage = messagesList.lastOrNull { it.role == "assistant" }

    // Refresh permissions when returning from system Settings screens
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshPermissions()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(wakeTrigger) {
        if (wakeTrigger.first) {
            onConsumeWakeTrigger()
            navController.navigate(BipRoutes.VOICE) {
                launchSingleTop = true
            }
            viewModel.handleExternalWakeTrigger(wakeTrigger.second)
        }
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

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .onPreviewKeyEvent { keyEvent ->
                if (keyEvent.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when {
                    keyEvent.key == Key.Escape -> {
                        viewModel.stopAllVoice()
                        true
                    }
                    keyEvent.isCtrlPressed && keyEvent.key == Key.N -> {
                        viewModel.startNewConversation()
                        navigateTopLevel(BipRoutes.CHAT)
                        true
                    }
                    keyEvent.isCtrlPressed && keyEvent.key == Key.M -> {
                        viewModel.onOrbTap()
                        true
                    }
                    keyEvent.isCtrlPressed && keyEvent.key == Key.One -> {
                        navigateTopLevel(BipRoutes.HOME); true
                    }
                    keyEvent.isCtrlPressed && keyEvent.key == Key.Two -> {
                        navigateTopLevel(BipRoutes.VOICE); true
                    }
                    keyEvent.isCtrlPressed && keyEvent.key == Key.Three -> {
                        navigateTopLevel(BipRoutes.CHAT); true
                    }
                    keyEvent.isCtrlPressed && keyEvent.key == Key.Four -> {
                        navigateTopLevel(BipRoutes.MEMORY); true
                    }
                    keyEvent.isCtrlPressed && keyEvent.key == Key.Five -> {
                        navigateTopLevel(BipRoutes.HISTORY); true
                    }
                    keyEvent.isCtrlPressed && keyEvent.key == Key.Six -> {
                        navigateTopLevel(BipRoutes.SETTINGS); true
                    }
                    else -> false
                }
            }
    ) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            containerColor = ObsidianBlack,
            contentWindowInsets = WindowInsets.safeDrawing,
            bottomBar = {
                if (!useRail && currentRoute != BipRoutes.PERMISSIONS) {
                    NavigationBar(
                        containerColor = MidnightSurface,
                        windowInsets = WindowInsets.navigationBars
                    ) {
                        TOP_NAV_ITEMS.forEach { item ->
                            val selected = currentRoute == item.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTopLevel(item.route) },
                                icon = { Icon(item.icon, contentDescription = item.label) },
                                label = { Text(item.label) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = ElectricBlue,
                                    selectedTextColor = ElectricBlue,
                                    indicatorColor = ElectricBlue.copy(alpha = 0.16f),
                                    unselectedIconColor = TextMuted,
                                    unselectedTextColor = TextMuted
                                ),
                                modifier = Modifier.testTag("nav_${item.route}")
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
                if (useRail && currentRoute != BipRoutes.PERMISSIONS) {
                    NavigationRail(
                        containerColor = MidnightSurface
                    ) {
                        TOP_NAV_ITEMS.forEach { item ->
                            val selected = currentRoute == item.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTopLevel(item.route) },
                                icon = { Icon(item.icon, contentDescription = item.label) },
                                label = { Text(item.label) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = ElectricBlue,
                                    selectedTextColor = ElectricBlue,
                                    indicatorColor = ElectricBlue.copy(alpha = 0.16f),
                                    unselectedIconColor = TextMuted,
                                    unselectedTextColor = TextMuted
                                ),
                                modifier = Modifier.testTag("rail_${item.route}")
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = BipRoutes.HOME,
                    modifier = Modifier.weight(1f)
                ) {
                    composable(BipRoutes.HOME) {
                        MainAssistantScreen(
                            settings = settings,
                            orbPhase = orbPhase,
                            voiceState = voiceState,
                            dailyBrief = dailyBrief,
                            typingFootsteps = typingFootsteps,
                            pendingAction = pendingAction,
                            suggestedMemory = suggestedMemory,
                            streamingReply = streamingReply,
                            latestAssistantMessage = latestAssistantMessage,
                            aiError = aiError,
                            statusBanner = statusBanner,
                            wakeServiceRunning = wakeServiceRunning,
                            micGranted = permissions.microphone,
                            isDefaultAssistant = permissions.isDefaultAssistant,
                            onOrbClick = { viewModel.onOrbTap() },
                            onQuickPrompt = { viewModel.sendPrompt(it, speakResponse = true) },
                            onOpenVoiceScreen = { navigateTopLevel(BipRoutes.VOICE) },
                            onOpenChatScreen = { navigateTopLevel(BipRoutes.CHAT) },
                            onOpenPermissions = { navController.navigate(BipRoutes.PERMISSIONS) },
                            onSetDefaultAssistant = requestDefaultAssistant,
                            onRefreshBrief = { viewModel.refreshDailyBrief() },
                            onConfirmAction = { viewModel.confirmPendingAction() },
                            onCancelAction = { viewModel.cancelPendingAction() },
                            onAcceptMemory = { viewModel.acceptSuggestedMemory() },
                            onDismissMemory = { viewModel.dismissSuggestedMemory() },
                            onDismissError = { viewModel.dismissError() }
                        )
                    }

                    composable(BipRoutes.VOICE) {
                        VoiceConversationScreen(
                            settings = settings,
                            orbPhase = orbPhase,
                            voiceState = voiceState,
                            typingFootsteps = typingFootsteps,
                            streamingReply = streamingReply,
                            messages = messagesList,
                            pendingAction = pendingAction,
                            suggestedMemory = suggestedMemory,
                            aiError = aiError,
                            onOrbClick = { viewModel.onOrbTap() },
                            onInterruptSpeech = { viewModel.interruptSpeech() },
                            onStopVoice = { viewModel.stopAllVoice() },
                            onLanguageChange = { newLang ->
                                viewModel.updateSettings(settings.copy(preferredLanguage = newLang, selectedVoiceName = ""))
                            },
                            onConfirmAction = { viewModel.confirmPendingAction() },
                            onCancelAction = { viewModel.cancelPendingAction() },
                            onAcceptMemory = { viewModel.acceptSuggestedMemory() },
                            onDismissMemory = { viewModel.dismissSuggestedMemory() },
                            onDismissError = { viewModel.dismissError() }
                        )
                    }

                    composable(BipRoutes.CHAT) {
                        TextChatScreen(
                            messagesState = activeMessagesState,
                            streamingReply = streamingReply,
                            isThinking = isThinking,
                            typingFootsteps = typingFootsteps,
                            pendingAction = pendingAction,
                            suggestedMemory = suggestedMemory,
                            activeWeather = activeWeather,
                            activeNews = activeNews,
                            aiError = aiError,
                            onSendPrompt = { viewModel.sendPrompt(it, speakResponse = false) },
                            onMicClick = {
                                navigateTopLevel(BipRoutes.VOICE)
                                viewModel.startVoiceListening()
                            },
                            onSpeakText = { text -> viewModel.speakText(text) },
                            onNewChat = { viewModel.startNewConversation() },
                            onConfirmAction = { viewModel.confirmPendingAction() },
                            onCancelAction = { viewModel.cancelPendingAction() },
                            onAcceptMemory = { viewModel.acceptSuggestedMemory() },
                            onDismissMemory = { viewModel.dismissSuggestedMemory() },
                            onDismissError = { viewModel.dismissError() }
                        )
                    }

                    composable(BipRoutes.HISTORY) {
                        ConversationHistoryScreen(
                            conversationsState = conversationsState,
                            activeConversationId = activeConversationId,
                            onSelectConversation = { id ->
                                viewModel.selectConversation(id)
                                navigateTopLevel(BipRoutes.CHAT)
                            },
                            onNewConversation = {
                                viewModel.startNewConversation()
                                navigateTopLevel(BipRoutes.CHAT)
                            },
                            onDeleteConversation = { viewModel.deleteConversation(it) },
                            onClearAll = { viewModel.clearAllHistory() }
                        )
                    }

                    composable(BipRoutes.MEMORY) {
                        MemoryManagementScreen(
                            memoriesState = memoriesState,
                            tasksState = tasksState,
                            onAddMemory = { cat, content, pinned ->
                                viewModel.addManualMemory(cat, content, pinned)
                            },
                            onUpdateMemory = { mem, cat, content, pinned ->
                                viewModel.updateMemory(mem, cat, content, pinned)
                            },
                            onDeleteMemory = { viewModel.deleteMemory(it) },
                            onAddTask = { title, notes, delay ->
                                viewModel.addTaskReminder(title, notes, delay)
                            },
                            onToggleTask = { viewModel.toggleTask(it) },
                            onDeleteTask = { viewModel.deleteTask(it) }
                        )
                    }

                    composable(BipRoutes.SETTINGS) {
                        SettingsScreen(
                            settings = settings,
                            userEmail = userEmail,
                            availableVoices = availableVoices,
                            wakeServiceRunning = wakeServiceRunning,
                            isDefaultAssistant = permissions.isDefaultAssistant,
                            onUpdateSettings = { viewModel.updateSettings(it) },
                            onPreviewVoice = { viewModel.previewVoice(it) },
                            onSetDefaultAssistant = requestDefaultAssistant,
                            onOpenPermissions = { navController.navigate(BipRoutes.PERMISSIONS) },
                            onClearHistory = { viewModel.clearAllHistory() },
                            onSignOut = {
                                GoogleAuthHelper.signOut(
                                    credentialManager = credentialManager,
                                    scope = scope,
                                    onBeforeFirebaseSignOut = {
                                        viewModel.stopAllVoice()
                                        BipWakeWordService.stop(context)
                                    }
                                )
                            }
                        )
                    }

                    composable(BipRoutes.PERMISSIONS) {
                        PermissionsSetupScreen(
                            permissions = permissions,
                            capturedNotifications = liveNotifications,
                            onPermissionsUpdated = { viewModel.refreshPermissions() },
                            onSetDefaultAssistant = requestDefaultAssistant,
                            onOpenBatterySettings = { deviceBridge.openBatteryOptimizationSettings() },
                            onOpenAppSettings = { deviceBridge.openAppDetailsSettings() },
                            onBack = { navController.popBackStack() }
                        )
                    }
                }
            }
        }
    }
}
