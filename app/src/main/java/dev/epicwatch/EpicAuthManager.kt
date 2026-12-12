package dev.epicwatch

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import okhttp3.Credentials
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Epic account authorization-code login and encrypted refresh-token storage. */
object EpicAuthManager {
    private const val OAUTH_HOST = "account-public-service-prod03.ol.epicgames.com"
    private const val CLIENT_ID = "34a02cf8f4414e29b15921876da36f9a"
    private const val CLIENT_SECRET = "daafbccc737745039dffe53d94fc76cf"
    private const val KEY_ALIAS = "epicwatch.refresh-token"
    private const val PREFS = "epicwatch"
    private const val TOKEN_KEY = "refresh_token_encrypted"
    private val client = OkHttpClient()

    fun loginUrl(): String {
        val redirect = "https://www.epicgames.com/id/api/redirect?clientId=$CLIENT_ID&responseType=code"
        return "https://www.epicgames.com/id/login?redirectUrl=" +
            URLEncoder.encode(redirect, Charsets.UTF_8.name())
    }

    fun getAccountName(context: Context): String? =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("epic_account_name", null)

    fun isSignedIn(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).contains(TOKEN_KEY)

    fun exchangeAuthorizationCode(context: Context, code: String): String {
        require(code.isNotBlank()) { "Epic returned an empty authorization code." }
        val body = FormBody.Builder()
            .add("grant_type", "authorization_code")
            .add("code", code)
            .add("token_type", "eg1")
            .build()
        val request = Request.Builder()
            .url("https://$OAUTH_HOST/account/api/oauth/token")
            .header("Authorization", Credentials.basic(CLIENT_ID, CLIENT_SECRET))
            .header("User-Agent", "UELauncher/14.0.8-22004686")
            .post(body)
            .build()
        client.newCall(request).execute().use { response ->
            val payload = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val message = runCatching { JSONObject(payload).optString("errorMessage") }.getOrNull()
                error(message?.takeIf { it.isNotBlank() } ?: "Epic sign-in failed (HTTP ${response.code}).")
            }
            val json = JSONObject(payload)
            val refreshToken = json.optString("refresh_token")
            if (refreshToken.isBlank()) error("Epic did not return a refresh token.")
            val displayName = json.optString("displayName").ifBlank { "Epic account" }
            saveRefreshToken(context, refreshToken)
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString("epic_account_name", displayName)
                .putString("epic_account_id", json.optString("account_id"))
                .apply()
            return displayName
        }
    }

    fun getValidAccessToken(context: Context): String? {
        val refreshToken = readRefreshToken(context) ?: return null
        val body = FormBody.Builder()
            .add("grant_type", "refresh_token")
            .add("refresh_token", refreshToken)
            .add("token_type", "eg1")
            .build()
        val request = Request.Builder()
            .url("https://$OAUTH_HOST/account/api/oauth/token")
            .header("Authorization", Credentials.basic(CLIENT_ID, CLIENT_SECRET))
            .header("User-Agent", "UELauncher/14.0.8-22004686")
            .post(body)
            .build()
        client.newCall(request).execute().use { response ->
            val payload = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                if (response.code == 400 || response.code == 401) signOut(context)
                error("Could not refresh the Epic session (HTTP ${response.code}).")
            }
            val json = JSONObject(payload)
            val accessToken = json.optString("access_token")
            if (accessToken.isBlank()) error("Epic did not return an access token.")
            json.optString("refresh_token").takeIf { it.isNotBlank() }?.let {
                saveRefreshToken(context, it)
            }
            return accessToken
        }
    }

    fun signOut(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .remove(TOKEN_KEY).remove("epic_account_name").remove("epic_account_id").apply()
    }

    private fun saveRefreshToken(context: Context, token: String) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val encrypted = cipher.doFinal(token.toByteArray(Charsets.UTF_8))
        val combined = cipher.iv + encrypted
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(TOKEN_KEY, Base64.encodeToString(combined, Base64.NO_WRAP)).apply()
    }

    private fun readRefreshToken(context: Context): String? {
        val encoded = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(TOKEN_KEY, null) ?: return null
        return runCatching {
            val combined = Base64.decode(encoded, Base64.NO_WRAP)
            require(combined.size > 12)
            val iv = combined.copyOfRange(0, 12)
            val ciphertext = combined.copyOfRange(12, combined.size)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(ciphertext), Charsets.UTF_8)
        }.getOrElse {
            signOut(context)
            null
        }
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            ).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return generator.generateKey()
    }
}
