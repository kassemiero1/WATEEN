package com.wateen.android.data

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.ui.Modifier
import com.wateen.android.WateenApp
import com.wateen.android.l10n.L10n
import com.wateen.android.l10n.tr
import com.wateen.android.ui.PrimaryButton
import com.wateen.android.ui.Spacing
import com.wateen.android.ui.Type
import com.wateen.android.ui.W
import com.wateen.android.ui.WText
import com.wateen.android.ui.WateenTheme

/** What Health Connect shows when someone asks why Wateen wants access. */
class HealthRationaleActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: Context) = super.attachBaseContext(WateenApp.localized(newBase))

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            WateenTheme(S.appearanceRaw, L10n.arabicDigits) {
                Column(Modifier.fillMaxSize().background(W.colors.background).windowInsetsPadding(WindowInsets.safeDrawing).padding(Spacing.l),
                    verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
                    WText(tr("Apple Health"), style = Type.largeTitle)
                    WText(tr("Optional. Save what you log to Health, and fill in your weight and height from it."), style = Type.headline, color = W.colors.textSecondary)
                    WText(tr("Water, caffeine and meal calories and macros go to Health as you log them."), style = Type.subheadline, color = W.colors.textSecondary)
                    WText(tr("Everything Wateen measures and works out stays on this iPhone."), style = Type.subheadline, color = W.colors.textSecondary)
                    PrimaryButton(tr("Done"), Modifier.fillMaxWidth()) { finish() }
                }
            }
        }
    }
}
