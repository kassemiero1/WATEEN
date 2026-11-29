package com.wateen.android.data

import android.content.Context
import android.net.Uri
import com.wateen.android.BuildConfig
import com.wateen.android.ble.WhoopBle
import com.wateen.android.l10n.tr
import com.wateen.core.ai.AIProvider
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * One file with everything (Backup.swift): logs and saved foods, the band
 * store (records, nights, imports, references) and settings. AI keys stay in
 * the phone's keystore and are not included. Raw frame logs are optional.
 */
object Backup {
    @Serializable data class Manifest(val version: Int = 1, val created: Long = System.currentTimeMillis(), val app: String, val rawIncluded: Boolean, val platform: String = "android")

    @Serializable data class IntakeRow(
        val kind: String, val amount: Double, val date: Long, val label: String,
        val protein: Double? = null, val carbs: Double? = null, val fat: Double? = null, val syncID: String? = null,
    )

    @Serializable data class Food(
        val name: String, val arabicName: String? = null, val serving: String, val kcal: Double, val protein: Double, val carbs: Double, val fat: Double,
        val barcode: String? = null, val brand: String? = null, val lastUsed: Long, val uses: Int,
    )

    class BackupError(message: String) : Exception(message)

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    /** Settings that belong to this phone, not to the person: never carried over. */
    fun isDeviceKey(k: String) = k.startsWith("demo.") || k.startsWith("report.") || k in setOf(WhoopBle.KEY_PERIPHERAL, WhoopBle.KEY_LAST_SYNC, "ai.connected")

    suspend fun export(ctx: Context, includeRaw: Boolean): File {
        val day = LocalDate.now(ZoneId.systemDefault()).toString()   // the local date, not UTC
        val dir = File(ctx.cacheDir, "exports").apply { mkdirs() }
        val out = File(dir, "Wateen-backup-$day.zip")
        out.delete()
        val db = com.wateen.android.data.Intake.db
        val entries = db.intake().allNow()
        val foods = db.foods().allNow()
        ZipOutputStream(out.outputStream().buffered()).use { zip ->
            fun add(name: String, bytes: ByteArray) { zip.putNextEntry(ZipEntry(name)); zip.write(bytes); zip.closeEntry() }
            add("manifest.json", json.encodeToString(Manifest.serializer(), Manifest(app = BuildConfig.VERSION_NAME, rawIncluded = includeRaw)).toByteArray())
            add("intake.json", json.encodeToString(ListSerializer(IntakeRow.serializer()), entries.map {
                IntakeRow(it.kindRaw, it.amount, it.date, it.label, it.protein, it.carbs, it.fat, it.syncID)
            }).toByteArray())
            add("foods.json", json.encodeToString(ListSerializer(Food.serializer()), foods.map {
                Food(it.name, it.arabicName, it.serving, it.kcal, it.protein, it.carbs, it.fat, it.barcode, it.brand, it.lastUsed, it.uses)
            }).toByteArray())
            // Each value keeps its type: {"b": true}, {"i": 3}, {"l": bits}, {"s": "text"}.
            val prefs = Prefs.sp.all.filterKeys { !isDeviceKey(it) }.mapNotNull { (k, v) ->
                val typed: JsonElement = when (v) {
                    is Boolean -> JsonObject(mapOf("b" to JsonPrimitive(v)))
                    is Int -> JsonObject(mapOf("i" to JsonPrimitive(v)))
                    is Long -> JsonObject(mapOf("l" to JsonPrimitive(v)))
                    is String -> JsonObject(mapOf("s" to JsonPrimitive(v)))
                    else -> return@mapNotNull null
                }
                k to typed
            }.toMap()
            add("settings.json", json.encodeToString(JsonObject.serializer(), JsonObject(prefs)).toByteArray())
            for (f in BandStore.files) {
                if (f.name.startsWith("raw-") && !includeRaw) continue
                zip.putNextEntry(ZipEntry("band/" + f.name)); f.inputStream().use { it.copyTo(zip) }; zip.closeEntry()
            }
        }
        return out
    }

    /** Replaces everything on this phone with the backup. */
    suspend fun restore(ctx: Context, uri: Uri): Manifest {
        val files = mutableMapOf<String, ByteArray>()
        runCatching {
            ctx.contentResolver.openInputStream(uri)!!.use { input ->
                ZipInputStream(input.buffered()).use { z ->
                    while (true) {
                        val e = z.nextEntry ?: break
                        if (!e.isDirectory) files[e.name] = z.readBytes()
                    }
                }
            }
        }
        val manifest = files["manifest.json"]?.let { runCatching { json.decodeFromString(Manifest.serializer(), String(it)) }.getOrNull() }
            ?: throw BackupError(tr("That isn't a Wateen backup."))
        if (manifest.version > 1) throw BackupError(tr("This backup is from a newer Wateen. Install the latest build first."))
        // Read everything first, so a bad file can't leave a half-restored phone.
        val intake = files["intake.json"]?.let { json.decodeFromString(ListSerializer(IntakeRow.serializer()), String(it)) }
        val foods = files["foods.json"]?.let { json.decodeFromString(ListSerializer(Food.serializer()), String(it)) }
        val prefs = files["settings.json"]?.let { json.parseToJsonElement(String(it)).jsonObject }

        val db = com.wateen.android.data.Intake.db
        if (intake != null) {
            db.intake().deleteAll()
            for (i in intake) db.intake().insert(IntakeEntry(kindRaw = i.kind, amount = i.amount, date = i.date, label = i.label,
                protein = i.protein, carbs = i.carbs, fat = i.fat, syncID = i.syncID))
        }
        if (foods != null) {
            db.foods().deleteAll()
            for (f in foods) db.foods().insert(SavedFood(name = f.name, arabicName = f.arabicName, serving = f.serving, kcal = f.kcal,
                protein = f.protein, carbs = f.carbs, fat = f.fat, barcode = f.barcode, brand = f.brand, lastUsed = f.lastUsed, uses = f.uses))
        }
        if (prefs != null) {
            val e = Prefs.sp.edit()
            for ((k, v) in prefs) {
                if (isDeviceKey(k)) continue
                val o = runCatching { v.jsonObject }.getOrNull() ?: continue
                o["b"]?.jsonPrimitive?.booleanOrNull?.let { e.putBoolean(k, it) }
                o["i"]?.jsonPrimitive?.let { e.putInt(k, it.int) }
                o["l"]?.jsonPrimitive?.let { e.putLong(k, it.long) }
                o["s"]?.jsonPrimitive?.let { e.putString(k, it.content) }
            }
            // AI keys live in this phone's keystore: connected only if one is there.
            e.putBoolean("ai.connected", AIStore.key(AIStore.provider).isNotEmpty())
            e.commit()
            Prefs.reload()
        }
        val band = files.filterKeys { it.startsWith("band/") }
        if (band.isNotEmpty()) {
            BandStore.eraseAll()
            for ((name, data) in band) {
                // Plain file names only: no "band/../../" paths out of the folder.
                val leaf = name.removePrefix("band/")
                if (leaf.isEmpty() || leaf.contains('/') || leaf == ".." || leaf == ".") continue
                File(BandStore.realFolder, leaf).writeBytes(data)
            }
        }
        return manifest
    }
}
