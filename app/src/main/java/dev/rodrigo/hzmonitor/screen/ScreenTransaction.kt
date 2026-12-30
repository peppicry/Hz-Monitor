package dev.rodrigo.hzmonitor.screen

fun interface CancelTimeout { fun cancel() }
fun interface ScreenScheduler { fun schedule(delayMillis: Long, action: () -> Unit): CancelTimeout }

enum class ScreenPhase { IDLE, PREPARED, WAITING, CONFIRMED, RESTORED, RECOVERY_REQUIRED }
data class ScreenSession(
    val phase: ScreenPhase = ScreenPhase.IDLE,
    val token: String? = null,
    val deadline: Long = 0,
    val snapshot: ScreenSnapshot? = null,
    val backup: ScreenBackup? = null,
    val message: String? = null,
)

/** Runs in the independent Shizuku process. No Activity timer controls rollback. */
class ScreenTransaction(
    private val access: ScreenAccess,
    private val clock: () -> Long,
    private val scheduler: ScreenScheduler,
    private val tokenFactory: () -> String,
) {
    private var session = ScreenSession()
    private var request: ScreenRequest? = null
    private var timeout: CancelTimeout? = null
    private var sizeWritten = false
    private var densityWritten = false

    @Synchronized fun state(refresh: Boolean = false): ScreenSession {
        if (refresh && session.phase !in setOf(ScreenPhase.PREPARED, ScreenPhase.WAITING, ScreenPhase.RECOVERY_REQUIRED)) {
            session = session.copy(snapshot = access.read())
        }
        return session
    }

    @Synchronized fun prepare(value: ScreenRequest): ScreenSession {
        value.validate()
        check(session.phase !in setOf(ScreenPhase.PREPARED, ScreenPhase.WAITING, ScreenPhase.RECOVERY_REQUIRED)) {
            ScreenNotice.FINISH_TEST.name
        }
        val before = access.read()
        val target = value.target(before)
        check(target != before) { ScreenNotice.ALREADY_APPLIED.name }
        request = value
        sizeWritten = false
        densityWritten = false
        val applicationDeadline = clock() + 30_000L
        session = ScreenSession(ScreenPhase.PREPARED, tokenFactory(), applicationDeadline, before,
            backup = ScreenBackup(before, value.changesSize, value.changesDensity))
        // A lost client before or during apply must not leave a reservation indefinitely.
        val token = session.token!!
        timeout?.cancel()
        timeout = scheduler.schedule(30_000L) {
            synchronized(this) {
                if (session.token == token && session.phase == ScreenPhase.PREPARED) {
                    rollbackInternal(ScreenNotice.TEST_TIMEOUT.name)
                }
            }
        }
        return session
    }

    @Synchronized fun apply(token: String): ScreenSession {
        requireToken(token)
        check(session.phase == ScreenPhase.PREPARED) { ScreenNotice.NOT_PREPARED.name }
        val value = requireNotNull(request)
        val before = requireNotNull(session.backup).before
        check(access.read() == before) { ScreenNotice.DISPLAY_CHANGED.name }
        try {
            if (value.changesSize) {
                sizeWritten = true // Also restore after a write that throws after making a partial change.
                access.writeSize(value.size)
            }
            if (value.changesDensity) {
                densityWritten = true
                access.writeDensity(value.density)
            }
            val actual = access.read()
            if (value.changesSize && !value.changesDensity && actual.overrideDensity != before.overrideDensity) {
                densityWritten = true
            }
            check(value.matches(before, actual)) { ScreenNotice.UNCONFIRMED.name }
            if (clock() >= session.deadline) {
                return rollbackInternal(ScreenNotice.TEST_TIMEOUT.name)
            }

            // Only now expose the confirmation window. The user receives the full 20 seconds.
            timeout?.cancel()
            val confirmationDeadline = clock() + 20_000L
            session = session.copy(phase = ScreenPhase.WAITING, deadline = confirmationDeadline, snapshot = actual)
            timeout = scheduler.schedule(20_000L) {
                synchronized(this) {
                    if (session.token == token && session.phase == ScreenPhase.WAITING) {
                        rollbackInternal(ScreenNotice.CONFIRMATION_TIMEOUT.name)
                    }
                }
            }
        } catch (error: Exception) {
            rollbackInternal(ScreenNotice.failure(ScreenNotice.APPLY_FAILED, error))
        }
        return session
    }

    @Synchronized fun confirm(token: String): ScreenSession {
        requireToken(token)
        check(session.phase == ScreenPhase.WAITING) { ScreenNotice.NO_CONFIRMATION.name }
        if (clock() >= session.deadline) return rollbackInternal(ScreenNotice.CONFIRMATION_TIMEOUT.name)
        try {
            val actual = access.read()
            check(requireNotNull(request).matches(requireNotNull(session.backup).before, actual)) {
                ScreenNotice.CHANGED_TEST.name
            }
            // A slow verification must not accept an expired confirmation.
            if (clock() >= session.deadline) return rollbackInternal(ScreenNotice.CONFIRMATION_TIMEOUT.name)
            timeout?.cancel()
            session = session.copy(phase = ScreenPhase.CONFIRMED, deadline = 0, snapshot = actual,
                message = ScreenNotice.KEPT.name)
        } catch (error: Exception) {
            rollbackInternal(ScreenNotice.failure(ScreenNotice.CONFIRMATION_FAILED, error))
        }
        return session
    }

    @Synchronized fun cancel(token: String): ScreenSession {
        requireToken(token)
        check(session.phase in setOf(ScreenPhase.PREPARED, ScreenPhase.WAITING, ScreenPhase.RECOVERY_REQUIRED)) {
            ScreenNotice.TEST_FINISHED.name
        }
        return rollbackInternal(null)
    }

    @Synchronized fun shutdown() {
        if (session.phase in setOf(ScreenPhase.PREPARED, ScreenPhase.WAITING, ScreenPhase.RECOVERY_REQUIRED)) rollbackInternal(null)
        timeout?.cancel()
    }

    private fun requireToken(token: String) {
        require(token.isNotEmpty() && token == session.token) { ScreenNotice.INVALID_TEST.name }
    }

    private fun rollbackInternal(reason: String?): ScreenSession {
        timeout?.cancel()
        val before = requireNotNull(session.backup).before
        // Only parameters this transaction attempted to write are restored.
        val failures = mutableListOf<Exception>()
        if (sizeWritten) {
            val observed = runCatching { access.read() }.getOrNull()
            // A size operation may have an OEM density side effect, even when verification failed.
            if (observed == null || observed.overrideDensity != before.overrideDensity) densityWritten = true
        }
        if (sizeWritten) try { access.writeSize(before.overrideSize) } catch (e: Exception) { failures.add(e) }
        if (densityWritten) try { access.writeDensity(before.overrideDensity) } catch (e: Exception) { failures.add(e) }
        var actual: ScreenSnapshot? = null
        try {
            actual = access.read()
            check((!sizeWritten || actual.overrideSize == before.overrideSize) &&
                (!densityWritten || actual.overrideDensity == before.overrideDensity)) { ScreenNotice.RESTORE_UNCONFIRMED.name }
        } catch (e: Exception) { failures.add(e) }
        session = session.copy(
            phase = if (failures.isEmpty()) ScreenPhase.RESTORED else ScreenPhase.RECOVERY_REQUIRED,
            deadline = 0, snapshot = actual ?: session.snapshot,
            message = if (failures.isEmpty()) listOfNotNull(reason, ScreenNotice.RESTORED.name).joinToString("|")
                else ScreenNotice.RETRY_RESTORE.name,
        )
        return session
    }
}
