package com.wateen.android.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBackIos
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.UnfoldMore
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.wateen.android.l10n.tr

// MARK: Navigation, screens, sheets and forms
//
// The iPhone app's NavigationStack, large-title screens, sheets and grouped
// Forms, rebuilt in Compose so every screen keeps the same structure.

/** One pushed page. */
class Page(val key: String, val content: @Composable () -> Unit)

/** A stack of pages for one tab (or one sheet). */
class Navigator(val stack: SnapshotStateList<Page> = mutableStateListOf()) {
    fun push(key: String, content: @Composable () -> Unit) { stack.add(Page(key, content)) }
    fun pop() { if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex) }
    fun popToRoot() { stack.clear() }
    val canPop: Boolean get() = stack.isNotEmpty()
}

val LocalNav = compositionLocalOf { Navigator() }
/** True in screen renders: sheets draw inline instead of in a dialog window. */
val LocalInlineSheets = staticCompositionLocalOf { false }
/** Pops the sheet a screen is shown in (dismiss). Null outside a sheet. */
val LocalDismiss = compositionLocalOf<(() -> Unit)?> { null }

/** A tab or sheet root with its own stack; back pops the stack first. */
@Composable
fun NavHost(nav: Navigator = remember { Navigator() }, root: @Composable () -> Unit) {
    BackHandler(enabled = nav.canPop) { nav.pop() }
    CompositionLocalProvider(LocalNav provides nav) {
        AnimatedContent(
            targetState = nav.stack.size to nav.stack.lastOrNull(),
            transitionSpec = {
                if (targetState.first >= initialState.first) slideInHorizontally { it } togetherWith slideOutHorizontally { -it / 4 } + fadeOut()
                else slideInHorizontally { -it / 4 } + fadeIn() togetherWith slideOutHorizontally { it }
            },
            contentKey = { it.second?.let { p -> System.identityHashCode(p) } ?: 0 },
            label = "nav",
        ) { (_, page) -> if (page == null) root() else page.content() }
    }
}

// MARK: Large-title screen

/**
 * Standard scrolling screen (Screen in Components.swift): page background,
 * gutters, a large title that turns into an inline title on scroll, glass
 * toolbar buttons, and the screen's one glow behind the top summary.
 */
@Composable
fun Screen(
    title: String,
    glow: GlowStyle? = null,
    leading: (@Composable RowScope.() -> Unit)? = null,
    trailing: @Composable RowScope.() -> Unit = {},
    bottomInset: Dp = 110.dp,
    scroll: ScrollState = rememberScrollState(),
    spacing: Dp = Spacing.l,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = W.colors
    val nav = LocalNav.current
    val dismiss = LocalDismiss.current
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val density = LocalDensity.current
    val collapsed = scroll.value > with(density) { 44.dp.toPx() }
    val barAlpha by animateFloatAsState(if (collapsed) 1f else 0f, tween(180), label = "bar")
    Box(Modifier.fillMaxSize().background(c.background)) {
        Column(Modifier.fillMaxSize().verticalScroll(scroll)) {
            Box {
                if (glow != null) AtmosphereGlow(glow, Modifier.fillMaxWidth().height(470.dp).offset(y = (-140).dp + top))
                Column(Modifier.padding(horizontal = Spacing.gutter).padding(top = top + 56.dp, bottom = bottomInset)) {
                    WText(tr(title), style = Type.largeTitle, modifier = Modifier.padding(bottom = 2.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(spacing), content = content)
                }
            }
        }
        // Toolbar: back (or the screen's leading item), the inline title, trailing items.
        Box(Modifier.fillMaxWidth().height(top + 56.dp + 14.dp)) {
            // Solid behind the bar (like the iPhone's bar material), then a short fade so text never shows through the title.
            Column(Modifier.matchParentSize().alpha(barAlpha)) {
                Box(Modifier.fillMaxWidth().height(top + 56.dp).background(c.background))
                Box(Modifier.fillMaxWidth().height(14.dp).background(Brush.verticalGradient(listOf(c.background, c.background.copy(alpha = 0f)))))
            }
            Box(Modifier.fillMaxWidth().padding(top = top).height(56.dp).padding(horizontal = Spacing.gutter)) {
                Row(Modifier.align(Alignment.CenterStart), verticalAlignment = Alignment.CenterVertically) {
                    when {
                        leading != null -> leading()
                        nav.canPop -> GlassIcon(Icons.AutoMirrored.Filled.ArrowBackIos, tr("Back")) { nav.pop() }
                        dismiss != null -> {}
                    }
                }
                // The inline title only appears once the large title has scrolled away, so it never crowds the buttons.
                if (barAlpha > 0f) WText(tr(title), style = Type.headline, maxLines = 1,
                    modifier = Modifier.align(Alignment.Center).alpha(barAlpha).widthIn(max = 200.dp))
                Row(Modifier.align(Alignment.CenterEnd), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) { trailing() }
            }
        }
    }
}

/** A round glass toolbar button with an icon (iOS 26 toolbar items). */
@Composable
fun GlassIcon(icon: ImageVector, label: String, tint: Color = W.colors.textPrimary, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier.size(44.dp).shadow(6.dp, CircleShape, ambientColor = Color.Black.copy(alpha = 0.08f), spotColor = Color.Black.copy(alpha = 0.08f))
            .glassCapsule().clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, tint = tint, modifier = Modifier.size(22.dp)) }
}

