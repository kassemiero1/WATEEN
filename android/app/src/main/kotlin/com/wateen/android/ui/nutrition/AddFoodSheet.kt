package com.wateen.android.ui.nutrition

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import com.wateen.android.data.AIStore
import com.wateen.android.data.Intake
import com.wateen.android.data.S
import com.wateen.android.data.SavedFood
import com.wateen.android.data.aiErrorText
import com.wateen.android.l10n.Fmt
import com.wateen.android.l10n.L10n
import com.wateen.android.l10n.displayDigits
import com.wateen.android.l10n.latinDigits
import com.wateen.android.l10n.tr
import com.wateen.android.ui.CancelButton
import com.wateen.android.ui.DateTimeRow
import com.wateen.android.ui.FormRow
import com.wateen.android.ui.FormSection
import com.wateen.android.ui.FormScreen
import com.wateen.android.ui.GlassText
import com.wateen.android.ui.InlineBar
import com.wateen.android.ui.LocalNav
import com.wateen.android.ui.PendingNote
import com.wateen.android.ui.PrimaryButton
import com.wateen.android.ui.RaisedField
import com.wateen.android.ui.Radius
import com.wateen.android.ui.RowDivider
import com.wateen.android.ui.SearchField
import com.wateen.android.ui.SecondaryButton
import com.wateen.android.ui.Spacing
import com.wateen.android.ui.StepperRow
import com.wateen.android.ui.Sym
import com.wateen.android.ui.TextRow
import com.wateen.android.ui.ToggleRow
import com.wateen.android.ui.Type
import com.wateen.android.ui.ValueRow
import com.wateen.android.ui.W
import com.wateen.android.ui.WSheet
import com.wateen.android.ui.WText
import com.wateen.android.ui.WTextField
import com.wateen.android.ui.WateenSpinner
import com.wateen.android.ui.numberText
import com.wateen.android.ui.parseNumber
import com.wateen.core.ai.AIError
import com.wateen.core.ai.AIMessage
import com.wateen.core.ai.MealEstimate
import com.wateen.core.nutrition.FoodItem
import com.wateen.core.nutrition.FoodLibrary
import com.wateen.core.nutrition.OpenFoodFacts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID
import java.util.concurrent.Executors
import kotlin.math.max
import kotlin.math.roundToLong

// MARK: - Add food
//
// One sheet for every way of logging a meal: search (your saved foods plus the
// built-in library, English or Arabic, by category), scan a barcode (Open Food
// Facts), describe it in words or snap a photo (your own AI), or type the
// numbers by hand. Everything lands in the same review form (AddFoodSheet.swift).

private enum class Route { SCAN, DESCRIBE, PHOTO }

typealias MealLog = (name: String, kcal: Double, protein: Double?, carbs: Double?, fat: Double?, date: Long) -> Unit

