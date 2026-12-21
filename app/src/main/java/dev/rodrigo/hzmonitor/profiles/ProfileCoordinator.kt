package dev.rodrigo.hzmonitor.profiles

import android.content.Context
import dev.rodrigo.hzmonitor.ServiceRuntime
import dev.rodrigo.hzmonitor.advanced.RefreshRateController
import dev.rodrigo.hzmonitor.advanced.RefreshSettings
import dev.rodrigo.hzmonitor.advanced.ShizukuAccess
import dev.rodrigo.hzmonitor.display.DisplayRates
import dev.rodrigo.hzmonitor.display.DisplayRepository
import dev.rodrigo.hzmonitor.model.ServicePhase
import dev.rodrigo.hzmonitor.settings.SettingsStore
import dev.rodrigo.hzmonitor.util.DiagnosticLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

data class ProfileRuntimeState(
    val message: String = "Perfis desativados",
    val activePackage: String? = null,
    val restorationPending: Boolean = false,
    val error: Boolean = false,
)

/** One sequential worker, no shell polling, no writes for an unchanged target.
 * The existing monitor service is observed, not modified or duplicated. */
class ProfileCoordinator(
    context: Context,
    private val scope: CoroutineScope,
    private val store: AppProfileStore,
    private val journal: ProfileJournal,
    private val environment: ProfileEnvironment,
    private val display: DisplayRepository,
    private val runtime: ServiceRuntime,
    private val settings: SettingsStore,
    private val control: RefreshRateController,
    private val log: DiagnosticLog,
) {
    private val ownPackage = context.packageName
    private val reader = ForegroundAppReader(context)
    private val wake = Channel<Unit>(Channel.CONFLATED)
    private val mutable = MutableStateFlow(ProfileRuntimeState(restorationPending = journal.pending.value))
    val state = mutable.asStateFlow()
    private var target: RefreshSettings? = null
    private var recoverFirst = journal.pending.value
    private var blocked = false

    init {
        listOf<Flow<*>>(
            store.state,
            environment.state,
            runtime.state.map { it.phase }.distinctUntilChanged(),
            settings.state.map { it.monitorRequested }.distinctUntilChanged(),
            journal.pending,
            display.state.map { it.snapshot?.let { s ->
                Triple(s.activeMode.width, s.activeMode.height, DisplayRates.available(s))
            } }.distinctUntilChanged(),
            control.state.map { it.busy }.distinctUntilChanged(),
        ).forEach { flow -> scope.launch { flow.collect { wake.trySend(Unit) } } }
        scope.launch {
            control.state.map { it.access }.distinctUntilChanged().collect {
                blocked = false
                wake.trySend(Unit)
            }
        }
        scope.launch {
            while (isActive) {
                evaluateSafely()
                if (eligible() && !blocked) withTimeoutOrNull(1_500L) { wake.receive() }
                else wake.receive()
            }
        }
    }

    fun refresh() {
        environment.refresh()
        blocked = false
        wake.trySend(Unit)
    }

    private fun eligible(): Boolean = store.state.value.let { config ->
        config.enabled && config.error == null && config.profiles.isNotEmpty() &&
            settings.state.value.monitorRequested && runtime.state.value.phase == ServicePhase.RUNNING &&
            environment.state.value.usageGranted && environment.state.value.screenReady &&
            control.state.value.access == ShizukuAccess.READY
    }

    private suspend fun evaluateSafely() {
        if (blocked) return
        try {
            evaluate()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            blocked = true
            target = null
            recoverFirst = journal.pending.value
            mutable.value = ProfileRuntimeState(
                if (journal.pending.value) "Restauração pendente. Verifique o Shizuku e tente novamente."
                else "Não foi possível aplicar o perfil. Verifique a conexão e tente novamente.",
                restorationPending = journal.pending.value, error = true,
            )
            log.event("APP_PROFILE_OPERATION_FAILED", error = error)
            control.refresh()
        }
    }

    private suspend fun evaluate() {
        val config = store.state.value
        if (recoverFirst) {
            if (!restore("Restauração pendente")) return
            recoverFirst = false
        }
        if (!eligible()) {
            val message = when {
                config.error != null -> config.error
                !config.enabled -> "Perfis desativados"
                !settings.state.value.monitorRequested || runtime.state.value.phase != ServicePhase.RUNNING -> "Aguardando o monitor"
                !environment.state.value.usageGranted -> "Permita o acesso ao uso"
                control.state.value.access != ShizukuAccess.READY -> "Conecte e autorize o Shizuku"
                !environment.state.value.screenReady -> "Pausado com a tela bloqueada"
                else -> "Nenhum perfil configurado"
            }
            if (restore(message)) mutable.value = ProfileRuntimeState(message, error = config.error != null)
            if (!config.enabled || !environment.state.value.usageGranted) reader.reset()
            return
        }
        val pkg = reader.foregroundPackage()
        val profile = pkg?.takeUnless { it == ownPackage }?.let(config.profiles::get)
        if (profile == null) {
            val message = if (pkg == null) "Aguardando aplicativo em primeiro plano" else "Configuração geral"
            if (restore(message)) mutable.value = ProfileRuntimeState(message)
            return
        }
        val rates = DisplayRates.available(display.state.value.snapshot)
        if (!profile.isAvailable(rates)) {
            val message = "Perfil indisponível na resolução atual"
            if (restore(message)) mutable.value = ProfileRuntimeState(message, error = true)
            return
        }
        val desired = profile.settings()
        if (target != desired) {
            val applied = control.updateAppProfile(desired) {
                // Connection establishment may have taken seconds: recheck the foreground,
                // permissions, current configuration and device modes before writing.
                eligible() && store.state.value.profiles[pkg] == profile &&
                    profile.isAvailable(DisplayRates.available(display.state.value.snapshot)) &&
                    reader.foregroundPackage() == pkg
            }
            if (!applied) return
            target = desired
        }
        mutable.value = ProfileRuntimeState("Perfil em uso · ${profile.summary()}", activePackage = pkg)
    }

    private suspend fun restore(message: String): Boolean {
        target = null
        if (!journal.pending.value) return true
        if (control.state.value.access != ShizukuAccess.READY || !control.updateAppProfile(null)) {
            mutable.value = ProfileRuntimeState("$message · restauração pendente", restorationPending = true)
            return false
        }
        return true
    }
}
