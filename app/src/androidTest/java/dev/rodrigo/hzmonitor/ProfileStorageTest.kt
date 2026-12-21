package dev.rodrigo.hzmonitor

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import androidx.test.platform.app.InstrumentationRegistry
import dev.rodrigo.hzmonitor.advanced.RefreshSettings
import dev.rodrigo.hzmonitor.profiles.*
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

class ProfileStorageTest {
    private val context = object : ContextWrapper(InstrumentationRegistry.getInstrumentation().targetContext) {
        override fun getSharedPreferences(name: String, mode: Int): SharedPreferences =
            baseContext.getSharedPreferences("profile_test_$name", mode)
    }
    @Before fun before() { clear() }
    @After fun after() { clear() }
    private fun clear() {
        listOf("app_profiles", "app_profile_session").forEach {
            check(context.getSharedPreferences(it, Context.MODE_PRIVATE).edit().clear().commit())
        }
    }
    @Test fun profilesStartDisabledAndSurviveAStoreRecreation() = runBlocking {
        val store = AppProfileStore(context)
        assertFalse(store.state.value.enabled)
        val profile = AppProfile(ProfileMode.FIXED, 80f, 80f)
        store.save("com.example.video", profile); store.setEnabled(true)
        val reopened = AppProfileStore(context)
        assertTrue(reopened.state.value.enabled); assertEquals(profile, reopened.state.value.profiles["com.example.video"])
        reopened.remove("com.example.video")
        assertTrue(AppProfileStore(context).state.value.profiles.isEmpty())
    }
    @Test fun recoveryJournalPreservesAbsentKeysAndCompletionState() {
        val journal = ProfileJournal(context)
        assertFalse(journal.pending.value)
        val settings = RefreshSettings(null, "120")
        val backup = ProfileBackup(settings, settings, RefreshSettings("80", "80"))
        journal.write(backup)
        val reopened = ProfileJournal(context)
        assertTrue(reopened.pending.value); assertEquals(backup, reopened.read())
        reopened.write(backup.copy(completed = true))
        assertTrue(ProfileJournal(context).read()!!.completed)
        reopened.clear(); assertFalse(ProfileJournal(context).pending.value)
    }
    @Test fun malformedProfileDataIsNotSilentlyOverwritten() = runBlocking {
        context.getSharedPreferences("app_profiles", Context.MODE_PRIVATE).edit().putString("profiles", "invalid").commit()
        val store = AppProfileStore(context)
        assertNotNull(store.state.value.error)
        val failure = runCatching { store.setEnabled(true) }
        assertTrue(failure.isFailure)
        assertEquals("invalid", context.getSharedPreferences("app_profiles", Context.MODE_PRIVATE).getString("profiles", null))
    }
}
