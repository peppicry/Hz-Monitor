package dev.rodrigo.hzmonitor.profiles

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.rodrigo.hzmonitor.R
import dev.rodrigo.hzmonitor.appGraph
import dev.rodrigo.hzmonitor.display.DisplayRates
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class ProfileCatalogState(val apps: List<ProfileApp> = emptyList(), val loading: Boolean = true, val error: Int? = null)

class ProfilesViewModel(application: Application) : AndroidViewModel(application) {
    private val graph = application.appGraph
    val configuration = graph.profileStore.state
    val runtime = graph.profiles.state
    val environment = graph.profileEnvironment.state
    val control = graph.refreshControl.state
    val display = graph.display.state
    private val mutableCatalog = MutableStateFlow(ProfileCatalogState())
    val catalog = mutableCatalog.asStateFlow()
    private val mutableBusy = MutableStateFlow(false)
    val busy = mutableBusy.asStateFlow()
    private val mutableMessage = MutableStateFlow<Int?>(null)
    val message = mutableMessage.asStateFlow()
    private var loadJob: Job? = null

    fun refresh() {
        graph.profiles.refresh()
        if (loadJob?.isActive == true) return
        loadJob = viewModelScope.launch {
            mutableCatalog.value = mutableCatalog.value.copy(loading = true, error = null)
            try { mutableCatalog.value = ProfileCatalogState(graph.profileCatalog.load(), loading = false) }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (error: Exception) {
                graph.log.event("PROFILE_APP_LIST_FAILED", error = error)
                mutableCatalog.value = mutableCatalog.value.copy(loading = false, error = R.string.apps_load_failed)
            }
        }
    }

    fun setEnabled(enabled: Boolean) = edit { graph.profileStore.setEnabled(enabled) }
    fun save(packageName: String, profile: AppProfile, onSaved: () -> Unit) = edit {
        if (!profile.isAvailable(DisplayRates.available(graph.display.state.value.snapshot))) {
            mutableMessage.value = R.string.rate_unavailable
            return@edit
        }
        graph.profileStore.save(packageName, profile)
        onSaved()
    }
    fun remove(packageName: String, onSaved: () -> Unit) = edit {
        graph.profileStore.remove(packageName)
        onSaved()
    }
    suspend fun icon(packageName: String) = graph.profileCatalog.icon(packageName)
    fun retry() { graph.refreshControl.refresh(); graph.profiles.refresh() }
    fun clearMessage() { mutableMessage.value = null }

    private fun edit(block: suspend () -> Unit) {
        if (mutableBusy.value) return
        mutableBusy.value = true
        viewModelScope.launch {
            try { block() }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (error: Exception) {
                graph.log.event("APP_PROFILE_SAVE_FAILED", error = error)
                mutableMessage.value = R.string.profile_save_failed
            } finally { mutableBusy.value = false }
        }
    }
}
