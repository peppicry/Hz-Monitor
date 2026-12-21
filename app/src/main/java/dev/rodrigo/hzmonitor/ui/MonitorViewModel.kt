package dev.rodrigo.hzmonitor.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import dev.rodrigo.hzmonitor.appGraph
import dev.rodrigo.hzmonitor.settings.AppSettings

class MonitorViewModel(application: Application) : AndroidViewModel(application) {
    private val graph = application.appGraph
    val display = graph.display.state
    val statistics = graph.display.statistics
    val service = graph.runtime.state
    val settings = graph.settings.state
    val tilePresence = graph.tilePresence.state
    val diagnostics = graph.diagnostics.state
    val refreshControl = graph.refreshControl.state
    val profileEnvironment = graph.profileEnvironment.state
    val refreshMode = graph.refreshMode.state
    val displayDetails = graph.displayDetails.state
    fun updateSettings(change: (AppSettings) -> AppSettings) = graph.settings.update(change)
    fun start() = graph.controller.start("visible_activity_user")
    fun stop() = graph.controller.stop("visible_activity_user")
    fun refreshDiagnostics() { graph.diagnostics.refresh("user_requested") }
    fun refreshAdvancedControls() = graph.refreshControl.refresh()
    fun refreshProfileAccess() = graph.profileEnvironment.refresh()
    fun requestShizukuPermission() = graph.refreshControl.requestPermission()
    fun applyAdaptive(maxHz: Float) = graph.refreshControl.applyAdaptive(maxHz)
    fun applyFixed(rateHz: Float) = graph.refreshControl.applyFixed(rateHz)
    fun applyMinimum(minHz: Float?) = graph.refreshControl.applyMinimum(minHz)
    fun applyMaximum(maxHz: Float?) = graph.refreshControl.applyMaximum(maxHz)
    fun restoreRefreshSettings() = graph.refreshControl.restoreOriginal()
}