/** A glass capsule toolbar button with text ("Done", "Log"). */
@Composable
fun GlassText(label: String, bold: Boolean = true, color: Color = W.colors.brand, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        Modifier.heightIn(min = 44.dp).shadow(6.dp, CircleShape, ambientColor = Color.Black.copy(alpha = 0.08f), spotColor = Color.Black.copy(alpha = 0.08f))
            .glassCapsule().clickable(enabled = enabled, role = Role.Button, onClick = onClick).padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        WText(label, style = if (bold) Type.headline else Type.body, color = color.copy(alpha = if (enabled) 1f else 0.35f), maxLines = 1)
    }
}

// MARK: Sheets

/** A sheet with the iPhone's inline bar: Cancel, title, and a confirm action. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WSheet(
    onDismiss: () -> Unit,
    container: Color? = null,
    content: @Composable () -> Unit,
) {
    if (LocalInlineSheets.current) {
        // Screen renders: the sheet's page drawn in place (a dialog window can't be captured).
        Box(Modifier.fillMaxSize().background(container ?: W.colors.background)) {
            CompositionLocalProvider(LocalDismiss provides onDismiss) { NavHost { content() } }
        }
        return
    }
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = state,
        containerColor = container ?: W.colors.background,
        dragHandle = null,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        CompositionLocalProvider(LocalDismiss provides onDismiss) {
            Box(Modifier.fillMaxWidth().imePadding()) { NavHost { content() } }
        }
    }
}

/** The bar at the top of a sheet or a pushed form: leading, centered title, trailing. */
@Composable
fun InlineBar(
    title: String,
    leading: @Composable RowScope.() -> Unit = {},
    trailing: @Composable RowScope.() -> Unit = {},
) {
    Box(Modifier.fillMaxWidth().height(64.dp).padding(horizontal = Spacing.gutter)) {
        Row(Modifier.align(Alignment.CenterStart), verticalAlignment = Alignment.CenterVertically, content = leading)
        WText(tr(title), style = Type.headline, maxLines = 1, align = TextAlign.Center, modifier = Modifier.align(Alignment.Center).widthIn(max = 220.dp))
        Row(Modifier.align(Alignment.CenterEnd), verticalAlignment = Alignment.CenterVertically, content = trailing)
    }
}

/** Cancel (glass X) for a sheet's leading slot. */
@Composable
fun CancelButton(onClick: () -> Unit) = GlassIcon(Icons.Filled.Close, tr("Cancel"), onClick = onClick)

