package com.wateen.android.ui.coach

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.wateen.android.data.AIStore
import com.wateen.android.data.S
import com.wateen.android.data.aiErrorText
import com.wateen.android.l10n.tr
import com.wateen.android.ui.Card
import com.wateen.android.ui.FormRow
import com.wateen.android.ui.FormScreen
import com.wateen.android.ui.FormSection
import com.wateen.android.ui.GlassText
import com.wateen.android.ui.GlowStyle
import com.wateen.android.ui.LocalDismiss
import com.wateen.android.ui.PrimaryButton
import com.wateen.android.ui.RowDivider
import com.wateen.android.ui.Screen
import com.wateen.android.ui.SearchField
import com.wateen.android.ui.Spacing
import com.wateen.android.ui.Sym
import com.wateen.android.ui.ToggleRow
import com.wateen.android.ui.Type
import com.wateen.android.ui.W
import com.wateen.android.ui.WSheet
import com.wateen.android.ui.WText
import com.wateen.android.ui.WTextField
import com.wateen.android.ui.WateenSpinner
import com.wateen.core.ai.AIConfig
import com.wateen.core.ai.AIModelInfo
import com.wateen.core.ai.AIProvider
import kotlinx.coroutines.launch

// MARK: - Connect your own AI (AIConnectPanel.swift)
//
// Used in setup (optional) and in Settings > AI. Pick a provider, paste a key,
// pick a model, then "Test and connect" sends one tiny request. The key is
// encrypted on the phone; nothing passes through any Wateen server (there isn't one).

private sealed interface AIStatus { data object Ok : AIStatus; data class Failed(val message: String) : AIStatus }

private const val OPENROUTER = "https://openrouter.ai/api/v1"

