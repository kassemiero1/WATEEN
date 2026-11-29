package com.wateen.android

import android.app.Application
import android.content.Context
import android.content.res.Configuration
import com.wateen.android.data.Prefs
import com.wateen.android.l10n.AppLanguage
import com.wateen.android.l10n.L10n
import java.util.Locale

class WateenApp : Application() {
    override fun onCreate() {
        super.onCreate()
        ctx = this
        Prefs.init(this)
        L10n.init(this)
        Thread { runCatching { com.wateen.core.nutrition.FoodLibrary.load(assets.open("FoodLibraryData.txt").bufferedReader().use { it.readText() }) } }.start()
        com.wateen.android.data.Notifications.createChannels()
    }

    companion object {
        /** The application, for files and the database. */
        lateinit var ctx: Application
            private set

        /** The activity's context in the chosen language (and direction). */
        fun localized(base: Context): Context {
            val raw = base.getSharedPreferences("wateen", Context.MODE_PRIVATE).getString(AppLanguage.KEY, null)
            val arabic = AppLanguage.resolved(raw) == AppLanguage.ARABIC
            val locale = Locale.forLanguageTag(if (arabic) "ar-SA" else "en")
            val config = Configuration(base.resources.configuration)
            config.setLocale(locale)
            config.setLayoutDirection(locale)
            return base.createConfigurationContext(config)
        }
    }
}
