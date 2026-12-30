package com.health.friday.desktop.features.windows

import com.health.friday.desktop.features.widgets.WidgetConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class WindowManager {
    // Keeps track of which widgets are currently detached into their own windows
    private val _detachedWidgets = MutableStateFlow<Set<WidgetConfig>>(emptySet())
    val detachedWidgets: StateFlow<Set<WidgetConfig>> = _detachedWidgets.asStateFlow()

    private val _isMainWindowVisible = MutableStateFlow(true)
    val isMainWindowVisible: StateFlow<Boolean> = _isMainWindowVisible.asStateFlow()

    private val _isOverlayVisible = MutableStateFlow(false)
    val isOverlayVisible: StateFlow<Boolean> = _isOverlayVisible.asStateFlow()

    private val _isCommandSurfaceVisible = MutableStateFlow(false)
    val isCommandSurfaceVisible: StateFlow<Boolean> = _isCommandSurfaceVisible.asStateFlow()

    private val _isHudOverlayMode = MutableStateFlow(false)
    val isHudOverlayMode: StateFlow<Boolean> = _isHudOverlayMode.asStateFlow()

    fun detachWidget(config: WidgetConfig) {
        _detachedWidgets.value = _detachedWidgets.value + config
    }

    fun closeDetachedWindow(config: WidgetConfig) {
        _detachedWidgets.value = _detachedWidgets.value - config
    }

    fun setMainWindowVisible(visible: Boolean) {
        _isMainWindowVisible.value = visible
    }

    fun toggleMainWindow() {
        _isMainWindowVisible.value = !_isMainWindowVisible.value
    }

    fun setOverlayVisible(visible: Boolean) {
        _isOverlayVisible.value = visible
    }

    fun toggleOverlay() {
        _isOverlayVisible.value = !_isOverlayVisible.value
    }

    fun setCommandSurfaceVisible(visible: Boolean) {
        _isCommandSurfaceVisible.value = visible
    }

    fun toggleCommandSurface() {
        _isCommandSurfaceVisible.value = !_isCommandSurfaceVisible.value
    }

    fun toggleHudMode() {
        _isHudOverlayMode.value = !_isHudOverlayMode.value
    }
}
