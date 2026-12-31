package dev.rodrigo.hzmonitor

import android.app.job.JobInfo
import android.content.res.Configuration
import android.os.LocaleList
import androidx.test.platform.app.InstrumentationRegistry
import dev.rodrigo.hzmonitor.screen.ScreenNotice
import dev.rodrigo.hzmonitor.update.*
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class LanguageAndUpdatesTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun appAndServiceResourcesFollowTheSelectedLocale() {
        for ((language, expected) in mapOf(
            "en" to listOf("Settings", "Screen off", "Check for updates", "Settings kept."),
            "de" to listOf("Einstellungen", "Display aus", "Nach Updates suchen", "Einstellungen beibehalten."),
            "pt-BR" to listOf("Configurações", "Tela desligada", "Verificar atualizações", "Configuração mantida."),
        )) {
            val config = Configuration(context.resources.configuration)
            config.setLocales(LocaleList.forLanguageTags(language))
            val local = context.createConfigurationContext(config)
            assertEquals(expected, listOf(local.getString(R.string.hz_nav_settings), local.getString(R.string.screen_off),
                local.getString(R.string.update_check), ScreenNotice.render(local, ScreenNotice.KEPT.name)))
            assertTrue(local.getString(R.string.update_download_progress, 42).contains("42%"))
            assertTrue(ScreenNotice.render(local, "unexpected exception").contains(local.getString(R.string.operation_failed)))
        }
    }

    @Suppress("DEPRECATION")
    @Test fun dailyJobDoesNotCompeteWithTheLaunchCheck() {
        val job = Updates.dailyJob(context)
        assertTrue(job.isPeriodic)
        assertTrue(job.isPersisted)
        assertEquals(JobInfo.NETWORK_TYPE_ANY, job.networkType)
        assertEquals(DAY, job.intervalMillis)
        assertEquals(22 * 60 * 60 * 1000L, job.intervalMillis - job.flexMillis)
    }

    private fun metadata(): JSONObject {
        val asset = JSONObject().put("name", "Hz-Monitor-1.8.0.apk").put("state", "uploaded")
            .put("digest", "sha256:" + "a".repeat(64)).put("size", 3_000_000L)
            .put("browser_download_url", "$REPOSITORY/releases/download/v1.8.0/Hz-Monitor-1.8.0.apk")
        return JSONObject().put("tag_name", "v1.8.0").put("draft", false).put("prerelease", false)
            .put("assets", JSONArray().put(asset))
    }

    @Test fun offersOnlyStableNewerReleases() {
        val json = metadata()
        assertEquals("1.8.0", GitHubUpdates.parse(json.toString(), "1.7.0")?.version)
        assertNull(GitHubUpdates.parse(json.toString(), "1.8.0"))
        assertNull(GitHubUpdates.parse(json.toString(), "2.0.0"))
        assertNull(GitHubUpdates.parse(json.put("draft", true).toString(), "1.7.0"))
        assertNull(GitHubUpdates.parse(json.put("draft", false).put("prerelease", true).toString(), "1.7.0"))
    }

    @Test fun rejectsSubstitutedUrlsInvalidMetadataAndMissingAssets() {
        for ((key, replacement) in mapOf("name" to "unsigned.apk", "state" to "pending",
            "browser_download_url" to "https://example.org/other.apk", "digest" to "sha256:bad", "size" to -1)) {
            val json = metadata()
            json.getJSONArray("assets").getJSONObject(0).put(key, replacement)
            assertThrows(InvalidRelease::class.java) { GitHubUpdates.parse(json.toString(), "1.7.0") }
        }
        assertThrows(InvalidRelease::class.java) { GitHubUpdates.parse("{}", "1.7.0") }
    }

    @Test fun rejectsReinstallOfSameBuildOnDevice() {
        val apk = java.io.File(context.applicationInfo.sourceDir)
        val same = Release(BuildConfig.VERSION_NAME, apk.length(), "a".repeat(64))
        assertThrows(IncompatiblePackage::class.java) { GitHubUpdates.verifyPackage(context, apk, same) }
    }
}
