package com.wateen.core.ai

import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.Base64
import java.util.UUID

// AI/AIClient.swift + AIModels.swift: bring-your-own AI. Requests go
// straight from the phone to the provider; this file builds and parses them.

enum class AIProvider(val raw: String, val title: String, val company: String, val keyURL: String?, val keyPrefixHint: String, val models: List<String>) {
    ANTHROPIC("anthropic", "Claude", "Anthropic", "https://console.anthropic.com/settings/keys", "sk-ant-…",
        listOf("claude-opus-5-5", "claude-sonnet-5-5", "claude-haiku-5-5")),
    OPENAI("openAI", "ChatGPT", "OpenAI", "https://platform.openai.com/api-keys", "sk-…", listOf("gpt-5", "gpt-5-mini")),
    GEMINI("gemini", "Gemini", "Google", "https://aistudio.google.com/app/apikey", "AIza…", listOf("gemini-2.5-pro", "gemini-2.5-flash")),
    COMPATIBLE("compatible", "Other", "OpenAI-compatible API", null, "API key", emptyList());

    val defaultModel: String get() = models.firstOrNull() ?: ""
    companion object { fun of(raw: String?) = entries.firstOrNull { it.raw == raw } ?: ANTHROPIC }
}

data class AIConfig(val provider: AIProvider, val apiKey: String, val model: String, val baseURL: String = "")

data class AIMessage(val role: Role, val text: String, val image: ByteArray? = null, val id: String = UUID.randomUUID().toString()) {
    enum class Role(val raw: String) { USER("user"), ASSISTANT("assistant") }
}

sealed class AIError(val description: String) : Exception(description) {
    object NotConfigured : AIError("No AI connected. Add one in Settings.")
    object BadURL : AIError("That address doesn't look right.")
    class Http(val code: Int, val msg: String) : AIError(httpText(code, msg))
    object Refused : AIError("The model declined to answer that.")
    object EmptyReply : AIError("The provider sent back an empty answer.")

    companion object {
        fun httpText(code: Int, message: String) = when {
            code == 401 || code == 403 -> "The key was rejected. Check it and try again."
            code == 429 -> "The provider says you've hit a limit or are out of credit."
            "chat/completions" in message -> "That model can't chat ($code). Pick a chat model instead, for example with Browse models."
            else -> "The provider returned an error ($code). $message"
        }
    }
}

class AIRequest(val url: String, val headers: Map<String, String>, val body: String)

class AIClient(val config: AIConfig) {
    fun makeRequest(system: String, messages: List<AIMessage>, maxTokens: Int, effort: String = "medium"): AIRequest {
        val headers = linkedMapOf("content-type" to "application/json")
        val body = JSONObject()
        val url: String
        fun b64(d: ByteArray) = Base64.getEncoder().encodeToString(d)
        when (config.provider) {
            AIProvider.ANTHROPIC -> {
                url = "https://api.anthropic.com/v1/messages"
                headers["x-api-key"] = config.apiKey
                headers["anthropic-version"] = "2026-10-21"
                headers["anthropic-beta"] = "server-side-fallback-2026-07-01"
                body.put("model", config.model).put("max_tokens", maxTokens).put("system", system).put("fallbacks", "default")
                    .put("output_config", JSONObject().put("effort", effort))
                val list = JSONArray()
                for (m in messages) {
                    val content = JSONArray()
                    m.image?.let { content.put(JSONObject().put("type", "image").put("source",
                        JSONObject().put("type", "base64").put("media_type", "image/jpeg").put("data", b64(it)))) }
                    content.put(JSONObject().put("type", "text").put("text", m.text))
                    list.put(JSONObject().put("role", m.role.raw).put("content", content))
                }
                body.put("messages", list)
            }
            AIProvider.OPENAI, AIProvider.COMPATIBLE -> {
                val base = if (config.provider == AIProvider.OPENAI) "https://api.openai.com/v1" else config.baseURL.trim('/', ' ')
                url = "$base/chat/completions"
                if (!url.startsWith("http")) throw AIError.BadURL
                headers["Authorization"] = "Bearer ${config.apiKey}"
                val list = JSONArray().put(JSONObject().put("role", "system").put("content", system))
                for (m in messages) {
                    val img = m.image
                    if (img != null) list.put(JSONObject().put("role", m.role.raw).put("content", JSONArray()
                        .put(JSONObject().put("type", "text").put("text", m.text))
                        .put(JSONObject().put("type", "image_url").put("image_url", JSONObject().put("url", "data:image/jpeg;base64," + b64(img))))))
                    else list.put(JSONObject().put("role", m.role.raw).put("content", m.text))
                }
                body.put("model", config.model).put("messages", list)
                body.put(if (config.provider == AIProvider.OPENAI) "max_completion_tokens" else "max_tokens", maxTokens)
            }
            AIProvider.GEMINI -> {
                val model = URLEncoder.encode(config.model, "UTF-8").replace("+", "%20").replace("%2F", "/")
                url = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent"
                headers["x-goog-api-key"] = config.apiKey
                val contents = JSONArray()
                for (m in messages) {
                    val parts = JSONArray()
                    m.image?.let { parts.put(JSONObject().put("inline_data", JSONObject().put("mime_type", "image/jpeg").put("data", b64(it)))) }
                    parts.put(JSONObject().put("text", m.text))
                    contents.put(JSONObject().put("role", if (m.role == AIMessage.Role.USER) "user" else "model").put("parts", parts))
                }
                body.put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", system))))
                    .put("contents", contents).put("generationConfig", JSONObject().put("maxOutputTokens", maxTokens))
            }
        }
        return AIRequest(url, headers, body.toString())
    }

