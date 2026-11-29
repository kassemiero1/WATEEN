package com.wateen.android.ui.settings

import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.wateen.android.BuildConfig
import com.wateen.android.R
import com.wateen.android.data.AIStore
import com.wateen.android.data.Appearance
import com.wateen.android.data.BandStore
import com.wateen.android.data.Prefs
import com.wateen.android.data.RamadanMode
import com.wateen.android.data.RamadanSchedule
import com.wateen.android.data.S
import com.wateen.android.data.Sex
import com.wateen.android.data.StringPref
import com.wateen.android.data.rememberNotificationAsk
import com.wateen.android.l10n.AppDigits
import com.wateen.android.l10n.AppLanguage
import com.wateen.android.l10n.Fmt
import com.wateen.android.l10n.L10n
import com.wateen.android.l10n.displayDigits
import com.wateen.android.l10n.tr
import com.wateen.android.ui.ButtonRow
import com.wateen.android.ui.ContentRow
import com.wateen.android.ui.FormRow
import com.wateen.android.ui.FormScreen
import com.wateen.android.ui.FormSection
import com.wateen.android.ui.GlassText
import com.wateen.android.ui.LocalDismiss
import com.wateen.android.ui.LocalNav
import com.wateen.android.ui.NavRow
import com.wateen.android.ui.PickerRow
import com.wateen.android.ui.RowDivider
import com.wateen.android.ui.Segmented
import com.wateen.android.ui.Spacing
import com.wateen.android.ui.StepperRow
import com.wateen.android.ui.Sym
import com.wateen.android.ui.TextRow
import com.wateen.android.ui.TimeRow
import com.wateen.android.ui.ToggleRow
import com.wateen.android.ui.Type
import com.wateen.android.ui.W
import com.wateen.android.ui.WSheet
import com.wateen.android.ui.WText
import com.wateen.android.ui.coach.AISettingsScreen
import com.wateen.android.ui.importer.HealthConnectImportScreen
import com.wateen.android.ui.importer.WhoopImportScreen
import com.wateen.core.nutrition.ActivityLevel
import com.wateen.core.nutrition.BiologicalSex
import com.wateen.core.nutrition.EnergyTarget
import com.wateen.core.nutrition.WeightGoal
import kotlin.math.abs

// MARK: - Settings (SettingsView.swift)
//
// The native grouped form: a utility screen, so the familiar system look.

/** Settings > App icon. Each choice is a launcher alias; one is enabled at a time. */
enum class AppIconChoice(val raw: String, val title: String, val alias: String, val preview: Int) {
    AUTOMATIC("automatic", "Automatic", ".IconAutomatic", R.drawable.icon_preview_light),
    LIGHT("light", "Light (appearance)", ".IconLight", R.drawable.icon_preview_light),
    DARK("dark", "Dark", ".IconDark", R.drawable.icon_preview_dark);

    companion object {
        var storedRaw by StringPref("ui.appIcon", "automatic")
        val current: AppIconChoice get() = entries.firstOrNull { it.raw == storedRaw } ?: AUTOMATIC

        fun apply(ctx: Context, choice: AppIconChoice): Boolean = runCatching {
            val pm = ctx.packageManager
            // Enable the new one first so the launcher always has an entry.
            pm.setComponentEnabledSetting(ComponentName(ctx.packageName, ctx.packageName + choice.alias),
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP)
            for (o in entries) if (o != choice) pm.setComponentEnabledSetting(ComponentName(ctx.packageName, ctx.packageName + o.alias),
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP)
            true
        }.getOrDefault(false)
    }
}

/** Settings, shown as a sheet from Today's gear. */
@Composable
fun SettingsSheet(onDismiss: () -> Unit) = WSheet(onDismiss) { SettingsScreen() }

