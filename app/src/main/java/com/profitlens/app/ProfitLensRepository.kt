package com.profitlens.app

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.security.SecureRandom
import java.time.Instant
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class NativeSession(
    val userId: String,
    val email: String
)

data class NativeAuthResult(
    val message: String,
    val session: NativeSession? = null,
    val requiresPasswordReset: Boolean = false,
    val error: Boolean = false
)

data class SavedCalculation(
    val id: String,
    val name: String,
    val currency: String,
    val price: Double,
    val cost: Double,
    val contribution: Double,
    val marginPercent: Double,
    val quantity: Int,
    val updatedAt: Long
)

data class NativeSubscription(
    val status: String = "free",
    val sourcePlatform: String? = null,
    val currentPeriodEnd: String? = null
)

class ProfitLensRepository(context: Context) {
    private val appContext = context.applicationContext
    private val authStore = AuthStore(appContext)
    private val authPreferences: SharedPreferences =
        appContext.getSharedPreferences("profitlens_auth", Context.MODE_PRIVATE)

    suspend fun restoreSession(): NativeSession? = withContext(Dispatchers.IO) {
        val stored = authStore.load() ?: return@withContext null
        try {
            val access = stored.optString("access")
            val user = try {
                SupabaseApi.getUser(access)
            } catch (_: Exception) {
                val refreshed = authStore.refreshSession()
                SupabaseApi.getUser(refreshed.getString("access_token"))
            }
            val latest = authStore.load() ?: return@withContext null
            val userId = user.optString("id", latest.optString("user_id"))
            val email = user.optString("email", latest.optString("email"))
            if (userId.isBlank()) return@withContext null
            NativeSession(userId, email)
        } catch (_: Exception) {
            authStore.clear()
            null
        }
    }

    suspend fun signIn(email: String, password: String): NativeAuthResult = withContext(Dispatchers.IO) {
        try {
            val response = SupabaseApi.signIn(email.trim(), password)
            val access = response.optString("access_token")
            val refresh = response.optString("refresh_token")
            val user = response.optJSONObject("user")
            val userId = user?.optString("id").orEmpty()
            if (access.isBlank() || refresh.isBlank() || userId.isBlank()) {
                return@withContext NativeAuthResult("Giriş oturumu oluşturulamadı. E-posta doğrulamasını kontrol edin.", error = true)
            }
            authStore.save(access, refresh, userId, user?.optString("email") ?: email.trim())
            NativeAuthResult("Giriş başarılı.", NativeSession(userId, user?.optString("email") ?: email.trim()))
        } catch (error: Exception) {
            NativeAuthResult(error.message ?: "Giriş başarısız.", error = true)
        }
    }

    suspend fun signUp(email: String, password: String): NativeAuthResult = withContext(Dispatchers.IO) {
        try {
            val verifier = createVerifier()
            authPreferences.edit().putString("pkce_verifier", verifier).apply()
            val response = SupabaseApi.signUp(email.trim(), password, challengeFor(verifier))
            val access = response.optString("access_token")
            val refresh = response.optString("refresh_token")
            val user = response.optJSONObject("user")
            val userId = user?.optString("id").orEmpty()
            if (access.isBlank() || refresh.isBlank() || userId.isBlank()) {
                return@withContext NativeAuthResult("Kayıt alındı. E-posta doğrulama bağlantısını açtıktan sonra giriş yapın.")
            }
            authPreferences.edit().remove("pkce_verifier").apply()
            authStore.save(access, refresh, userId, user?.optString("email") ?: email.trim())
            NativeAuthResult("Hesap oluşturuldu.", NativeSession(userId, email.trim()))
        } catch (error: Exception) {
            NativeAuthResult(error.message ?: "Kayıt oluşturulamadı.", error = true)
        }
    }

    suspend fun startGoogleOAuth(): String = withContext(Dispatchers.IO) {
        val verifier = createVerifier()
        authPreferences.edit().putString("pkce_verifier", verifier).apply()
        SupabaseApi.googleOAuthUrl(verifier, challengeFor(verifier))
    }

