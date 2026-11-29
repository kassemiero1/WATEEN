package com.wateen.android.ui.coach

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.wateen.android.data.AIStore
import com.wateen.android.data.IntakeEntry
import com.wateen.android.data.IntakeKind
import com.wateen.android.data.Intake
import com.wateen.android.data.S
import com.wateen.android.data.aiErrorText
import com.wateen.android.l10n.Fmt
import com.wateen.android.l10n.displayDigits
import com.wateen.android.l10n.latinDigits
import com.wateen.android.l10n.tr
import com.wateen.android.ui.AICard
import com.wateen.android.ui.Card
import com.wateen.android.ui.CardTitle
import com.wateen.android.ui.ClaimChip
import com.wateen.android.ui.ClaimKind
import com.wateen.android.ui.GlassIcon
import com.wateen.android.ui.GlowStyle
import com.wateen.android.ui.LocalNav
import com.wateen.android.ui.PendingNote
import com.wateen.android.ui.PrimaryButton
import com.wateen.android.ui.Screen
import com.wateen.android.ui.SecondaryButton
import com.wateen.android.ui.SectionHeader
import com.wateen.android.ui.Spacing
import com.wateen.android.ui.StatTile
import com.wateen.android.ui.Sym
import com.wateen.android.ui.Type
import com.wateen.android.ui.W
import com.wateen.android.ui.WText
import com.wateen.android.ui.WTextField
import com.wateen.android.ui.WateenMark
import com.wateen.android.ui.WateenSpinner
import com.wateen.android.ui.glassCapsule
import com.wateen.core.ai.AIError
import com.wateen.core.ai.AIMessage
import com.wateen.core.ai.AIProvider
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import java.net.SocketTimeoutException
import kotlin.math.abs
import kotlin.math.max

// MARK: - Coach (CoachView.swift)
//
// Chat with your own AI about your own data. Off until an AI is connected;
// then every question carries the last 7 days of logs.

/** Free or busy models can hang; give up after this and say so. */
private const val TIMEOUT_S = 90L

private val suggestions = listOf("How was my week?", "Is my protein enough?", "When should I stop caffeine?", "What should I eat tonight?")