    companion object {
        fun parseReply(provider: AIProvider, data: String): String {
            val root = runCatching { JSONObject(data) }.getOrNull() ?: throw AIError.EmptyReply
            val text: String? = when (provider) {
                AIProvider.ANTHROPIC -> {
                    if (root.optString("stop_reason") == "refusal") throw AIError.Refused
                    val blocks = root.optJSONArray("content") ?: JSONArray()
                    (0 until blocks.length()).mapNotNull { blocks.optJSONObject(it) }.filter { it.optString("type") == "text" }
                        .joinToString("") { it.optString("text") }
                }
                AIProvider.OPENAI, AIProvider.COMPATIBLE -> root.optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("message")
                    ?.let { if (it.isNull("content")) null else it.optString("content") }
                AIProvider.GEMINI -> {
                    val parts = root.optJSONArray("candidates")?.optJSONObject(0)?.optJSONObject("content")?.optJSONArray("parts") ?: JSONArray()
                    (0 until parts.length()).mapNotNull { parts.optJSONObject(it)?.optString("text") }.joinToString("")
                }
            }
            if (text.isNullOrBlank()) throw AIError.EmptyReply
            return text
        }

        fun errorMessage(data: String): String = runCatching { JSONObject(data).getJSONObject("error").getString("message") }.getOrDefault("")

        fun modelsURL(baseURL: String): String = baseURL.trim('/', ' ') + "/models"
    }
}

data class AIModelInfo(val id: String, val name: String, val free: Boolean, val images: Boolean) {
    companion object {
        fun isChat(id: String, name: String): Boolean {
            val text = "$id $name".lowercase()
            val excluded = listOf("decision", "decider", "embed", "rerank", "moderation", "guard", "tts", "voice",
                "whisper", "transcri", "speech", "audio", "image-gen", "dall-e", "imagen", "flux", "stable-diffusion")
            return excluded.none { it in text }
        }

        fun parseList(data: String): List<AIModelInfo> {
            val list = runCatching { JSONObject(data).getJSONArray("data") }.getOrNull() ?: return emptyList()
            fun strings(a: JSONArray?) = a?.let { x -> (0 until x.length()).map { x.optString(it) } }
            return (0 until list.length()).mapNotNull { i ->
                val m = list.optJSONObject(i) ?: return@mapNotNull null
                val id = m.optString("id").takeIf { it.isNotEmpty() } ?: return@mapNotNull null
                val pricing = m.optJSONObject("pricing")
                fun zero(k: String) = pricing?.optString(k)?.toDoubleOrNull() == 0.0
                val arch = m.optJSONObject("architecture")
                val inputs = strings(arch?.optJSONArray("input_modalities")) ?: emptyList()
                val outputs = strings(arch?.optJSONArray("output_modalities")) ?: listOf("text")
                val name = m.optString("name")
                if ("text" !in outputs || !isChat(id, name)) return@mapNotNull null
                AIModelInfo(id, name.ifEmpty { id }, id.endsWith(":free") || (zero("prompt") && zero("completion")), "image" in inputs)
            }.sortedWith { a, b -> a.name.compareTo(b.name, ignoreCase = true) }
        }
    }
}

data class MealEstimate(val name: String, val kcal: Double, val protein: Double, val carbs: Double, val fat: Double, val note: String?) {
    companion object {
        val instructions = """
You estimate the nutrition of a meal for a food log. The person lives in Saudi Arabia, so expect Saudi, Gulf and Arabic dishes and Arabic names, and typical local portion sizes. Use metric units.
Reply with ONLY one JSON object, no other text, in this shape:
{"name": "short English name of the whole meal", "kcal": number, "protein": grams, "carbs": grams, "fat": grams, "note": "one short sentence on what you assumed, e.g. portion size"}
Totals are for everything described or shown. If it isn't food, use kcal 0 and say so in note.""".trimStart('\n')

        fun parse(reply: String): MealEstimate? {
            val a = reply.indexOf('{')
            val b = reply.lastIndexOf('}')
            if (a < 0 || b <= a) return null
            val obj = runCatching { JSONObject(reply.substring(a, b + 1)) }.getOrNull() ?: return null
            fun num(k: String): Double {
                val v = obj.opt(k)
                if (v is Number) return v.toDouble()
                if (v is String) return Regex("[0-9]+(\\.[0-9]+)?").find(v)?.value?.toDoubleOrNull() ?: 0.0
                return 0.0
            }
            fun r(x: Double) = x.swiftRoundedLocal()
            return MealEstimate(obj.optString("name").ifEmpty { "Meal" }, r(num("kcal")), r(num("protein")), r(num("carbs")), r(num("fat")),
                if (obj.isNull("note")) null else obj.optString("note").takeIf { obj.has("note") })
        }
    }
}

private fun Double.swiftRoundedLocal() = if (this >= 0) kotlin.math.floor(this + 0.5) else kotlin.math.ceil(this - 0.5)
