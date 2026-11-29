package com.wateen.android

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import com.wateen.android.ble.BandHub
import com.wateen.android.ble.BandService
import com.wateen.android.data.Insights
import com.wateen.android.data.Reminders
import com.wateen.android.data.S
import com.wateen.android.l10n.L10n
import com.wateen.android.ui.RootView
import com.wateen.android.ui.WateenTheme
import com.wateen.android.ui.health.BreathingCheckScreen
import com.wateen.android.ui.onboarding.OnboardingScreen

/**
 * The app (RootView in WateenApp.swift): five tabs, the first-run setup as a
 * full-screen cover, and the breathing check over everything when the alarm
 * asks for it.
 */
class MainActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(WateenApp.localized(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            WateenTheme(appearance = S.appearanceRaw, arabicDigits = L10n.arabicDigits) {
                Box(Modifier.fillMaxSize()) {
                    if (S.onboarded) RootView() else OnboardingScreen()
                    AnimatedVisibility(S.pendingBreathCheck, enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut()) {
                        BreathingCheckScreen { S.pendingBreathCheck = false }
                    }
                }
            }
        }
        // Reconnect to a paired band and work out the latest scores.
        BandHub.ble.onNewData = { Insights.refresh() }
        if (BandHub.ble.isPaired) { BandHub.ble.resume(); BandService.start(this) }
        Insights.refresh()
        Reminders.syncAll()
    }

    override fun onResume() {
        super.onResume()
        Insights.refresh()
        com.wateen.android.data.WidgetSync.update()
    }
}
