package com.health.friday.desktop

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyShortcut
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.*
import cafe.adriel.voyager.navigator.Navigator
import com.health.friday.desktop.daemon.BootConfigurator
import com.health.friday.desktop.daemon.HeadlessDaemon
import com.health.friday.desktop.di.appModule
import com.health.friday.desktop.features.command.CommandSurfaceOverlay
import com.health.friday.desktop.features.layout.AdaptiveLayoutState
import com.health.friday.desktop.features.overlay.AssistantOverlayWindow
import com.health.friday.desktop.features.widgets.*
import com.health.friday.desktop.features.windows.WindowManager
import com.health.friday.desktop.repository.DesktopRepository
import com.health.friday.desktop.theme.AmbientState
import com.health.friday.desktop.theme.FridayTheme
import com.health.friday.desktop.ui.DesktopHudScreen
import com.health.friday.desktop.ui.components.AmbientLayer
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.koin.core.context.GlobalContext
import org.koin.core.context.startKoin
import java.awt.SystemTray

fun main() {
    BootConfigurator.ensureRunOnStartup()

    startKoin {
        modules(appModule)
    }

    val daemon = GlobalContext.get().get<HeadlessDaemon>()
    val repository = GlobalContext.get().get<DesktopRepository>()
    val windowManager = GlobalContext.get().get<WindowManager>()
    val layoutState = GlobalContext.get().get<AdaptiveLayoutState>()

    application {
        val isMainWindowVisible by windowManager.isMainWindowVisible.collectAsState()
        val isOverlayVisible by windowManager.isOverlayVisible.collectAsState()
        val isCommandSurfaceVisible by windowManager.isCommandSurfaceVisible.collectAsState()
        val isHudOverlayMode by windowManager.isHudOverlayMode.collectAsState()
        val detachedWidgets by windowManager.detachedWidgets.collectAsState()

        val dailySignals by repository.dailySignals.collectAsState()
        val meals by repository.meals.collectAsState()
        val tasks by repository.tasks.collectAsState()
        val waterEntries by repository.cloudWaterEntries.collectAsState()
        val messages by repository.messages.collectAsState()

        var currentAmbientState by remember { mutableStateOf(AmbientState.IDLE) }

        val windowState = rememberWindowState(width = 1200.dp, height = 800.dp)
        val isTraySupported = remember { SystemTray.isSupported() }
        val appIcon = painterResource("icon.png")
        val scope = rememberCoroutineScope()

        LaunchedEffect(Unit) {
            while (true) {
                delay(10000)
                currentAmbientState = AmbientState.THINKING
                delay(6000)
                currentAmbientState = AmbientState.IDLE
            }
        }

        // Global OS Hotkey Listener (Alt + Space)
        LaunchedEffect(Unit) {
            daemon.hotkeyFlow.collect { pressed ->
                if (pressed) {
                    windowManager.toggleCommandSurface()
                }
            }
        }

        if (isTraySupported) {
            Tray(
                icon = appIcon,
                tooltip = "FRIDAY (Daemon Running - Alt+Space to Summon)",
                onAction = {
                    windowManager.setMainWindowVisible(true)
                    windowState.isMinimized = false
                },
                menu = {
                    Item(if (isMainWindowVisible) "Hide Dashboard" else "Show Dashboard (Alt+Space)", onClick = {
                        windowManager.toggleMainWindow()
                        if (windowManager.isMainWindowVisible.value) {
                            windowState.isMinimized = false
                        }
                    })
                    Item(
                        text = if (isOverlayVisible) "Hide Floating Orb" else "Show Floating Orb",
                        onClick = { windowManager.toggleOverlay() }
                    )
                    Item("Command Bar (Alt+Space)", onClick = {
                        windowManager.toggleCommandSurface()
                    })
                    Separator()
                    Item("Quit Daemon", onClick = {
                        daemon.stop()
                        exitApplication()
                    })
                }
            )
        }

        if (isMainWindowVisible) {
            Window(
                onCloseRequest = {
                    if (isTraySupported) {
                        windowManager.setMainWindowVisible(false)
                    } else {
                        windowState.isMinimized = true
                    }
                },
                title = "F.R.I.D.A.Y. Desktop",
                icon = appIcon,
                state = windowState,
                alwaysOnTop = isHudOverlayMode
            ) {
                MenuBar {
                    Menu("View") {
                        Item("Toggle Floating Orb", shortcut = KeyShortcut(Key.O, ctrl = true)) {
                            windowManager.toggleOverlay()
                        }
                        Item("Command Surface", shortcut = KeyShortcut(Key.K, ctrl = true)) {
                            windowManager.toggleCommandSurface()
                        }
                        Item(if (isHudOverlayMode) "Unpin Always On Top" else "Pin Always On Top") {
                            windowManager.toggleHudMode()
                        }
                    }
                }

                FridayTheme {
                    Box(modifier = Modifier.fillMaxSize()) {
                        AmbientLayer(
                            state = currentAmbientState,
                            modifier = Modifier.fillMaxSize()
                        )
                        Navigator(DesktopHudScreen())
                    }
                }
            }
        }

        // Dynamically Spawn Live Detached Native OS Windows for all WidgetTypes
        detachedWidgets.forEach { config ->
            key(config.id) {
                Window(
                    onCloseRequest = { windowManager.closeDetachedWindow(config) },
                    title = "FRIDAY - ${config.type.name.replace('_', ' ')}",
                    icon = appIcon,
                    state = rememberWindowState(width = 420.dp, height = config.defaultHeight.coerceAtLeast(260.dp))
                ) {
                    FridayTheme {
                        when (config.type) {
                            WidgetType.HEALTH_VITALS -> HealthVitalsWidget(signals = dailySignals)
                            WidgetType.TASK_TRACKER -> TaskTrackerWidget(
                                tasks = tasks,
                                onToggle = { repository.toggleTask(it) },
                                config = config
                            )
                            WidgetType.NUTRITION_LOG -> NutritionLogWidget(
                                meals = meals,
                                signals = dailySignals,
                                waterEntries = waterEntries,
                                onAddWater = { repository.addWater(it) },
                                config = config
                            )
                            WidgetType.MINI_ASSISTANT -> MiniAssistantWidget(
                                messages = messages,
                                onSendMessage = { repository.sendMessage(it) },
                                config = config
                            )
                        }
                    }
                }
            }
        }

        if (isOverlayVisible) {
            AssistantOverlayWindow(
                onClose = { windowManager.setOverlayVisible(false) }
            )
        }

        if (isCommandSurfaceVisible) {
            Window(
                onCloseRequest = { windowManager.setCommandSurfaceVisible(false) },
                transparent = true,
                undecorated = true,
                alwaysOnTop = true,
                state = rememberWindowState(placement = WindowPlacement.Fullscreen)
            ) {
                FridayTheme {
                    CommandSurfaceOverlay(
                        isVisible = isCommandSurfaceVisible,
                        onClose = { windowManager.setCommandSurfaceVisible(false) },
                        onSubmitQuery = { query ->
                            repository.sendMessage(query)
                            windowManager.setCommandSurfaceVisible(false)
                            if (!isOverlayVisible) {
                                windowManager.setMainWindowVisible(true)
                            }
                        },
                        onActionSelected = { actionId ->
                            when (actionId) {
                                "add_water" -> repository.addWater(250)
                                "new_chat" -> {
                                    repository.createNewSession()
                                    windowManager.setOverlayVisible(true)
                                }
                                "open_orb" -> windowManager.toggleOverlay()
                                "focus_mode" -> layoutState.toggleFocusMode()
                                "sync_drive" -> scope.launch { runCatching { repository.syncGoogleDrive() } }
                                "log_symptoms" -> {
                                    repository.sendMessage("My vitals look elevated; help me log symptoms.")
                                    windowManager.setOverlayVisible(true)
                                }
                                "start_breathing" -> {
                                    repository.sendMessage("Guide me through a 2-minute box breathing recovery exercise.")
                                    windowManager.setOverlayVisible(true)
                                }
                            }
                            windowManager.setCommandSurfaceVisible(false)
                        }
                    )
                }
            }
        }
    }
}
