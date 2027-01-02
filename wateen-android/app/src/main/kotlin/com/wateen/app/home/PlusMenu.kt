package com.wateen.app.home

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.wateen.app.design.*
import com.wateen.app.food.LocalFood
import com.wateen.app.pages.FullSheet
import com.wateen.app.pages.LocalGo
import com.wateen.app.settings.LocalProfile
import com.wateen.shared.intake.CaffeinePreset
import com.wateen.shared.time.roundedInt

// The + by My Day (PlusMenu.swift): what it offers, in a panel over the dimmed page.

@Composable
internal fun AddButton() {
    var adding by remember { mutableStateOf(false) }; var place by remember { mutableStateOf(Rect.Zero) }
    Box(Modifier.size(32.dp).onGloballyPositioned { place = it.boundsInWindow() }.background(Palette.ink.now, RoundedCornerShape(8.dp)).tap(tr("Add to my day")) { adding = true }, Alignment.Center) {
        Glyph(Icon.PLUS, 16.dp, Palette.onInk, 2.3.dp)
        if (adding) AddMenu(place) { adding = false }
    }
}

private val panel = listOf(Tone(0xFAFBFF, 0x2C3A5C), Tone(0xF1F3FD, 0x2B2D49), Tone(0xECEEFA, 0x26283A))
private val symbol = Tone(0x5D678F, 0xA9B0CC)
private val edge = Tone(0x1B2140, 0xFFFFFF, 0.08f, 0.07f)

private class Entry(val title: String, val icon: Icon?, val stays: Boolean = false, val tap: () -> Unit)

/** [button]: where the + is, in the window's pixels. */
@Composable
internal fun AddMenu(button: Rect, close: () -> Unit) = FullSheet {
    val go = LocalGo.current; val food = LocalFood.current; val words = LocalWords.current; val caffeine = LocalProfile.current.caffeine; val still = LocalStill.current
    var drinks by remember { mutableStateOf(false) }
    val open = remember { Animatable(if (still) 1f else 0f) }
    LaunchedEffect(Unit) { open.animateTo(1f, spring(0.82f, 520f)) }
    BackHandler(onBack = close)
    val entries = if (drinks) CaffeinePreset.all.map { p -> Entry(words.tr("%@, %lld mg", words.tr(p.name), p.milligrams.roundedInt()), null) { food.caffeine(p.milligrams, p.name) } } + listOf(null, Entry(words.tr("Custom amount or time…"), null) { go("caffeine") })
    else listOfNotNull(Entry(words.tr("Start activity"), Icon.STOPWATCH) { go("live") }, Entry(words.tr("Add activity"), Icon.PLUS) { go("addActivity") }, Entry(words.tr("Strength Trainer"), Icon.DUMBBELL) { go("strength") }, Entry(words.tr("Journal"), Icon.BOOK_CLOSED) { go("journal") }) +
        null + listOfNotNull(Entry(words.tr("Meal"), Icon.FORK) { go("meal") }, Entry(words.tr("Water, 250 ml"), Icon.DROP) { food.water(250.0) }, if (caffeine) Entry(words.tr("Caffeine"), Icon.CUP, stays = true) { drinks = true } else null)
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = open.value.coerceIn(0f, 1f) }.background(Color.Black.copy(alpha = 0.58f)).clickable(null, null, onClick = close))
    LeftToRight {
        // The + turns into a way out, in the same place.
        with(LocalDensity.current) { Box(Modifier.fillMaxSize()) { Box(Modifier.offset((button.center.x.toDp() - 19.dp), (button.center.y.toDp() - 19.dp)).size(38.dp).background(Tone(0xFFFFFF, 0x31383D).now, RoundedCornerShape(11.dp)).tap(tr("Close"), onClick = close), Alignment.Center) { Glyph(Icon.CLOSE, 17.dp, Palette.text, 2.2.dp) } } }
    }
    val shape = RoundedCornerShape(22.dp)
    Box(Modifier.fillMaxWidth().layout { m, c ->
        val gap = 12.dp.roundToPx(); val room = c.maxHeight - 40.dp.roundToPx(); val p = m.measure(c.copy(minWidth = 0, minHeight = 0, maxHeight = room - gap * 3))
        val under = (button.center.y + 19.dp.toPx()).toInt() + gap; val over = (button.center.y - 19.dp.toPx()).toInt() - gap - p.height
        val y = if (under + p.height <= room) under else if (over >= gap * 3) over else room - p.height
        // By the + on whichever side it is: the left in Arabic.
        val x = if (button.center.x > c.maxWidth / 2f) c.maxWidth - p.width - gap else gap
        layout(c.maxWidth, c.maxHeight) { p.placeWithLayer(x, y) { val s = 0.92f + 0.08f * open.value; scaleX = s; scaleY = s; alpha = open.value.coerceIn(0f, 1f); transformOrigin = TransformOrigin(if (x > gap) 1f else 0f, if (y >= button.center.y) 0f else 1f) } }
    }) {
        Column(Modifier.width(288.dp).shadow(24.dp, shape).background(Brush.linearGradient(0f to panel[0].now, 0.45f to panel[1].now, 1f to panel[2].now, start = Offset.Zero, end = Offset(240f, 1100f)), shape).border(1.dp, edge.now, shape).clickable(null, null) {}.verticalScroll(rememberScrollState()).padding(horizontal = 22.dp, vertical = 10.dp)) {
            for (e in entries) if (e == null) Box(Modifier.padding(vertical = 4.dp).fillMaxWidth().height(1.dp).background(edge.now)) else
                Row(Modifier.fillMaxWidth().heightIn(min = if (drinks) 46.dp else 53.dp).tap { if (!e.stays) close(); e.tap() }, Arrangement.spacedBy(18.dp), Alignment.CenterVertically) {
                    e.icon?.let { Glyph(it, 24.dp, symbol, 1.6.dp) }
                    if (e.icon == null) W(e.title, 16.0, modifier = Modifier.weight(1f)) else Caps(e.title, 12.5, modifier = Modifier.weight(1f))
                    if (e.stays) Glyph(Icon.FORWARD, 13.dp, symbol, 2.dp)
                }
        }
    }
}
