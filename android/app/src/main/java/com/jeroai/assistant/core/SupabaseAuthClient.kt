package com.jeroai.assistant.core

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class SupabaseAuthConfig(
    val projectUrl: String,
    val anonKey: String
) {
    fun validated(): SupabaseAuthConfig {
        val normalized = projectUrl.trim().trimEnd('/')
        val parsed = runCatching { URL(normalized) }.getOrNull()
        require(parsed != null && parsed.protocol == "https" && !parsed.host.isNullOrBlank() &&
            parsed.userInfo == null && parsed.query == null && parsed.ref == null) {
            "Supabase URL must be a valid HTTPS project URL."
        }
        require(anonKey.isNotBlank()) { "Supabase publishable/anon key is required." }
        return copy(projectUrl = normalized, anonKey = anonKey.trim())
    }
}

data class JeroUserSession(
    val userId: String,
    val accessToken: String,
    val refreshToken: String,
    val expiresAtMillis: Long
)

/**
 * Stores the Supabase session encrypted with an AES-GCM key held by Android
 * Keystore. The Supabase anon/publishable key is public client configuration;
 * never place a Supabase service-role key or AI-provider key in this app.
 */
private class SecureSessionStore(context: Context) {
    private val preferences = context.applicationContext
        .getSharedPreferences("jero_secure_session", Context.MODE_PRIVATE)

    @Synchronized
    fun save(session: JeroUserSession) {
        val json = JSONObject()
            .put("userId", session.userId)
            .put("accessToken", session.accessToken)
            .put("refreshToken", session.refreshToken)
            .put("expiresAtMillis", session.expiresAtMillis)
            .toString()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, secretKey())
        val encrypted = cipher.doFinal(json.toByteArray(Charsets.UTF_8))
        val combined = cipher.iv + encrypted
        preferences.edit()
            .putString("session", Base64.encodeToString(combined, Base64.NO_WRAP))
            .apply()
    }

    @Synchronized
    fun load(): JeroUserSession? = runCatching {
        val encoded = preferences.getString("session", null) ?: return null
        val combined = Base64.decode(encoded, Base64.NO_WRAP)
        require(combined.size > 12) { "Invalid encrypted session." }
        val iv = combined.copyOfRange(0, 12)
        val encrypted = combined.copyOfRange(12, combined.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(128, iv))
        val json = JSONObject(String(cipher.doFinal(encrypted), Charsets.UTF_8))
        JeroUserSession(
            userId = json.getString("userId"),
            accessToken = json.getString("accessToken"),
            refreshToken = json.getString("refreshToken"),
            expiresAtMillis = json.getLong("expiresAtMillis")
        )
    }.getOrNull()

    @Synchronized
    fun clear() {
        preferences.edit().remove("session").apply()
    }

    private fun secretKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val alias = "jero_session_aes_gcm"
        (keyStore.getKey(alias, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(
                alias,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return generator.generateKey()
    }
}

/**
 * Minimal Supabase Auth REST client. Run network methods on Dispatchers.IO.
 * The access-token supplier can be passed to NeuralGatewayProvider.
 */
private class SupabaseAuthException(val statusCode: Int, message: String) : IllegalStateException(message)

class SupabaseAuthClient(context: Context, config: SupabaseAuthConfig) {
    private val settings = config.validated()
    private val store = SecureSessionStore(context)

    @Synchronized
    fun signInWithPassword(email: String, password: String): JeroUserSession {
        require(email.isNotBlank() && password.isNotBlank()) { "Email and password are required." }
        val response = request(
            "/auth/v1/token?grant_type=password",
            JSONObject().put("email", email.trim()).put("password", password)
        )
        return parseAndSave(response)
    }

    @Synchronized
    fun getValidAccessToken(): String? {
        val current = store.load() ?: return null
        if (current.expiresAtMillis > System.currentTimeMillis() + 60_000L) {
            return current.accessToken
        }
        return try {
            val response = request(
                "/auth/v1/token?grant_type=refresh_token",
                JSONObject().put("refresh_token", current.refreshToken)
            )
            parseAndSave(response).accessToken
        } catch (error: SupabaseAuthException) {
            // Clear only when Supabase explicitly rejects the refresh token.
            if (error.statusCode == 400 || error.statusCode == 401) store.clear()
            null
        } catch (_: Exception) {
            // Preserve the encrypted session during transient network failures.
            null
        }
    }

    fun currentUserId(): String? = store.load()?.userId

    @Synchronized
    fun signOutLocally() = store.clear()

    private fun parseAndSave(response: JSONObject): JeroUserSession {
        val userId = response.optJSONObject("user")?.optString("id").orEmpty()
        val accessToken = response.optString("access_token")
        val refreshToken = response.optString("refresh_token")
        require(userId.isNotBlank() && accessToken.isNotBlank() && refreshToken.isNotBlank()) {
            "Supabase did not return a complete signed-in session."
        }
        val expiresIn = response.optLong("expires_in", 3600L).coerceAtLeast(60L)
        val session = JeroUserSession(
            userId = userId,
            accessToken = accessToken,
            refreshToken = refreshToken,
            expiresAtMillis = System.currentTimeMillis() + expiresIn * 1000L
        )
        store.save(session)
        return session
    }

    private fun readLimitedResponse(input: java.io.InputStream): String {
        val output = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(8 * 1024)
        var total = 0
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            total += count
            if (total > MAX_AUTH_RESPONSE_BYTES) {
                throw IllegalStateException("Supabase authentication response exceeded the size limit.")
            }
            output.write(buffer, 0, count)
        }
        return output.toString(Charsets.UTF_8.name())
    }

    private fun request(path: String, body: JSONObject): JSONObject {
        val connection = URL(settings.projectUrl + path).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "POST"
            connection.connectTimeout = 10_000
            connection.readTimeout = 20_000
            connection.doOutput = true
            connection.setRequestProperty("apikey", settings.anonKey)
            connection.setRequestProperty("Content-Type", "application/json")
            connection.setRequestProperty("Accept", "application/json")
            connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.use { readLimitedResponse(it) }.orEmpty()
            if (status !in 200..299) {
                val message = runCatching {
                    JSONObject(text).optString("msg")
                        .ifBlank { JSONObject(text).optString("message") }
                }.getOrDefault("")
                throw SupabaseAuthException(status, message.take(240).ifBlank { "Sign-in request failed ($status)." })
            }
            return JSONObject(text)
        } finally {
            connection.disconnect()
        }
    }
    
    private companion object {
        const val MAX_AUTH_RESPONSE_BYTES = 256 * 1024
    }
}
