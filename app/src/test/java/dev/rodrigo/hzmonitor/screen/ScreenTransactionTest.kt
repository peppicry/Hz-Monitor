package dev.rodrigo.hzmonitor.screen

import org.junit.Assert.*
import org.junit.Test

class ScreenTransactionTest {
    private class Clock : ScreenScheduler {
        var now = 0L
        private val jobs = mutableListOf<Job>()
        private class Job(val at: Long, val action: () -> Unit, var active: Boolean = true)
        override fun schedule(delayMillis: Long, action: () -> Unit): CancelTimeout {
            val job = Job(now + delayMillis, action); jobs.add(job)
            return CancelTimeout { job.active = false }
        }
        fun advance(millis: Long) {
            now += millis
            jobs.toList().filter { it.active && it.at <= now }.forEach { it.active = false; it.action() }
        }
    }
    private class Access : ScreenAccess {
        var value = ScreenSnapshot(ScreenSize(1440, 3120), ScreenSize(1080, 2340), 480, 420)
        val writes = mutableListOf<String>()
        var failDensityOnce = false
        var failSize = false
        var reads = 0
        var onRead: (() -> Unit)? = null
        var onDensityWrite: (() -> Unit)? = null
        var densitySideEffect = false
        var canonicalizeDefaultSize = false
        override fun read(): ScreenSnapshot { reads++; onRead?.invoke(); return value }
        override fun writeSize(value: ScreenSize?) {
            writes.add("size:$value")
            if (failSize) error("size denied")
            this.value = this.value.copy(overrideSize =
                if (canonicalizeDefaultSize && value == this.value.defaultSize) null else value)
            if (densitySideEffect) this.value = this.value.copy(overrideDensity = 999)
        }
        override fun writeDensity(value: Int?) {
            writes.add("density:$value")
            this.value = this.value.copy(overrideDensity = value)
            onDensityWrite?.invoke()
            if (failDensityOnce) { failDensityOnce = false; error("partial density write") }
        }
    }
    private class Fixture {
        val clock = Clock(); val access = Access()
        var sequence = 0
        val engine = ScreenTransaction(access, { clock.now }, clock) { "token-${++sequence}" }
        fun start(request: ScreenRequest = ScreenRequest(ScreenSize(1200, 2600), 440)): String {
            val token = engine.prepare(request).token!!; engine.apply(token); return token
        }
    }
    @Test fun preparationDoesNotWrite() { val f = Fixture(); f.engine.prepare(ScreenRequest(density = 450)); assertTrue(f.access.writes.isEmpty()) }
    @Test fun abandonedPreparationDoesNotWrite() {
        val f = Fixture(); f.engine.prepare(ScreenRequest(density = 450)); f.clock.advance(30_000)
        assertTrue(f.access.writes.isEmpty()); assertEquals(ScreenPhase.RESTORED, f.engine.state().phase)
    }
    @Test fun unchangedResolutionIsOmittedWhenOnlyDensityDiffers() {
        val current = ScreenSnapshot(ScreenSize(1440, 3120), ScreenSize(1080, 2340), 480, 384)
        val reduced = ScreenRequest(size = ScreenSize(1080, 2340), density = 394).forApplicationAgainst(current)
        assertNull(reduced.size); assertEquals(394, reduced.density)
        assertFalse(reduced.changesSize); assertTrue(reduced.changesDensity)
    }
    @Test fun resetAlreadyAtDefaultIsOmittedWithoutDroppingOtherChange() {
        val current = ScreenSnapshot(ScreenSize(1440, 3120), null, 480, 384)
        val reduced = ScreenRequest(resetSize = true, density = 394).forApplicationAgainst(current)
        assertFalse(reduced.resetSize); assertEquals(394, reduced.density)
    }
    @Test fun densityOnlyLeavesResolutionUntouched() {
        val f = Fixture(); val before = f.access.value; f.start(ScreenRequest(density = 440))
        assertEquals(before.overrideSize, f.access.value.overrideSize)
        f.clock.advance(20_000); assertEquals(before, f.access.value)
        assertTrue(f.access.writes.none { it.startsWith("size") })
    }
    @Test fun sizeOnlyLeavesDensityUntouched() {
        val f = Fixture(); val before = f.access.value; f.start(ScreenRequest(size = ScreenSize(1200, 2600)))
        assertEquals(before.overrideDensity, f.access.value.overrideDensity)
        f.clock.advance(20_000); assertEquals(before, f.access.value)
        assertTrue(f.access.writes.none { it.startsWith("density") })
    }
    @Test fun effectiveDefaultIsAcceptedIfAndroidClearsForcedOverride() {
        val f = Fixture()
        f.access.canonicalizeDefaultSize = true
        val token = f.start(ScreenRequest(size = f.access.value.defaultSize))
        assertEquals(ScreenPhase.WAITING, f.engine.state().phase)
        assertNull(f.access.value.overrideSize)
        assertEquals(f.access.value.defaultSize, f.access.value.size)
        assertEquals(ScreenPhase.CONFIRMED, f.engine.confirm(token).phase)
    }
    @Test fun timeoutRestoresExactCustomizedValues() {
        val f = Fixture(); val before = f.access.value; f.start(); f.clock.advance(19_999)
        assertEquals(ScreenPhase.WAITING, f.engine.state().phase)
        f.clock.advance(1); assertEquals(before, f.access.value); assertEquals(ScreenPhase.RESTORED, f.engine.state().phase)
    }
    @Test fun fullConfirmationWindowStartsAfterSlowVerifiedApply() {
        val f = Fixture()
        f.access.onDensityWrite = { f.clock.now = 7_000L }
        f.start(ScreenRequest(density = 440))
        assertEquals(ScreenPhase.WAITING, f.engine.state().phase)
        assertEquals(27_000L, f.engine.state().deadline)
        f.clock.advance(19_999)
        assertEquals(ScreenPhase.WAITING, f.engine.state().phase)
        f.clock.advance(1)
        assertEquals(ScreenPhase.RESTORED, f.engine.state().phase)
    }
    @Test fun applicationSafetyDeadlineRollsBackBeforeConfirmation() {
        val f = Fixture(); val before = f.access.value
        f.access.onDensityWrite = { f.clock.now = 30_000L }
        f.start(ScreenRequest(density = 440))
        assertEquals(ScreenPhase.RESTORED, f.engine.state().phase)
        assertEquals(before, f.access.value)
    }
    @Test fun defaultAndExplicitEqualDefaultRemainDistinct() {
        val f = Fixture(); f.access.value = f.access.value.copy(overrideSize = null, overrideDensity = 480)
        val before = f.access.value; f.start(); f.clock.advance(20_000); assertEquals(before, f.access.value)
    }
    @Test fun resetOnlyResetsTheRequestedParameter() {
        val f = Fixture(); f.start(ScreenRequest(resetSize = true))
        assertNull(f.access.value.overrideSize); assertEquals(420, f.access.value.overrideDensity)
    }
    @Test fun confirmationStopsRollback() {
        val f = Fixture(); val token = f.start(); val after = f.access.value
        assertEquals(ScreenPhase.CONFIRMED, f.engine.confirm(token).phase)
        f.clock.advance(60_000); assertEquals(after, f.access.value)
    }
    @Test fun elapsedDeadlineRejectsConfirmationEvenBeforeSchedulerRuns() {
        val f = Fixture(); val before = f.access.value; val token = f.start(); f.clock.now = 20_000
        assertEquals(ScreenPhase.RESTORED, f.engine.confirm(token).phase); assertEquals(before, f.access.value)
    }
    @Test fun slowConfirmationCannotExtendDeadline() {
        val f = Fixture(); val token = f.start(); f.access.onRead = { f.clock.now = 21_000 }
        assertEquals(ScreenPhase.RESTORED, f.engine.confirm(token).phase)
    }
    @Test fun partiallyFailedSecondWriteRollsBackBoth() {
        val f = Fixture(); val before = f.access.value; f.access.failDensityOnce = true; f.start()
        assertEquals(before, f.access.value); assertEquals(ScreenPhase.RESTORED, f.engine.state().phase)
    }
    @Test fun rollbackFailureIsNotReportedAsSuccessAndCanBeRetried() {
        val f = Fixture(); val before = f.access.value; val token = f.start(); f.access.failSize = true
        f.clock.advance(20_000); assertEquals(ScreenPhase.RECOVERY_REQUIRED, f.engine.state().phase)
        assertThrows(IllegalStateException::class.java) { f.engine.prepare(ScreenRequest(density = 460)) }
        f.access.failSize = false; assertEquals(ScreenPhase.RESTORED, f.engine.cancel(token).phase); assertEquals(before, f.access.value)
    }
    @Test fun staleTokensAndConcurrentAppliesAreRejected() {
        val f = Fixture(); val token = f.start()
        assertThrows(IllegalArgumentException::class.java) { f.engine.confirm("other") }
        assertThrows(IllegalStateException::class.java) { f.engine.apply(token) }
        assertThrows(IllegalStateException::class.java) { f.engine.prepare(ScreenRequest(density = 460)) }
    }
    @Test fun pollingDoesNotReadTheDisplayAgain() {
        val f = Fixture(); f.start(); val reads = f.access.reads
        repeat(20) { f.engine.state() }; assertEquals(reads, f.access.reads)
    }
    @Test fun shutdownAttemptsRollback() {
        val f = Fixture(); val before = f.access.value; f.start(); f.engine.shutdown(); assertEquals(before, f.access.value)
    }
    @Test fun noOpAndInvalidRequestsNeverWrite() {
        val f = Fixture()
        assertThrows(IllegalStateException::class.java) { f.engine.prepare(ScreenRequest(density = 420)) }
        listOf(ScreenRequest(), ScreenRequest(density = 0), ScreenRequest(density = 1201),
            ScreenRequest(ScreenSize(Int.MAX_VALUE, Int.MAX_VALUE)), ScreenRequest(ScreenSize(1, 400)),
            ScreenRequest(density = 300, resetDensity = true)).forEach {
            assertThrows(IllegalArgumentException::class.java) { f.engine.prepare(it) }
        }
        assertTrue(f.access.writes.isEmpty())
    }
    @Test fun changedConfigurationBetweenPrepareAndApplyNeverGetsOverwritten() {
        val f = Fixture(); val token = f.engine.prepare(ScreenRequest(density = 450)).token!!
        f.access.value = f.access.value.copy(overrideDensity = 460)
        assertThrows(IllegalStateException::class.java) { f.engine.apply(token) }
        f.clock.advance(30_000); assertEquals(460, f.access.value.overrideDensity); assertTrue(f.access.writes.isEmpty())
    }
    @Test fun unexpectedDensitySideEffectIsRestored() {
        val f = Fixture(); val before = f.access.value; f.access.densitySideEffect = true
        f.start(ScreenRequest(size = ScreenSize(1200, 2600)))
        assertEquals(ScreenPhase.RESTORED, f.engine.state().phase); assertEquals(before, f.access.value)
    }
    @Test fun parserRejectsErrorsOverflowAndCommands() {
        assertEquals(ScreenSize(1080, 2340), ScreenOutput.dimensions("1080,2340"))
        assertNull(ScreenOutput.setting("null\n")); assertEquals(420, ScreenOutput.density("420"))
        listOf("Error", "1080x2340; reboot", "0x3120", "99999999999x3120").forEach {
            assertThrows(IllegalStateException::class.java) { ScreenOutput.dimensions(it) }
        }
    }
    @Test fun savedNamesAndLegendsAreValidatedSeparatelyFromValues() {
        ScreenPreset("a", "Uso diário", "Legenda", ScreenRequest(density = 400)).validate()
        assertThrows(IllegalArgumentException::class.java) { ScreenPreset("a", " ", "", ScreenRequest(density = 400)).validate() }
        assertThrows(IllegalArgumentException::class.java) { ScreenPreset("a", "Nome", "a".repeat(241), ScreenRequest(density = 400)).validate() }
    }
}