// MARK: Grouped forms (SwiftUI Form / List, inset grouped)

/** A scrolling grouped form with an inline title bar (sheets, Settings pages). */
@Composable
fun FormScreen(
    title: String,
    leading: (@Composable RowScope.() -> Unit)? = null,
    trailing: @Composable RowScope.() -> Unit = {},
    scroll: ScrollState = rememberScrollState(),
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = W.colors
    val nav = LocalNav.current
    val inSheet = LocalDismiss.current != null
    val top = if (inSheet) 0.dp else WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    Column(Modifier.fillMaxSize().background(c.background)) {
        Spacer(Modifier.height(top))
        InlineBar(title, leading = {
            when {
                leading != null -> leading()
                nav.canPop -> GlassIcon(Icons.AutoMirrored.Filled.ArrowBackIos, tr("Back")) { nav.pop() }
            }
        }, trailing = trailing)
        Column(
            Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(scroll).padding(horizontal = Spacing.gutter)
                .padding(bottom = bottom + 24.dp),
            content = content,
        )
    }
}

/** One inset-grouped section: optional header, rounded rows, optional footer. */
@Composable
fun FormSection(
    header: String? = null,
    footer: String? = null,
    modifier: Modifier = Modifier,
    footerContent: (@Composable () -> Unit)? = null,
    rows: @Composable ColumnScope.() -> Unit,
) {
    val c = W.colors
    Column(modifier.fillMaxWidth().padding(top = if (header != null) 18.dp else 14.dp)) {
        if (header != null) WText(tr(header), style = Type.headline, modifier = Modifier.padding(start = 16.dp, bottom = 8.dp, top = 4.dp))
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.hero)).background(c.surface), content = rows)
        if (footer != null) WText(tr(footer), style = Type.footnote, color = c.textSecondary, modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp))
        footerContent?.let { Box(Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp)) { it() } }
    }
}

/** Divider between rows, inset from the leading edge. */
@Composable
fun RowDivider(inset: Dp = 16.dp) = WDivider(Modifier.padding(start = inset))

/** A form row: leading content, trailing content, optional tap. */
@Composable
fun FormRow(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    minHeight: Dp = 52.dp,
    content: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier.fillMaxWidth().heightIn(min = minHeight)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        content = content,
    )
}

/** Title (and optional subtitle) on the leading side of a row. */
@Composable
fun RowScope.RowTitle(title: String, subtitle: String? = null, color: Color = W.colors.textPrimary, icon: ImageVector? = null, iconTint: Color = W.colors.brand) {
    if (icon != null) Icon(icon, null, tint = iconTint, modifier = Modifier.size(22.dp))
    Column(Modifier.weight(1f)) {
        WText(title, style = Type.body, color = color)
        if (subtitle != null) WText(subtitle, style = Type.footnote, color = W.colors.textSecondary)
    }
}

/** Navigation row: title, value, chevron. */
@Composable
fun NavRow(title: String, value: String? = null, subtitle: String? = null, icon: ImageVector? = null, iconTint: Color = W.colors.brand, onClick: () -> Unit) {
    FormRow(onClick = onClick) {
        RowTitle(title, subtitle, icon = icon, iconTint = iconTint)
        if (value != null) WText(value, style = Type.body, color = W.colors.textSecondary, maxLines = 1)
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = W.colors.textTertiary, modifier = Modifier.size(20.dp))
    }
}

/** Label and value (LabeledContent). */
@Composable
fun ValueRow(title: String, value: String, valueColor: Color = W.colors.textSecondary) {
    FormRow {
        RowTitle(title)
        WText(value, style = Type.body, color = valueColor, maxLines = 1)
    }
}

