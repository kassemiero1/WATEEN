package com.wateen.app.pages

import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.wateen.app.Samples
import com.wateen.app.design.WateenTheme
import com.wateen.app.design.Words
import com.wateen.app.settings.Choices
import com.wateen.app.settings.LocalChoices
import com.wateen.shared.health.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** The new design's Recovery and Sleep, and the switch back to the earlier ones. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w402dp-h4600dp-320dpi")
class NewPagesTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val choices by lazy { Choices(RuntimeEnvironment.getApplication().getSharedPreferences("newPages", 0)) }
    private val went = mutableListOf<String>()
    private val words = Words(false, emptyMap())
    private val recovery = RecoveryReading(null, Samples.nights.last(), 29, 53, Samples.week(RecoveryReading.metrics), listOf("Late meal"), 12.0, Samples.recovery, Samples.baseline)
    private val sleep = Samples.nights.last().let { SleepReading(Samples.now + 40_000.0, null, it, SleepScore(it, Samples.nights.dropLast(1).takeLast(4), Samples.need.total, cal = Samples.cal), Samples.need.total, Samples.need, Samples.nights.dropLast(1), Samples.sleep, true) }

    private fun show(page: @Composable () -> Unit) = rule.setContent { WateenTheme(words, true, still = true) { CompositionLocalProvider(LocalGo provides { went += it }, LocalChoices provides choices) { page() } } }
    private fun tap(name: String) { rule.onAllNodesWithText(name)[0].performClick(); rule.waitForIdle() }

    @Test fun tilesOpenTheMonth() {
        show { RecoveryPage(recovery) }
        for (name in listOf("Resting HR", "Respiratory rate", "Sleep performance")) tap(name)
        assertEquals(listOf("trend/RESTING_HR/month", "trend/BREATHING/month", "trend/SLEEP_SCORE/month"), went)
    }

    @Test fun theWeekShowsOneNumberAtATime() {
        show { SleepPage(sleep) }
        rule.onNodeWithText("SLEEP DEBT").assertDoesNotExist()
        rule.onAllNodesWithText("Trend view")[0].performClick()
        // Further along the row than the screen reaches.
        rule.onNodeWithText("Efficiency").performScrollTo().performClick(); rule.waitForIdle()
        rule.onAllNodesWithText("Trend view")[0].performClick()
        rule.onAllNodes(hasText("Sleep debt") and isSelectable() or (hasText("Sleep debt") and hasClickAction()))[0].performScrollTo().performClick(); rule.waitForIdle()
        rule.onNodeWithText("SLEEP DEBT").assertExists()
        assertEquals(listOf("trend/SLEEP_SCORE", "trend/EFFICIENCY"), went)
    }

    @Test fun theNightIsSeenThreeWays() {
        show { SleepPage(sleep) }
        rule.onNodeWithText("RESTORATIVE SLEEP").assertExists(); rule.onNodeWithText("MEDIUM").assertDoesNotExist()
        tap("Heart rate"); rule.onNodeWithText("RESTORATIVE SLEEP").assertDoesNotExist(); rule.onNodeWithText("Lowest", substring = true).assertExists()
        tap("Stress"); rule.onNodeWithText("MEDIUM").assertExists()
    }

    @Test fun theSwitchBringsBackTheEarlierPages() {
        choices.newDesign = false
        show { RecoveryPage(recovery) }
        rule.onNodeWithText("Your body needs rest.").assertDoesNotExist(); rule.onNodeWithText("More from Wateen").assertExists()
        choices.newDesign = true; rule.waitForIdle()
        rule.onNodeWithText("Your body needs rest.").assertExists(); rule.onNodeWithText("More from Wateen").assertDoesNotExist()
    }

    @Test fun whatTheRingSays() {
        val s = Samples.recovery!!
        val mixed = s.copy(hrvZ = 1.0, rhrZ = 0.0, sleepScore = -1.0)
        assertEquals("You're recovered." to "Your HRV helped most. Short sleep held it back most.", recoverySays(recovery.copy(score = 70, recovery = mixed), words))
        // Less than a point either way isn't worth naming.
        val flat = s.copy(hrvZ = 0.01, rhrZ = 0.01, sleepScore = -0.01)
        assertEquals("You're partly recovered." to null, recoverySays(recovery.copy(score = 50, recovery = flat), words))
        // An earlier day has no parts of its own.
        assertEquals("Your body needs rest." to null, recoverySays(recovery.copy(label = Samples.day), words))
        assertEquals("Getting to know you", recoverySays(RecoveryReading(week = recovery.week, nightsLeft = 2), words).first)
        assertEquals("Not your best night.", sleepSays(sleep, words, false).first)
        assertEquals("No night yet" to null, sleepSays(sleep.copy(night = null, label = Samples.day), words, false))
        assertEquals("This night isn't scored.", sleepSays(sleep.copy(score = null), words, false).first)
    }
}
