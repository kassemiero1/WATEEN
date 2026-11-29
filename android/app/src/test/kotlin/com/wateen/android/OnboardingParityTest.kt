package com.wateen.android

import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.wateen.android.data.Prefs
import com.wateen.android.data.S
import com.wateen.android.l10n.L10n
import com.wateen.android.ui.WateenTheme
import com.wateen.android.ui.onboarding.OnboardingScreen
import com.wateen.android.ui.onboarding.PairingFlow
import com.wateen.android.ui.onboarding.Step
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Setup and pairing at phone size (402 x 874, like the iPhone shots), without motion. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class OnboardingParityTest {
    private fun run(lang: String) {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        Prefs.init(ctx); L10n.init(ctx)
        S.language = if (lang == "ar") "arabic" else "english"
        L10n.set(arabic = lang == "ar", arabicDigits = false)
        S.onboarded = false
        com.wateen.android.ui.Motion.enabled = false
        S.sexRaw = "woman"; S.featureCycle = true
        for (dark in listOf(false, true)) {
            S.appearanceRaw = if (dark) "dark" else "light"
            val mode = if (dark) "dark" else "light"
            for (step in Step.entries) {
                if (step == Step.BAND) continue
                captureRoboImage("build/screens/parity-$lang-onboarding-${step.ordinal}-$mode.png") {
                    WateenTheme(appearance = S.appearanceRaw, arabicDigits = false) { OnboardingScreen(initial = step, motion = false) {} }
                }
            }
            for (page in 0..4) runCatching {
                captureRoboImage("build/screens/parity-$lang-pairing-$page-$mode.png") {
                    WateenTheme(appearance = S.appearanceRaw, arabicDigits = false) { PairingFlow({}, {}, {}, initialPage = page, motion = false) }
                }
            }.onFailure { System.err.println("RENDER FAILED $lang pairing-$page: $it"); it.printStackTrace() }
        }
    }

    @Test @Config(sdk = [34], qualifiers = "en-w402dp-h874dp-xxhdpi")
    fun english() = run("en")

    @Test @Config(sdk = [34], qualifiers = "ar-rSA-ldrtl-w402dp-h874dp-xxhdpi")
    fun arabic() = run("ar")
}