@Composable
fun AIConnectPanel() {
    val c = W.colors
    val scope = rememberCoroutineScope()
    val uri = LocalUriHandler.current
    val focus = LocalFocusManager.current
    val haptic = LocalHapticFeedback.current
    var provider by remember { mutableStateOf(AIStore.provider) }
    var key by remember { mutableStateOf(AIStore.key(AIStore.provider)) }
    var model by remember { mutableStateOf(AIStore.model(AIStore.provider)) }
    var baseURL by remember { mutableStateOf(AIStore.baseURL) }
    var testing by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<AIStatus?>(null) }
    var reveal by remember { mutableStateOf(false) }
    var showModels by remember { mutableStateOf(false) }
    var modelMenu by remember { mutableStateOf(false) }

    fun select(p: AIProvider) {
        provider = p; key = AIStore.key(p); model = AIStore.model(p); status = null
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    fun test() {
        focus.clearFocus()
        if (provider == AIProvider.COMPATIBLE && baseURL.isBlank()) baseURL = OPENROUTER
        // Say what's missing instead of doing nothing.
        if (key.isBlank()) { status = AIStatus.Failed("Paste your API key first."); return }
        if (model.isBlank()) {
            status = AIStatus.Failed(if (provider == AIProvider.COMPATIBLE)
                "Type a model name. On OpenRouter it looks like openai/gpt-4o-mini (copy it from the model's page)." else "Choose a model.")
            return
        }
        status = null
        testing = true
        val config = AIConfig(provider, key.trim(), model.trim(), baseURL)
        scope.launch {
            status = try {
                AIStore.test(config)
                AIStore.provider = provider
                AIStore.setKey(config.apiKey, provider)
                AIStore.setModel(config.model, provider)
                AIStore.baseURL = baseURL
                S.aiConnected = true
                AIStatus.Ok
            } catch (e: Throwable) { AIStatus.Failed(aiErrorText(e)) }
            testing = false
        }
    }

    Column(Modifier.animateContentSize(), verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
        // Provider
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            for (p in AIProvider.entries) {
                val on = provider == p
                Column(
                    Modifier.weight(1f).heightIn(min = 64.dp).clip(RoundedCornerShape(14.dp)).background(if (on) c.ink else c.raised)
                        .clickable(role = Role.RadioButton) { select(p) }
                        .semantics { selected = on; contentDescription = "${tr(p.title)}, ${tr(p.company)}" }
                        .padding(vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
                ) {
                    Icon(Sym(icon(p)), null, tint = if (on) c.onInk else c.textPrimary, modifier = Modifier.size(22.dp))
                    WText(tr(p.title), style = Type.captionSemibold, color = if (on) c.onInk else c.textPrimary, maxLines = 1)
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
            if (provider == AIProvider.COMPATIBLE) {
                Field("Address") { WTextField(baseURL, { baseURL = it }, OPENROUTER, Modifier.weight(1f), KeyboardType.Uri) }
            }
            Field("API key") {
                WTextField(key, { key = it }, provider.keyPrefixHint, Modifier.weight(1f), KeyboardType.Password,
                    style = Type.body.copy(fontFamily = FontFamily.Monospace),
                    visual = if (reveal) VisualTransformation.None else PasswordVisualTransformation())
                Icon(Sym(if (reveal) "eye.slash" else "eye"), tr(if (reveal) "Hide key" else "Show key"), tint = c.textSecondary,
                    modifier = Modifier.size(36.dp).clip(CircleShape).clickable(role = Role.Button) { reveal = !reveal }.padding(8.dp))
            }
            Field("Model") {
                WTextField(model, { model = it }, if (provider == AIProvider.COMPATIBLE) "e.g. openai/gpt-4o-mini" else "model name",
                    Modifier.weight(1f), KeyboardType.Uri, style = Type.body.copy(fontFamily = FontFamily.Monospace))
                if (provider.models.isNotEmpty()) Box {
                    Icon(Sym("chevron.up.chevron.down"), tr("Choose a model"), tint = c.textSecondary,
                        modifier = Modifier.size(36.dp).clip(CircleShape).clickable(role = Role.Button) { modelMenu = true }.padding(8.dp))
                    DropdownMenu(modelMenu, { modelMenu = false }, containerColor = c.raised) {
                        for (m in provider.models) DropdownMenuItem({ Text(m, color = c.textPrimary) }, { model = m; modelMenu = false })
                    }
                }
            }
        }

        if (provider == AIProvider.COMPATIBLE) {
            IconLink("Browse models", Sym("list.bullet.rectangle")) { showModels = true }
        }
        provider.keyURL?.let { url -> IconLink(tr("Get an API key from %@", provider.company), Sym("arrow.up.right.square")) { uri.openUri(url) } }

        PrimaryButton(tr(if (testing) "Testing…" else if (S.aiConnected && status == null) "Test again" else "Test and connect"),
            Modifier.fillMaxWidth(), enabled = !testing) { test() }

        when (val s = status) {
            AIStatus.Ok -> StatusLabel(tr("Connected to %@. Coach and AI meal logging are on.", tr(provider.title)), "checkmark.circle.fill", c.recovery)
            is AIStatus.Failed -> StatusLabel(tr(s.message), "exclamationmark.triangle.fill", c.alert)
            null -> if (S.aiConnected) StatusLabel(tr("Connected to %@ · %@", tr(AIStore.provider.title), AIStore.model(AIStore.provider)), "checkmark.circle.fill", c.recovery)
        }

        if (S.aiConnected) {
            WText(tr("Unlink"), style = Type.footnoteSemibold, color = c.alert, modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable(role = Role.Button) {
                // Unlink the provider in use, even if another tile is selected.
                AIStore.setKey("", AIStore.provider)
                if (provider == AIStore.provider) key = ""
                S.aiConnected = false
                status = null
            }.padding(vertical = 4.dp))
        }

        WText(tr("Your key is stored in this iPhone's Keychain and only sent to %@. Coach sends your logged numbers with each question; you pay the provider for what you use.",
            if (provider == AIProvider.COMPATIBLE) tr("the address above") else provider.company), style = Type.caption, color = c.textTertiary)
    }

    if (showModels) ModelBrowser(baseURL.ifBlank { OPENROUTER }, key, onDismiss = { showModels = false }) { picked ->
        model = picked
        if (baseURL.isBlank()) baseURL = OPENROUTER
        status = null
    }
}

@Composable
private fun Field(label: String, content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        WText(tr(label), style = Type.footnoteSemibold, color = W.colors.textSecondary)
        Row(Modifier.fillMaxWidth().heightIn(min = 44.dp).clip(RoundedCornerShape(12.dp)).background(W.colors.raised).padding(horizontal = Spacing.s),
            verticalAlignment = Alignment.CenterVertically, content = content)
    }
}

@Composable
private fun IconLink(label: String, icon: ImageVector, onClick: () -> Unit) {
    Row(Modifier.clip(RoundedCornerShape(6.dp)).clickable(role = Role.Button, onClick = onClick).padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Icon(icon, null, tint = W.colors.brand, modifier = Modifier.size(16.dp))
        WText(tr(label), style = Type.footnoteSemibold, color = W.colors.brand)
    }
}

@Composable
private fun StatusLabel(text: String, icon: String, color: Color) {
    Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Icon(Sym(icon), null, tint = color, modifier = Modifier.size(16.dp).padding(top = 1.dp))
        WText(text, style = Type.footnoteSemibold, color = color)
    }
}