    suspend fun requestPasswordReset(email: String): NativeAuthResult = withContext(Dispatchers.IO) {
        try {
            val verifier = createVerifier()
            authPreferences.edit().putString("pkce_verifier", verifier).apply()
            SupabaseApi.recoverPassword(email.trim(), challengeFor(verifier))
            NativeAuthResult("Şifre sıfırlama bağlantısı gönderildiyse e-posta kutunuzu kontrol edin.")
        } catch (error: Exception) {
            NativeAuthResult(error.message ?: "Şifre sıfırlama isteği başarısız.", error = true)
        }
    }

    suspend fun completeAuthCallback(uri: Uri): NativeAuthResult = withContext(Dispatchers.IO) {
        if (uri.scheme != "profitlens" || uri.host != "auth") {
            return@withContext NativeAuthResult("Desteklenmeyen kimlik doğrulama bağlantısı.", error = true)
        }
        val authError = uri.getQueryParameter("error")
        if (!authError.isNullOrBlank()) {
            authPreferences.edit().remove("pkce_verifier").apply()
            return@withContext NativeAuthResult(
                uri.getQueryParameter("error_description") ?: authError,
                error = true
            )
        }
        val code = uri.getQueryParameter("code")
            ?: return@withContext NativeAuthResult("Doğrulama kodu bulunamadı.", error = true)
        val verifier = authPreferences.getString("pkce_verifier", "").orEmpty()
        if (verifier.isBlank()) {
            return@withContext NativeAuthResult("Güvenli doğrulama anahtarı bulunamadı. Yeniden deneyin.", error = true)
        }
        try {
            val session = SupabaseApi.exchangeCode(code, verifier)
            val access = session.getString("access_token")
            val refresh = session.getString("refresh_token")
            val user = session.optJSONObject("user") ?: SupabaseApi.getUser(access)
            val userId = user.optString("id")
            val email = user.optString("email")
            if (userId.isBlank()) throw IllegalStateException("Kullanıcı kimliği alınamadı.")
            authStore.save(access, refresh, userId, email)
            authPreferences.edit().remove("pkce_verifier").apply()
            NativeAuthResult(
                if (uri.path == "/reset") "Şifre sıfırlama doğrulandı." else "E-posta doğrulandı.",
                NativeSession(userId, email),
                requiresPasswordReset = uri.path == "/reset"
            )
        } catch (error: Exception) {
            NativeAuthResult(error.message ?: "Doğrulama bağlantısı tamamlanamadı.", error = true)
        }
    }

    suspend fun updatePassword(password: String): NativeAuthResult = withContext(Dispatchers.IO) {
        try {
            val session = authStore.load() ?: return@withContext NativeAuthResult("Oturum bulunamadı.", error = true)
            SupabaseApi.updatePassword(session.getString("access"), password)
            NativeAuthResult("Şifreniz güncellendi.", NativeSession(session.getString("user_id"), session.optString("email")))
        } catch (error: Exception) {
            NativeAuthResult(error.message ?: "Şifre güncellenemedi.", error = true)
        }
    }

    suspend fun signOut() = withContext(Dispatchers.IO) {
        val session = authStore.load()
        authStore.clear()
        if (session != null) {
            try {
                SupabaseApi.signOut(session.optString("access"))
            } catch (_: Exception) {
                // Local credentials are cleared even when remote sign-out is unavailable.
            }
        }
    }

    suspend fun loadCalculations(): List<SavedCalculation> = withContext(Dispatchers.IO) {
        val session = authStore.load() ?: return@withContext emptyList()
        val access = currentAccessToken()
        val rows = SupabaseApi.downloadRecords(access, session.getString("user_id"))
        buildList {
            for (index in 0 until rows.length()) {
                val row = rows.optJSONObject(index) ?: continue
                if (!row.isNull("deleted_at")) continue
                val payload = row.optJSONObject("payload") ?: continue
                val id = row.optString("record_id")
                add(
                    SavedCalculation(
                        id = id,
                        name = payload.optString("name", "Ürün"),
                        currency = payload.optString("currency", "TRY"),
                        price = payload.optDouble("price", 0.0),
                        cost = payload.optDouble("cost", 0.0),
                        contribution = payload.optDouble("net_contribution", 0.0),
                        marginPercent = payload.optDouble("net_margin", 0.0),
                        quantity = payload.optInt("quantity", 1).coerceAtLeast(1),
                        updatedAt = payload.optLong("date", System.currentTimeMillis())
                    )
                )
            }
        }.sortedByDescending { it.updatedAt }
    }

