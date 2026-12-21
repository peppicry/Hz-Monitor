package dev.rodrigo.hzmonitor.model

data class DisplayModeInfo(
    val id: Int, val width: Int, val height: Int, val refreshRate: Float,
    val alternativeRefreshRates: List<Float> = emptyList(),
) {
    val resolution: String get() = "$width × $height"
}
data class DisplaySnapshot(
    val displayId: Int, val name: String, val logicalRefreshRate: Float?,
    val activeMode: DisplayModeInfo, val supportedModes: List<DisplayModeInfo>, val powerState: Int,
)
data class RateChange(val timestampMillis: Long, val logicalRefreshRate: Float?, val modeId: Int, val modeRate: Float)
data class DisplayState(
    val snapshot: DisplaySnapshot? = null, val observing: Boolean = false,
    val history: List<RateChange> = emptyList(), val error: String? = null,
)
enum class ServicePhase(val label: String) {
    STOPPED("Parado"), STARTING("Iniciando"), RUNNING("Em primeiro plano"), STOPPING("Parando"), ERROR("Falha")
}
data class ServiceState(val phase: ServicePhase = ServicePhase.STOPPED,
    val detail: String = "Monitor em segundo plano desativado", val startedAtMillis: Long? = null)
data class DiagnosticState(
    val checkedAtMillis: Long? = null, val notificationPermission: Boolean = false,
    val notificationsEnabled: Boolean = false, val channelImportance: Int? = null,
    val notificationPresent: Boolean = false, val ignoringBatteryOptimizations: Boolean = false,
    val backgroundRestricted: Boolean = false, val powerSaveMode: Boolean = false, val error: String? = null,
) {
    val canShowNotification: Boolean get() = notificationPermission && notificationsEnabled &&
        (channelImportance == null || channelImportance > 0) && error == null
}

