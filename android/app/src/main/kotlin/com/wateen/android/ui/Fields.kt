package com.wateen.android.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.material3.AlertDialog
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.wateen.android.l10n.Fmt
import com.wateen.android.l10n.displayDigits
import com.wateen.android.l10n.latinDigits
import com.wateen.android.l10n.tr
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

// MARK: Text fields, number fields, date and time pickers

/** A plain text field (SwiftUI TextField in a Form row), placeholder in the tertiary color. */
@Composable
fun WTextField(
    value: String,
    onChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    keyboard: KeyboardType = KeyboardType.Text,
    singleLine: Boolean = true,
    minLines: Int = 1,
    align: TextAlign = TextAlign.Start,
    style: androidx.compose.ui.text.TextStyle = Type.body,
) {
    val c = W.colors
    BasicTextField(
        value = value, onValueChange = onChange, modifier = modifier,
        singleLine = singleLine, minLines = minLines,
        textStyle = style.copy(color = c.textPrimary, textAlign = align),
        cursorBrush = SolidColor(c.brand),
        keyboardOptions = KeyboardOptions(keyboardType = keyboard),
        decorationBox = { inner ->
            Box(contentAlignment = if (align == TextAlign.End) Alignment.CenterEnd else Alignment.CenterStart) {
                if (value.isEmpty()) WText(tr(placeholder), style = style, color = c.textTertiary, align = align, modifier = Modifier.fillMaxWidth())
                inner()
            }
        },
    )
}

/** A text field on a raised rounded background (outside forms). */
@Composable
fun RaisedField(value: String, onChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier, keyboard: KeyboardType = KeyboardType.Text) {
    Box(modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(12.dp)).background(W.colors.raised).padding(horizontal = Spacing.s),
        contentAlignment = Alignment.CenterStart) {
        WTextField(value, onChange, placeholder, Modifier.fillMaxWidth(), keyboard)
    }
}

/** A text row in a form. */
@Composable
fun TextRow(value: String, onChange: (String) -> Unit, placeholder: String, keyboard: KeyboardType = KeyboardType.Text, singleLine: Boolean = true, minLines: Int = 1) {
    FormRow { WTextField(value, onChange, placeholder, Modifier.weight(1f), keyboard, singleLine, minLines) }
}

/** Parses a typed number in either digit set; null when empty or not a number. */
fun parseNumber(s: String): Double? = s.latinDigits().replace(",", ".").trim().toDoubleOrNull()

/** A typed number shown without a trailing ".0". */
fun numberText(v: Double?): String = when {
    v == null -> ""
    v == Math.floor(v) && kotlin.math.abs(v) < 1e12 -> v.toLong().toString()
    else -> v.toString()
}

/** Number row: title, right-aligned field, unit (Form numberField). */
@Composable
fun NumberRow(title: String, text: String, onChange: (String) -> Unit, unit: String) {
    FormRow {
        WText(tr(title), style = Type.body, modifier = Modifier.weight(1f))
        WTextField(text, onChange, "0".displayDigits(), Modifier.widthIn(min = 60.dp, max = 100.dp), KeyboardType.Decimal, align = TextAlign.End)
        WText(tr(unit), style = Type.body, color = W.colors.textSecondary)
    }
}

// MARK: Date and time

/** The compact capsule the iPhone's date picker shows. */
@Composable
fun PickerCapsule(text: String, onClick: () -> Unit) {
    WText(text, Modifier.clip(CircleShape).background(W.colors.raised).clickable(role = Role.Button, onClick = onClick)
        .padding(horizontal = 12.dp, vertical = 7.dp), style = Type.body.copy(fontFeatureSettings = "tnum"), maxLines = 1)
}