    suspend fun saveCalculation(
        name: String,
        currency: String,
        values: Map<String, Double>,
        reserveMode: String,
        vatMode: String,
        marketplace: String
    ): SavedCalculation = withContext(Dispatchers.IO) {
        val session = authStore.load() ?: throw IllegalStateException("Önce giriş yapın.")
        val access = currentAccessToken()
        val id = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        val payload = JSONObject().apply {
            put("id", id)
            put("name", name.trim())
            put("currency", currency)
            put("date", now)
            values.forEach { (key, value) -> put(key, value) }
            put("reserveMode", reserveMode)
            put("vatMode", vatMode)
            put("marketplace", marketplace)
            put("net_contribution", values["net_contribution"] ?: 0.0)
            put("net_margin", values["net_margin"] ?: 0.0)
        }
        val row = JSONObject().apply {
            put("user_id", session.getString("user_id"))
            put("record_id", id)
            put("payload", payload)
            put("updated_at", Instant.now().toString())
            put("deleted_at", JSONObject.NULL)
        }
        SupabaseApi.uploadRows(access, JSONArray().put(row))
        SavedCalculation(
            id, name.trim(), currency, values["price"] ?: 0.0, values["cost"] ?: 0.0,
            values["net_contribution"] ?: 0.0, values["net_margin"] ?: 0.0,
            (values["quantity"] ?: 1.0).toInt().coerceAtLeast(1), now
        )
    }

    suspend fun runProductRadar(input: JSONObject): JSONObject = withContext(Dispatchers.IO) {
        SupabaseApi.productRadar(currentAccessToken(), input)
    }

    suspend fun loadSubscription(): NativeSubscription = withContext(Dispatchers.IO) {
        val session = authStore.load() ?: return@withContext NativeSubscription()
        val rows = SupabaseApi.subscription(currentAccessToken(), session.getString("user_id"))
        val row = rows.optJSONObject(0) ?: return@withContext NativeSubscription()
        NativeSubscription(
            status = row.optString("status", "free"),
            sourcePlatform = row.optString("source_platform").takeIf { it.isNotBlank() && it != "null" },
            currentPeriodEnd = row.optString("current_period_end").takeIf { it.isNotBlank() && it != "null" }
        )
    }

    suspend fun verifyGooglePlayPurchase(purchaseToken: String, productId: String, obfuscatedAccountId: String): NativeSubscription =
        withContext(Dispatchers.IO) {
            val response = SupabaseApi.verifyGooglePlayPurchase(
                currentAccessToken(), purchaseToken, productId, obfuscatedAccountId
            )
            NativeSubscription(
                status = response.optString("status", "free"),
                sourcePlatform = response.optString("source_platform", "google_play"),
                currentPeriodEnd = response.optString("current_period_end").takeIf { it.isNotBlank() && it != "null" }
            )
        }

    suspend fun obfuscatedAccountId(): String = withContext(Dispatchers.IO) {
        val session = authStore.load() ?: throw IllegalStateException("Oturum bulunamadı.")
        Base64.encodeToString(
            MessageDigest.getInstance("SHA-256").digest(session.getString("user_id").toByteArray()),
            Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP
        )
    }

    suspend fun deleteAccount() = withContext(Dispatchers.IO) {
        SupabaseApi.deleteAccount(currentAccessToken())
        authStore.clear()
    }

    private fun currentAccessToken(): String {
        val session = authStore.load() ?: throw IllegalStateException("Oturum bulunamadı.")
        val access = session.getString("access")
        val expiry = runCatching {
            val payload = access.split(".")[1]
            val decoded = String(Base64.decode(payload, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP))
            JSONObject(decoded).optLong("exp", 0L)
        }.getOrDefault(0L)
        if (expiry > System.currentTimeMillis() / 1000L + 60L) return access
        val refreshed = authStore.refreshSession()
        return refreshed.optString("access_token").takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("Oturum yenilenemedi. Yeniden giriş yapın.")
    }

    private fun createVerifier(): String {
        val bytes = ByteArray(64)
        SecureRandom().nextBytes(bytes)
        return Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
    }

    private fun challengeFor(verifier: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray())
        return Base64.encodeToString(digest, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
    }
}
