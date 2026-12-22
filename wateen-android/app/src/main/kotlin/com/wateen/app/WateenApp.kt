package com.wateen.app

import android.app.Application
import com.wateen.app.band.BandRadio
import com.wateen.app.band.BandStore
import com.wateen.app.band.ConnectionLog
import com.wateen.app.band.Memory
import com.wateen.app.design.Words
import com.wateen.app.home.Insights
import com.wateen.app.settings.ProfileStore
import java.io.File

class WateenApp : Application() {
    private val folder by lazy { File(filesDir, "band") }
    val log by lazy { ConnectionLog(File(folder, "connection-log.txt")) }
    val memory by lazy { Memory(getSharedPreferences("band", MODE_PRIVATE)) }
    val store by lazy { BandStore(folder, log::add) }
    val profiles by lazy { ProfileStore(File(filesDir, "profile"), log::add) }
    val insights by lazy { Insights(store, { memory.listenOnly }, log::add, profile = profiles::read).also { store.onSaved = it::soon } }
    val band by lazy { insights; BandRadio(this, memory, store, log) }
    val words: Words get() = Words.load(this, memory.language?.let { it == "arabic" } ?: (resources.configuration.locales[0].language == "ar"), memory.arabicDigits)
}