@Composable
fun AddFoodSheet(onDismiss: () -> Unit, onLog: MealLog) = WSheet(onDismiss) { AddFoodRoot(onDismiss, onLog) }

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AddFoodRoot(onDismiss: () -> Unit, onLog: MealLog) {
    val c = W.colors
    val nav = LocalNav.current
    val saved by Intake.foods.collectAsState()
    var query by remember { mutableStateOf("") }
    var route by remember { mutableStateOf<Route?>(null) }
    var menuFor by remember { mutableStateOf<SavedFood?>(null) }

    fun review(draft: Draft) = nav.push("review-" + draft.id) {
        FoodReviewForm(draft) { final, save ->
            onLog(final.name.trim().ifEmpty { "Meal" }, final.kcal, final.protein, final.carbs, final.fat, final.date)
            // Coffees, teas, colas and energy drinks count toward caffeine too.
            final.caffeine?.takeIf { it > 0 }?.let { Intake.logCaffeine(it, final.name, final.date) }
            if (save) remember(final, saved)
            draft.savedID?.let { id -> saved.firstOrNull { it.id == id }?.let { Intake.updateFood(it.copy(lastUsed = System.currentTimeMillis(), uses = it.uses + 1)) } }
            onDismiss()
        }
    }

    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    Column(Modifier.fillMaxWidth().background(c.background)) {
        InlineBar("Add food", leading = { CancelButton(onDismiss) })
        SearchField(query, { query = it }, "Search foods and drinks, e.g. eggs or بيض", Modifier.padding(horizontal = Spacing.gutter))
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = Spacing.gutter).padding(bottom = bottom + 24.dp)) {
            Column(Modifier.padding(top = 14.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    Tile("Scan", Sym("barcode.viewfinder"), c.activity, Modifier.weight(1f)) { route = Route.SCAN }
                    Tile("Describe", Sym("text.bubble.fill"), c.ai, Modifier.weight(1f)) { route = Route.DESCRIBE }
                    Tile("Photo", Sym("camera.fill"), c.sleep, Modifier.weight(1f)) { route = Route.PHOTO }
                    Tile("Manual", Sym("square.and.pencil"), c.nutrition, Modifier.weight(1f)) { review(Draft()) }
                }
                if (!S.aiConnected) WText(tr("Describe and Photo use your own AI. Connect one in Settings > AI."), style = Type.footnote,
                    color = c.textSecondary, modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp))
            }

            val mine = saved.filter { it.item.matches(query) }
            if (mine.isNotEmpty()) FormSection(header = "My foods") {
                mine.forEachIndexed { i, food ->
                    Box {
                        Box(Modifier.combinedClickable(onClick = { review(Draft.of(food.item, savedID = food.id)) }, onLongClick = { menuFor = food })) {
                            FoodRow(food.item)
                        }
                        DropdownMenu(menuFor == food, onDismissRequest = { menuFor = null }, containerColor = c.raised) {
                            DropdownMenuItem(leadingIcon = { Icon(Sym("trash"), null, tint = c.alert) },
                                text = { WText(tr("Delete"), color = c.alert, style = Type.body) },
                                onClick = { menuFor = null; Intake.deleteFood(food) })
                        }
                    }
                    if (i < mine.lastIndex) RowDivider()
                }
            }
            val note = "Typical portions. Recipes and brands vary, so treat these as estimates."
            if (query.isBlank()) {
                // Browse: one section per category.
                for (category in FoodLibrary.categories) {
                    val items = FoodLibrary.all.filter { it.category == category }
                    FormSection(header = category, footer = if (category == FoodLibrary.categories.last()) note else null) {
                        items.forEachIndexed { i, item ->
                            Box(Modifier.clickable { review(Draft.of(item, estimate = true)) }) { FoodRow(item) }
                            if (i < items.lastIndex) RowDivider()
                        }
                    }
                }
            } else {
                val library = FoodLibrary.search(query)
                if (library.isNotEmpty()) FormSection(header = "Foods and drinks", footer = note) {
                    library.forEachIndexed { i, item ->
                        Box(Modifier.clickable { review(Draft.of(item, estimate = true)) }) { FoodRow(item) }
                        if (i < library.lastIndex) RowDivider()
                    }
                }
            }
        }
    }

    when (route) {
        Route.SCAN -> BarcodeLookupSheet(onDismiss = { route = null }) { item -> route = null; review(Draft.of(item)) }
        Route.DESCRIBE -> DescribeMealSheet(onDismiss = { route = null }) { d -> route = null; review(d) }
        Route.PHOTO -> PhotoMealSheet(onDismiss = { route = null }) { d -> route = null; review(d) }
        null -> {}
    }
}

