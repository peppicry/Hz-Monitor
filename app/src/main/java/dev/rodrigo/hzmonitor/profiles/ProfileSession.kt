package dev.rodrigo.hzmonitor.profiles

import dev.rodrigo.hzmonitor.advanced.RefreshSettings
import dev.rodrigo.hzmonitor.advanced.RefreshSettingsAccess
import dev.rodrigo.hzmonitor.advanced.SettingsTransaction

/** Separate from the manual controller's original-settings backup. */
data class ProfileBackup(
    val original: RefreshSettings,
    val before: RefreshSettings,
    val target: RefreshSettings,
    val completed: Boolean = false,
)

interface ProfileSessionStorage {
    fun read(): ProfileBackup?
    fun write(backup: ProfileBackup)
    fun clear()
}

/** All calls run under the controller's existing write mutex, off the main thread. */
class ProfileSession(private val storage: ProfileSessionStorage) {
    fun apply(access: RefreshSettingsAccess, target: RefreshSettings): RefreshSettings {
        var saved = storage.read()
        if (saved != null && !saved.completed) {
            restore(access)
            saved = null
        }
        val current = access.read()
        if (saved != null && !owns(current, saved)) {
            // Another actor changed the settings: its values become the new baseline.
            storage.clear()
            saved = null
        }
        if (SettingsTransaction.equivalent(current, target)) return current
        // Persist before either setting is touched; survives process death between writes.
        val backup = ProfileBackup(saved?.original ?: current, current, target)
        storage.write(backup)
        val after = SettingsTransaction(access).apply(current, target)
        storage.write(backup.copy(completed = true))
        return after
    }

    fun restore(access: RefreshSettingsAccess): RefreshSettings? {
        val saved = storage.read() ?: return null
        val current = access.read()
        val after = if (SettingsTransaction.equivalent(current, saved.original) ||
            (saved.completed && !owns(current, saved))) {
            // Do not undo a newer manual/system change that is not ours.
            current
        } else {
            // Recovery itself can be interrupted between the two writes.
            storage.write(ProfileBackup(saved.original, current, saved.original))
            SettingsTransaction(access).apply(current, saved.original)
        }
        // A failed clear keeps recovery pending, including after a successful writeback.
        storage.clear()
        return after
    }

    private fun owns(current: RefreshSettings, saved: ProfileBackup): Boolean =
        matches(current.minimum, saved.before.minimum, saved.target.minimum) &&
            matches(current.peak, saved.before.peak, saved.target.peak)

    private fun matches(value: String?, before: String?, target: String?): Boolean =
        SettingsTransaction.equivalent(RefreshSettings(value, null), RefreshSettings(before, null)) ||
            SettingsTransaction.equivalent(RefreshSettings(value, null), RefreshSettings(target, null))
}
