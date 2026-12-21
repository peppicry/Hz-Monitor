package dev.rodrigo.hzmonitor.profiles

import android.content.Context
import dev.rodrigo.hzmonitor.advanced.RefreshSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject

class AppProfileStore(context: Context) {
    private val prefs = context.getSharedPreferences("app_profiles", Context.MODE_PRIVATE)
    private val lock = Mutex()
    private var failed = false
    private val mutable = MutableStateFlow(load())
    val state = mutable.asStateFlow()

    suspend fun setEnabled(enabled: Boolean) = update { it.copy(enabled = enabled) }
    suspend fun save(packageName: String, profile: AppProfile) {
        require(packageName.isNotBlank() && profile.isValid())
        update { it.copy(profiles = it.profiles + (packageName to profile)) }
    }
    suspend fun remove(packageName: String) = update { it.copy(profiles = it.profiles - packageName) }

    private suspend fun update(change: (ProfileConfiguration) -> ProfileConfiguration) = lock.withLock {
        check(!failed && mutable.value.error == null) { "Reabra o app para verificar o armazenamento dos perfis." }
        val next = change(mutable.value)
        // Finishing a save must publish the same state even if the screen's coroutine
        // is cancelled after the disk commit. No system setting is written here.
        withContext(NonCancellable + Dispatchers.IO) {
            val items = JSONObject()
            next.profiles.toSortedMap().forEach { (pkg, profile) ->
                items.put(pkg, JSONObject().put("mode", profile.mode.name)
                    .put("min", profile.minimumHz.toDouble()).put("max", profile.maximumHz.toDouble()))
            }
            val saved = prefs.edit().putBoolean("enabled", next.enabled)
                .putString("profiles", items.toString()).commit()
            if (!saved) {
                failed = true
                mutable.value = mutable.value.copy(error = "Falha ao salvar. Reabra o app antes de tentar novamente.")
                error("Profile preferences could not be persisted")
            }
            mutable.value = next
        }
    }

    private fun load(): ProfileConfiguration = try {
        val items = JSONObject(prefs.getString("profiles", "{}") ?: "{}")
        val profiles = items.keys().asSequence().associateWith { pkg ->
            val item = items.getJSONObject(pkg)
            AppProfile(ProfileMode.valueOf(item.getString("mode")),
                item.getDouble("min").toFloat(), item.getDouble("max").toFloat()).also {
                require(pkg.isNotBlank() && it.isValid())
            }
        }
        ProfileConfiguration(prefs.getBoolean("enabled", false), profiles)
    } catch (_: Exception) {
        // Preserve unreadable data; never silently overwrite it with an empty configuration.
        ProfileConfiguration(error = "Não foi possível ler os perfis salvos.")
    }
}

class ProfileJournal(context: Context) : ProfileSessionStorage {
    private val prefs = context.getSharedPreferences("app_profile_session", Context.MODE_PRIVATE)
    private var failed = false
    private val mutablePending = MutableStateFlow(prefs.contains("backup"))
    val pending = mutablePending.asStateFlow()

    override fun read(): ProfileBackup? {
        check(!failed) { "Profile journal requires reopening the app after a storage error" }
        val raw = prefs.getString("backup", null) ?: return null
        val root = JSONObject(raw)
        return ProfileBackup(decode(root.getJSONObject("original")),
            decode(root.getJSONObject("before")), decode(root.getJSONObject("target")), root.optBoolean("completed", false))
    }

    override fun write(backup: ProfileBackup) {
        check(!failed)
        val root = JSONObject().put("original", encode(backup.original))
            .put("before", encode(backup.before)).put("target", encode(backup.target)).put("completed", backup.completed)
        persist(prefs.edit().putString("backup", root.toString()).commit(), true)
    }

    override fun clear() {
        check(!failed)
        persist(prefs.edit().remove("backup").commit(), false)
    }

    private fun persist(saved: Boolean, pending: Boolean) {
        if (!saved) {
            failed = true
            mutablePending.value = true
            error("Profile recovery journal could not be persisted")
        }
        mutablePending.value = pending
    }

    private fun encode(settings: RefreshSettings) = JSONObject()
        .put("min", settings.minimum ?: JSONObject.NULL).put("max", settings.peak ?: JSONObject.NULL)

    private fun decode(value: JSONObject): RefreshSettings {
        require(value.has("min") && value.has("max")) { "Incomplete profile recovery journal" }
        return RefreshSettings(if (value.isNull("min")) null else value.getString("min"),
            if (value.isNull("max")) null else value.getString("max"))
    }
}
