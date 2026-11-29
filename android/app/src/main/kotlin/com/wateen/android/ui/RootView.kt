package com.wateen.android.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wateen.android.l10n.tr
import com.wateen.android.ui.today.TodayScreen

/** Five tabs: Today, Nutrition, Health, Lab, Coach (RootView in WateenApp.swift). */
enum class Tab(val title: String, val icon: String) {
    TODAY("Today", "sun.horizon.fill"),
    NUTRITION("Nutrition", "fork.knife"),
    HEALTH("Health", "heart.fill"),
    LAB("Lab", "chart.bar.xaxis"),
    COACH("Coach", "mark"),
}

@Composable
fun RootView(initial: Tab = Tab.TODAY, tabRoots: Map<Tab, @Composable () -> Unit> = defaultTabs()) {
    var tab by rememberSaveable { mutableStateOf(initial) }
    val navs = remember { Tab.entries.associateWith { Navigator() } }
    Box(Modifier.fillMaxSize().background(W.colors.background)) {
        // Each tab keeps its own stack, like a NavigationStack per tab.
        NavHost(navs.getValue(tab)) { tabRoots.getValue(tab)() }
        // The keyboard covers the tab bar, as on the iPhone.
        val typing = imeShowing()
        if (!typing) TabBar(tab, Modifier.align(Alignment.BottomCenter)) { t ->
            if (t == tab) navs.getValue(t).popToRoot() else tab = t
        }
    }
}

fun defaultTabs(): Map<Tab, @Composable () -> Unit> = mapOf(
    Tab.TODAY to { TodayScreen() },
    Tab.NUTRITION to { com.wateen.android.ui.nutrition.NutritionScreen() },
    Tab.HEALTH to { com.wateen.android.ui.health.HealthScreen() },
    Tab.LAB to { com.wateen.android.ui.lab.LabScreen() },
    Tab.COACH to { com.wateen.android.ui.coach.CoachScreen() },
)

/** The floating glass tab bar (iOS 26). */
@Composable
fun TabBar(current: Tab, modifier: Modifier = Modifier, onSelect: (Tab) -> Unit) {
    val c = W.colors
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    Row(
        modifier.padding(start = 20.dp, end = 20.dp, bottom = bottom + 8.dp).fillMaxWidth().height(62.dp)
            .shadow(16.dp, CircleShape, ambientColor = Color.Black.copy(alpha = 0.12f), spotColor = Color.Black.copy(alpha = 0.12f))
            .clip(CircleShape)
            .background(if (c.dark) Color(0xFF1F2024).copy(alpha = 0.94f) else Color.White.copy(alpha = 0.94f))
            .padding(4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for (t in Tab.entries) {
            val on = t == current
            Column(
                Modifier.weight(1f).fillMaxSize().clip(CircleShape)
                    .background(if (on) (if (c.dark) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.06f)) else Color.Transparent)
                    .clickable(remember { MutableInteractionSource() }, null, role = Role.Tab) { onSelect(t) }
                    .semantics { selected = on; contentDescription = tr(t.title) },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                val tint = if (on) c.brand else c.textPrimary
                if (t == Tab.COACH) WateenMark(24.dp, tint = tint)
                else Icon(Sym(t.icon), null, tint = tint, modifier = Modifier.size(24.dp))
                WText(tr(t.title), style = TextStyle(fontSize = 10.sp, fontWeight = FontWeight.SemiBold), color = tint, maxLines = 1)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun imeShowing(): Boolean = WindowInsets.isImeVisible
