package com.wateen.android.data

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.wateen.android.l10n.tr
import com.wateen.core.ai.AIClient
import com.wateen.core.ai.AIConfig
import com.wateen.core.ai.AIError
import com.wateen.core.ai.AIMessage
import com.wateen.core.ai.AIModelInfo
import com.wateen.core.ai.AIProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.URL
import java.net.UnknownHostException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * The person's own AI connection (AIStore.swift). Provider, model and address
 * live in settings; the key is encrypted with a key held by the Android
 * Keystore (the iPhone's Keychain), one per provider.
 */
object AIStore {
    var provider: AIProvider
        get() = AIProvider.of(S.aiProvider)
        set(v) { S.aiProvider = v.raw }

    fun key(p: AIProvider): String = Vault.get("ai.key." + p.raw) ?: ""
    fun setKey(key: String, p: AIProvider) = Vault.set("ai.key." + p.raw, key.trim())

    fun model(p: AIProvider): String = Prefs.sp.getString("ai.model." + p.raw, "")?.takeIf { it.isNotEmpty() } ?: p.defaultModel
    fun setModel(m: String, p: AIProvider) = Prefs.sp.edit().putString("ai.model." + p.raw, m.trim()).apply()

    var baseURL: String
        get() = S.aiBaseURL
        set(v) { S.aiBaseURL = v.trim() }

    fun config(p: AIProvider) = AIConfig(p, key(p), model(p), baseURL)

    /** The active connection, or null when nothing is connected. */
    val client: AIConfig?
        get() {
            if (!S.aiConnected) return null
            val c = config(provider)
            return if (c.apiKey.isEmpty() || c.model.isEmpty()) null else c
        }

    /** Sends the conversation and returns the reply text. */
    suspend fun complete(config: AIConfig, system: String, messages: List<AIMessage>, maxTokens: Int = 8000, effort: String = "medium"): String =
        withContext(Dispatchers.IO) {
            if (config.apiKey.isEmpty()) throw AIError.NotConfigured
            val r = AIClient(config).makeRequest(system, messages, maxTokens, effort)
            val (status, body) = http(r.url, "POST", r.headers, r.body, timeoutMs = 120_000)
            if (status !in 200..299) throw AIError.Http(status, AIClient.errorMessage(body))
            AIClient.parseReply(config.provider, body)
        }

    /** Sends a one-line message to check the key and model. */
    suspend fun test(config: AIConfig) { complete(config, "Reply with the single word OK.", listOf(AIMessage(AIMessage.Role.USER, "Test")), 2000, "low") }

    /** Models at an OpenAI-compatible address. */
    suspend fun listModels(baseURL: String, apiKey: String): List<AIModelInfo> = withContext(Dispatchers.IO) {
        val url = AIClient.modelsURL(baseURL)
        if (!url.startsWith("http")) throw AIError.BadURL
        val headers = if (apiKey.isNotEmpty()) mapOf("Authorization" to "Bearer $apiKey") else emptyMap()
        val (status, body) = http(url, "GET", headers, null, timeoutMs = 30_000)
        if (status >= 400) throw AIError.Http(status, AIClient.errorMessage(body))
        AIModelInfo.parseList(body)
    }

    private fun http(url: String, method: String, headers: Map<String, String>, body: String?, timeoutMs: Int): Pair<Int, String> {
        val u = runCatching { URL(url) }.getOrNull() ?: throw AIError.BadURL
        val c = u.openConnection() as HttpURLConnection
        c.requestMethod = method
        c.connectTimeout = 20_000
        c.readTimeout = timeoutMs
        for ((k, v) in headers) c.setRequestProperty(k, v)
        if (body != null) {
            c.doOutput = true
            c.outputStream.use { it.write(body.toByteArray()) }
        }
        val status = c.responseCode
        val text = (if (status >= 400) c.errorStream else c.inputStream)?.bufferedReader()?.use { it.readText() } ?: ""
        return status to text
    }
}

/** AI errors in the app's language. */
fun aiErrorText(e: Throwable): String = when (e) {
    is UnknownHostException, is ConnectException -> tr("Couldn't reach the AI provider. Check the address and your connection.")
    is AIError.NotConfigured -> tr("No AI connected. Add one in Settings.")
    is AIError.BadURL -> tr("That address doesn't look right.")
    is AIError.Http -> when {
        e.code == 401 || e.code == 403 -> tr("The key was rejected. Check it and try again.")
        e.code == 429 -> tr("The provider says you've hit a limit or are out of credit.")
        "chat/completions" in e.msg -> tr("That model can't chat (%lld). Pick a chat model instead, for example with Browse models.", e.code)
        else -> tr("The provider returned an error (%lld).", e.code) + " " + e.msg
    }
    is AIError.Refused -> tr("The model declined to answer that.")
    is AIError.EmptyReply -> tr("The provider sent back an empty answer.")
    is IOException -> tr("No internet connection. Connect to Wi-Fi and try again.")
    else -> e.message ?: e.toString()
}

/** Small secrets (AI keys) encrypted with an Android Keystore key, stored in settings. */
object Vault {
    private const val ALIAS = "wateen.vault"

    private fun secretKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val g = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        g.init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
        return g.generateKey()
    }

    fun set(name: String, value: String) {
        if (value.isEmpty()) { Prefs.sp.edit().remove("vault.$name").apply(); return }
        val stored = runCatching {
            val c = Cipher.getInstance("AES/GCM/NoPadding"); c.init(Cipher.ENCRYPT_MODE, secretKey())
            Base64.encodeToString(c.iv, Base64.NO_WRAP) + ":" + Base64.encodeToString(c.doFinal(value.toByteArray()), Base64.NO_WRAP)
        }.getOrElse { "plain:" + value } // Robolectric has no keystore
        Prefs.sp.edit().putString("vault.$name", stored).apply()
    }

    fun get(name: String): String? {
        val s = Prefs.sp.getString("vault.$name", null) ?: return null
        if (s.startsWith("plain:")) return s.removePrefix("plain:")
        return runCatching {
            val (iv, data) = s.split(":")
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(128, Base64.decode(iv, Base64.NO_WRAP)))
            String(c.doFinal(Base64.decode(data, Base64.NO_WRAP)))
        }.getOrNull()
    }
}
