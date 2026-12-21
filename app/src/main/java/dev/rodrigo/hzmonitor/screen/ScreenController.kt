package dev.rodrigo.hzmonitor.screen

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import dev.rodrigo.hzmonitor.util.DiagnosticLog
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import rikka.shizuku.Shizuku
import java.util.UUID

data class ScreenControlState(
    val session: ScreenSession = ScreenSession(),
    val saved: ScreenSavedData = ScreenSavedData(),
    val busy: Boolean = false,
    val connected: Boolean = false,
    val error: String? = null,
    val storageError: String? = null,
) {
    val applying: Boolean get() = session.phase == ScreenPhase.PREPARED
    val testing: Boolean get() = session.phase == ScreenPhase.WAITING
    val canRestore: Boolean get() = saved.recovery != null || saved.previous != null
}

/** Lives in AppGraph, not an Activity; screen recreation cannot cancel an in-flight write. */
class ScreenController(context: Context, private val scope: CoroutineScope, private val log: DiagnosticLog) {
    private val store = ScreenStore(context.applicationContext)
    private val mutable = MutableStateFlow(ScreenControlState(saved = store.data, storageError = store.loadError))
    val state = mutable.asStateFlow()
    private val operation = Mutex()
    private val connectionLock = Mutex()
    private var pollJob: Job? = null
    private var remote: IScreenConfigurationService? = null
    private var pending: CompletableDeferred<IScreenConfigurationService>? = null
    private val args = Shizuku.UserServiceArgs(ComponentName(context.applicationContext, ScreenConfigurationService::class.java))
        .tag("hz_screen_configuration").processNameSuffix("hz_screen_configuration").version(1).daemon(true)
    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            if (binder == null) pending?.completeExceptionally(IllegalStateException("Conexão indisponível."))
            else {
                remote = IScreenConfigurationService.Stub.asInterface(binder)
                pending?.complete(requireNotNull(remote))
            }
            pending = null
        }
        override fun onServiceDisconnected(name: ComponentName?) {
            remote = null
            pending?.completeExceptionally(IllegalStateException("Shizuku desconectado."))
            pending = null
            mutable.update { it.copy(connected = false) }
        }
    }

    fun refresh() = run { receive(read(requireRemote(), true)) }

    /**
     * Polling never takes the user-action mutex and never marks the UI busy.
     * A stale WAITING reply is discarded once a confirm/revert action has advanced the session.
     */
    fun poll() {
        val expected = mutable.value.session
        if (expected.phase != ScreenPhase.WAITING || pollJob?.isActive == true) return
        pollJob = scope.launch {
            try {
                val value = read(requireRemote(), false)
                val current = mutable.value.session
                if (current.phase == ScreenPhase.WAITING && current.token == expected.token &&
                    value.token == expected.token) {
                    receive(value)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log.event("SCREEN_CONFIGURATION_POLL_FAILED", error = e)
            }
        }
    }

    fun save(id: String?, name: String, legend: String, request: ScreenRequest) = run {
        val preset = ScreenPreset(id ?: UUID.randomUUID().toString(), name.trim(), legend.trim(), request)
        preset.validate()
        withContext(Dispatchers.IO) {
            store.update { old -> old.copy(presets = if (old.presets.any { it.id == preset.id })
                old.presets.map { if (it.id == preset.id) preset else it } else old.presets + preset) }
        }
        publishSaved()
    }
    fun remove(id: String) = run {
        withContext(Dispatchers.IO) { store.update { it.copy(presets = it.presets.filterNot { value -> value.id == id }) } }
        publishSaved()
    }
    fun apply(request: ScreenRequest) = run { begin(request) }
    fun restorePrevious() = run {
        val backup = store.data.recoveryOrigin ?: store.data.recovery ?: store.data.previous ?: error("Não há configuração anterior salva.")
        val service = requireRemote()
        val current = read(service, true)
        if (current.phase == ScreenPhase.RECOVERY_REQUIRED && current.token == store.data.recoveryToken) {
            receive(withContext(Dispatchers.IO) { ScreenCodec.session(service.cancel(requireNotNull(current.token))) })
        } else {
            check(current.phase !in setOf(ScreenPhase.PREPARED, ScreenPhase.WAITING, ScreenPhase.RECOVERY_REQUIRED)) {
                "Conclua ou reverta o teste anterior."
            }
            val actual = requireNotNull(current.snapshot) { "Não foi possível verificar a configuração atual." }
            if (backup.request().target(actual) == actual) {
                // A lost daemon may have restored the screen before exiting. Only an explicit
                // restore action plus a fresh readback may clear this orphaned recovery journal.
                withContext(Dispatchers.IO) {
                    store.update { it.copy(recovery = null, recoveryToken = null, recoveryOrigin = null) }
                }
                publishSaved()
                mutable.update { it.copy(session = current.copy(message = "A configuração anterior já está aplicada."), connected = true) }
            } else begin(backup.request(), restoring = true)
        }
    }
    fun restoreDefault() = apply(ScreenRequest(resetSize = true, resetDensity = true))
    fun confirm() = run {
        val token = mutable.value.session.token ?: error("Não há teste ativo.")
        val service = requireRemote()
        receive(withContext(Dispatchers.IO) { ScreenCodec.session(service.confirm(token)) })
    }
    fun cancel() = run {
        val token = mutable.value.session.token ?: error("Não há teste ativo.")
        val service = requireRemote()
        receive(withContext(Dispatchers.IO) { ScreenCodec.session(service.cancel(token)) })
    }

    private suspend fun begin(request: ScreenRequest, restoring: Boolean = false) {
        check(store.loadError == null) { requireNotNull(store.loadError) }
        check(restoring || store.data.recovery == null) { "Primeiro recupere a configuração anterior pendente." }
        request.validate()
        val service = requireRemote()

        val effectiveRequest = if (restoring) request else {
            val current = read(service, true)
            check(current.phase !in setOf(ScreenPhase.PREPARED, ScreenPhase.WAITING, ScreenPhase.RECOVERY_REQUIRED)) {
                "Conclua ou reverta o teste anterior."
            }
            val actual = requireNotNull(current.snapshot) { "Não foi possível verificar a configuração atual." }
            val reduced = request.forApplicationAgainst(actual)
            if (!reduced.changesSize && !reduced.changesDensity) {
                mutable.update {
                    it.copy(session = current.copy(message = "Esta configuração já está aplicada."),
                        connected = true, error = null)
                }
                return
            }
            reduced
        }
        effectiveRequest.validate()

        val prepared = withContext(Dispatchers.IO) {
            ScreenCodec.session(service.prepare(ScreenCodec.request(effectiveRequest).toString()))
        }
        val token = requireNotNull(prepared.token)
        try {
            // Write the recovery journal durably BEFORE permitting any system change.
            withContext(Dispatchers.IO) {
                store.update { it.copy(recovery = requireNotNull(prepared.backup), recoveryToken = token,
                    recoveryOrigin = if (restoring) it.recoveryOrigin ?: it.recovery else null) }
            }
            publishSaved()
        } catch (error: Exception) {
            withContext(NonCancellable + Dispatchers.IO) { runCatching { service.cancel(token) } }
            throw error
        }
        mutable.update { it.copy(session = prepared) }
        receive(withContext(Dispatchers.IO) { ScreenCodec.session(service.apply(token)) })
    }

    private suspend fun receive(value: ScreenSession) {
        mutable.update { it.copy(session = value, connected = true) }
        if (value.token == store.data.recoveryToken &&
            value.phase in setOf(ScreenPhase.CONFIRMED, ScreenPhase.RESTORED)) {
            withContext(Dispatchers.IO) {
                store.update {
                    val confirmed = value.phase == ScreenPhase.CONFIRMED
                    it.copy(previous = if (confirmed) value.backup else it.previous,
                        recovery = if (confirmed) null else it.recoveryOrigin,
                        recoveryToken = null, recoveryOrigin = null)
                }
            }
            publishSaved()
        }
    }
    private fun publishSaved() { mutable.update { it.copy(saved = store.data, storageError = store.loadError) } }
    private suspend fun read(service: IScreenConfigurationService, refresh: Boolean) =
        withContext(Dispatchers.IO) { ScreenCodec.session(service.state(refresh)) }
    private suspend fun requireRemote(): IScreenConfigurationService = connectionLock.withLock {
        check(Shizuku.pingBinder()) { "Conecte o Shizuku em Ajustes para consultar e alterar a tela." }
        val permission = try {
            Shizuku.checkSelfPermission()
        } catch (error: RuntimeException) {
            throw IllegalStateException("O serviço Shizuku não respondeu à consulta de autorização.", error)
        }
        check(permission == PackageManager.PERMISSION_GRANTED) {
            "Ative e autorize o Shizuku em Ajustes para consultar e alterar a tela."
        }
        remote?.takeIf { it.asBinder().isBinderAlive }?.let { return@withLock it }
        val deferred = CompletableDeferred<IScreenConfigurationService>()
        pending = deferred
        try {
            Shizuku.bindUserService(args, connection)
            withTimeout(5_000L) { deferred.await() }
        } finally { if (pending === deferred) pending = null }
    }
    private fun run(clearError: Boolean = true, block: suspend () -> Unit) {
        if (!operation.tryLock()) return
        mutable.update { it.copy(busy = true, error = if (clearError) null else it.error) }
        scope.launch {
            try { block() }
            catch (e: CancellationException) {
                if (e is TimeoutCancellationException) mutable.update { it.copy(error = "A conexão com o Shizuku excedeu o tempo limite.") }
                else throw e
            } catch (e: Exception) {
                log.event("SCREEN_CONFIGURATION_FAILED", error = e)
                mutable.update { it.copy(error = e.message?.take(240) ?: "Não foi possível concluir a operação.",
                    connected = runCatching { Shizuku.pingBinder() && remote?.asBinder()?.isBinderAlive == true &&
                        Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED }.getOrDefault(false)) }
            } finally {
                publishSaved()
                mutable.update { it.copy(busy = false) }
                operation.unlock()
            }
        }
    }
}
