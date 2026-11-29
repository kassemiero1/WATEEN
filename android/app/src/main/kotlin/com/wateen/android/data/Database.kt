package com.wateen.android.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import com.wateen.core.intake.CaffeineDose
import kotlinx.coroutines.flow.Flow
import java.util.UUID

// MARK: Logged intake and saved foods (IntakeEntry.swift, SavedFood.swift)

enum class IntakeKind(val raw: String) {
    CAFFEINE("caffeine"), WATER("water"), MEAL("meal");
    companion object { fun of(raw: String) = entries.firstOrNull { it.raw == raw } ?: WATER }
}

/** One logged drink or meal. Amount: mg caffeine, ml water, kcal meal. */
@Entity(tableName = "intake")
data class IntakeEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val kindRaw: String,
    val amount: Double,
    val date: Long,
    val label: String,
    val protein: Double? = null,
    val carbs: Double? = null,
    val fat: Double? = null,
    val syncID: String? = UUID.randomUUID().toString(),
) {
    val kind: IntakeKind get() = IntakeKind.of(kindRaw)
}

@Entity(tableName = "saved_food")
data class SavedFood(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val arabicName: String? = null,
    val serving: String,
    val kcal: Double,
    val protein: Double,
    val carbs: Double,
    val fat: Double,
    val barcode: String? = null,
    val brand: String? = null,
    val lastUsed: Long = System.currentTimeMillis(),
    val uses: Int = 0,
)

@Dao
interface IntakeDao {
    @Query("SELECT * FROM intake ORDER BY date")
    fun all(): Flow<List<IntakeEntry>>

    @Query("SELECT * FROM intake ORDER BY date")
    suspend fun allNow(): List<IntakeEntry>

    @Insert suspend fun insert(e: IntakeEntry): Long
    @Update suspend fun update(e: IntakeEntry)
    @Delete suspend fun delete(e: IntakeEntry)
    @Query("DELETE FROM intake") suspend fun deleteAll()
}

@Dao
interface FoodDao {
    @Query("SELECT * FROM saved_food ORDER BY lastUsed DESC")
    fun all(): Flow<List<SavedFood>>

    @Query("SELECT * FROM saved_food ORDER BY lastUsed DESC")
    suspend fun allNow(): List<SavedFood>

    @Insert suspend fun insert(f: SavedFood): Long
    @Update suspend fun update(f: SavedFood)
    @Delete suspend fun delete(f: SavedFood)
    @Query("DELETE FROM saved_food") suspend fun deleteAll()
}

@Database(entities = [IntakeEntry::class, SavedFood::class], version = 1, exportSchema = false)
abstract class WateenDatabase : RoomDatabase() {
    abstract fun intake(): IntakeDao
    abstract fun foods(): FoodDao

    companion object {
        @Volatile private var instance: WateenDatabase? = null
        fun get(context: Context): WateenDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, WateenDatabase::class.java, "wateen.db")
                .build().also { instance = it }
        }
    }
}

fun List<IntakeEntry>.caffeineDoses(): List<CaffeineDose> =
    filter { it.kind == IntakeKind.CAFFEINE }.map { CaffeineDose(it.amount, it.date) }
