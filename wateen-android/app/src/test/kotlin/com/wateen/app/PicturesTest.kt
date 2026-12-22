package com.wateen.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import com.wateen.app.design.*
import com.wateen.app.home.*
import com.wateen.shared.health.StrainPlanner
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
    @Test fun home() = picture("home") { w ->
        fun time(t: String, pm: Boolean) = if (arabic) t + " " + (if (pm) "م" else "ص") else t + " " + (if (pm) "PM" else "AM")
        HomeScreen(HomeState("S", "Sara", 6, 95, true, 53, 45, 8.0, StrainPlanner.target(45), 0.6, time("11:36", true), listOf(
            ActivityRow(Icon.MOON, "3:56", w.tr("Sleep"), time("2:50", false), time("6:51", false)),
            ActivityRow(Icon.ARMCHAIR, "1:17", w.tr("Nap"), time("3:46", true), time("5:09", true)))))
    }

    companion object {
        @JvmStatic @ParameterizedRobolectricTestRunner.Parameters(name = "arabic {0}, dark {1}")
        fun looks() = listOf(arrayOf(false, true), arrayOf(false, false), arrayOf(true, true), arrayOf(true, false))
    }
}