/** Saves the reviewed food per serving to My foods, replacing the same product. */
private fun remember(d: Draft, saved: List<SavedFood>) {
    val shown = d.name.trim()
    if (shown.isEmpty()) return
    // In Arabic the form shows the Arabic name; keep the English one as the name so English search still works.
    val name = if (shown == d.arabicName && d.englishName.isNotEmpty()) d.englishName else shown
    val n = max(d.servings, 0.25)
    // Same product: same barcode. Without a barcode: same name, also without one.
    saved.firstOrNull { if (d.barcode != null) it.barcode == d.barcode else (it.barcode == null && it.name == name) }?.let { Intake.deleteFood(it) }
    Intake.saveFood(SavedFood(name = name, arabicName = d.arabicName, serving = d.serving, kcal = d.kcal / n, protein = (d.protein ?: 0.0) / n,
        carbs = (d.carbs ?: 0.0) / n, fat = (d.fat ?: 0.0) / n, barcode = d.barcode, brand = d.brand, uses = 1))
}

val SavedFood.item: FoodItem get() = FoodItem(name, arabicName, serving, kcal, protein, carbs, fat, barcode, brand)

@Composable
private fun Tile(title: String, icon: ImageVector, color: Color, modifier: Modifier, onClick: () -> Unit) {
    Column(modifier.heightIn(min = 72.dp).clip(RoundedCornerShape(16.dp)).background(W.colors.surface).clickable(role = Role.Button, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically)) {
        Spacer(Modifier.height(10.dp))
        Icon(icon, null, tint = color, modifier = Modifier.size(22.dp))
        WText(tr(title), style = Type.captionSemibold, maxLines = 1)
        Spacer(Modifier.height(10.dp))
    }
}

/** What gets reviewed before logging. Totals for the amount eaten. */
data class Draft(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "",
    /** The library or saved English name, kept when the form shows Arabic. */
    val englishName: String = "",
    val arabicName: String? = null,
    val serving: String = "1 serving",
    val servings: Double = 1.0,
    val kcal: Double = 0.0,
    val protein: Double? = null,
    val carbs: Double? = null,
    val fat: Double? = null,
    val barcode: String? = null,
    val brand: String? = null,
    val arabicServing: String? = null,
    /** Caffeine in mg for the amount eaten (built-in drinks). */
    val caffeine: Double? = null,
    val note: String? = null,
    val estimate: Boolean = false,
    val date: Long = System.currentTimeMillis(),
    val savedID: Long? = null,
    /** Per-serving base, so changing servings rescales. */
    val base: FoodItem? = null,
) {
    /** Scales what's in the form, so numbers the user corrected stay corrected. */
    fun rescale(n: Double): Draft {
        val old = servings
        val b = base
        if (b == null || old <= 0) return copy(servings = n)
        val f = n / old
        return copy(servings = n, kcal = Math.rint(kcal * f), protein = protein?.let { Math.rint(it * f * 10) / 10 },
            carbs = carbs?.let { Math.rint(it * f * 10) / 10 }, fat = fat?.let { Math.rint(it * f * 10) / 10 },
            caffeine = b.caffeine?.let { Math.rint(it * n) })
    }

    /** "100 g" or "100 ml" servings (Open Food Facts): pick the amount in grams or ml. */
    val per100Unit: String? get() = Regex("100 ?(g|ml)").matchEntire(serving)?.groupValues?.get(1)

    /** The serving in the app's language. */
    val shownServing: String get() = shownServing(serving, arabicServing)

    companion object {
        fun of(item: FoodItem, estimate: Boolean = false, savedID: Long? = null) = Draft(
            name = if (L10n.isArabic) item.arabicName ?: item.name else item.name, englishName = item.name,
            arabicName = item.arabicName, serving = item.serving, kcal = item.kcal, protein = item.protein, carbs = item.carbs, fat = item.fat,
            barcode = item.barcode, brand = item.brand, arabicServing = item.arabicServing, caffeine = item.caffeine,
            estimate = estimate, savedID = savedID, base = item)

        fun of(e: MealEstimate) = Draft(name = e.name, kcal = e.kcal, protein = e.protein, carbs = e.carbs, fat = e.fat, note = e.note,
            estimate = true, serving = "as described")
    }
}

