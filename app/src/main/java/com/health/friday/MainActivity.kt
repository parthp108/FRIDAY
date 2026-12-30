package com.health.friday

import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.health.friday.ai.AiMessage
import com.health.friday.assistant.AssistantRoleManager
import com.health.friday.assistant.AssistantScreen
import com.health.friday.chat.ChatRepository
import com.health.friday.data.local.ChatConversation
import com.health.friday.health.HealthScreen
import com.health.friday.home.HomeScreen
import com.health.friday.journal.JournalScreen
import com.health.friday.loom.LoomQuickLogActions
import com.health.friday.loom.LoomRoute
import com.health.friday.nutrition.NutritionScreen
import com.health.friday.presentation.FridayAppController
import com.health.friday.proactive.DaytimeWaterWorker
import com.health.friday.proactive.EveningCheckinWorker
import com.health.friday.proactive.ProactiveBedtimeJournalWorker
import com.health.friday.proactive.ProactiveMealWorker
import com.health.friday.proactive.ProactiveSleepGuardWorker
import com.health.friday.proactive.ProactiveWorkoutWorker
import com.health.friday.proactive.SurpriseIntelligenceWorker
import com.health.friday.settings.SettingsScreen
import com.health.friday.tasks.TasksScreen
import com.health.friday.telemetry.HealthTelemetryWorker
import com.health.friday.ui.components.FridayPullStringSwitch
import com.health.friday.ui.components.fridayGlassBackdrop
import com.health.friday.ui.theme.FRIDAYTheme
import com.health.friday.ui.theme.FridayBackground
import com.health.friday.ui.theme.FridayBlue
import com.health.friday.ui.theme.FridayBorder
import com.health.friday.ui.theme.FridayBorderBright
import com.health.friday.ui.theme.FridayCard
import com.health.friday.ui.theme.FridayCyan
import com.health.friday.ui.theme.FridayMuted
import com.health.friday.ui.theme.FridayPureWhite
import com.health.friday.ui.theme.FridayRoyalBlue
import com.health.friday.ui.theme.FridaySky
import com.health.friday.ui.theme.FridaySurfaceHighlight
import com.health.friday.ui.theme.FridayText
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {

    private val resumeCount =
        mutableIntStateOf(0)
    private val isAssistLaunch =
        mutableStateOf(false)
    private var lastResumeSyncTriggerMs = 0L

    override fun onResume() {
        super.onResume()

        resumeCount.intValue =
            resumeCount.intValue + 1

        val appContainer = (applicationContext as FridayApplication).container
        if (appContainer.cloudSyncSecurity.hasLocalMasterKey()) {
            val now = System.currentTimeMillis()
            if (now - lastResumeSyncTriggerMs >= 10_000L) {
                lastResumeSyncTriggerMs = now
                appContainer.driveSyncEngine.triggerInstantSync(this)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        checkAssistIntent(intent)
    }

    private fun checkAssistIntent(intent: Intent?) {
        if (intent == null) return
        val action = intent.action
        if (action == Intent.ACTION_MAIN) {
            isAssistLaunch.value = false
            intent.removeExtra("open_assistant")
            return
        }
        val isOpenAssistant = intent.getBooleanExtra("open_assistant", false)

        val isAssistAction = (action == Intent.ACTION_ASSIST ||
                action == Intent.ACTION_VOICE_COMMAND ||
                action == "android.intent.action.SEARCH_LONG_PRESS" ||
                isOpenAssistant) && action != Intent.ACTION_MAIN

        if (isAssistAction) {
            isAssistLaunch.value = true
            intent.action = null
            intent.removeExtra("open_assistant")
        } else {
            isAssistLaunch.value = false
        }
    }

    override fun onCreate(
        savedInstanceState: Bundle?
    ) {
        super.onCreate(
            savedInstanceState
        )
        checkAssistIntent(intent)
        AssistantRoleManager.enforceAssistantBindingViaShizuku(this)

        if (
            android.os.Build.VERSION.SDK_INT >=
            android.os.Build.VERSION_CODES.TIRAMISU &&
            checkSelfPermission(
                android.Manifest.permission.POST_NOTIFICATIONS
            ) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(
                arrayOf(
                    android.Manifest.permission.POST_NOTIFICATIONS
                ),
                1001
            )
        }

        enableEdgeToEdge()

        val appContainer = (applicationContext as FridayApplication).container


        // Eagerly pre-load Qwen3 local LLM in background if enabled
        appContainer.localLlmClient.preloadModel()

        // Ambient Audio Mesh Foreground Service ("Hey Friday" wakeword listener) - Disabled by default to save battery
        // To launch on demand or if enabled in settings:
        // val fgIntent = Intent(this, FridayForegroundService::class.java)
        // startForegroundService(fgIntent)

        // PHASE 8: Start Background Telemetry Sync & Proactive Workers
        HealthTelemetryWorker.schedulePeriodic(this)
        HealthTelemetryWorker.runNow(this)
        EveningCheckinWorker.runNow(this)
        DaytimeWaterWorker.schedule(this)
        ProactiveMealWorker.schedule(this)
        ProactiveBedtimeJournalWorker.schedule(this)
        ProactiveSleepGuardWorker.schedule(this)
        ProactiveWorkoutWorker.schedule(this)
        SurpriseIntelligenceWorker.schedule(this)
        if (appContainer.cloudSyncSecurity.hasLocalMasterKey()) {
            com.health.friday.sync.cloud.DriveSyncWorker.schedulePeriodic(this)
            lastResumeSyncTriggerMs = System.currentTimeMillis()
            appContainer.driveSyncEngine.triggerInstantSync(this)
        }

        setContent {
            val settingsRepo = appContainer.settingsRepository
            var isDarkTheme by remember { mutableStateOf(settingsRepo.isDarkModeEnabled()) }

            LaunchedEffect(isDarkTheme) {
                enableEdgeToEdge(
                    statusBarStyle = if (isDarkTheme) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(
                            android.graphics.Color.TRANSPARENT,
                            android.graphics.Color.TRANSPARENT
                        )
                    },
                    navigationBarStyle = if (isDarkTheme) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(
                            android.graphics.Color.TRANSPARENT,
                            android.graphics.Color.TRANSPARENT
                        )
                    }
                )
            }

            FRIDAYTheme(
                darkTheme = isDarkTheme,
                dynamicColor = false
            ) {

                val usageRefreshKey =
                    resumeCount.intValue

                FridayApp(
                    controller = appContainer.appController,
                    usageRefreshKey = usageRefreshKey,
                    isAssistLaunch = isAssistLaunch.value,
                    isDarkTheme = isDarkTheme,
                    onToggleTheme = {
                        val newDark = !isDarkTheme
                        isDarkTheme = newDark
                        settingsRepo.saveDarkModeEnabled(newDark)
                    }
                )
            }
        }
    }
}

