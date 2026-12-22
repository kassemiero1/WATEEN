package com.wateen.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import com.wateen.app.band.*
import com.wateen.app.design.*
import com.wateen.app.home.*
import com.wateen.app.settings.*
import com.wateen.shared.band.*
import com.wateen.shared.health.StrainPlanner
import com.wateen.shared.time.Moment
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Every screen at the iPhone pictures' size (402 x 874 points at 3x), to lay beside them (parity/side.py). */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w402dp-h874dp-480dpi")
class PicturesTest(private val arabic: Boolean, private val dark: Boolean) {
    @get:Rule val rule = createComposeRule()

    private fun picture(name: String, page: @Composable (Words) -> Unit) {
        val words = Words.load(RuntimeEnvironment.getApplication(), arabic)
        rule.setContent { WateenTheme(words, dark, still = true) { CompositionLocalProvider(LocalStatusBar provides 62.dp) { page(words) } } }
        rule.onRoot().captureRoboImage("build/pictures/$name-${if (arabic) "ar" else "en"}-${if (dark) "dark" else "light"}.png")
    }

    /** The iPhone's fixed Home numbers (HomePin). */
    @Test fun home() = picture("home") { w -> HomeScreen(homeState(w)) }

    /** The whole page at once, and as it is before the first night. */
    @Test @Config(qualifiers = "w402dp-h2100dp-480dpi") fun homeWhole() = picture("home-whole") { w -> HomeScreen(homeState(w)) }
    @Test @Config(qualifiers = "w402dp-h2100dp-480dpi") fun homeNew() = picture("home-new") { w ->
        HomeScreen(HomeState("و", null, 0, 95, true, null, null, null, null, null, null, emptyList(), Tonight("10:45", "07:00"), week(Moment(1_798_000_000.0), w.arabic), DashMetric.entries.map { DashItem(it) }, 3))
    }

    private fun homeState(w: Words): HomeState {
        fun time(t: String, pm: Boolean) = if (arabic) t + " " + (if (pm) "م" else "ص") else t + " " + (if (pm) "PM" else "AM")
        return HomeState("S", "Sara", 6, 95, true, 53, 45, 8.0, StrainPlanner.target(45), 0.6, time("11:36", true), listOf(
            ActivityRow(Icon.MOON, "3:56", w.tr("Sleep"), time("2:50", false), time("6:51", false)),
            ActivityRow(Icon.ARMCHAIR, "1:17", w.tr("Nap"), time("3:46", true), time("5:09", true))), Tonight("11:57", "07:00"), week(Moment(1_797_930_000.0), arabic), listOf(
            DashItem(DashMetric.HRV, "49", "46", Trend.UP, true), DashItem(DashMetric.RESTING_HR, "57", "58"), DashItem(DashMetric.STEPS, null, "9,452"),
            DashItem(DashMetric.ZONES_LOW, "0:22", "0:22"), DashItem(DashMetric.ZONES_HIGH, "0:30", "0:30"), DashItem(DashMetric.STRENGTH, "0:00", "0:00"),
            DashItem(DashMetric.VO2), DashItem(DashMetric.CALORIES, "2,263", "1,970", Trend.UP)))
    }

    private fun device(state: BandState, night: Coverage? = null, ask: Boolean = false) = DeviceInfo(state, null, ask, "", night)
    private val paired = BandState(Phase.Connected, savedId = "x", band = BandStatus("50.42.1.0", "1A2B", 95.0, false, 62, LockDetector.State.Unlocked, listenOnly = false))

    @Test fun device() = picture("device") { DeviceSettings(device(paired), DeviceActions()) }
    @Test fun deviceAdvanced() = picture("device-advanced") { DeviceSettings(device(paired), DeviceActions(), startAdvanced = true) }
    @Test fun devicePairing() = picture("device-pairing") { DeviceSettings(device(BandState(Phase.Scanning, listOf(Found("a", "WHOOP 5A00", -50)))), DeviceActions()) }

    /** The whole page at once, with everything that can show. */
    @Test @Config(qualifiers = "w402dp-h1700dp-480dpi") fun deviceWhole() = picture("device-whole") {
        val start = Moment(1_790_000_000.0)
        val night = Coverage((0L until 28_000L).map { BandRecord(start + it.toDouble(), 55, motion = MotionState.of(0)) }, start, start + 86400.0)
        DeviceSettings(device(paired.copy(band = paired.band.copy(problem = Note("The band disconnected. Sync resumes next time."), sync = SyncStatus.Syncing(12480), lastSync = start)), night, ask = true), DeviceActions())
    }
    @Test fun question() = picture("question") { Question("Forget this band?", "Your data stays on this phone. To pair again, also unpair it in the phone's Bluetooth settings.", "Forget", true, {}) {} }

    companion object {
        @JvmStatic @ParameterizedRobolectricTestRunner.Parameters(name = "arabic {0}, dark {1}")
        fun looks() = listOf(arrayOf(false, true), arrayOf(false, false), arrayOf(true, true), arrayOf(true, false))
    }
}
