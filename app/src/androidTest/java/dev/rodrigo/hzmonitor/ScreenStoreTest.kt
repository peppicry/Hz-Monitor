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
    @Test fun existingFileSurvivesRenameAndCopyWithoutLosingPartialRequestsOrRecovery() = fixture { context, dir ->
        val file = File(dir, "screen-configurations.json")
        file.writeText("""{"version":1,"presets":[
            {"id":"density","name":"Leitura","request":{"density":384}},
            {"id":"size","name":"Arbeit","legend":"Hinweis","request":{"size":{"w":1080,"h":2340}}}],
            "recovery":{"before":{"defaultSize":{"w":1080,"h":2340},"defaultDensity":450},
            "sizeChanged":false,"densityChanged":true},"recoveryToken":"existing"}""")
        val store = ScreenStore(context)
        assertNull(store.loadError)
        val old = store.data
        val renamed = old.presets.first().copy(name = "Novo")
        val copy = old.presets.last().copy(id = "copy")
        store.update { it.copy(presets = listOf(renamed, it.presets.last(), copy)) }
        val reopened = ScreenStore(context).data
        assertEquals(old.copy(presets = listOf(renamed, old.presets.last(), copy)), reopened)
        assertEquals(ScreenRequest(density = 384), reopened.presets.first().request)
        assertEquals(ScreenRequest(ScreenSize(1080, 2340)), reopened.presets.last().request)
        assertEquals("existing", reopened.recoveryToken)
        assertEquals(450, reopened.recovery?.before?.defaultDensity)
    }

    @Test fun corruptStorageIsNotOverwritten() = fixture { context, dir ->
        val file = File(dir, "screen-configurations.json"); file.writeText("invalid-json")
        val store = ScreenStore(context)
        assertNotNull(store.loadError)
        assertThrows(IllegalStateException::class.java) { store.update { ScreenSavedData() } }
        assertEquals("invalid-json", file.readText())
    }
}
