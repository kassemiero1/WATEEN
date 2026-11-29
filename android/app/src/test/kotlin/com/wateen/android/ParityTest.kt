package com.wateen.android

import androidx.compose.runtime.Composable
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.wateen.android.data.DemoMode
import com.wateen.android.data.Insights
import com.wateen.android.data.Prefs
import com.wateen.android.data.S
import com.wateen.android.l10n.L10n
import com.wateen.android.ui.RootView
import com.wateen.android.ui.WateenTheme
import com.wateen.android.ui.NavHost
import com.wateen.android.ui.today.TodayScreen
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Renders every screen with demo data, under the same names as the iPhone's
 * ui-audit screenshots, for the side-by-side comparison. Tall canvas so a
 * whole scroll fits. Output: app/build/screens/parity-*.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ParityTest {
    private val screens: List<Pair<String, @Composable () -> Unit>> = listOf(
        "today" to { NavHost { TodayScreen() } },
        "nutrition" to { NavHost { com.wateen.android.ui.nutrition.NutritionScreen() } },
        "health" to { NavHost { com.wateen.android.ui.health.HealthScreen() } },
        "sleep" to { NavHost { com.wateen.android.ui.health.SleepScreen() } },
        "strain" to { NavHost { com.wateen.android.ui.health.StrainScreen() } },
        "alarm" to { NavHost { com.wateen.android.ui.health.AlarmScreen() } },
        "band" to { NavHost { com.wateen.android.ui.health.BandScreen() } },
        "tabs" to { RootView() },
    )

    private fun run(lang: String, arabicDigits: Boolean) {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        Prefs.init(ctx); L10n.init(ctx)
        S.language = if (lang == "ar") "arabic" else "english"
        S.digits = if (arabicDigits) "arabic" else "western"
        L10n.set(arabic = lang == "ar", arabicDigits = arabicDigits)
        S.onboarded = true
        S.name = if (lang == "ar") "سارة" else "Sara"
        DemoMode.fill()
        Insights.refreshNow()
        for ((name, content) in screens) for (dark in listOf(false, true)) {
            S.appearanceRaw = if (dark) "dark" else "light"
            captureRoboImage("build/screens/parity-$lang-$name-${if (dark) "dark" else "light"}.png") {
                WateenTheme(appearance = S.appearanceRaw, arabicDigits = L10n.arabicDigits) { content() }
            }
        }
    }

    @Test @Config(sdk = [34], qualifiers = "en-w402dp-h2400dp-xxhdpi")
    fun english() = run("en", false)

    @Test @Config(sdk = [34], qualifiers = "ar-rSA-ldrtl-w402dp-h2400dp-xxhdpi")
    fun arabic() = run("ar", false)
}