/** The serving in the app's language: the library's own Arabic when there is one, otherwise the catalog or a unit swap. */
fun shownServing(serving: String, arabic: String?): String =
    if (L10n.isArabic && arabic != null) arabic.displayDigits() else Fmt.serving(serving).displayDigits()

val FoodItem.shownServing: String get() = shownServing(serving, arabicServing)

@Composable
fun FoodRow(item: FoodItem) {
    val c = W.colors
    FormRow(Modifier.semantics(mergeDescendants = true) {}) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                val ar = item.arabicName
                if (L10n.isArabic && ar != null) WText(ar.displayDigits(), style = Type.subheadlineSemibold)
                else {
                    WText(item.name, style = Type.subheadlineSemibold, modifier = Modifier.weight(1f, fill = false))
                    if (ar != null) WText(ar.displayDigits(), style = Type.subheadline, color = c.textSecondary, maxLines = 1)
                }
            }
            WText(listOfNotNull(item.brand, item.shownServing).joinToString(" · "), style = Type.caption, color = c.textSecondary)
        }
        WText(Fmt.number(item.kcal), style = Type.subheadlineSemibold.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, fontFeatureSettings = "tnum"))
        WText(tr("kcal"), style = Type.caption, color = c.textTertiary)
    }
}

// MARK: - Review form

@Composable
fun FoodReviewForm(initial: Draft, onLog: (Draft, Boolean) -> Unit) {
    var d by remember { mutableStateOf(initial) }
    var save by remember { mutableStateOf(initial.barcode != null && initial.savedID == null) }
    // Typed text, so "1." or an empty field stay as typed while editing.
    var kcal by remember { mutableStateOf(numberText(initial.kcal.takeIf { it != 0.0 })) }
    var protein by remember { mutableStateOf(numberText(initial.protein)) }
    var carbs by remember { mutableStateOf(numberText(initial.carbs)) }
    var fat by remember { mutableStateOf(numberText(initial.fat)) }
    fun sync(next: Draft) { d = next; kcal = numberText(next.kcal.takeIf { it != 0.0 }); protein = numberText(next.protein); carbs = numberText(next.carbs); fat = numberText(next.fat) }
    val valid = MealValues.valid(d.kcal, d.protein, d.carbs, d.fat)

    FormScreen(if (d.estimate) "Check the estimate" else "Log food", trailing = {
        GlassText(tr("Log"), enabled = d.kcal > 0 && valid) { onLog(d, save) }
    }) {
        val footer = when {
            !valid && d.kcal != 0.0 -> MealValues.hint
            d.note != null -> d.note
            d.estimate -> "Estimate. Adjust the numbers if you know better."
            else -> null
        }
        FormSection(footer = footer) {
            TextRow(d.name, { d = d.copy(name = it) }, "What did you eat?")
            if (d.base != null) {
                RowDivider()
                val unit = d.per100Unit
                if (unit != null) {
                    // Per 100 g/ml: choose the amount, 10 at a time (a 330 ml can works).
                    val amount = Math.rint(d.servings * 100)
                    StepperRow(tr("Amount"), if (unit == "ml") Fmt.ml(amount) else Fmt.grams(amount), minusEnabled = amount > 10, plusEnabled = amount < 2000,
                        onMinus = { sync(d.rescale(maxOf(10.0, amount - 10) / 100)) }, onPlus = { sync(d.rescale(minOf(2000.0, amount + 10) / 100)) })
                } else {
                    val s = d.servings
                    StepperRow(tr("Servings"), Fmt.decimal(s, if (s == Math.rint(s)) 0 else 1) + " × " + d.shownServing,
                        minusEnabled = s > 0.5, plusEnabled = s < 10,
                        onMinus = { sync(d.rescale(maxOf(0.5, s - 0.5))) }, onPlus = { sync(d.rescale(minOf(10.0, s + 0.5))) })
                }
            }
            RowDivider()
            NumberField("Calories", kcal, { kcal = it; d = d.copy(kcal = parseNumber(it) ?: 0.0) }, "kcal")
            d.caffeine?.takeIf { it > 0 }?.let { RowDivider(); ValueRow(tr("Caffeine"), Fmt.mg(it)) }
        }
        FormSection(header = "Macros") {
            NumberField("Protein", protein, { protein = it; d = d.copy(protein = parseNumber(it)) }, "g"); RowDivider()
            NumberField("Carbs", carbs, { carbs = it; d = d.copy(carbs = parseNumber(it)) }, "g"); RowDivider()
            NumberField("Fat", fat, { fat = it; d = d.copy(fat = parseNumber(it)) }, "g")
        }
        FormSection {
            DateTimeRow("Time", d.date, { d = d.copy(date = it) }, max = System.currentTimeMillis() + 60_000)
            if (d.savedID == null) { RowDivider(); ToggleRow(tr("Save to My foods"), save) { save = it } }
        }
    }
}