/** A switch row (Toggle). */
@Composable
fun ToggleRow(title: String, checked: Boolean, subtitle: String? = null, enabled: Boolean = true, tint: Color = SwitchGreen, onChange: (Boolean) -> Unit) {
    FormRow(onClick = if (enabled) ({ onChange(!checked) }) else null) {
        RowTitle(title, subtitle, color = if (enabled) W.colors.textPrimary else W.colors.textTertiary)
        WSwitch(checked, enabled = enabled, tint = tint, onChange = onChange)
    }
}

/** A tappable text row in a color ("Turn off", "Delete"). */
@Composable
fun ButtonRow(title: String, color: Color = W.colors.brand, enabled: Boolean = true, icon: ImageVector? = null, onClick: () -> Unit) {
    FormRow(onClick = if (enabled) onClick else null) {
        if (icon != null) Icon(icon, null, tint = color.copy(alpha = if (enabled) 1f else 0.4f), modifier = Modifier.size(20.dp))
        WText(title, style = Type.body, color = color.copy(alpha = if (enabled) 1f else 0.4f), modifier = Modifier.weight(1f))
    }
}

/** Stepper row: label with value, then − / +. */
@Composable
fun StepperRow(title: String, value: String, minusEnabled: Boolean = true, plusEnabled: Boolean = true, onMinus: () -> Unit, onPlus: () -> Unit) {
    FormRow {
        Column(Modifier.weight(1f)) { WText(title, style = Type.body) }
        WText(value, style = Type.body, color = W.colors.textSecondary, maxLines = 1)
        Stepper(onMinus, onPlus, minusEnabled, plusEnabled)
    }
}

/** A menu picker row: title and the chosen option, tap for the list. */
@Composable
fun <T> PickerRow(title: String, options: List<T>, selected: T, label: (T) -> String, subtitle: String? = null, verbatim: Boolean = false, onSelect: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    FormRow(onClick = { open = true }) {
        RowTitle(title, subtitle)
        Box {
            Row(verticalAlignment = Alignment.CenterVertically) {
                WText(label(selected), style = Type.body, color = W.colors.textSecondary, maxLines = 1, convertDigits = !verbatim)
                Icon(Icons.Filled.UnfoldMore, null, tint = W.colors.textTertiary, modifier = Modifier.size(16.dp))
            }
            DropdownMenu(open, onDismissRequest = { open = false }, containerColor = W.colors.raised) {
                for (o in options) DropdownMenuItem(text = { WText(label(o), style = Type.body, convertDigits = !verbatim) }, onClick = { open = false; onSelect(o) })
            }
        }
    }
}

/** A row holding free content (a text field, a chart, a note). */
@Composable
fun ContentRow(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), content = content)
}

/** The iPhone switch: 51×31 capsule, green when on. */
val SwitchGreen = Color(0xFF34C759)

@Composable
fun WSwitch(checked: Boolean, enabled: Boolean = true, tint: Color = SwitchGreen, onChange: (Boolean) -> Unit) {
    val c = W.colors
    val x by animateFloatAsState(if (checked) 1f else 0f, tween(180), label = "switch")
    Box(
        Modifier.size(51.dp, 31.dp).alpha(if (enabled) 1f else 0.5f).clip(CircleShape)
            .background(if (checked) tint else if (c.dark) Color(0xFF39393D) else Color(0xFFE9E9EB))
            .clickable(enabled = enabled, role = Role.Switch) { onChange(!checked) },
    ) {
        // offset() already mirrors in Arabic, like the iPhone's switch.
        val shift = (20 * x).dp
        Box(Modifier.padding(2.dp).offset(x = shift).size(27.dp)
            .shadow(2.dp, CircleShape).clip(CircleShape).background(Color.White))
    }
}

/** A box that fills the width with content at the start, for simple rows. */
@Composable
fun Leading(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) =
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart, content = content)

/** Spacer helper. */
@Composable
fun VSpace(h: Dp) = Spacer(Modifier.height(h))

@Composable
fun HSpace(w: Dp) = Spacer(Modifier.width(w))
