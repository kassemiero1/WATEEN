package com.wateen.android.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
    visual: androidx.compose.ui.text.input.VisualTransformation = androidx.compose.ui.text.input.VisualTransformation.None,
) {
    val c = W.colors
    BasicTextField(
        value = value, onValueChange = onChange, modifier = modifier,
        singleLine = singleLine, minLines = minLines, visualTransformation = visual,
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
fun DateTimeRow(title: String, millis: Long, onChange: (Long) -> Unit, max: Long? = null, withTime: Boolean = true, withDate: Boolean = true, inCard: Boolean = false) {
    var pickDate by remember { mutableStateOf(false) }
    var pickTime by remember { mutableStateOf(false) }
    if (inCard) Labeled(title) {
        if (withDate) PickerCapsule(Fmt.date(millis)) { pickDate = true }
        if (withTime) PickerCapsule(Fmt.time(millis)) { pickTime = true }
    } else FormRow {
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

/** The time wheels in a short sheet with the title and Done (TimeWheels). */
@Composable
fun TimeDialog(title: String, minutes: Int, onDismiss: () -> Unit, onSet: (Int) -> Unit) = WSheet(onDismiss) {
    var m by remember { mutableStateOf(minutes) }
    Column(Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
        InlineBar(title, trailing = { GlassText(tr("Done")) { onSet(m); onDismiss() } })
        TimeWheelPicker(m, { m = it }, Modifier.fillMaxWidth().padding(horizontal = Spacing.gutter))
    }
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

// MARK: Wheels (UIPickerView style)

/**
 * One iOS-style wheel: rows scroll and snap, the middle row is the value,
 * rows fade toward the edges, and the middle sits on a rounded band.
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun <T> Wheel(items: List<T>, selected: T, label: (T) -> String, modifier: Modifier = Modifier, cyclic: Boolean = false, onSelect: (T) -> Unit) {
    val rowH = 34.dp
    val visible = 5
    val repeats = if (cyclic) 200 else 1
    val count = items.size * repeats
    val base = if (cyclic) items.size * (repeats / 2) else 0
    val start = base + items.indexOf(selected).coerceAtLeast(0)
    val state = androidx.compose.foundation.lazy.rememberLazyListState(start)
    val fling = androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior(state)
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    // The row nearest the middle is the value.
    val centre by androidx.compose.runtime.remember { androidx.compose.runtime.derivedStateOf { state.firstVisibleItemIndex + if (state.firstVisibleItemScrollOffset > 0) 1 else 0 } }
    androidx.compose.runtime.LaunchedEffect(centre) {
        val v = items[Math.floorMod(centre, items.size)]
        if (v != selected) { onSelect(v); haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove) }
    }
    androidx.compose.runtime.LaunchedEffect(selected) {
        val want = items.indexOf(selected)
        if (want >= 0 && Math.floorMod(centre, items.size) != want && !state.isScrollInProgress) {
            val target = if (cyclic) centre - Math.floorMod(centre, items.size) + want else want
            state.scrollToItem(target)
        }
    }
    Box(modifier.height(rowH * visible), contentAlignment = Alignment.Center) {
        Box(Modifier.fillMaxWidth().height(rowH).clip(RoundedCornerShape(8.dp)).background(W.colors.raised))
        androidx.compose.foundation.lazy.LazyColumn(
            state = state, flingBehavior = fling, modifier = Modifier.fillMaxWidth().height(rowH * visible),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = rowH * (visible / 2)),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            items(count) { i ->
                val dist = kotlin.math.abs(i - centre)
                WText(label(items[Math.floorMod(i, items.size)]), Modifier.height(rowH).padding(top = 5.dp),
                    style = Type.title3.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Normal, fontFeatureSettings = "tnum"),
                    color = if (dist == 0) W.colors.textPrimary else W.colors.textTertiary.copy(alpha = if (dist == 1) 0.9f else 0.45f), maxLines = 1)
            }
        }
    }
}

/** Hour (1-12), minute and AM/PM wheels in the chosen digits, left to right in both languages like a clock. */
@Composable
fun TimeWheelPicker(minutes: Int, onChange: (Int) -> Unit, modifier: Modifier = Modifier) {
    val h12 = ((minutes / 60) % 12).let { if (it == 0) 12 else it }
    val pm = minutes >= 12 * 60
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(modifier, horizontalArrangement = Arrangement.Center) {
            Wheel((1..12).toList(), h12, { it.toString().displayDigits() }, Modifier.widthIn(max = 90.dp).weight(1f), cyclic = true) { h ->
                onChange(((h % 12) + (if (pm) 12 else 0)) * 60 + minutes % 60)
            }
            Wheel((0..59).toList(), minutes % 60, { "%02d".format(it).displayDigits() }, Modifier.widthIn(max = 90.dp).weight(1f), cyclic = true) { m ->
                onChange((minutes / 60) * 60 + m)
            }
            Wheel(listOf(false, true), pm, { tr(if (it) "PM" else "AM") }, Modifier.widthIn(max = 90.dp).weight(1f)) { p ->
                onChange(((minutes / 60) % 12 + (if (p) 12 else 0)) * 60 + minutes % 60)
            }
        }
    }
}
