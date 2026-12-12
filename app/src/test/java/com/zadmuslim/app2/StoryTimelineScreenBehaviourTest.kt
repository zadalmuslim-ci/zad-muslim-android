/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodes
import androidx.compose.ui.test.onNodeWithTag
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * «خط زمني للقصص» — الصف A4 ليها `read` (مفيش فعل بطل)، فالتست بيحرس **الربط**:
 * الأصل المشحون بيوصل للشاشة، والعدّاد بيتحسب من البيانات، ولو الأصل مش موجود الشاشة بتقول السبب
 * (`stories_missing`) بدل صفحة فاضية.
 *
 * البيانات نفسها (العقد والمانيفست) عليها `StoryTimelineTest` — **مفيش تكرار هنا**.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class StoryTimelineScreenBehaviourTest {
    @get:Rule val rule = createComposeRule()

    private val topicTag = SemanticsMatcher("tag starts with story_") {
        it.config.getOrNull(SemanticsProperties.TestTag)?.startsWith("story_") == true
    }

    @Before fun loadStories() {
        val ctx = RuntimeEnvironment.getApplication()
        Assets.stories = ctx.assets.open("story_timeline_42.js").bufferedReader().use { it.readText() }
        StoryData.resetForTest()
    }

    @Test fun theTimelineIsDrawnFromTheShippedAssetAndTheCounterComesFromTheData() {
        val all = StoryData.topics()
        assertTrue("أصل القصص المشحون فاضي — التست مالوش معنى", all.isNotEmpty())
        val counts = StoryData.counters(all)
        rule.setContent { StoryTimelineScreen() }
        rule.waitForIdle()
        rule.onNodeWithTag("stories_root").assertExists()
        rule.onNodeWithTag("stories_count").assertTextEquals(
            "قصص القرآن — " + ar(all.size) + " موضوعًا · " + ar(counts.first) + " قصة · " +
                ar(counts.second) + " مش سرد"
        )
        assertTrue("مفيش ولا موضوع مرسوم", rule.onAllNodes(topicTag).fetchSemanticsNodes().isNotEmpty())
    }

    @Test fun withoutTheAssetTheScreenSaysWhyInsteadOfDrawingNothing() {
        Assets.stories = ""
        StoryData.resetForTest()
        rule.setContent { StoryTimelineScreen() }
        rule.waitForIdle()
        rule.onNodeWithTag("stories_missing").assertExists()
    }
}
