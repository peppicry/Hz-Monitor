package dev.rodrigo.hzmonitor

import androidx.annotation.StringRes
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.test.platform.app.InstrumentationRegistry
import dev.rodrigo.hzmonitor.settings.AppLanguage

internal fun testString(@StringRes id: Int, vararg args: Any): String {
    val context = AppLanguage.contextFor(InstrumentationRegistry.getInstrumentation().targetContext)
    return context.getString(id, *args)
}

/** Open a real category, or reuse its restored sheet after a configuration change. */
internal fun ComposeTestRule.openCategory(facet: String) {
    val tag = "category_" + facet
    if (onAllNodesWithTag("close_category").fetchSemanticsNodes().isNotEmpty()) {
        if (onAllNodesWithTag("sheet_" + facet).fetchSemanticsNodes().isNotEmpty()) return
        onNodeWithTag("close_category").performClick()
    }
    onNodeWithTag("expressiveSettings").performScrollToNode(hasTestTag(tag))
    onNodeWithTag(tag).performScrollTo().performClick()
    onNodeWithTag("sheet_" + facet).assertIsDisplayed()
}