/** The conversation survives tab switches, like the iPhone's view state. */
private object Conversation {
    val messages = mutableStateListOf<AIMessage>()
    var thinking by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    var request: Job? = null
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CoachScreen() {
    val c = W.colors
    val nav = LocalNav.current
    val focus = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    val entries by Intake.entries.collectAsState()
    val scroll = rememberScrollState()
    var draft by remember { mutableStateOf("") }
    val connected = S.aiConnected
    val conv = Conversation

    fun send(raw: String) {
        val text = raw.trim()
        if (text.isEmpty() || conv.thinking) return
        val client = AIStore.client ?: run { conv.error = aiErrorText(AIError.NotConfigured); return }
        focus.clearFocus()
        draft = ""
        conv.error = null
        conv.messages += AIMessage(AIMessage.Role.USER, text)
        conv.thinking = true
        val history = conv.messages.toList()
        val system = CoachContext.systemPrompt(entries)
        conv.request = scope.launch {
            try {
                val reply = withTimeout(TIMEOUT_S * 1000) { AIStore.complete(client, system, history) }
                conv.messages += AIMessage(AIMessage.Role.ASSISTANT, reply.latinDigits())
            } catch (e: TimeoutCancellationException) {
                conv.error = tr("No answer after %lld seconds. The model may be busy or slow; try again, or pick another model in Settings > AI.", TIMEOUT_S.toInt())
            } catch (e: kotlinx.coroutines.CancellationException) {
                if (conv.messages.isNotEmpty()) conv.error = tr("Stopped.")
            } catch (e: SocketTimeoutException) {
                conv.error = tr("No answer after %lld seconds. The model may be busy or slow; try again, or pick another model in Settings > AI.", TIMEOUT_S.toInt())
            } catch (e: Throwable) {
                conv.error = aiErrorText(e)
            } finally {
                conv.thinking = false; conv.request = null
            }
        }
    }

    LaunchedEffect(conv.messages.size, conv.thinking) { scroll.animateScrollTo(scroll.maxValue) }

    val imeBottom = WindowInsets.ime.asPaddingValues().calculateBottomPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    Box(Modifier.fillMaxSize()) {
        Screen("Coach", glow = GlowStyle.COACH, scroll = scroll, bottomInset = if (connected) 176.dp else 110.dp, trailing = {
            if (connected && conv.messages.isNotEmpty()) GlassIcon(Sym("square.and.pencil"), tr("New conversation")) {
                conv.request?.cancel(); conv.request = null; conv.messages.clear(); conv.error = null
            }
        }) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
                WateenMark(34.dp)
                WText(if (connected) tr("Talking to %@ about your own data", assistantName()) else tr("Explains your own data, with evidence"),
                    style = Type.footnoteSemibold, color = c.textSecondary)
            }

            WeeklySummaryCard(entries, conv.thinking) { send(tr(CoachContext.weeklyReportPrompt)) }

            if (connected) {
                if (conv.messages.isEmpty()) {
                    SectionHeader("Try asking")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (s in suggestions) WText(tr(s), style = Type.footnoteSemibold,
                            modifier = Modifier.clip(CircleShape).background(c.raised).clickable(role = Role.Button) { send(tr(s)) }
                                .padding(horizontal = 12.dp, vertical = 8.dp))
                    }
                }
                for (m in conv.messages) Bubble(m)
                if (conv.thinking) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    WateenSpinner(22.dp)
                    WText(tr("Thinking…"), style = Type.footnote, color = c.textSecondary)
                }
                conv.error?.let { WText(it, style = Type.footnote, color = c.alert) }
            } else {
                AICard("How Coach answers") {
                    Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
                        WText(tr("Every answer is built from numbers Wateen computed on your iPhone, and each claim carries a tag:"), style = Type.subheadline)
                        Claim(ClaimKind.MEASURED, "straight from the band or your logs.")
                        Claim(ClaimKind.ESTIMATE, "a model's best guess, like caffeine in your body.")
                        Claim(ClaimKind.PATTERN, "something that repeated in your data. Likely related, not proven.")
                    }
                }
                Card {
                    Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
                        WText(tr("Connect your AI to switch Coach on"), style = Type.subheadlineSemibold)
                        WText(tr("Use your own Claude, ChatGPT or Gemini key. It stays on this iPhone."), style = Type.footnote, color = c.textSecondary)
                        PrimaryButton(tr("Connect AI"), Modifier.fillMaxWidth()) { nav.push("ai") { AISettingsScreen() } }
                    }
                }
            }
        }

        if (connected) {
            // Above the tab bar, or above the keyboard while typing (the tab bar hides then).
            val bottom = if (imeBottom > 0.dp) imeBottom + Spacing.xs else navBottom + 8.dp + 62.dp + Spacing.s
            Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = Spacing.gutter).padding(bottom = bottom),
                verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                Box(Modifier.weight(1f).heightIn(min = 44.dp).glassCapsule().padding(horizontal = Spacing.m, vertical = 10.dp), contentAlignment = Alignment.CenterStart) {
                    WTextField(draft, { draft = it }, "Ask about your health", Modifier.fillMaxWidth(), singleLine = false, style = Type.body)
                }
                val canSend = !conv.thinking && draft.isNotBlank()
                if (conv.thinking) {
                    Box(Modifier.size(44.dp).clip(CircleShape).background(c.ink).clickable(role = Role.Button) { conv.request?.cancel() }
                        .semantics { contentDescription = tr("Stop") }, contentAlignment = Alignment.Center) {
                        Icon(Sym("stop.fill"), null, tint = c.onInk, modifier = Modifier.size(18.dp))
                    }
                } else {
                    Box(Modifier.size(44.dp).clip(CircleShape).background(if (canSend) c.ink else c.raised)
                        .clickable(enabled = canSend, role = Role.Button) { send(draft) }
                        .semantics { contentDescription = tr("Send") }, contentAlignment = Alignment.Center) {
                        Icon(Sym("arrow.up"), null, tint = if (canSend) c.onInk else c.textTertiary, modifier = Modifier.size(20.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun Claim(kind: ClaimKind, text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs), verticalAlignment = Alignment.Top) {
        ClaimChip(kind)
        WText(tr(text), style = Type.subheadline)
    }
}

/** Claude, ChatGPT or Gemini by name; for "Other", a friendly name from the model id. */
private fun assistantName(): String {
    val p = AIStore.provider
    if (p != AIProvider.COMPATIBLE) return p.title
    return friendlyName(AIStore.model(p)) ?: tr(p.title)
}

fun friendlyName(id: String): String? {
    val tail = id.split("/").lastOrNull() ?: id
    val base = tail.split(":").firstOrNull() ?: tail
    var word = base.split('-', '_', '.', ' ').firstOrNull()?.takeIf { it.isNotEmpty() } ?: return null
    while (word.length > 2 && word.last().isDigit()) word = word.dropLast(1)
    val known = mapOf("gpt" to "ChatGPT", "chatgpt" to "ChatGPT", "o" to "ChatGPT", "claude" to "Claude", "gemini" to "Gemini",
        "gemma" to "Gemma", "deepseek" to "DeepSeek", "llama" to "Llama", "qwen" to "Qwen", "glm" to "GLM",
        "mistral" to "Mistral", "kimi" to "Kimi", "grok" to "Grok", "phi" to "Phi", "nemotron" to "Nemotron")
    val key = word.lowercase()
    return known[key] ?: (key.take(1).uppercase() + key.drop(1))
}

@Composable
private fun Bubble(message: AIMessage) {
    val c = W.colors
    val mine = message.role == AIMessage.Role.USER
    Row(Modifier.fillMaxWidth().padding(start = if (mine) 48.dp else 0.dp, end = if (mine) 0.dp else 24.dp),
        horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            SelectionContainer {
                WText(message.text.displayDigits(), style = Type.subheadline, color = if (mine) c.onInk else c.textPrimary,
                    modifier = Modifier.clip(RoundedCornerShape(18.dp)).background(if (mine) c.ink else c.surface).padding(horizontal = 14.dp, vertical = 10.dp))
            }
            if (!mine && message.text.hasForeignScript) Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Icon(Sym("character.bubble"), null, tint = c.caution, modifier = Modifier.size(14.dp))
                WText(tr("This model mixed in another language. For better Arabic, pick another model in Settings > AI."), style = Type.caption, color = c.caution)
            }
        }
    }
}