@Composable
private fun NumberField(title: String, text: String, onChange: (String) -> Unit, unit: String) = com.wateen.android.ui.NumberRow(title, text, onChange, unit)

// MARK: - Barcode

@Composable
fun BarcodeLookupSheet(onDismiss: () -> Unit, onFound: (FoodItem) -> Unit) = WSheet(onDismiss) {
    val c = W.colors
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var code by remember { mutableStateOf("") }
    var looking by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    // Set when the code isn't in Open Food Facts, to offer logging it by hand.
    var notFound by remember { mutableStateOf<String?>(null) }
    var granted by remember { mutableStateOf(ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    val hasCamera = ctx.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)
    DisposableEffect(Unit) { if (hasCamera && !granted) ask.launch(Manifest.permission.CAMERA); onDispose {} }

    fun lookup() {
        val url = OpenFoodFacts.productURL(code.latinDigits())
        if (url == null) { message = "That doesn't look like a barcode."; return }
        looking = true; message = null; notFound = null
        scope.launch {
            val body = withContext(Dispatchers.IO) {
                runCatching {
                    val conn = URL(url).openConnection() as HttpURLConnection
                    conn.setRequestProperty("User-Agent", "Wateen/0.1 (personal Android app)")
                    conn.connectTimeout = 15_000; conn.readTimeout = 20_000
                    (if (conn.responseCode >= 400) conn.errorStream else conn.inputStream)?.bufferedReader()?.use { it.readText() } ?: ""
                }.getOrNull()
            }
            looking = false
            if (body == null) { message = "Couldn't reach Open Food Facts. Check the Wi-Fi."; return@launch }
            val item = OpenFoodFacts.parse(body, code.latinDigits())
            if (item != null) onFound(item)
            else { message = "Not in Open Food Facts yet. Enter it by hand and save it to My foods so the next scan finds it."; notFound = code.latinDigits() }
        }
    }

    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    Column(Modifier.fillMaxWidth().background(c.background)) {
        InlineBar("Scan a barcode", leading = { CancelButton(onDismiss) })
        Column(Modifier.fillMaxWidth().padding(horizontal = Spacing.gutter).padding(bottom = bottom + 24.dp),
            verticalArrangement = Arrangement.spacedBy(Spacing.m), horizontalAlignment = Alignment.CenterHorizontally) {
            if (hasCamera && granted) {
                BarcodeScanner(Modifier.fillMaxWidth().height(340.dp).clip(RoundedCornerShape(Radius.card))) { found ->
                    if (!looking) { code = found; lookup() }
                }
            } else PendingNote("The camera scanner isn't available here. Type the number under the barcode instead.")
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
                RaisedField(code, { code = it }, "Barcode number", Modifier.weight(1f), KeyboardType.Number)
                SecondaryButton(tr("Look up"), enabled = code.latinDigits().length >= 6 && !looking) { lookup() }
            }
            if (looking) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                WateenSpinner(18.dp); WText(tr("Looking up %@…", code).displayDigits(), style = Type.footnote, color = c.textSecondary)
            }
            message?.let { WText(tr(it), style = Type.footnote, color = c.textSecondary, align = TextAlign.Center) }
            notFound?.let { missing ->
                SecondaryButton(tr("Enter it by hand")) {
                    onFound(FoodItem(name = "", serving = "1 serving", kcal = 0.0, protein = 0.0, carbs = 0.0, fat = 0.0, barcode = missing))
                }
            }
        }
    }
}

