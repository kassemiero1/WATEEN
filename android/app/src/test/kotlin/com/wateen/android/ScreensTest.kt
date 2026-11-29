package com.wateen.android

import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.wateen.android.ble.BandTestState
import com.wateen.android.ble.Phase
import com.wateen.android.ui.BandTestContent
import com.wateen.android.ui.SettingsCard
import com.wateen.android.ui.WateenTheme
import com.wateen.core.band.BandVariant
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Renders the Band test screen for design review, in light and dark, English
 * and Arabic. A tall screen shows the whole scroll. Output: app/build/screens.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ScreensTest {
    private val testing = BandTestState(
        running = true, mode = 0, phase = Phase.CONNECTED, bandName = "WHOOP …4F2A",
        infoRead = true, model = "MG", firmware = "50.43.2.0", variant = BandVariant.MG,
        evidence = listOf("model: MG"), liveBpm = 64, liveSource = "0x2A37", liveAtMillis = 1,
        battery = 82.0, whoopFrames = 146,
    )

    private fun shot(name: String, state: BandTestState, appearance: String, arabicDigits: Boolean = false,
                     permission: Boolean = true, unrestricted: Boolean = false, settings: Boolean = false) {
        val prefs = AppPrefs(ApplicationProvider.getApplicationContext())
        if (settings) prefs.language = "ar"
        captureRoboImage("build/screens/$name.png") {
            WateenTheme(appearance = appearance, arabicDigits = arabicDigits) {
                BandTestContent(
                    state = state, mode = state.mode, onMode = {}, permission = permission, bluetoothOn = true,
                    unrestricted = unrestricted, liveFresh = state.liveBpm != null,
                    onStartStop = {}, onAllowBackground = {}, onSendReport = {},
                    settingsOpen = settings, onToggleSettings = {},
                    settings = { SettingsCard(prefs, restart = {}, onDone = {}) },
                )
            }
        }
    }

    @Test @Config(sdk = [34], qualifiers = "en-w400dp-h1900dp-xxhdpi")
    fun englishLight() = shot("1-testing-english-light", testing, "light")

    @Test @Config(sdk = [34], qualifiers = "en-w400dp-h1900dp-xxhdpi")
    fun englishDark() = shot("2-testing-english-dark", testing, "dark")

    @Test @Config(sdk = [34], qualifiers = "ar-rSA-ldrtl-w400dp-h1900dp-xxhdpi")
    fun arabicLight() = shot("3-testing-arabic-light", testing, "light")

    @Test @Config(sdk = [34], qualifiers = "ar-rSA-ldrtl-w400dp-h1900dp-xxhdpi")
    fun arabicDarkArabicDigits() = shot("4-testing-arabic-dark-arabic-digits", testing, "dark", arabicDigits = true)

    @Test @Config(sdk = [34], qualifiers = "en-w400dp-h1600dp-xxhdpi")
    fun startLight() = shot("5-start-english-light", BandTestState(), "light", permission = false, unrestricted = true)

    @Test @Config(sdk = [34], qualifiers = "ar-rSA-ldrtl-w400dp-h1900dp-xxhdpi")
    fun settingsArabicDark() = shot("6-settings-arabic-dark", BandTestState(), "dark", unrestricted = true, settings = true)
}
