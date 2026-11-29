package com.wateen.android

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import com.wateen.android.ui.LocalInlineSheets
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
        "lab-trends" to { NavHost { com.wateen.android.ui.lab.LabScreen(0) } },
        "lab-patterns" to { NavHost { com.wateen.android.ui.lab.LabScreen(1) } },
        "lab-scores" to { NavHost { com.wateen.android.ui.lab.LabScreen(2) } },
        "lab-data" to { NavHost { com.wateen.android.ui.lab.LabScreen(3) } },
        "coach" to { NavHost { com.wateen.android.ui.coach.CoachScreen() } },
        "settings" to { NavHost { com.wateen.android.ui.settings.SettingsScreen() } },
        "ai" to { NavHost { com.wateen.android.ui.coach.AISettingsScreen() } },
        "comparison" to { NavHost { com.wateen.android.ui.lab.ComparisonScreen() } },
        "whoopImport" to { NavHost { com.wateen.android.ui.importer.WhoopImportScreen() } },
        "healthImport" to { NavHost { com.wateen.android.ui.importer.HealthConnectImportScreen() } },
        "breathing" to { NavHost { com.wateen.android.ui.health.BreathingCheckScreen {} } },
        "replay" to { NavHost { com.wateen.android.ui.health.ReplayScreen() } },
        "addFood" to { com.wateen.android.ui.nutrition.AddFoodSheet({}) { _, _, _, _, _, _ -> } },
        "meal" to { com.wateen.android.ui.nutrition.MealSheet({}) { _, _, _, _, _, _ -> } },
        "caffeine" to { com.wateen.android.ui.nutrition.CustomCaffeineSheet({}) { _, _ -> } },
        "cycleLog" to { com.wateen.android.ui.health.CycleLogSheet {} },
        "experiment" to { com.wateen.android.ui.lab.NewExperimentSheet({}) {} },
        "activity" to { com.wateen.android.ui.health.AddActivitySheet({}) {} },
        "screenshotImport" to { com.wateen.android.ui.lab.ScreenshotImportSheet {} },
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
        com.wateen.android.ui.Motion.enabled = false
        DemoMode.fill()
        Insights.refreshNow()
        fun shoot(name: String, content: @Composable () -> Unit) {
            for (dark in listOf(false, true)) {
                S.appearanceRaw = if (dark) "dark" else "light"
                runCatching {
                    captureRoboImage("build/screens/parity-$lang-$name-${if (dark) "dark" else "light"}.png") {
                        WateenTheme(appearance = S.appearanceRaw, arabicDigits = L10n.arabicDigits) {
                            CompositionLocalProvider(LocalInlineSheets provides true) { content() }
                        }
                    }
                }.onFailure { System.err.println("RENDER FAILED $lang $name: $it"); it.printStackTrace() }
            }
        }
        for ((name, content) in screens) shoot(name, content)

        // Variants the iPhone audit also shoots.
        val dao = com.wateen.android.data.Intake.db.intake()
        val now = System.currentTimeMillis()
        kotlinx.coroutines.runBlocking {
            dao.insert(com.wateen.android.data.IntakeEntry(kindRaw = "caffeine", amount = 130.0, date = now - 3 * 3_600_000, label = "Coffee"))
            dao.insert(com.wateen.android.data.IntakeEntry(kindRaw = "caffeine", amount = 90.0, date = now - 40 * 60_000, label = "Tea"))
            dao.insert(com.wateen.android.data.IntakeEntry(kindRaw = "water", amount = 500.0, date = now - 2 * 3_600_000, label = "Water"))
        }
        shoot("nutrition-logged") { NavHost { com.wateen.android.ui.nutrition.NutritionScreen() } }
        S.aiConnected = true
        shoot("coach-week") { NavHost { com.wateen.android.ui.coach.CoachScreen() } }
        S.aiConnected = false
        kotlinx.coroutines.runBlocking { dao.deleteAll() }
        S.ramadanModeRaw = "on"; S.sexRaw = "woman"; S.featureCycle = true
        Insights.refreshNow()
        shoot("today-ramadan-woman") { NavHost { TodayScreen() } }
        S.ramadanModeRaw = "automatic"; S.sexRaw = "unset"; S.featureCycle = false
    }

    @Test @Config(sdk = [34], qualifiers = "en-w402dp-h2400dp-xxhdpi")
    fun english() = run("en", false)

    @Test @Config(sdk = [34], qualifiers = "ar-rSA-ldrtl-w402dp-h2400dp-xxhdpi")
    fun arabic() = run("ar", false)
}
