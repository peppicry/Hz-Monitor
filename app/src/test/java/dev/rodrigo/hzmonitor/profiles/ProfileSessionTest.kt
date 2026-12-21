package dev.rodrigo.hzmonitor.profiles

import dev.rodrigo.hzmonitor.advanced.*
import org.junit.Assert.*
import org.junit.Test

class ProfileSessionTest {
    private class MemoryStorage : ProfileSessionStorage {
        var value: ProfileBackup? = null
        var failWrite = false
        var failClear = false
        override fun read() = value
        override fun write(backup: ProfileBackup) { check(!failWrite); value = backup }
        override fun clear() { check(!failClear); value = null }
    }
    private class Access(var value: RefreshSettings) : RefreshSettingsAccess {
        var writes = 0
        var failOnceAt = -1
        override fun read() = value
        private fun checkWrite() { writes++; if (writes == failOnceAt) error("Test write failure") }
        override fun writeMinimum(value: String?) { checkWrite(); this.value = this.value.copy(minimum = value) }
        override fun writePeak(value: String?) { checkWrite(); this.value = this.value.copy(peak = value) }
    }
    private val general = RefreshSettings(null, null)
    private val rate80 = RefreshSettings("80", "80")
    private val rate60 = RefreshSettings("60", "60")

    @Test fun restoresAbsentSystemKeysInsteadOfFactoryValues() {
        val storage = MemoryStorage(); val access = Access(general); val session = ProfileSession(storage)
        session.apply(access, rate80); assertEquals(rate80, access.value)
        session.restore(access); assertEquals(general, access.value); assertNull(storage.value)
    }
    @Test fun preservesOriginalAcrossAppToAppChanges() {
        val original = RefreshSettings("24", "120")
        val storage = MemoryStorage(); val access = Access(original); val session = ProfileSession(storage)
        session.apply(access, rate80); session.apply(access, rate60)
        assertEquals(original, storage.value?.original)
        session.restore(access); assertEquals(original, access.value)
    }
    @Test fun unchangedSettingsDoNotIssueWritesOrCreateABackup() {
        val storage = MemoryStorage(); val access = Access(rate80); val session = ProfileSession(storage)
        repeat(3) { session.apply(access, rate80) }
        assertEquals(0, access.writes); assertNull(storage.value)
    }
    @Test fun failureToPersistBeforeWritingLeavesTheDeviceUntouched() {
        val storage = MemoryStorage().apply { failWrite = true }; val access = Access(general)
        assertThrows(IllegalStateException::class.java) { ProfileSession(storage).apply(access, rate80) }
        assertEquals(0, access.writes); assertEquals(general, access.value)
    }
    @Test fun partialApplyRollsBackAndKeepsRecoveryAvailable() {
        val storage = MemoryStorage(); val access = Access(general).apply { failOnceAt = 2 }
        val session = ProfileSession(storage)
        assertThrows(SettingsWriteException::class.java) { session.apply(access, rate80) }
        assertEquals(general, access.value); assertNotNull(storage.value)
        session.restore(access); assertNull(storage.value)
    }
    @Test fun processDeathBetweenProfileWritesRestoresTheBaseline() {
        val storage = MemoryStorage().apply { value = ProfileBackup(general, rate60, rate80) }
        val access = Access(RefreshSettings("60", "80"))
        ProfileSession(storage).restore(access)
        assertEquals(general, access.value); assertNull(storage.value)
    }
    @Test fun incompleteReadbackMustNotBeMistakenForAnExternalChange() {
        val storage = MemoryStorage().apply { value = ProfileBackup(general, rate60, rate80) }
        val access = Access(RefreshSettings("48", "90"))
        ProfileSession(storage).restore(access)
        assertEquals(general, access.value)
    }
    @Test fun processDeathDuringRestoreRemainsRecoverable() {
        val original = RefreshSettings("24", "120")
        val storage = MemoryStorage().apply { value = ProfileBackup(original, rate80, original) }
        val access = Access(RefreshSettings("24", "80"))
        ProfileSession(storage).restore(access)
        assertEquals(original, access.value); assertNull(storage.value)
    }
    @Test fun clearFailureDoesNotClaimRecoveryCompleted() {
        val storage = MemoryStorage(); val access = Access(general); val session = ProfileSession(storage)
        session.apply(access, rate80); storage.failClear = true
        assertThrows(IllegalStateException::class.java) { session.restore(access) }
        assertNotNull(storage.value); assertEquals(general, access.value)
        storage.failClear = false; session.restore(access); assertNull(storage.value)
    }
    @Test fun newerExternalSettingsArePreservedAfterACompletedProfile() {
        val storage = MemoryStorage(); val access = Access(general); val session = ProfileSession(storage)
        session.apply(access, rate80)
        val external = RefreshSettings("0", "120"); access.value = external
        session.restore(access)
        assertEquals(external, access.value); assertNull(storage.value)
    }
    @Test fun applyingAfterAnInterruptedSessionFirstRecoversItsBaseline() {
        val storage = MemoryStorage().apply { value = ProfileBackup(general, rate60, rate80) }
        val access = Access(RefreshSettings("60", "80")); val session = ProfileSession(storage)
        session.apply(access, rate60)
        assertEquals(general, storage.value?.original)
        session.restore(access); assertEquals(general, access.value)
    }
}