/** Chinese, Japanese, Korean, Hebrew or Cyrillic letters: signs a weak model drifted. */
val String.hasForeignScript: Boolean
    get() = codePoints().anyMatch { u -> u in 0x0400..0x04FF || u in 0x0590..0x05FF || u in 0x3040..0x30FF || u in 0x3400..0x4DBF || u in 0x4E00..0x9FFF || u in 0xAC00..0xD7AF }

/** Seven-day numbers, computed locally. Works without any AI. */
@Composable
fun WeeklySummaryCard(entries: List<IntakeEntry>, busy: Boolean, onAskCoach: () -> Unit) {
    val c = W.colors
    val start = Fmt.startOfDay(System.currentTimeMillis()) - 6 * 86_400_000L
    val week = entries.filter { it.date >= start }
    val meals = week.filter { it.kind == IntakeKind.MEAL }
    val loggedDays = meals.map { Fmt.startOfDay(it.date) }.toSet().size
    val kcal = if (loggedDays > 0) meals.sumOf { it.amount } / loggedDays else 0.0
    val protein = if (loggedDays > 0) meals.sumOf { it.protein ?: 0.0 } / loggedDays else 0.0
    val water = week.filter { it.kind == IntakeKind.WATER }.sumOf { it.amount } / 7
    val caffeine = week.filter { it.kind == IntakeKind.CAFFEINE }.sumOf { it.amount } / 7
    Card {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CardTitle("This week", Sym("calendar"), c.ai, Modifier.weight(1f))
                ClaimChip(ClaimKind.MEASURED)
            }
            if (week.isEmpty()) PendingNote("Log meals, water and caffeine and your weekly averages show up here.")
            else {
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    StatTile(if (loggedDays > 0) Fmt.number(kcal) else null, "kcal / day", Modifier.weight(1f))
                    StatTile(if (loggedDays > 0) Fmt.grams(protein) else null, "protein / day", Modifier.weight(1f))
                    StatTile(Fmt.water(water), "water / day", Modifier.weight(1f))
                }
                WText(summary(kcal, protein, water, caffeine, loggedDays), style = Type.footnote, color = c.textSecondary)
            }
            if (S.aiConnected && week.isNotEmpty()) {
                Box(Modifier.padding(top = Spacing.xxs)) {
                    if (busy) Row(Modifier.fillMaxWidth().heightIn(min = 44.dp).glassCapsule().padding(horizontal = Spacing.m),
                        horizontalArrangement = Arrangement.spacedBy(Spacing.xs, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
                        WateenSpinner(18.dp)
                        WText(tr("Writing your report…"), style = Type.subheadlineSemibold, color = c.textPrimary.copy(alpha = 0.4f))
                    } else SecondaryButton(tr("Write my weekly report"), Modifier.fillMaxWidth(), leading = Sym("sparkles"), onClick = onAskCoach)
                }
            }
        }
    }
}

private fun summary(kcal: Double, protein: Double, water: Double, caffeine: Double, days: Int): String {
    val parts = mutableListOf<String>()
    if (days > 0) {
        parts += tr("Meals logged on %lld of 7 days.", days)
        val diff = (kcal - S.kcalGoal).toInt()
        parts += if (abs(diff) < 100) tr("Calories on target.") else if (diff > 0) tr("Calories %lld over your goal on average.", abs(diff))
        else tr("Calories %lld under your goal on average.", abs(diff))
        if (protein < S.proteinGoal * 0.85) parts += tr("Protein below goal.")
    }
    parts += if (water >= S.waterGoal * 0.9) tr("Water on track.") else tr("Water %lld%% of goal.", (water / max(S.waterGoal, 1.0) * 100).toInt())
    if (caffeine > 0) parts += tr("Caffeine about %lld mg a day.", caffeine.toInt())
    return parts.joinToString(" ")
}
