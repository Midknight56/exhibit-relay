package com.midknightltd.exhibitrelay.ui

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import com.midknightltd.exhibitrelay.debug.DebugWorld
import com.midknightltd.exhibitrelay.logic.TestShared
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals

/**
 * The Register's three tool buttons (Import, Locations, History): no label line ends inside a word. The lead saw
 * "Location / s" at 390 dark: the three equal cells were narrower than the word. They now share the row by content, and
 * stack when they do not fit, as the board does at 320.
 */
@RunWith(RobolectricTestRunner::class)
class ToolRowWordsTest {
    @get:Rule val rule = createComposeRule()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    @Before fun setUp() = TestShared.install()
    @After fun tearDown() = scope.cancel()

    private fun brokenWords(fontScale: Float): List<String> {
        val world = DebugWorld(scope)
        Seed.workspace(world.core)
        rule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                ExhibitRelayApp(world.core, Screen.Register())
            }
        }
        rule.waitForIdle()
        return listOf("Import", "Locations", "History").flatMap { name ->
            val node = rule.onNode(hasText(name), useUnmergedTree = true).fetchSemanticsNode()
            val results = mutableListOf<TextLayoutResult>()
            node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(results)
            val layout = results.single()
            val text = layout.layoutInput.text.text
            (0 until layout.lineCount - 1).filter { line ->
                val end = layout.getLineEnd(line, visibleEnd = false)
                end in 1 until text.length && !text[end - 1].isWhitespace() && !text[end].isWhitespace()
            }.map { "$name: line ${it + 1} ends inside a word" }
        }
    }

    @Test @Config(qualifiers = "w393dp-h851dp-night")
    fun noToolLabelBreaksInsideAWordAt393Dark() = assertEquals(emptyList<String>(), brokenWords(1f))

    @Test @Config(qualifiers = "w393dp-h851dp")
    fun noToolLabelBreaksInsideAWordAt393Light() = assertEquals(emptyList<String>(), brokenWords(1f))

    @Test @Config(qualifiers = "w320dp-h568dp")
    fun noToolLabelBreaksInsideAWordAt320WithTextAt200() = assertEquals(emptyList<String>(), brokenWords(2f))

    @Test @Config(qualifiers = "w360dp-h800dp")
    fun noToolLabelBreaksInsideAWordAt360WithTextAt130() = assertEquals(emptyList<String>(), brokenWords(1.3f))
}
