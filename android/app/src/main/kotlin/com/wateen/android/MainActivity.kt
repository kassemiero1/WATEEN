package com.wateen.android

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.mutableIntStateOf
import androidx.core.content.ContextCompat
import com.wateen.android.ble.BandTester
import com.wateen.android.ui.BandTestScreen
import com.wateen.android.ui.WateenTheme

class MainActivity : ComponentActivity() {
    private lateinit var prefs: AppPrefs
    private lateinit var tester: BandTester
    /** Bumped on every resume so the screen re-reads permissions and battery settings. */
    private val resumeTick = mutableIntStateOf(0)

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppPrefs.localized(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        prefs = AppPrefs(this)
        tester = BandTester(this)
        setContent {
            WateenTheme(appearance = prefs.appearance, arabicDigits = prefs.language == "ar" && prefs.arabicDigits) {
                BandTestScreen(
                    tester = tester,
                    prefs = prefs,
                    resumeTick = resumeTick.intValue,
                    hasPermission = ::hasBluetoothPermission,
                    batteryUnrestricted = ::batteryUnrestricted,
                    openBatterySettings = ::openBatterySettings,
                    restart = { recreate() },
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        resumeTick.intValue++
    }

    override fun onDestroy() {
        if (isFinishing) tester.stop()
        super.onDestroy()
    }

    private fun hasBluetoothPermission(): Boolean = listOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
        .all { ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED }

    private fun batteryUnrestricted(): Boolean =
        getSystemService(PowerManager::class.java)?.isIgnoringBatteryOptimizations(packageName) == true

    /** Samsung stops background apps; "Unrestricted" keeps the band connection alive. */
    @SuppressLint("BatteryLife")
    private fun openBatterySettings() {
        val ask = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName"))
        runCatching { startActivity(ask) }.onFailure {
            runCatching { startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))) }
        }
    }
}
