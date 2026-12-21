package dev.rodrigo.hzmonitor

import android.content.ContextWrapper
import androidx.test.platform.app.InstrumentationRegistry
import dev.rodrigo.hzmonitor.screen.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.util.UUID

class ScreenStoreTest {
    private fun fixture(block: (ContextWrapper, File) -> Unit) {
        val base = InstrumentationRegistry.getInstrumentation().targetContext
        val dir = File(base.cacheDir, "screen-store-test-${UUID.randomUUID()}").apply { mkdirs() }
        val context = object : ContextWrapper(base) { override fun getFilesDir() = dir }
        try { block(context, dir) } finally { dir.deleteRecursively() }
    }
    @Test fun recordsAndRecoverySurviveReopeningAndDeletingDoesNotApplyAnything() = fixture { context, _ ->
        val preset = ScreenPreset("one", "Uso diário", "Minha legenda", ScreenRequest(density = 400))
        val before = ScreenSnapshot(ScreenSize(1440, 3120), ScreenSize(1080, 2340), 480, 420)
        val backup = ScreenBackup(before, true, false)
        val store = ScreenStore(context)
        store.update { ScreenSavedData(listOf(preset), backup, backup, "pending", backup) }
        val reopened = ScreenStore(context)
        assertEquals(store.data, reopened.data)
        reopened.update { it.copy(presets = emptyList()) }
        val after = ScreenStore(context).data
        assertTrue(after.presets.isEmpty()); assertEquals(backup, after.previous)
        assertEquals(backup, after.recovery); assertEquals(backup, after.recoveryOrigin)
    }
    @Test fun corruptStorageIsNotOverwritten() = fixture { context, dir ->
        val file = File(dir, "screen-configurations.json"); file.writeText("invalid-json")
        val store = ScreenStore(context)
        assertNotNull(store.loadError)
        assertThrows(IllegalStateException::class.java) { store.update { ScreenSavedData() } }
        assertEquals("invalid-json", file.readText())
    }
}
