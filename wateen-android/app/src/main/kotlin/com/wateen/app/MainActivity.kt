package com.wateen.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import com.wateen.app.design.WateenTheme
import com.wateen.app.design.Words
import com.wateen.app.home.HomeScreen
import com.wateen.app.home.HomeState

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val words = Words.load(this, resources.configuration.locales[0].language == "ar")
        // No band yet: every reading is empty until phase 4.
        val empty = HomeState("و", null, 0, null, false, null, null, null, null, null, null, emptyList())
        setContent { WateenTheme(words, isSystemInDarkTheme()) { HomeScreen(empty) } }
    }
}