/**
 * Date (and time) row, Gregorian, in the chosen digits (WDatePicker.swift).
 * [millis] is the chosen moment; [max] caps it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateTimeRow(title: String, millis: Long, onChange: (Long) -> Unit, max: Long? = null, withTime: Boolean = true, withDate: Boolean = true) {
    var pickDate by remember { mutableStateOf(false) }
    var pickTime by remember { mutableStateOf(false) }
    FormRow {
        WText(tr(title), style = Type.body, modifier = Modifier.weight(1f))
        if (withDate) PickerCapsule(Fmt.date(millis)) { pickDate = true }
        if (withTime) PickerCapsule(Fmt.time(millis)) { pickTime = true }
    }
    if (pickDate) {
        val z = Instant.ofEpochMilli(millis).atZone(Fmt.zone)
        val state = rememberDatePickerState(
            initialSelectedDateMillis = z.toLocalDate().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean =
                    max == null || utcTimeMillis <= LocalDate.ofInstant(Instant.ofEpochMilli(max), Fmt.zone).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
            },
        )
        DatePickerDialog(
            onDismissRequest = { pickDate = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { sel ->
                        val d = Instant.ofEpochMilli(sel).atZone(ZoneOffset.UTC).toLocalDate()
                        var out = z.with(d).toInstant().toEpochMilli()
                        if (max != null) out = minOf(out, max)
                        onChange(out)
                    }
                    pickDate = false
                }) { WText(tr("Done"), color = W.colors.brand, style = Type.headline) }
            },
            dismissButton = { TextButton(onClick = { pickDate = false }) { WText(tr("Cancel"), color = W.colors.brand) } },
            colors = DatePickerDefaults.colors(containerColor = W.colors.surface),
        ) { DatePicker(state, showModeToggle = false) }
    }
    if (pickTime) TimeDialog(title, (Instant.ofEpochMilli(millis).atZone(Fmt.zone).let { it.hour * 60 + it.minute }), onDismiss = { pickTime = false }) { m ->
        val z = Instant.ofEpochMilli(millis).atZone(Fmt.zone).withHour(m / 60).withMinute(m % 60).withSecond(0)
        var out = z.toInstant().toEpochMilli()
        if (max != null) out = minOf(out, max)
        onChange(out)
    }
}

/** Hour, minute and AM/PM, read left to right in both languages like a clock (TimeWheelPicker). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimeDialog(title: String, minutes: Int, onDismiss: () -> Unit, onSet: (Int) -> Unit) {
    val state = rememberTimePickerState(minutes / 60, minutes % 60, is24Hour = false)
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = W.colors.surface,
        title = { WText(tr(title), style = Type.headline) },
        text = {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                TimePicker(state, colors = TimePickerDefaults.colors(selectorColor = W.colors.brand))
            }
        },
        confirmButton = { TextButton(onClick = { onSet(state.hour * 60 + state.minute); onDismiss() }) { WText(tr("Done"), color = W.colors.brand, style = Type.headline) } },
        dismissButton = { TextButton(onClick = onDismiss) { WText(tr("Cancel"), color = W.colors.brand) } },
    )
}

/** Time-of-day row (TimeField.swift): title and a capsule with the time. */
@Composable
fun TimeRow(title: String, minutes: Int, onChange: (Int) -> Unit, labelsHidden: Boolean = false) {
    var editing by remember { mutableStateOf(false) }
    FormRow {
        if (!labelsHidden) WText(tr(title), style = Type.body, modifier = Modifier.weight(1f))
        PickerCapsule(Fmt.time(minutes)) { editing = true }
    }
    if (editing) TimeDialog(title, minutes, onDismiss = { editing = false }, onSet = onChange)
}

/** Just the capsule, for use inside cards. */
@Composable
fun TimeCapsule(title: String, minutes: Int, onChange: (Int) -> Unit) {
    var editing by remember { mutableStateOf(false) }
    PickerCapsule(Fmt.time(minutes)) { editing = true }
    if (editing) TimeDialog(title, minutes, onDismiss = { editing = false }, onSet = onChange)
}

/** Label with trailing content on one line, inside cards (LabeledContent). */
@Composable
fun Labeled(title: String, modifier: Modifier = Modifier, trailing: @Composable () -> Unit) {
    Row(modifier.fillMaxWidth().heightIn(min = 36.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        WText(tr(title), style = Type.subheadline, modifier = Modifier.weight(1f))
        trailing()
    }
}

/** A column with a fixed gap, for card bodies. */
@Composable
fun Stack(gap: Dp = Spacing.s, modifier: Modifier = Modifier, content: @Composable () -> Unit) =
    Column(modifier, verticalArrangement = Arrangement.spacedBy(gap)) { content() }

/** The always-visible search field under a sheet's title (searchable, navigationBarDrawer). */
@Composable
fun SearchField(value: String, onChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier) {
    val c = W.colors
    Row(modifier.fillMaxWidth().heightIn(min = 40.dp).clip(RoundedCornerShape(20.dp)).background(c.raised).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        androidx.compose.material3.Icon(Sym("magnifyingglass"), null, tint = c.textSecondary, modifier = Modifier.padding(vertical = 10.dp).size(18.dp))
        WTextField(value, onChange, placeholder, Modifier.weight(1f))
        if (value.isNotEmpty()) androidx.compose.material3.Icon(Sym("xmark.circle.fill"), tr("Clear"), tint = c.textTertiary,
            modifier = Modifier.size(18.dp).clip(CircleShape).clickable { onChange("") })
    }
}
