package com.wateen.app

import android.app.Application
import com.wateen.app.alarm.Waker
import com.wateen.app.band.BandRadio
import com.wateen.app.band.BandStore
import com.wateen.app.band.ConnectionLog
import com.wateen.app.band.Memory
import com.wateen.app.design.Words
import com.wateen.app.home.Insights
import com.wateen.app.band.dataKey
import com.wateen.app.band.keystoreKey
import com.wateen.app.pages.Activities
import com.wateen.app.profile.MedalCenter
import com.wateen.app.profile.Photo
import com.wateen.app.pages.LiveWorkout
import com.wateen.app.pages.Reader
import com.wateen.app.settings.Choices
import com.wateen.app.settings.ProfileStore
import java.io.File

class WateenApp : Application() {
    private val folder by lazy { File(filesDir, "band") }
    val log by lazy { ConnectionLog(File(folder, "connection-log.txt")) }
    val memory by lazy { Memory(getSharedPreferences("band", MODE_PRIVATE)) }
    val store by lazy { BandStore(folder, log::add) }
    val profiles by lazy { ProfileStore(File(filesDir, "profile"), log::add) }
    val choices by lazy { Choices(getSharedPreferences("choices", MODE_PRIVATE)) }
    /** In their own folder with their own key, so erasing the band's data keeps them. */
    val activities by lazy { File(filesDir, "log").let { f -> val key by lazy { f.mkdirs(); dataKey(f, ::keystoreKey) }; Activities(f, { key }, log::add) } }
    val insights by lazy {
        Insights(store, { memory.listenOnly }, log::add, profile = profiles::read, chosen = { p -> p.copy(sleepNeed = choices.sleepNeed, maxHR = choices.maxHR.takeIf { it > 0 }, zoneBounds = choices.zoneBounds) })
            .also { store.onSaved = it::soon; it.worked = { t -> reader.note(t) } }
    }
    val reader: Reader by lazy { Reader(store, insights, choices, activities) }
    val medals by lazy { MedalCenter(store, choices, activities) }
    val photo by lazy { Photo(File(filesDir, "profile"), log::add) }
    val live by lazy { LiveWorkout(this) { band.current.value.band.bpm } }
    val band by lazy { insights; BandRadio(this, memory, store, log) }
    val waker by lazy { Waker(this) }
    fun noticesOn() = getSystemService(android.app.NotificationManager::class.java).areNotificationsEnabled()
    val words: Words get() = Words.load(this, memory.language?.let { it == "arabic" } ?: (resources.configuration.locales[0].language == "ar"), memory.arabicDigits)
}