@Composable
fun SettingsScreen() {
    val c = W.colors
    val ctx = LocalContext.current
    val nav = LocalNav.current
    val dismiss = LocalDismiss.current
    val activity = ctx as? Activity
    var healthNote by remember { mutableStateOf<String?>(null) }
    var languageChanged by remember { mutableStateOf(false) }
    var iconError by remember { mutableStateOf(false) }
    var appIcon by remember { mutableStateOf(AppIconChoice.current) }
    val askNotify = rememberNotificationAsk { ok -> if (!ok) S.recoveryReady = false }
    val sex = S.sex
    val goal = WeightGoal.of(S.weightGoalRaw)
    val activityLevel = ActivityLevel.of(S.activityRaw)
    val target = EnergyTarget(if (sex == Sex.WOMAN) BiologicalSex.FEMALE else BiologicalSex.MALE, S.age, S.heightCm, S.weightKg, activityLevel, goal)

    // Goals and Ramadan times show on the home-screen widget.
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { com.wateen.android.data.WidgetSync.update() } }

    FormScreen("Settings", trailing = { GlassText(tr("Done")) { dismiss?.invoke() } }) {
        FormSection(footer = "Connect your own Claude, ChatGPT or Gemini to switch on Coach and AI meal logging.") {
            NavRow(tr("AI"), value = tr(if (S.aiConnected) AIStore.provider.title else "Not connected"), icon = Sym("sparkles")) {
                nav.push("ai") { AISettingsScreen() }
            }
        }

        FormSection(footer = "Moving from the Whoop app, or have years of sleep in Apple Health? Bring your history over from their data exports.") {
            // Read the stamp so the row updates after an import or removal.
            @Suppress("UNUSED_VARIABLE") val stamp = BandStore.importStamp
            NavRow(tr("Import from Whoop"), value = if (BandStore.savedImport() == null) null else tr("Imported"), icon = Sym("square.and.arrow.down")) {
                nav.push("whoopImport") { WhoopImportScreen() }
            }
            RowDivider(52.dp)
            NavRow(tr("Import from Apple Health"), value = if (!BandStore.hasHealthImport) null else tr("Imported"), icon = Sym("heart.text.square")) {
                nav.push("healthImport") { HealthConnectImportScreen() }
            }
        }

        HealthConnectSection(note = healthNote, onNote = { healthNote = it })

        FormSection("Morning notification", footer = "One quiet notification when last night has synced and your recovery is scored.") {
            ToggleRow(tr("Recovery ready"), S.recoveryReady) { on -> S.recoveryReady = on; if (on) askNotify() }
        }

        val lang = AppLanguage.resolved(S.language)
        FormSection("Language", footer = if (languageChanged) "Done. A few system texts, like Siri and notifications, switch the next time you open Wateen."
            else "Arabic switches the whole app to right-to-left, and lets you pick how numbers look.") {
            PickerRow(tr("Language"), AppLanguage.choices, lang, { it.nativeName }) { l ->
                if (l == lang) return@PickerRow
                S.language = l.raw; languageChanged = true
                activity?.let { L10n.refresh(it); it.recreate() }
            }
            // Arabic-Indic digits only make sense in Arabic; English always uses 123.
            if (lang == AppLanguage.ARABIC) {
                RowDivider()
                PickerRow(tr("Digits"), AppDigits.entries, AppDigits.of(S.digits), { it.sample }) { d ->
                    S.digits = d.raw
                    activity?.let { L10n.refresh(it); it.recreate() }
                }
            }
        }

        BackupSection()
        DemoSection()

        FormSection("Appearance") {
            ContentRow {
                Segmented(Appearance.entries.map { tr(it.title) }, Appearance.entries.indexOf(S.appearance), Modifier.fillMaxWidth()) { S.appearance = Appearance.entries[it] }
            }
        }

        FormSection("App icon", footer = if (iconError) "iOS didn't allow the icon change. Try again." else "Automatic follows your iPhone's light or dark icon style.") {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(Spacing.m)) {
                for (choice in AppIconChoice.entries) {
                    val on = appIcon == choice
                    Column(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).semantics { selected = on }
                        .clickable(role = Role.Button) {
                            val previous = appIcon
                            appIcon = choice
                            val ok = AppIconChoice.apply(ctx, choice)
                            iconError = !ok
                            if (ok) AppIconChoice.storedRaw = choice.raw else appIcon = previous   // don't keep a choice Android refused
                        }.padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Image(painterResource(choice.preview), null, Modifier.size(60.dp).clip(RoundedCornerShape(14.dp))
                            .border(BorderStroke(if (on) 2.5.dp else 1.dp, if (on) c.brand else c.separator), RoundedCornerShape(14.dp)))
                        WText(tr(choice.title), style = Type.captionSemibold, color = if (on) c.brand else c.textSecondary)
                    }
                }
            }
        }

        FormSection("You") {
            TextRow(S.name, { S.name = it }, tr("Your first name"))
            RowDivider()
            PickerRow(tr("Sex"), listOf(Sex.UNSET, Sex.MAN, Sex.WOMAN), sex, { tr(when (it) { Sex.UNSET -> "Not set"; Sex.MAN -> "Male"; Sex.WOMAN -> "Female" }) }) { S.sex = it }
            if (sex == Sex.WOMAN) { RowDivider(); ToggleRow(tr("Cycle tracking"), S.featureCycle) { S.featureCycle = it } }
            RowDivider()
            ToggleRow(tr("Caffeine"), S.featureCaffeine) { S.featureCaffeine = it }
            RowDivider()
            ToggleRow(tr("Hijri date"), S.featureHijri) { S.featureHijri = it }
            RowDivider()
            ButtonRow(tr("Run setup again")) { S.onboarded = false; dismiss?.invoke() }
        }

        FormSection("Body and calories", footer = tr(goal.detail) + " " + tr("Mifflin-St Jeor resting energy (%lld kcal) times your activity, then adjusted for your goal. Carbs %lld g and fat %lld g fill the rest.",
            target.restingKcal.toInt(), target.carbsG.toInt(), target.fatG.toInt())) {
            StepperRow(tr("Born in"), S.birthYear.toString().displayDigits(), S.birthYear > 1930, S.birthYear < 2015, { S.birthYear -= 1 }, { S.birthYear += 1 })
            RowDivider()
            StepperRow(tr("Height"), tr("%lld cm", S.heightCm.toInt()), S.heightCm > 120, S.heightCm < 230, { S.heightCm -= 1 }, { S.heightCm += 1 })
            RowDivider()
            StepperRow(tr("Weight"), tr("%lld kg", S.weightKg.toInt()), S.weightKg > 35, S.weightKg < 220, { S.weightKg -= 1 }, { S.weightKg += 1 })
            RowDivider()
            PickerRow(tr("Activity"), ActivityLevel.entries, activityLevel, { tr(it.title) }) { S.activityRaw = it.raw }
            RowDivider()
            PickerRow(tr("Goal"), WeightGoal.entries, goal, { tr(it.title) }) { S.weightGoalRaw = it.raw }
            RowDivider()
            ButtonRow(tr("Use %lld kcal · %lld g protein", target.kcal.toInt(), target.proteinG.toInt()), enabled = sex != Sex.UNSET) {
                // Keep within the steppers' ranges so the first tap doesn't jump.
                S.kcalGoal = target.kcal.coerceIn(1200.0, 4500.0); S.proteinGoal = target.proteinG.coerceIn(40.0, 300.0)
                S.carbsGoal = target.carbsG.coerceIn(50.0, 500.0); S.fatGoal = target.fatG.coerceIn(20.0, 200.0)
            }
            if (sex == Sex.UNSET) ContentRow { WText(tr("Set Sex above for an accurate target."), style = Type.caption, color = c.textSecondary) }
        }

        FormSection("Ramadan", footer = "Automatic turns on with the Hijri month. Set the times from your local mosque; iftar follows Riyadh sunset until you change it.") {
            PickerRow(tr("Ramadan mode"), RamadanMode.entries, S.ramadanMode, { tr(it.title) }) { S.ramadanMode = it }
            RowDivider()
            TimeRow("Suhoor ends", if (S.suhoorEnd >= 0) S.suhoorEnd else RamadanSchedule.suhoorEnd, { S.suhoorEnd = it })
            RowDivider()
            TimeRow("Iftar", if (S.iftarTime >= 0) S.iftarTime else RamadanSchedule.iftar(), { S.iftarTime = it })
            if (S.iftarTime >= 0) { RowDivider(); ButtonRow(tr("Use sunset in Riyadh for iftar")) { S.iftarTime = -1 } }
        }

        FormSection("Hijri date", footer = "Based on the Umm al-Qura calendar. Adjust if your country follows a local moon sighting.") {
            val adj = S.hijriAdjustment
            StepperRow(tr("Adjustment"), if (adj == 0) tr("None") else (if (adj > 0) "+" else "−") + tr(if (abs(adj) == 1) "%lld day" else "%lld days", abs(adj)),
                adj > -2, adj < 2, { S.hijriAdjustment -= 1 }, { S.hijriAdjustment += 1 })
        }

        FormSection("Nutrition", footer = "Most adults clear half their caffeine in about 5 hours, but it ranges from 3 to 7. Once the band is paired, Wateen can learn yours from sleep data.") {
            StepperRow(tr("Daily water goal"), Fmt.water(S.waterGoal), S.waterGoal > 1000, S.waterGoal < 5000, { S.waterGoal -= 250 }, { S.waterGoal += 250 })
            RowDivider()
            StepperRow(tr("Caffeine half-life"), Fmt.durationHours(S.caffeineHalfLife), S.caffeineHalfLife > 3, S.caffeineHalfLife < 8, { S.caffeineHalfLife -= 0.5 }, { S.caffeineHalfLife += 0.5 })
            RowDivider()
            StepperRow(tr("Sleep-friendly level"), Fmt.mg(S.caffeineThreshold), S.caffeineThreshold > 20, S.caffeineThreshold < 150, { S.caffeineThreshold -= 10 }, { S.caffeineThreshold += 10 })
            RowDivider()
            StepperRow(tr("Daily calories"), Fmt.kcal(S.kcalGoal), S.kcalGoal > 1200, S.kcalGoal < 4500, { S.kcalGoal = maxOf(1200.0, S.kcalGoal - 50) }, { S.kcalGoal = minOf(4500.0, S.kcalGoal + 50) })
            RowDivider()
            StepperRow(tr("Protein"), Fmt.grams(S.proteinGoal), S.proteinGoal > 40, S.proteinGoal < 300, { S.proteinGoal = maxOf(40.0, S.proteinGoal - 5) }, { S.proteinGoal = minOf(300.0, S.proteinGoal + 5) })
            RowDivider()
            StepperRow(tr("Carbs"), Fmt.grams(S.carbsGoal), S.carbsGoal > 50, S.carbsGoal < 500, { S.carbsGoal = maxOf(50.0, S.carbsGoal - 10) }, { S.carbsGoal = minOf(500.0, S.carbsGoal + 10) })
            RowDivider()
            StepperRow(tr("Fat"), Fmt.grams(S.fatGoal), S.fatGoal > 20, S.fatGoal < 200, { S.fatGoal = maxOf(20.0, S.fatGoal - 5) }, { S.fatGoal = minOf(200.0, S.fatGoal + 5) })
        }

        FormSection("About") {
            FormRow {
                WText(tr("Version"), style = Type.body, modifier = Modifier.weight(1f))
                WText(BuildConfig.VERSION_NAME.displayDigits(), style = Type.body, color = c.textSecondary)
            }
            RowDivider()
            ContentRow { WText(tr("Wateen is open source. Everything is computed and stored on this iPhone."), style = Type.footnote, color = c.textSecondary) }
        }
    }
}
