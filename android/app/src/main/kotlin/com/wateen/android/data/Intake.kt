package com.wateen.android.data

import com.wateen.android.WateenApp
import com.wateen.android.l10n.L10n
import com.wateen.android.l10n.displayDigits
import com.wateen.android.l10n.tr
import com.wateen.core.nutrition.FoodLibrary
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

/** Logged drinks and meals (IntakeLogger in IntakeViews.swift). */
object Intake {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val db: WateenDatabase get() = WateenDatabase.get(WateenApp.ctx)

    /** Every entry, oldest first, as live state for screens. */
    val entries: StateFlow<List<IntakeEntry>> by lazy {
        db.intake().all().stateIn(scope, SharingStarted.Eagerly, emptyList())
    }
    val foods: StateFlow<List<SavedFood>> by lazy {
        db.foods().all().stateIn(scope, SharingStarted.Eagerly, emptyList())
    }

    private fun insert(e: IntakeEntry) = scope.launch {
        db.intake().insert(e)
        HealthConnectSync.save(e)
        WidgetSync.update()
    }

    fun logCaffeine(mg: Double, label: String, atMillis: Long = System.currentTimeMillis()) =
        insert(IntakeEntry(kindRaw = IntakeKind.CAFFEINE.raw, amount = mg, date = atMillis, label = label))

    fun logWater(ml: Double, atMillis: Long = System.currentTimeMillis()) =
        insert(IntakeEntry(kindRaw = IntakeKind.WATER.raw, amount = ml, date = atMillis, label = "Water"))

    fun logMeal(name: String, kcal: Double, protein: Double?, carbs: Double?, fat: Double?, atMillis: Long = System.currentTimeMillis()) =
        insert(IntakeEntry(kindRaw = IntakeKind.MEAL.raw, amount = kcal, date = atMillis, label = name, protein = protein, carbs = carbs, fat = fat))

    fun delete(e: IntakeEntry) = scope.launch {
        HealthConnectSync.delete(e)
        db.intake().delete(e)
        WidgetSync.update()
    }

    fun update(e: IntakeEntry) = scope.launch { db.intake().update(e); WidgetSync.update() }

    /** Synchronous insert, for the screen renders. */
    fun insertNow(e: IntakeEntry) = runBlocking { db.intake().insert(e) }

    // Saved foods (SavedFood.swift)
    fun saveFood(f: SavedFood) = scope.launch { db.foods().insert(f) }
    fun updateFood(f: SavedFood) = scope.launch { db.foods().update(f) }
    fun deleteFood(f: SavedFood) = scope.launch { db.foods().delete(f) }
}

val IntakeEntry.displayName: String get() = FoodNames.display(label).displayDigits()

/**
 * The entry's name in the app's language. Entries keep the name they were
 * logged with, so a built-in food logged in English shows its Arabic name in
 * Arabic (and the other way round), and presets go through the catalog.
 */
object FoodNames {
    private val pairs by lazy { FoodLibrary.all.mapNotNull { f -> f.arabicName?.let { f.name to it } } }
    private val toArabic by lazy { pairs.reversed().toMap() }
    private val toEnglish by lazy { pairs.reversed().associate { (en, ar) -> ar to en } }

    fun display(label: String): String {
        if (label == "Caffeine") return tr("Caffeine (logged)")
        if (L10n.isArabic) toArabic[label]?.let { return it }
        if (!L10n.isArabic) toEnglish[label]?.let { return it }
        return L10n.lookup(label).displayDigits()
    }
}
