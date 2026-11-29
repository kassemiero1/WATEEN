package com.wateen.core.store

import kotlinx.serialization.json.Json

/** One JSON setup for everything Wateen saves (nights, days, imports, stages). */
val WJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = false
    explicitNulls = false
    allowSpecialFloatingPointValues = true
}
