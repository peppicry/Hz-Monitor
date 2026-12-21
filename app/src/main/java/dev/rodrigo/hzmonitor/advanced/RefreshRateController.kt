package dev.rodrigo.hzmonitor.advanced

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import dev.rodrigo.hzmonitor.profiles.ProfileSession
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import dev.rodrigo.hzmonitor.display.DisplayRepository
import dev.rodrigo.hzmonitor.display.DisplayRates
import dev.rodrigo.hzmonitor.util.DiagnosticLog
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import rikka.shizuku.Shizuku

enum class ShizukuAccess {
    NOT_INSTALLED,
    NOT_RUNNING,
    PERMISSION_REQUIRED,
    PERMISSION_DENIED,
    READY,
    ERROR,
}

data class RefreshRateControlState(
    val access: ShizukuAccess = ShizukuAccess.NOT_RUNNING,
    val minSetting: String? = null,
    val peakSetting: String? = null,
    val originalSaved: Boolean = false,
    val busy: Boolean = false,
    val confirmed: Boolean? = null,
    val result: String? = null,
)

class RefreshRateController(
    context: Context,
    private val scope: CoroutineScope,
    private val display: DisplayRepository,
    private val log: DiagnosticLog,
    private val profileSession: ProfileSession,
) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("refresh_rate_control", Context.MODE_PRIVATE)
    private val mutable = MutableStateFlow(
        RefreshRateControlState(originalSaved = prefs.getBoolean(PREF_ORIGINAL_SAVED, false))
    )
    val state = mutable.asStateFlow()

    private val operation = Mutex()
    private val connectionLock = Mutex()
    private var backupPersistenceFailed = false

    private var remote: IHzControlService? = null
    private var pendingRemote: CompletableDeferred<IHzControlService>? = null

    private val userServiceArgs = Shizuku.UserServiceArgs(
        ComponentName(appContext, HzControlUserService::class.java)
    )
        .processNameSuffix("hz_control")
        .tag("hz_control")
        .version(CONTROL_SERVICE_REVISION)
        .daemon(false)

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            if (service == null) {
                pendingRemote?.completeExceptionally(IllegalStateException("Shizuku returned no binder"))
                pendingRemote = null
                return
            }
            val resolved = IHzControlService.Stub.asInterface(service)
            remote = resolved
            pendingRemote?.complete(resolved)
            pendingRemote = null
            log.event("SHIZUKU_USER_SERVICE_CONNECTED")
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            remote = null
            pendingRemote?.completeExceptionally(IllegalStateException("Shizuku disconnected"))
            pendingRemote = null
            log.event("SHIZUKU_USER_SERVICE_DISCONNECTED")
        }
    }

    private val binderReceived = Shizuku.OnBinderReceivedListener {
        log.event("SHIZUKU_BINDER_RECEIVED")
        refresh()
    }

    private val binderDead = Shizuku.OnBinderDeadListener {
        remote = null
        pendingRemote?.completeExceptionally(IllegalStateException("Shizuku disconnected"))
        pendingRemote = null
        log.event("SHIZUKU_BINDER_DEAD")
        refresh()
    }

    private val permissionResult = Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
        if (requestCode == PERMISSION_REQUEST) {
            log.event("SHIZUKU_PERMISSION_RESULT", "granted=${grantResult == PackageManager.PERMISSION_GRANTED}")
            refresh()
        }
    }

    init {
        Shizuku.addBinderReceivedListenerSticky(binderReceived)
        Shizuku.addBinderDeadListener(binderDead)
        Shizuku.addRequestPermissionResultListener(permissionResult)
        refresh()
    }

    fun refresh() = runOperation("Não foi possível consultar o Shizuku.") { refreshInternal() }

    // Read-only fallback for firmware that restricts direct access to this setting.
    // Reuse existing authorization; never request permission or change a setting here.
    suspend fun readSamsungRefreshMode(): String? {
        return try {
            val service = informationService() ?: return null
            withContext(Dispatchers.IO) { service.getSamsungRefreshMode() }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            log.event("SELECTED_REFRESH_MODE_READ_FAILED", error = error)
            null
        }
    }

    // Optional information read using the existing grant; no permission prompt or setting write.
    suspend fun readDisplaySize(): String? {
        return try {
            val service = informationService() ?: return null
            withContext(Dispatchers.IO) { service.getDisplaySize() }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            log.event("DISPLAY_SIZE_READ_FAILED", error = error)
            null
        }
    }

    private suspend fun informationService(): IHzControlService? {
        if (!Shizuku.pingBinder() ||
            Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) return null
        return requireRemote()
    }

    // Main-thread callers take the lock before launching: rapid taps cannot queue conflicting writes.
    private fun runOperation(message: String, block: suspend () -> Unit) {
        if (!operation.tryLock()) return
        mutable.update { it.copy(busy = true) }
        scope.launch {
            try {
                block()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                fail(message, error)
            } finally {
                mutable.update { it.copy(busy = false) }
                operation.unlock()
            }
        }
    }

    fun requestPermission() {
        runOperation("Falha ao solicitar autorização.") {
            if (!Shizuku.pingBinder()) {
                refreshInternal()
                return@runOperation
            }
            try {
                if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
                    refreshInternal()
                } else if (Shizuku.shouldShowRequestPermissionRationale()) {
                    mutable.update {
                        it.copy(
                            access = ShizukuAccess.PERMISSION_DENIED,
                            result = "A permissão do Hz Monitor foi negada no Shizuku."
                        )
                    }
                } else {
                    Shizuku.requestPermission(PERMISSION_REQUEST)
                }
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                fail("Falha ao solicitar a permissão do Shizuku.", error)
            }
        }
    }

    fun applyAdaptive(maxHz: Float) = applyLimits(0f, maxHz, "Adaptativo")
    fun applyFixed(rateHz: Float) = applyLimits(rateHz, rateHz, "${RefreshRateRules.hzValue(rateHz)} Hz fixo")
    fun applyCustom(minHz: Float, maxHz: Float) = applyLimits(minHz, maxHz, "Limites manuais")
    fun applyMinimum(minHz: Float?) = applySingleMinimum(minHz)
    fun applyMaximum(maxHz: Float?) = applySingleMaximum(maxHz)

    fun restoreOriginal() = runOperation("Não foi possível restaurar os valores anteriores.") {
        if (!prefs.getBoolean(PREF_ORIGINAL_SAVED, false)) return@runOperation
        check(!backupPersistenceFailed) { "Restart required after a backup storage error" }
        if (!ensureReady()) return@runOperation
        mutable.update { it.copy(result = null, confirmed = null) }
        val service = requireRemote()
        val original = RefreshSettings(
            prefs.getString(PREF_ORIGINAL_MIN_VALUE, null).takeIf {
                prefs.getBoolean(PREF_ORIGINAL_MIN_PRESENT, false)
            },
            prefs.getString(PREF_ORIGINAL_PEAK_VALUE, null).takeIf {
                prefs.getBoolean(PREF_ORIGINAL_PEAK_PRESENT, false)
            },
        )
        val access = settingsAccess(service)
        withContext(NonCancellable + Dispatchers.IO) { profileSession.restore(access) }
        val after = withContext(Dispatchers.IO) {
            SettingsTransaction(access).apply(access.read(), original)
        }
        // The backup is cleared only after verified restoration and a durable disk commit.
        val cleared = withContext(Dispatchers.IO) {
            prefs.edit().putBoolean(PREF_ORIGINAL_SAVED, false).commit()
        }
        if (!cleared) {
            // SharedPreferences updates its in-memory map even when disk commit fails.
            // Retain both values and make the existing backup available for another attempt.
            prefs.edit().putBoolean(PREF_ORIGINAL_SAVED, true).apply()
            error("Backup completion could not be persisted")
        }
        mutable.update {
            it.copy(minSetting = after.minimum, peakSetting = after.peak, originalSaved = false,
                confirmed = true, result = "Configuração anterior restaurada.")
        }
        display.refresh("refresh_control_restore")
        log.event("REFRESH_LIMITS_RESTORED")
    }

    // Profiles share the same connection and mutex as manual controls. A busy operation
    // is retried by the coordinator; it never queues competing writes behind rapid taps.
    suspend fun updateAppProfile(
        target: RefreshSettings?,
        stillCurrent: suspend () -> Boolean = { true },
    ): Boolean {
        if (!operation.tryLock()) return false
        mutable.update { it.copy(busy = true) }
        try {
            if (!ensureReady()) return false
            val access = settingsAccess(requireRemote())
            if (target != null) {
                if (!stillCurrent()) return false
                validateLimits(requireNotNull(target.minimum?.toFloatOrNull()),
                    requireNotNull(target.peak?.toFloatOrNull()))
            }
            // Do not cancel between the durable journal and a setting write / rollback.
            val after = withContext(NonCancellable + Dispatchers.IO) {
                if (target == null) profileSession.restore(access) else profileSession.apply(access, target)
            }
            if (after != null) {
                mutable.update { it.copy(minSetting = after.minimum, peakSetting = after.peak) }
                display.refresh("app_profile")
            }
            return true
        } finally {
            mutable.update { it.copy(busy = false) }
            operation.unlock()
        }
    }

    private fun validateLimits(minHz: Float, maxHz: Float) {
        require(RefreshRateRules.validRange(minHz, maxHz)) { "Invalid refresh range" }
        val rates = DisplayRates.available(display.state.value.snapshot)
        require(rates.any { kotlin.math.abs(it - maxHz) < 0.001f } &&
            (minHz == 0f || rates.any { kotlin.math.abs(it - minHz) < 0.001f })) {
            "The selected rate is no longer available at the active resolution"
        }
    }

    private fun applyLimits(minHz: Float, maxHz: Float, action: String) =
        runOperation("Não foi possível alterar a preferência de Hz.") {
            validateLimits(minHz, maxHz)
            if (!ensureReady()) return@runOperation
            mutable.update { it.copy(result = null, confirmed = null) }
            val service = requireRemote()
            val access = settingsAccess(service)
            // Finish any profile session before capturing a manual-control backup.
            withContext(NonCancellable + Dispatchers.IO) { profileSession.restore(access) }
            val before = withContext(Dispatchers.IO) { access.read() }
            saveOriginalIfNeeded(before)
            val target = RefreshSettings(RefreshRateRules.hzValue(minHz), RefreshRateRules.hzValue(maxHz))
            val after = withContext(Dispatchers.IO) { SettingsTransaction(access).apply(before, target) }
            mutable.update {
                it.copy(access = ShizukuAccess.READY, minSetting = after.minimum, peakSetting = after.peak,
                    confirmed = true, result = "Preferência salva.")
            }
            display.refresh("refresh_control_apply")
            log.event("REFRESH_LIMITS_CONFIRMED", "action=$action requested=$target read=$after")
        }

    private fun applySingleMinimum(minHz: Float?) =
        runOperation("Não foi possível alterar o mínimo de Hz.") {
            if (!ensureReady()) return@runOperation
            mutable.update { it.copy(result = null, confirmed = null) }
            val service = requireRemote()
            val access = settingsAccess(service)
            withContext(NonCancellable + Dispatchers.IO) { profileSession.restore(access) }
            val before = withContext(Dispatchers.IO) { access.read() }

            val rates = DisplayRates.available(display.state.value.snapshot)
            if (minHz != null) {
                require(rates.any { kotlin.math.abs(it - minHz) < 0.001f }) {
                    "The selected minimum is no longer available at the active resolution"
                }
                before.peak?.toFloatOrNull()?.let { currentMax ->
                    require(RefreshRateRules.validMinimumWithStoredMaximum(minHz, currentMax)) {
                        "Minimum refresh rate cannot be greater than the configured maximum"
                    }
                }
            }

            saveOriginalIfNeeded(before)
            val requested = minHz?.let(RefreshRateRules::hzValue)
            val after = withContext(Dispatchers.IO) {
                applyMinimumOnly(access, before, requested)
            }
            mutable.update {
                it.copy(access = ShizukuAccess.READY, minSetting = after.minimum, peakSetting = after.peak,
                    confirmed = true, result = if (requested == null) "Mínimo sem limite." else "Mínimo salvo.")
            }
            display.refresh("refresh_control_minimum")
            log.event("REFRESH_MINIMUM_CONFIRMED", "requested=${requested ?: "default"} before=$before read=$after")
        }

    private fun applySingleMaximum(maxHz: Float?) =
        runOperation("Não foi possível alterar o máximo de Hz.") {
            if (!ensureReady()) return@runOperation
            mutable.update { it.copy(result = null, confirmed = null) }
            val service = requireRemote()
            val access = settingsAccess(service)
            withContext(NonCancellable + Dispatchers.IO) { profileSession.restore(access) }
            val before = withContext(Dispatchers.IO) { access.read() }

            val rates = DisplayRates.available(display.state.value.snapshot)
            if (maxHz != null) {
                require(rates.any { kotlin.math.abs(it - maxHz) < 0.001f }) {
                    "The selected maximum is no longer available at the active resolution"
                }
                val currentMin = before.minimum?.toFloatOrNull()?.takeIf { it > 0f }
                if (currentMin != null) {
                    require(RefreshRateRules.validRange(currentMin, maxHz)) {
                        "Maximum refresh rate cannot be lower than the configured minimum"
                    }
                }
            }

            saveOriginalIfNeeded(before)
            val requested = maxHz?.let(RefreshRateRules::hzValue)
            val after = withContext(Dispatchers.IO) {
                applyMaximumOnly(access, before, requested)
            }
            mutable.update {
                it.copy(access = ShizukuAccess.READY, minSetting = after.minimum, peakSetting = after.peak,
                    confirmed = true, result = if (requested == null) "Máximo sem limite." else "Máximo salvo.")
            }
            display.refresh("refresh_control_maximum")
            log.event("REFRESH_MAXIMUM_CONFIRMED", "requested=${requested ?: "default"} before=$before read=$after")
        }

    private fun applyMinimumOnly(
        access: RefreshSettingsAccess,
        before: RefreshSettings,
        minimum: String?,
    ): RefreshSettings = try {
        access.writeMinimum(minimum)
        access.read().also { after ->
            check(SettingsTransaction.equivalent(after, RefreshSettings(minimum, before.peak))) {
                "Minimum setting readback mismatch"
            }
        }
    } catch (failure: Exception) {
        val rollback = runCatching {
            access.writeMinimum(before.minimum)
            check(SettingsTransaction.equivalent(access.read(), before)) {
                "Minimum rollback readback mismatch"
            }
        }
        throw SettingsWriteException(rollback.isSuccess, failure).apply {
            rollback.exceptionOrNull()?.let(::addSuppressed)
        }
    }

    private fun applyMaximumOnly(
        access: RefreshSettingsAccess,
        before: RefreshSettings,
        maximum: String?,
    ): RefreshSettings = try {
        access.writePeak(maximum)
        access.read().also { after ->
            check(SettingsTransaction.equivalent(after, RefreshSettings(before.minimum, maximum))) {
                "Maximum setting readback mismatch"
            }
        }
    } catch (failure: Exception) {
        val rollback = runCatching {
            access.writePeak(before.peak)
            check(SettingsTransaction.equivalent(access.read(), before)) {
                "Maximum rollback readback mismatch"
            }
        }
        throw SettingsWriteException(rollback.isSuccess, failure).apply {
            rollback.exceptionOrNull()?.let(::addSuppressed)
        }
    }

    private suspend fun refreshInternal() {
        try {
            if (!Shizuku.pingBinder()) {
                remote = null
                val access = if (isShizukuInstalled()) ShizukuAccess.NOT_RUNNING else ShizukuAccess.NOT_INSTALLED
                mutable.update {
                    it.copy(
                        access = access,
                        minSetting = null,
                        peakSetting = null,
                        result = null,
                        confirmed = null,
                    )
                }
                return
            }
            if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
                mutable.update {
                    it.copy(
                        access = if (Shizuku.shouldShowRequestPermissionRationale()) {
                            ShizukuAccess.PERMISSION_DENIED
                        } else {
                            ShizukuAccess.PERMISSION_REQUIRED
                        },
                        result = null,
                        confirmed = null,
                    )
                }
                return
            }

            mutable.update { it.copy(access = ShizukuAccess.READY, busy = true) }
            val service = requireRemote()
            val values = readSettings(service)
            mutable.update {
                it.copy(
                    access = ShizukuAccess.READY,
                    minSetting = values.minimum,
                    peakSetting = values.peak,
                    originalSaved = prefs.getBoolean(PREF_ORIGINAL_SAVED, false),
                )
            }
        } catch (error: Exception) {
            if (error is CancellationException) throw error
            throw IllegalStateException("Falha ao ler os limites de Hz pelo Shizuku.", error)
        }
    }

    private suspend fun ensureReady(): Boolean {
        if (!Shizuku.pingBinder() ||
            Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED
        ) {
            refreshInternal()
            return false
        }
        return true
    }

    // Serialize connection setup independently of writes. Information reads cannot consume
    // the write lock while the rate buttons are enabled.
    private suspend fun requireRemote(): IHzControlService = connectionLock.withLock {
        remote?.takeIf { it.asBinder().isBinderAlive }?.let { return@withLock it }

        val deferred = CompletableDeferred<IHzControlService>()
        pendingRemote = deferred
        try {
            Shizuku.bindUserService(userServiceArgs, connection)
            withTimeoutOrNull(5_000) { deferred.await() }
                ?: error("Shizuku connection timed out")
        } catch (error: Exception) {
            if (pendingRemote === deferred) pendingRemote = null
            throw error
        }
    }

    private suspend fun readSettings(service: IHzControlService): RefreshSettings =
        withContext(Dispatchers.IO) { settingsAccess(service).read() }

    private fun settingsAccess(service: IHzControlService) = object : RefreshSettingsAccess {
        override fun read() = RefreshSettings(
            RefreshRateRules.cleanSetting(service.getSystemSetting(MIN_REFRESH_RATE)),
            RefreshRateRules.cleanSetting(service.getSystemSetting(PEAK_REFRESH_RATE)),
        )
        override fun writeMinimum(value: String?) = write(MIN_REFRESH_RATE, value)
        override fun writePeak(value: String?) = write(PEAK_REFRESH_RATE, value)
        private fun write(key: String, value: String?) {
            if (value == null) service.deleteSystemSetting(key) else service.putSystemSetting(key, value)
        }
    }

    private suspend fun saveOriginalIfNeeded(values: RefreshSettings) {
        check(!backupPersistenceFailed) { "Restart required after a backup storage error" }
        if (prefs.getBoolean(PREF_ORIGINAL_SAVED, false)) return
        val saved = withContext(Dispatchers.IO) {
            prefs.edit()
                .putBoolean(PREF_ORIGINAL_SAVED, true)
                .putBoolean(PREF_ORIGINAL_MIN_PRESENT, values.minimum != null)
                .putString(PREF_ORIGINAL_MIN_VALUE, values.minimum)
                .putBoolean(PREF_ORIGINAL_PEAK_PRESENT, values.peak != null)
                .putString(PREF_ORIGINAL_PEAK_VALUE, values.peak)
                .commit()
        }
        backupPersistenceFailed = !saved
        check(saved) { "Cannot persist original settings; no system changes were made" }
        mutable.update { it.copy(originalSaved = true) }
        log.event("REFRESH_LIMITS_ORIGINAL_SAVED", "values=$values")
    }

    @Suppress("DEPRECATION")
    private fun isShizukuInstalled(): Boolean = try {
        appContext.packageManager.getPackageInfo(SHIZUKU_PACKAGE, 0)
        true
    } catch (_: PackageManager.NameNotFoundException) {
        false
    }

    private fun fail(message: String, error: Exception) {
        log.event("REFRESH_CONTROL_FAILED", message, error)
        val connected = Shizuku.pingBinder()
        val permission = if (connected) runCatching { Shizuku.checkSelfPermission() } else null
        val authorizationUnavailable = permission?.isFailure == true ||
            error is UnsupportedOperationException || error.cause is UnsupportedOperationException
        val access = when {
            !connected -> ShizukuAccess.NOT_RUNNING
            authorizationUnavailable -> ShizukuAccess.ERROR
            permission?.getOrNull() == PackageManager.PERMISSION_DENIED -> ShizukuAccess.PERMISSION_REQUIRED
            permission?.getOrNull() == PackageManager.PERMISSION_GRANTED &&
                remote?.asBinder()?.isBinderAlive == true -> ShizukuAccess.READY
            else -> ShizukuAccess.ERROR
        }
        mutable.update {
            it.copy(access = access, confirmed = false,
                originalSaved = prefs.getBoolean(PREF_ORIGINAL_SAVED, false),
                result = when (error) {
                    is SettingsWriteException -> if (error.rolledBack) {
                        "Alteração não aplicada. Os valores anteriores foram mantidos."
                    } else "Alteração incompleta. Reconecte o Shizuku e restaure a configuração anterior."
                    else -> if (authorizationUnavailable) {
                        "A operação de autorização está indisponível no serviço Shizuku conectado."
                    } else message
                })
        }
    }

    private companion object {
        // Invalidate the old service after removing its SystemUI transactions.
        const val CONTROL_SERVICE_REVISION = 1
        const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"
        const val PERMISSION_REQUEST = 4102

        const val MIN_REFRESH_RATE = "min_refresh_rate"
        const val PEAK_REFRESH_RATE = "peak_refresh_rate"

        const val PREF_ORIGINAL_SAVED = "original_saved"
        const val PREF_ORIGINAL_MIN_PRESENT = "original_min_present"
        const val PREF_ORIGINAL_MIN_VALUE = "original_min_value"
        const val PREF_ORIGINAL_PEAK_PRESENT = "original_peak_present"
        const val PREF_ORIGINAL_PEAK_VALUE = "original_peak_value"
    }
}