private fun icon(p: AIProvider) = when (p) {
    AIProvider.ANTHROPIC -> "sparkle"
    AIProvider.OPENAI -> "bubble.left.and.bubble.right.fill"
    AIProvider.GEMINI -> "diamond.fill"
    AIProvider.COMPATIBLE -> "server.rack"
}

/** Model families known to write Arabic well (a rule of thumb, not a test). */
fun goodAtArabic(id: String): Boolean {
    val s = id.lowercase()
    return listOf("anthropic/", "openai/", "google/gemini", "google/gemma-3", "qwen/qwen3", "qwen/qwen-2.5-72", "deepseek/",
        "meta-llama/llama-4", "meta-llama/llama-3.3", "mistralai/mistral-large", "mistralai/mistral-medium", "mistralai/mistral-saba",
        "cohere/command-a", "cohere/command-r", "jais", "allam", "fanar").any { it in s }
}

/** Searchable list of the models at an OpenAI-compatible address. */
@Composable
fun ModelBrowser(baseURL: String, apiKey: String, onDismiss: () -> Unit, onPick: (String) -> Unit) = WSheet(onDismiss) {
    val c = W.colors
    val dismiss = LocalDismiss.current ?: onDismiss
    var models by remember { mutableStateOf<List<AIModelInfo>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var search by remember { mutableStateOf("") }
    var freeOnly by remember { mutableStateOf(true) }
    var imagesOnly by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        try {
            models = AIStore.listModels(baseURL, apiKey.trim())
            if (models.isEmpty()) error = "That address didn't return a model list."
        } catch (e: Throwable) { error = aiErrorText(e) }
        loading = false
    }
    val shown = models.filter { m ->
        (!freeOnly || m.free) && (!imagesOnly || m.images) &&
            (search.isEmpty() || m.name.contains(search, true) || m.id.contains(search, true))
    }.withIndex().sortedWith(compareBy({ !goodAtArabic(it.value.id) }, { it.index })).map { it.value }

    FormScreen("Models", leading = { GlassText(tr("Close"), bold = false) { dismiss() } }) {
        SearchField(search, { search = it }, "Search models", Modifier.padding(top = 4.dp))
        FormSection {
            ToggleRow("Free only", freeOnly) { freeOnly = it }
            RowDivider()
            ToggleRow("Reads photos (for meal logging)", imagesOnly) { imagesOnly = it }
        }
        FormSection(footer = if (!loading && error == null) tr("%lld of %lld models. Free models have daily limits.", shown.size, models.size) else null) {
            when {
                loading -> FormRow { WateenSpinner(); WText(tr("Loading models…"), color = c.textSecondary) }
                error != null -> FormRow { WText(tr(error!!), color = c.alert) }
                shown.isEmpty() -> FormRow { WText(tr("No models match."), color = c.textSecondary) }
            }
            shown.forEachIndexed { i, m ->
                if (i > 0 || loading || error != null) RowDivider()
                FormRow(onClick = { onPick(m.id); dismiss() }) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            WText(m.name, style = Type.subheadlineSemibold, modifier = Modifier.weight(1f, fill = false))
                            if (goodAtArabic(m.id)) WText(tr("Good at Arabic"), style = Type.caption2.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold),
                                color = c.recovery, modifier = Modifier.clip(CircleShape).background(c.recovery.copy(alpha = 0.15f)).padding(horizontal = 6.dp, vertical = 2.dp))
                        }
                        WText(m.id, style = Type.caption.copy(fontFamily = FontFamily.Monospace), color = c.textSecondary)
                    }
                }
            }
        }
    }
}

/** Settings > AI. */
@Composable
fun AISettingsScreen() = Screen("AI", glow = GlowStyle.COACH) {
    WText(tr("Bring your own AI. Wateen works with Claude, ChatGPT, Gemini, or any OpenAI-compatible service."),
        style = Type.footnoteSemibold, color = W.colors.textSecondary)
    Card { AIConnectPanel() }
}
