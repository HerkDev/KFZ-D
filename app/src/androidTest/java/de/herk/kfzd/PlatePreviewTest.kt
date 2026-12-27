package de.herk.kfzd

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.performTextReplacement
import androidx.test.platform.app.InstrumentationRegistry
import de.herk.kfzd.data.matcher.PlatePrefixSearch
import de.herk.kfzd.data.repository.GeographicalPlateRepository
import de.herk.kfzd.ui.PLATE_PREVIEW_HINT_TAG
import org.junit.Assert.assertEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import de.herk.kfzd.ui.DkfzApp
import de.herk.kfzd.ui.PLATE_PREVIEW_BAR_TAG
import de.herk.kfzd.ui.theme.DKFZTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class PlatePreviewTest {
    @get:Rule
    val composeRule = createComposeRule()

    private fun start() {
        composeRule.setContent {
            DKFZTheme(darkTheme = false) {
                DkfzApp(isDarkTheme = false, onThemeChange = {})
            }
        }
    }

    private fun type(text: String) {
        composeRule.onNode(hasSetTextAction()).performTextInput(text)
        composeRule.waitForIdle()
    }

    private fun block(identifier: String) =
        composeRule.onNode(hasClickAction() and hasText(identifier))

    private fun barVisible() =
        composeRule.onAllNodes(hasTestTag(PLATE_PREVIEW_BAR_TAG))
            .fetchSemanticsNodes().isNotEmpty()

    @Test
    fun noBarForEmptyInputOrSingleHit() {
        start()
        assertTrue(!barVisible())

        type("QQQ")
        assertTrue(!barVisible())
    }

    @Test
    fun barAppearsAfterFirstCharacterWithMultipleHits() {
        start()
        type("M")

        composeRule.onNodeWithTag(PLATE_PREVIEW_BAR_TAG).assertExists()
    }

    @Test
    fun tappingBlockSetsTextAndKeepsBarWhileTwoOrMoreHitsRemain() {
        start()
        type("B")

        block("BA").performClick()
        composeRule.waitForIdle()

        composeRule.onNode(hasSetTextAction()).assert(hasText("BA"))
        composeRule.onNode(hasSetTextAction()).assertIsFocused()
        assertTrue(barVisible())

        block("BAD").performClick()
        composeRule.waitForIdle()

        composeRule.onNode(hasSetTextAction()).assert(hasText("BAD"))
        assertTrue(!barVisible())
    }

    @Test
    fun blocksAreFingerSizedAndWiderForMoreCharacters() {
        start()
        type("B")

        block("BA").assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp)
        block("BAD").assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp)

        val twoChars = block("BA").fetchSemanticsNode().size.width
        val threeChars = block("BAD").fetchSemanticsNode().size.width
        assertTrue(threeChars > twoChars)
    }

    private val targetContext get() = InstrumentationRegistry.getInstrumentation().targetContext

    private fun hitCount(input: String) =
        PlatePrefixSearch(GeographicalPlateRepository(targetContext)).search(input).size

    private fun hintNode() = composeRule.onNodeWithTag(PLATE_PREVIEW_HINT_TAG, useUnmergedTree = true)

    @Test
    fun hintShowsCountWithScrollNoteOnlyWhenBlocksOverflow() {
        start()
        type("M")
        val manyHits = targetContext.getString(R.string.preview_hint_count_scroll, hitCount("M"))
        composeRule.onNode(hasText(manyHits), useUnmergedTree = true).assertExists()

        composeRule.onNode(hasSetTextAction()).performTextReplacement("")
        composeRule.waitForIdle()
        assertTrue(!hintVisible())

        type("BA")
        val fewHits = targetContext.getString(R.string.preview_hint_count, hitCount("BA"))
        composeRule.onNode(hasText(fewHits), useUnmergedTree = true).assertExists()
    }

    @Test
    fun hintIsNotInAccessibilityTreeAndBarHasNoLiveRegion() {
        start()
        type("M")

        val hintText = targetContext.getString(R.string.preview_hint_count_scroll, hitCount("M"))
        composeRule.onAllNodes(hasText(hintText), useUnmergedTree = true).assertCountEquals(1)
        composeRule.onAllNodes(hasText(hintText)).assertCountEquals(0)
        composeRule.onNodeWithTag(PLATE_PREVIEW_BAR_TAG)
            .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.LiveRegion))
        hintNode().assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.LiveRegion))
    }

    @Test
    fun hintSitsTwoDpBelowFrame() {
        start()
        type("M")

        val frame = composeRule.onNodeWithTag(PLATE_PREVIEW_BAR_TAG).getBoundsInRoot()
        val hint = hintNode().getBoundsInRoot()
        assertEquals(2f, (hint.top - frame.bottom).value, 0.5f)
    }

    private fun hintVisible() =
        composeRule.onAllNodes(hasTestTag(PLATE_PREVIEW_HINT_TAG), useUnmergedTree = true)
            .fetchSemanticsNodes().isNotEmpty()
}
