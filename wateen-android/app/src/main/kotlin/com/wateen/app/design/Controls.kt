package com.wateen.app.design

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// Components.swift and HealthComponents.swift: cards and buttons at the iPhone's sizes.

@Composable
fun Card(spacing: Dp = 10.dp, content: @Composable ColumnScope.() -> Unit) = Column(Modifier.fillMaxWidth().card().padding(16.dp), Arrangement.spacedBy(spacing), content = content)

@Composable
fun CardTitle(title: String, icon: Icon, color: Tone, modifier: Modifier = Modifier) = Row(modifier, Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
    Glyph(icon, 14.dp, color, 1.6.dp)
    Caps(tr(title), 12.0, spread = 0.12, lines = 1, shrinkTo = 0.7)
}

/** The solid pill: white in dark mode, ink in light. */
@Composable
fun PrimaryButton(title: String, enabled: Boolean = true, onClick: () -> Unit) =
    Box(Modifier.alpha(if (enabled) 1f else 0.4f).heightIn(min = 52.dp).tap(enabled = enabled, onClick = onClick).background(Palette.ink.now, CircleShape).padding(horizontal = 22.dp, vertical = 12.dp), Alignment.Center) {
        Caps(tr(title), 14.0, Palette.onInk, align = TextAlign.Center)
    }

/** The outlined pill. */
@Composable
fun SecondaryButton(title: String, enabled: Boolean = true, onClick: () -> Unit) =
    Box(Modifier.alpha(if (enabled) 1f else 0.4f).heightIn(min = 48.dp).tap(enabled = enabled, onClick = onClick).border(1.5.dp, Palette.text.now.copy(alpha = 0.7f), CircleShape).padding(horizontal = 20.dp, vertical = 10.dp), Alignment.Center) {
        Caps(tr(title), 13.0, align = TextAlign.Center)
    }

private val switchOff = Tone(0x787880, 0x787880, 0.16f, 0.32f)

/** The iPhone's switch. */
@Composable
fun Switch(on: Boolean, change: (Boolean) -> Unit) {
    val place by animateFloatAsState(if (on) 1f else 0f, label = "switch")
    Box(Modifier.size(51.dp, 31.dp).toggleable(on, null, null, role = Role.Switch, onValueChange = change).background(if (on) Palette.brand.now else switchOff.now, CircleShape)) {
        Box(Modifier.padding(2.dp).offset(x = 20.dp * place).size(27.dp).background(Color.White, CircleShape))
    }
}

private val alertFill = Tone(0xF9F9F9, 0x252528)

/** A question in the middle of the screen, like the iPhone's alerts. */
@Composable
fun Question(title: String, message: String?, confirm: String, danger: Boolean, dismiss: () -> Unit, extra: @Composable () -> Unit = {}, onConfirm: () -> Unit) {
    BackHandler(onBack = dismiss)
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.4f)).clickable(null, null, onClick = dismiss), Alignment.Center) {
        Column(Modifier.width(300.dp).background(alertFill.now, RoundedCornerShape(26.dp)).clickable(null, null) {}.padding(20.dp), Arrangement.spacedBy(10.dp)) {
            W(tr(title), 17.0, FontWeight.SemiBold)
            message?.let { W(tr(it), 15.0, color = Palette.text2) }
            extra()
            Row(Modifier.padding(top = 8.dp), Arrangement.spacedBy(10.dp)) {
                for ((word, action) in listOf("Cancel" to dismiss, confirm to { dismiss(); onConfirm() }))
                    Box(Modifier.weight(1f).height(46.dp).tap(onClick = action).background(switchOff.now, CircleShape), Alignment.Center) {
                        W(tr(word), 16.0, FontWeight.SemiBold, if (danger && word == confirm) Palette.alert else Palette.text)
                    }
            }
        }
    }
}
