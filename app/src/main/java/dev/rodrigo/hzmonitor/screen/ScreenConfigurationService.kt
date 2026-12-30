package dev.rodrigo.hzmonitor.screen

import android.content.Context
import android.os.Binder
import android.os.SystemClock
import androidx.annotation.Keep
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

@Keep
class ScreenConfigurationService() : IScreenConfigurationService.Stub() {
    @Keep constructor(@Suppress("UNUSED_PARAMETER") context: Context) : this()
    private val executor = Executors.newSingleThreadScheduledExecutor { task ->
        Thread(task, "screen-rollback").apply { isDaemon = true }
    }
    private var ownerUid: Int? = null
    private var engine: ScreenTransaction? = null

    private fun invoke(block: (ScreenTransaction) -> ScreenSession): String {
        val uid = Binder.getCallingUid()
        val identity = Binder.clearCallingIdentity()
        try {
            val resolved = synchronized(this) {
                require(ownerUid == null || ownerUid == uid) { ScreenNotice.UNAUTHORIZED.name }
                ownerUid = uid
                engine ?: ScreenTransaction(WindowScreenAccess(uid / 100_000), SystemClock::elapsedRealtime,
                    ScreenScheduler { delay, action ->
                        val future = executor.schedule({ action() }, delay, TimeUnit.MILLISECONDS)
                        CancelTimeout { future.cancel(false) }
                    }, { UUID.randomUUID().toString() }).also { engine = it }
            }
            return ScreenCodec.session(block(resolved))
        } finally { Binder.restoreCallingIdentity(identity) }
    }
    override fun state(refresh: Boolean) = invoke { it.state(refresh) }
    override fun prepare(request: String) = invoke {
        require(request.length <= 4096) { ScreenNotice.INVALID_REQUEST.name }
        it.prepare(ScreenCodec.request(JSONObject(request)))
    }
    override fun apply(token: String) = invoke { it.apply(token) }
    override fun confirm(token: String) = invoke { it.confirm(token) }
    override fun cancel(token: String) = invoke { it.cancel(token) }
    override fun destroy() {
        val identity = Binder.clearCallingIdentity()
        try { synchronized(this) { engine }?.shutdown() }
        finally {
            executor.shutdownNow()
            Binder.restoreCallingIdentity(identity)
            System.exit(0)
        }
    }
}
