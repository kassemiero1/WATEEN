package com.wateen.app

import android.app.Application
import com.wateen.app.band.BandRadio
import com.wateen.app.band.BandStore
import com.wateen.app.band.ConnectionLog
import com.wateen.app.band.Memory
import com.wateen.app.design.Words
import java.io.File

class WateenApp : Application() {
    private val folder by lazy { File(filesDir, "band") }
    val log by lazy { ConnectionLog(File(folder, "connection-log.txt")) }
    val memory by lazy { Memory(getSharedPreferences("band", MODE_PRIVATE)) }
    val store by lazy { BandStore(folder, log::add) }
    val band by lazy { BandRadio(this, memory, store, log) }
    val words: Words get() = Words.load(this, resources.configuration.locales[0].language == "ar")
}