@Composable
fun FridayApp(
    controller: FridayAppController,
    usageRefreshKey: Int,
    isAssistLaunch: Boolean = false,
    isDarkTheme: Boolean = false,
    onToggleTheme: () -> Unit = {}
) {

    var selectedScreen by remember {
        mutableStateOf(0)
    }

    var healthInitialTab by remember { mutableIntStateOf(0) }
    var nutritionScrollTarget by remember { mutableStateOf<String?>(null) }
    var tasksScrollTarget by remember { mutableStateOf<String?>(null) }

    var showAssistant by remember(isAssistLaunch) {
        mutableStateOf(isAssistLaunch)
    }

    var startVoiceDirectly by remember {
        mutableStateOf(false)
    }

    LaunchedEffect(isAssistLaunch) {
        if (isAssistLaunch) {
            showAssistant = true
        } else {
            showAssistant = false
            startVoiceDirectly = false
            selectedScreen = 0
        }
    }

    var showHistory by remember {
        mutableStateOf(false)
    }

    var showJournal by remember {
        mutableStateOf(false)
    }

    var assistantMessages by remember {
        mutableStateOf<List<AiMessage>>(
            emptyList()
        )
    }

    var restoredMessages by remember {
        mutableStateOf<List<AiMessage>>(
            emptyList()
        )
    }

    var activeConversationId by remember {
        mutableStateOf<Long?>(null)
    }

    val scope =
        rememberCoroutineScope()

    fun closeWithoutSaving() {
        showAssistant = false
        startVoiceDirectly = false
        showHistory = false
        assistantMessages = emptyList()
        restoredMessages = emptyList()
        activeConversationId = null
        controller.clearAssistantConversation()
    }

    fun saveConversation() {
        val snapshot = assistantMessages
        val convId = activeConversationId
        scope.launch {
            controller.saveConversation(
                messages = snapshot,
                conversationId = convId
            )
        }
    }

    fun returnFromHistory() {
        restoredMessages = assistantMessages
        showHistory = false
    }

    fun openSavedConversation(conversation: ChatConversation) {
        scope.launch {
            val messages = controller.loadSavedConversation(conversation.id)
            restoredMessages = messages
            assistantMessages = messages
            activeConversationId = conversation.id
            showHistory = false
            showAssistant = true
        }
    }

    if (showHistory) {
        BackHandler {
            returnFromHistory()
        }

        ChatHistoryScreen(
            repository = controller.chatRepository,
            onBack = { returnFromHistory() },
            onOpenConversation = { openSavedConversation(it) }
        )

    } else if (showAssistant) {

        BackHandler {
            closeWithoutSaving()
        }

        Scaffold(
            containerColor =
                FridayBackground,

            contentColor =
                FridayText,

            topBar = {

                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(
                                horizontal = 8.dp
                            ),

                    horizontalArrangement =
                        Arrangement.End
                ) {

                    TextButton(
                        onClick = {
                            saveConversation()
                        },

                        enabled =
                            assistantMessages.any {
                                it.role == "user" &&
                                        it.content.isNotBlank()
                            }
                    ) {

                        Text(
                            text = "Save",
                            color =
                                FridayCyan
                        )
                    }

                    TextButton(
                        onClick = {
                            closeWithoutSaving()
                        }
                    ) {

                        Text(
                            text = "Close",
                            color =
                                FridayCyan
                        )
                    }
                }
            }

        ) { innerPadding ->

            AssistantScreen(
                orchestrator = controller.aiOrchestrator,
                speechRecognizer = controller.speechRecognizer,
                ttsEngine = controller.ttsEngine,
                initialMessages = restoredMessages,
                autoStartLiveChat = startVoiceDirectly,
                onMessagesChanged = { newMessages: List<AiMessage> -> assistantMessages = newMessages },
                onOpenHistory = { showHistory = true },
                modifier = Modifier.padding(innerPadding).imePadding()
            )
        }

    } else if (showJournal) {

        BackHandler {
            showJournal = false
        }

        Scaffold(
            containerColor = FridayBackground,
            contentColor = FridayText
        ) { innerPadding ->

            JournalScreen(
                repository = controller.journalRepository,
                onBack = { showJournal = false },
                onSendWithFeedback = { entryText ->
                    controller.saveJournalWithFeedback(entryText)
                },
                onEditEntry = { entry, newText ->
                    controller.updateJournalEntry(entry, newText)
                },
                onRequestFeedbackForEntry = { entry ->
                    controller.generateJournalFeedbackForEntry(entry)
                },
                modifier = Modifier
                    .padding(innerPadding)
                    .imePadding()
            )
        }

    } else {

        val screens =
            listOf(
                "Home",
                "Loom",
                "Health",
                "Nutrition",
                "Tasks",
                "Settings"
            )

        val icons =
            listOf(
                Icons.Rounded.Home,
                Icons.Rounded.Timeline,
                Icons.Rounded.Favorite,
                Icons.Rounded.Restaurant,
                Icons.Rounded.CheckCircle,
                Icons.Rounded.Settings
            )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .fridayGlassBackdrop()
                .statusBarsPadding()
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                AnimatedContent(
                    targetState = selectedScreen,
                    transitionSpec = {
                        val isForward = targetState > initialState
                        val slideDirection = if (isForward) 1 else -1
                        (slideInHorizontally(
                            animationSpec = spring(
                                stiffness = Spring.StiffnessMediumLow,
                                dampingRatio = Spring.DampingRatioLowBouncy
                            ),
                            initialOffsetX = { fullWidth -> slideDirection * (fullWidth / 3) }
                        ) + fadeIn(animationSpec = spring(stiffness = Spring.StiffnessMediumLow))).togetherWith(
                            slideOutHorizontally(
                                animationSpec = spring(
                                    stiffness = Spring.StiffnessMediumLow,
                                    dampingRatio = Spring.DampingRatioNoBouncy
                                ),
                                targetOffsetX = { fullWidth -> -slideDirection * (fullWidth / 3) }
                            ) + fadeOut(animationSpec = spring(stiffness = Spring.StiffnessMediumLow))
                        )
                    },
                    label = "ScreenTransition"
                ) { targetScreen ->
                    when (targetScreen) {
                        0 -> HomeScreen(
                            repository = controller.nutritionRepository,
                            waterRepository = controller.waterRepository,
                            todoRepository = controller.todoRepository,
                            healthConnectRepository = controller.healthConnectRepository,
                            onOpenAssistant = {
                                restoredMessages = emptyList()
                                assistantMessages = emptyList()
                                activeConversationId = null
                                startVoiceDirectly = false
                                controller.clearAssistantConversation()
                                showAssistant = true
                            },
                            onOpenVoice = {
                                restoredMessages = emptyList()
                                assistantMessages = emptyList()
                                activeConversationId = null
                                startVoiceDirectly = true
                                controller.clearAssistantConversation()
                                showAssistant = true
                            },
                            onNavigateToNutrition = { target ->
                                nutritionScrollTarget = target
                                selectedScreen = 3
                            },
                            onNavigateToHealth = { tab ->
                                healthInitialTab = tab
                                selectedScreen = 2
                            },
                            onNavigateToTasks = {
                                tasksScrollTarget = "todo"
                                selectedScreen = 4
                            },
                            modifier = Modifier.fillMaxSize()
                        )

                        1 -> LoomRoute(
                            buildDay = controller::buildLoomDay,
                            quickLogActions = LoomQuickLogActions(
                                onLogWater = controller::quickLogWater,
                                onLogMeal = controller::quickLogEstimatedMeal,
                                onLogTodo = controller::quickLogTodo,
                                onLogJournal = controller::quickLogJournal
                            ),
                            modifier = Modifier.fillMaxSize()
                        )

                        2 -> HealthScreen(
                            repository = controller.healthConnectRepository,
                            syncer = controller.healthConnectArchiveSyncer,
                            initialTab = healthInitialTab,
                            modifier = Modifier.fillMaxSize()
                        )

                        3 -> NutritionScreen(
                            repository = controller.nutritionRepository,
                            waterRepository = controller.waterRepository,
                            scrollToTarget = nutritionScrollTarget,
                            modifier = Modifier.fillMaxSize()
                        )

                        4 -> TasksScreen(
                            todoRepository = controller.todoRepository,
                            goalRepository = controller.goalRepository,
                            reminderRepository = controller.reminderRepository,
                            usageRepository = controller.usageRepository,
                            usageRefreshKey = usageRefreshKey,
                            onOpenJournal = { showJournal = true },
                            scrollToTarget = tasksScrollTarget,
                            modifier = Modifier.fillMaxSize()
                        )

                        else -> SettingsScreen(
                            settings = controller.settingsRepository,
                            alarmRepository = controller.alarmRepository,
                            systemController = controller.systemController,
                            proactiveDao = controller.proactiveDao,
                            protocolEngine = controller.protocolEngine,
                            driveSyncStatusRepository = controller.driveSyncStatusRepository,
                            sovereignMeshCoordinator = controller.sovereignMeshCoordinator,
                            spotifyAuth = controller.spotifyAuth,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }

            // Dynamic Island Pill at Top Center
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .padding(top = 6.dp)
                    .zIndex(20f),
                contentAlignment = Alignment.TopCenter
            ) {
                com.health.friday.ui.components.FridayDynamicIsland()
            }

            // Pull-String Light Switch hanging from the top right
            FridayPullStringSwitch(
                isDarkTheme = isDarkTheme,
                onToggleTheme = onToggleTheme,
                modifier = Modifier.zIndex(25f)
            )

            // Floating Frosted Capsule Bottom Dock + Contextual FRIDAY Pill
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.End
            ) {
                if (selectedScreen != 0) {
                    Surface(
                        modifier = Modifier
                            .shadow(
                                elevation = 12.dp,
                                shape = RoundedCornerShape(50),
                                ambientColor = FridayRoyalBlue.copy(alpha = 0.35f),
                                spotColor = FridayRoyalBlue.copy(alpha = 0.35f)
                            )
                            .clip(RoundedCornerShape(50))
                            .clickable {
                                restoredMessages = emptyList()
                                assistantMessages = emptyList()
                                activeConversationId = null
                                startVoiceDirectly = false
                                controller.clearAssistantConversation()
                                showAssistant = true
                            },
                        shape = RoundedCornerShape(50),
                        color = Color.Transparent
                    ) {
                        Row(
                            modifier = Modifier
                                .background(
                                    Brush.linearGradient(
                                        colors = listOf(FridayRoyalBlue, FridaySky)
                                    )
                                )
                                .padding(horizontal = 16.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = "Open FRIDAY",
                                tint = FridayPureWhite,
                                modifier = Modifier.size(17.dp)
                            )
                            Text(
                                text = "FRIDAY",
                                color = FridayPureWhite,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                val currentNavStyle = controller.settingsRepository.getNavStyle()

                com.health.friday.ui.components.DynamicNavigationBar(
                    navStyle = currentNavStyle,
                    selectedScreen = selectedScreen,
                    onSelectScreen = { selectedScreen = it }
                )
            }
        }
    }
}

@Composable
private fun ChatHistoryScreen(
    repository:
    ChatRepository,

    onBack:
        () -> Unit,

    onOpenConversation:
        (ChatConversation) -> Unit
) {

    val conversations by
    repository
        .getConversations()
        .collectAsState(
            initial = emptyList()
        )

    val scope =
        rememberCoroutineScope()

    val dateFormat =
        remember {

            SimpleDateFormat(
                "dd MMM yyyy, HH:mm",
                Locale.getDefault()
            )
        }

    Scaffold(
        containerColor =
            FridayBackground,

        contentColor =
            FridayText

    ) { innerPadding ->

        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .background(
                        FridayBackground
                    )
                    .padding(
                        innerPadding
                    )
        ) {

            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(
                            start = 8.dp,
                            end = 16.dp,
                            top = 8.dp,
                            bottom = 8.dp
                        ),

                verticalAlignment =
                    Alignment.CenterVertically
            ) {

                TextButton(
                    onClick =
                        onBack
                ) {

                    Text(
                        text = "Back",
                        color =
                            FridayCyan
                    )
                }

                Text(
                    text = "Chat History",
                    color =
                        FridayText,

                    fontWeight =
                        FontWeight.Bold,

                    modifier =
                        Modifier.padding(
                            start = 8.dp
                        )
                )
            }

            if (conversations.isEmpty()) {

                Text(
                    text =
                        "No saved conversations.",

                    color =
                        FridayMuted,

                    modifier =
                        Modifier.padding(
                            20.dp
                        )
                )

            } else {

                LazyColumn(
                    modifier =
                        Modifier.fillMaxSize(),

                    contentPadding =
                        PaddingValues(
                            16.dp
                        ),

                    verticalArrangement =
                        Arrangement.spacedBy(
                            10.dp
                        )
                ) {

                    items(
                        conversations,
                        key = {
                            it.id
                        }
                    ) { conversation ->

                        Card(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, FridayBorder, RoundedCornerShape(22.dp)),
                            shape = RoundedCornerShape(22.dp),
                            colors =
                                CardDefaults
                                    .cardColors(
                                        containerColor =
                                            FridayCard
                                    ),

                            onClick = {
                                onOpenConversation(
                                    conversation
                                )
                            }
                        ) {

                            Column(
                                modifier =
                                    Modifier.padding(
                                        16.dp
                                    )
                            ) {

                                Text(
                                    text =
                                        conversation.title,

                                    color =
                                        FridayText,

                                    fontWeight =
                                        FontWeight.SemiBold
                                )

                                Text(
                                    text =
                                        dateFormat.format(
                                            Date(
                                                conversation.updatedAt
                                            )
                                        ),

                                    color =
                                        FridayMuted,

                                    modifier =
                                        Modifier.padding(
                                            top = 5.dp
                                        )
                                )

                                TextButton(
                                    onClick = {

                                        scope.launch {

                                            repository
                                                .deleteConversation(
                                                    conversation
                                                )
                                        }
                                    }
                                ) {

                                    Text(
                                        text =
                                            "Delete",

                                        color =
                                            FridayMuted
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
