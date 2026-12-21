package dev.rodrigo.hzmonitor.profiles

import org.junit.Assert.*
import org.junit.Test

class ProfileAppListTest {
    private val camera = ProfileApp("com.example.camera", "Câmera")
    private val settings = ProfileApp("com.example.settings", "Configurações")
    private val video = ProfileApp("com.example.video", "Vídeo")
    private val catalog = listOf(camera, settings, video)

    @Test fun configuredAppsAppearFirstWithoutDuplicates() {
        val groups = ProfileAppList.group(catalog, setOf(video.packageName), "")
        assertEquals(listOf(video), groups.configured)
        assertEquals(listOf(camera, settings), groups.others)
        assertEquals(catalog.size, (groups.configured + groups.others).distinct().size)
    }

    @Test fun preservesCatalogOrderInsideBothGroups() {
        val groups = ProfileAppList.group(catalog, setOf(video.packageName, camera.packageName), "")
        assertEquals(listOf(camera, video), groups.configured)
        assertEquals(listOf(settings), groups.others)
    }

    @Test fun removingAProfileReturnsTheAppToItsOriginalPosition() {
        val saved = setOf(video.packageName)
        val removed = ProfileAppList.group(catalog, saved - video.packageName, "")
        assertTrue(removed.configured.isEmpty())
        assertEquals(catalog, removed.others)
    }

    @Test fun searchFiltersBothGroupsAndPreservesConfiguredPriority() {
        val groups = ProfileAppList.group(catalog, setOf(video.packageName), "EXAMPLE")
        assertEquals(listOf(video, camera, settings), groups.configured + groups.others)
        val byLabel = ProfileAppList.group(catalog, setOf(video.packageName), "video")
        assertEquals(listOf(video), byLabel.configured)
        assertTrue(byLabel.others.isEmpty())
        assertEquals(listOf(settings), ProfileAppList.group(catalog, emptySet(), "configuracoes").others)
    }

    @Test fun missingAppsDoNotCreatePhantomRows() {
        val groups = ProfileAppList.group(catalog, setOf("com.removed"), "")
        assertTrue(groups.configured.isEmpty())
        assertEquals(catalog, groups.others)
    }

    @Test fun emptyAndUnmatchedQueriesRemainEmpty() {
        assertEquals(ProfileAppGroups(emptyList(), emptyList()), ProfileAppList.group(emptyList(), emptySet(), ""))
        assertEquals(ProfileAppGroups(emptyList(), emptyList()), ProfileAppList.group(catalog, setOf(video.packageName), "unknown"))
    }
}
