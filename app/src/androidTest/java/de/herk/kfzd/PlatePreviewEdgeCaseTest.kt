package de.herk.kfzd

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import de.herk.kfzd.ui.DkfzApp
import de.herk.kfzd.ui.PLATE_PREVIEW_BAR_TAG
import de.herk.kfzd.ui.PLATE_PREVIEW_HINT_TAG
import de.herk.kfzd.ui.PREVIEW_MIN_HITS
import de.herk.kfzd.ui.PlatePreview
import de.herk.kfzd.ui.theme.DKFZTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class PlatePreviewEdgeCaseTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val hits = mutableStateOf<List<String>>(emptyList())

    private fun host(minHits: Int = PREVIEW_MIN_HITS, fontScale: Float = 1f, width: Int = 360) {
        composeRule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                DKFZTheme(darkTheme = false) {
                    Box(Modifier.width(width.dp)) {
                        PlatePreview(
                            hits = hits.value,
                            onSelect = {},
                            onBoundsChange = {},
                            minHits = minHits
                        )
                    }
                }
            }
        }
    }

    private fun startApp() {
        composeRule.setContent {
            DKFZTheme(darkTheme = false) {
                DkfzApp(isDarkTheme = false, onThemeChange = {})
            }
        }
    }

    private fun barExists() =
        composeRule.onAllNodes(hasTestTag(PLATE_PREVIEW_BAR_TAG)).fetchSemanticsNodes().isNotEmpty()

    private fun hintExists() =
        composeRule.onAllNodes(hasTestTag(PLATE_PREVIEW_HINT_TAG), useUnmergedTree = true)
            .fetchSemanticsNodes().isNotEmpty()

    private fun hasScrollNote(count: Int) =
        composeRule.onAllNodes(
            hasText(context.getString(R.string.preview_hint_count_scroll, count)),
            useUnmergedTree = true
        ).fetchSemanticsNodes().isNotEmpty()

    private fun hasPlainHint(count: Int) =
        composeRule.onAllNodes(
            hasText(context.getString(R.string.preview_hint_count, count)),
            useUnmergedTree = true
        ).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun thresholdTwoShowsBarOnlyFromTwoHits() {
        host(minHits = 2)

        hits.value = emptyList()
        composeRule.waitForIdle()
        assertFalse(barExists())

        hits.value = listOf("BA")
        composeRule.waitForIdle()
        assertFalse(barExists())

        hits.value = listOf("BA", "BAD")
        composeRule.waitForIdle()
        assertTrue(barExists())
    }

    @Test
    fun thresholdOneShowsBarFromOneHit() {
        host(minHits = 1)

        hits.value = emptyList()
        composeRule.waitForIdle()
        assertFalse(barExists())

        hits.value = listOf("BAD")
        composeRule.waitForIdle()
        assertTrue(barExists())
        composeRule.onNode(hasClickAction() and hasText("BAD")).assertIsDisplayed()
        assertTrue(hasPlainHint(1))
    }

    private fun assertBlocksGrowAndKeepText(fontScale: Float) {
        val ids = listOf("BA", "BAD", "BD16", "0-10", "ABCDEF")
        host(minHits = 1, fontScale = fontScale)
        hits.value = ids
        composeRule.waitForIdle()

        val widths = ids.map {
            composeRule.onNode(hasClickAction() and hasText(it)).fetchSemanticsNode().size.width
        }
        assertTrue("scale $fontScale: 3 chars wider than 2", widths[1] > widths[0])
        assertTrue("scale $fontScale: 6 chars wider than 3", widths[4] > widths[1])

        ids.forEach { id ->
            val layouts = mutableListOf<TextLayoutResult>()
            composeRule.onNode(hasText(id), useUnmergedTree = true)
                .fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult]
                .action?.invoke(layouts)
            assertTrue("scale $fontScale: $id has a layout", layouts.isNotEmpty())
            val layout = layouts.first()
            assertEquals("scale $fontScale: $id is one line", 1, layout.lineCount)
            assertEquals("scale $fontScale: $id fully laid out", id.length, layout.getLineEnd(0, visibleEnd = true))
            val block = composeRule.onNode(hasClickAction() and hasText(id)).fetchSemanticsNode().size
            assertTrue("scale $fontScale: $id wider than its block", layout.size.width <= block.width)
        }
    }

    @Test
    fun longIdentifiersScaleAtDefaultFont() = assertBlocksGrowAndKeepText(1f)

    @Test
    fun longIdentifiersScaleAtLargestFont() = assertBlocksGrowAndKeepText(2f)

    @Test
    fun threeThousandHitsStayOperableAndReachable() {
        val ids = (0 until 3000).map { "M" + it.toString().padStart(4, '0') }
        hits.value = ids
        host()
        composeRule.waitForIdle()

        assertTrue(hasScrollNote(3000))
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText(ids.last()))
        composeRule.onNode(hasClickAction() and hasText(ids.last())).assertIsDisplayed()
    }

    @Test
    fun scrollNoteAppearsExactlyWhenBlocksExceedTheBarWidth() {
        val fontScale = 1.3f
        host(minHits = 1, fontScale = fontScale)
        val pad = composeRule.density.density * 4f
        var sawFit = false
        var sawOverflow = false

        for (n in 1..30) {
            val ids = (1..n).map { "M" + it.toString().padStart(3, '0') }
            hits.value = ids
            composeRule.waitForIdle()

            val barWidth = composeRule.onNodeWithTag(PLATE_PREVIEW_BAR_TAG).fetchSemanticsNode().size.width
            val blockWidth = composeRule.onNode(hasClickAction() and hasText(ids.first()))
                .fetchSemanticsNode().size.width
            val content = 2 * pad + n * blockWidth + (n - 1) * pad
            val overflows = content > barWidth

            assertEquals("n=$n content=$content bar=$barWidth", overflows, hasScrollNote(n))
            assertEquals("n=$n", !overflows, hasPlainHint(n))
            if (overflows) sawOverflow = true else sawFit = true
        }
        assertTrue(sawFit && sawOverflow)
    }

    private fun assertScrollNoteMatchesLayout(fontScale: Float) {
        host(minHits = 1, fontScale = fontScale)
        val ids = listOf("BA", "BAD", "BAR")
        hits.value = ids
        composeRule.waitForIdle()

        val pad = composeRule.density.density * 4f
        val barWidth = composeRule.onNodeWithTag(PLATE_PREVIEW_BAR_TAG).fetchSemanticsNode().size.width
        val blocks = ids.sumOf {
            composeRule.onNode(hasClickAction() and hasText(it)).fetchSemanticsNode().size.width
        }
        val fits = 2 * pad + blocks + 2 * pad <= barWidth
        assertEquals("scale $fontScale", fits, hasPlainHint(3))
        assertEquals("scale $fontScale", !fits, hasScrollNote(3))
    }

    @Test
    fun scrollNoteMatchesLayoutAtSmallFont() = assertScrollNoteMatchesLayout(0.85f)

    @Test
    fun scrollNoteMatchesLayoutAtDefaultFont() = assertScrollNoteMatchesLayout(1f)

    @Test
    fun scrollNoteMatchesLayoutAtLargestFont() = assertScrollNoteMatchesLayout(2f)

    @Test
    fun hintShowsTheNewCountImmediately() {
        host(minHits = 1)

        hits.value = listOf("BA", "BAD", "BAR")
        composeRule.waitForIdle()
        assertTrue(hasPlainHint(3))

        hits.value = listOf("BA", "BAD")
        composeRule.waitForIdle()
        assertTrue(hasPlainHint(2))
        assertFalse(hasPlainHint(3))
    }

    @Test
    fun confirmingTheSearchHidesPreviewAndTypingBringsItBack() {
        startApp()
        composeRule.onNode(hasSetTextAction()).performTextInput("B")
        composeRule.waitForIdle()
        assertTrue(barExists())
        assertTrue(hintExists())

        composeRule.onNode(hasSetTextAction()).performImeAction()
        composeRule.waitForIdle()
        assertFalse(barExists())
        assertFalse(hintExists())
        composeRule.onNode(hasSetTextAction()).assert(hasText("B"))

        composeRule.onNode(hasSetTextAction()).performTextReplacement("BA")
        composeRule.waitForIdle()
        assertTrue(barExists())
        assertTrue(hintExists())
    }
}