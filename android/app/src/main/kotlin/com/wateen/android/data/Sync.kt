package com.wateen.android.data

/** Health Connect sync of logged water, caffeine and meals (HealthSync.swift). Filled in with the Health Connect step. */
object HealthConnectSync {
    fun save(e: IntakeEntry) {}
    fun delete(e: IntakeEntry) {}
}

/** Home-screen widget snapshot (WidgetSync.swift). Filled in with the widget step. */
object WidgetSync {
    fun update() {}
}