/** Live camera barcode scanner (CameraX + on-device ML Kit). */
@androidx.annotation.OptIn(ExperimentalGetImage::class)
@Composable
fun BarcodeScanner(modifier: Modifier, onCode: (String) -> Unit) {
    val ctx = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val preview = remember { PreviewView(ctx).apply { scaleType = PreviewView.ScaleType.FILL_CENTER } }
    var last by remember { mutableStateOf<String?>(null) }
    DisposableEffect(owner) {
        val executor = Executors.newSingleThreadExecutor()
        val scanner = BarcodeScanning.getClient(BarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_EAN_13, Barcode.FORMAT_EAN_8, Barcode.FORMAT_UPC_E, Barcode.FORMAT_UPC_A, Barcode.FORMAT_CODE_128).build())
        val future = ProcessCameraProvider.getInstance(ctx)
        future.addListener({
            val provider = future.get()
            val p = Preview.Builder().build().also { it.surfaceProvider = preview.surfaceProvider }
            val analysis = ImageAnalysis.Builder().setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
            analysis.setAnalyzer(executor) { proxy ->
                val media = proxy.image
                if (media == null) { proxy.close(); return@setAnalyzer }
                scanner.process(InputImage.fromMediaImage(media, proxy.imageInfo.rotationDegrees))
                    .addOnSuccessListener { codes ->
                        val v = codes.firstNotNullOfOrNull { it.rawValue }
                        if (v != null && v != last) {
                            last = v
                            haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                            onCode(v)
                        }
                    }
                    .addOnCompleteListener { proxy.close() }
            }
            runCatching { provider.unbindAll(); provider.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, p, analysis) }
        }, ContextCompat.getMainExecutor(ctx))
        onDispose {
            runCatching { future.get().unbindAll() }
            scanner.close(); executor.shutdown()
        }
    }
    AndroidView({ preview }, modifier)
}

// MARK: - AI: describe or photo

private val saudiAddendum = "\nWrite \"name\" and \"note\" in natural Saudi Arabic (e.g. \"كبسة دجاج ولبن\", \"افترضت صحن متوسط\"), not formal Arabic."

private suspend fun estimate(text: String, image: ByteArray? = null): Result<Draft> = runCatching {
    val client = AIStore.client ?: throw AIError.NotConfigured
    val reply = AIStore.complete(client, MealEstimate.instructions + (if (L10n.isArabic) saudiAddendum else ""),
        listOf(AIMessage(AIMessage.Role.USER, text, image)), maxTokens = 3000, effort = "low")
    val e = MealEstimate.parse(reply.latinDigits()) ?: throw Unreadable
    Draft.of(e)
}

private object Unreadable : Exception()

private fun errorText(e: Throwable) = if (e === Unreadable) tr("The AI's answer wasn't readable. Try again.") else aiErrorText(e)

@Composable
fun DescribeMealSheet(onDismiss: () -> Unit, onEstimate: (Draft) -> Unit) = WSheet(onDismiss) {
    val c = W.colors
    val scope = rememberCoroutineScope()
    var text by remember { mutableStateOf("") }
    var working by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    FormScreen("Describe your meal", leading = { CancelButton(onDismiss) }, trailing = {
        if (working) Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) { WateenSpinner(18.dp) }
        else GlassText(tr("Estimate"), enabled = text.isNotBlank()) {
            working = true; error = null
            scope.launch { estimate(text).onSuccess(onEstimate).onFailure { error = errorText(it) }; working = false }
        }
    }) {
        FormSection(footerContent = {
            WText(error ?: tr("Your AI estimates calories and macros. English or Arabic both work."), style = Type.footnote,
                color = if (error == null) c.textSecondary else c.alert)
        }) {
            FormRow(minHeight = 96.dp) {
                WTextField(text, { text = it }, "e.g. a plate of chicken kabsa and a laban, or نص دجاج مع رز", Modifier.weight(1f).padding(vertical = 12.dp),
                    singleLine = false, minLines = 3)
            }
        }
    }
}

@Composable
fun PhotoMealSheet(onDismiss: () -> Unit, onEstimate: (Draft) -> Unit) = WSheet(onDismiss) {
    val c = W.colors
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var image by remember { mutableStateOf<Bitmap?>(null) }
    var extra by remember { mutableStateOf("") }
    var working by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    fun load(uri: Uri) { image = runCatching { decodePhoto(ctx, uri) }.getOrNull() }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> uri?.let(::load) }
    val shot = remember {
        File(ctx.cacheDir, "photos").apply { mkdirs() }.let { File(it, "meal.jpg") }
            .let { FileProvider.getUriForFile(ctx, ctx.packageName + ".files", it) }
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok -> if (ok) load(shot) }
    val hasCamera = ctx.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Column(Modifier.fillMaxWidth().background(c.background)) {
        InlineBar("Photo of your meal", leading = { CancelButton(onDismiss) })
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = Spacing.gutter).padding(bottom = bottom + 24.dp),
            verticalArrangement = Arrangement.spacedBy(Spacing.m), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.fillMaxWidth().height(260.dp).clip(RoundedCornerShape(Radius.card)).background(c.raised), contentAlignment = Alignment.Center) {
                val img = image
                if (img != null) Image(img.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                else Icon(Sym("fork.knife.circle"), null, tint = c.textTertiary, modifier = Modifier.size(54.dp))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
                if (hasCamera) SecondaryButton(tr("Camera"), Modifier.weight(1f), leading = Sym("camera.fill")) { camera.launch(shot) }
                SecondaryButton(tr("Library"), Modifier.weight(1f), leading = Sym("photo.on.rectangle")) {
                    pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }
            }
            RaisedField(extra, { extra = it }, "Anything to add? e.g. half portion, no rice", Modifier.fillMaxWidth())
            PrimaryButton(tr(if (working) "Estimating…" else "Estimate"), Modifier.fillMaxWidth(), enabled = image != null && !working) {
                val jpeg = image?.let(::jpeg) ?: return@PrimaryButton
                working = true; error = null
                val prompt = "Estimate this meal." + (if (extra.isEmpty()) "" else " Note from me: $extra")
                scope.launch { estimate(prompt, jpeg).onSuccess(onEstimate).onFailure { error = errorText(it) }; working = false }
            }
            error?.let { WText(it, style = Type.footnote, color = c.alert) }
            WText(tr("The photo goes to your AI provider for this estimate and isn't stored by Wateen."), style = Type.caption,
                color = c.textTertiary, align = TextAlign.Center)
        }
    }
}

/** Decodes a picked photo at most 2048 px on the long side (memory), upright. */
fun decodePhoto(ctx: android.content.Context, uri: Uri): Bitmap =
    ImageDecoder.decodeBitmap(ImageDecoder.createSource(ctx.contentResolver, uri)) { decoder, info, _ ->
        val s = max(info.size.width, info.size.height)
        if (s > 2048) decoder.setTargetSampleSize(s / 2048)
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
    }

/** Longest side 1024 px, JPEG 0.7: small enough to send fast on Wi-Fi. */
fun jpeg(image: Bitmap): ByteArray {
    val scale = minOf(1f, 1024f / max(image.width, image.height))
    val b = if (scale < 1f) Bitmap.createScaledBitmap(image, (image.width * scale).toInt(), (image.height * scale).toInt(), true) else image
    return ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.JPEG, 70, it) }.toByteArray()
}
