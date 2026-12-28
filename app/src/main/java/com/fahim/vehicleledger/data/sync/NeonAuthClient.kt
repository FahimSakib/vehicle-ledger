package com.fahim.vehicleledger.data.sync

import android.util.Base64
import com.fahim.vehicleledger.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

sealed interface AuthResult {
    data class SignedIn(
        val email: String,
        val userId: String?,
        val sessionCookie: String,
        val jwt: String?,
        val jwtExpiresAtMillis: Long
    ) : AuthResult

    data class NeedsVerification(val email: String) : AuthResult
    data object OtpVerified : AuthResult
    data class Error(val code: String?, val message: String) : AuthResult
    data object Offline : AuthResult
}

sealed interface SimpleAuthResult {
    data object Ok : SimpleAuthResult
    data class Error(val code: String?, val message: String) : SimpleAuthResult
    data object Offline : SimpleAuthResult
}

sealed interface RefreshResult {
    data class Ok(
        val sessionCookie: String,
        val userId: String?,
        val jwt: String,
        val jwtExpiresAtMillis: Long
    ) : RefreshResult

    data object SessionExpired : RefreshResult
    data object Offline : RefreshResult
}

/**
 * Minimal zero-dependency client for Neon Managed Better Auth REST endpoints.
 * Uses built-in HttpURLConnection + org.json. No Retrofit, OkHttp, or Origin spoofing.
 */
class NeonAuthClient(
    private val baseUrl: String = BuildConfig.NEON_AUTH_URL.trimEnd('/')
) {
    private data class HttpResponse(
        val code: Int,
        val body: String,
        val headers: Map<String, List<String>>
    )

    suspend fun signUp(email: String, password: String): AuthResult = withContext(Dispatchers.IO) {
        val cleanEmail = email.trim()
        val displayName = cleanEmail.substringBefore('@').ifBlank { "User" }
        val payload = JSONObject().apply {
            put("name", displayName)
            put("email", cleanEmail)
            put("password", password)
        }
        try {
            val res = request("POST", "$baseUrl/sign-up/email", payload.toString(), cookie = null)
            if (res.code in 200..299) {
                val cookie = extractCookieHeader(res.headers, existingCookie = null)
                val obj = runCatching { JSONObject(res.body) }.getOrNull()
                val userObj = obj?.optJSONObject("user")
                val userId = userObj?.optString("id")?.takeIf { it.isNotBlank() }
                val verified = userObj?.optBoolean("emailVerified", false) ?: false

                if (!cookie.isNullOrBlank() && verified) {
                    val jwtInfo = resolveJwtFromResponseOrSession(res.headers, cookie)
                    AuthResult.SignedIn(
                        email = userObj?.optString("email")?.takeIf { it.isNotBlank() } ?: cleanEmail,
                        userId = userId ?: jwtInfo.first?.let(::extractJwtSub),
                        sessionCookie = cookie,
                        jwt = jwtInfo.first,
                        jwtExpiresAtMillis = jwtInfo.second
                    )
                } else {
                    AuthResult.NeedsVerification(cleanEmail)
                }
            } else {
                parseAuthError(res.body, res.code)
            }
        } catch (_: IOException) {
            AuthResult.Offline
        } catch (e: Exception) {
            AuthResult.Error(null, e.localizedMessage ?: "Sign-up failed")
        }
    }

    suspend fun signIn(email: String, password: String): AuthResult = withContext(Dispatchers.IO) {
        val cleanEmail = email.trim()
        val payload = JSONObject().apply {
            put("email", cleanEmail)
            put("password", password)
        }
        try {
            val res = request("POST", "$baseUrl/sign-in/email", payload.toString(), cookie = null)
            if (res.code in 200..299) {
                val cookie = extractCookieHeader(res.headers, existingCookie = null)
                    ?: return@withContext AuthResult.Error(null, "Missing session cookie from server")
                val obj = runCatching { JSONObject(res.body) }.getOrNull()
                val userObj = obj?.optJSONObject("user")
                val jwtInfo = resolveJwtFromResponseOrSession(res.headers, cookie)
                val userId = userObj?.optString("id")?.takeIf { it.isNotBlank() }
                    ?: jwtInfo.first?.let(::extractJwtSub)
                AuthResult.SignedIn(
                    email = userObj?.optString("email")?.takeIf { it.isNotBlank() } ?: cleanEmail,
                    userId = userId,
                    sessionCookie = cookie,
                    jwt = jwtInfo.first,
                    jwtExpiresAtMillis = jwtInfo.second
                )
            } else {
                val err = parseAuthError(res.body, res.code)
                if (err.code?.contains("NOT_VERIFIED", ignoreCase = true) == true ||
                    err.message.contains("not verified", ignoreCase = true)
                ) {
                    AuthResult.NeedsVerification(cleanEmail)
                } else {
                    err
                }
            }
        } catch (_: IOException) {
            AuthResult.Offline
        } catch (e: Exception) {
            AuthResult.Error(null, e.localizedMessage ?: "Sign-in failed")
        }
    }

    suspend fun verifyEmailOtp(email: String, otp: String): AuthResult = withContext(Dispatchers.IO) {
        val cleanEmail = email.trim()
        val payload = JSONObject().apply {
            put("email", cleanEmail)
            put("otp", otp.trim())
        }
        try {
            val res = request("POST", "$baseUrl/email-otp/verify-email", payload.toString(), cookie = null)
            if (res.code in 200..299) {
                val cookie = extractCookieHeader(res.headers, existingCookie = null)
                if (!cookie.isNullOrBlank()) {
                    val obj = runCatching { JSONObject(res.body) }.getOrNull()
                    val userObj = obj?.optJSONObject("user")
                    val jwtInfo = resolveJwtFromResponseOrSession(res.headers, cookie)
                    val userId = userObj?.optString("id")?.takeIf { it.isNotBlank() }
                        ?: jwtInfo.first?.let(::extractJwtSub)
                    AuthResult.SignedIn(
                        email = userObj?.optString("email")?.takeIf { it.isNotBlank() } ?: cleanEmail,
                        userId = userId,
                        sessionCookie = cookie,
                        jwt = jwtInfo.first,
                        jwtExpiresAtMillis = jwtInfo.second
                    )
                } else {
                    AuthResult.OtpVerified
                }
            } else {
                parseAuthError(res.body, res.code)
            }
        } catch (_: IOException) {
            AuthResult.Offline
        } catch (e: Exception) {
            AuthResult.Error(null, e.localizedMessage ?: "Verification failed")
        }
    }

    suspend fun resendVerificationOtp(email: String): SimpleAuthResult = withContext(Dispatchers.IO) {
        val payload = JSONObject().apply {
            put("email", email.trim())
            put("type", "email-verification")
        }
        postSimple("$baseUrl/email-otp/send-verification-otp", payload.toString())
    }

    suspend fun requestPasswordReset(email: String): SimpleAuthResult = withContext(Dispatchers.IO) {
        val payload = JSONObject().apply {
            put("email", email.trim())
        }
        postSimple("$baseUrl/email-otp/request-password-reset", payload.toString())
    }

    suspend fun resetPassword(email: String, otp: String, newPassword: String): SimpleAuthResult =
        withContext(Dispatchers.IO) {
            val payload = JSONObject().apply {
                put("email", email.trim())
                put("otp", otp.trim())
                put("password", newPassword)
            }
            postSimple("$baseUrl/email-otp/reset-password", payload.toString())
        }

    /**
     * Calls GET /get-session with the stored session cookie.
     * Triggers Better Auth's sliding 7-day session renewal (when age > 1 day) and returns a fresh 15m JWT.
     */
    suspend fun refreshSessionAndJwt(currentCookie: String): RefreshResult = withContext(Dispatchers.IO) {
        try {
            val res = request("GET", "$baseUrl/get-session", body = null, cookie = currentCookie)
            if (res.code == 401 || res.code == 403) {
                return@withContext RefreshResult.SessionExpired
            }
            if (res.code !in 200..299) {
                return@withContext RefreshResult.Offline
            }

            val trimmed = res.body.trim()
            if (trimmed.isEmpty() || trimmed == "null") {
                return@withContext RefreshResult.SessionExpired
            }
            val obj = runCatching { JSONObject(trimmed) }.getOrNull()
                ?: return@withContext RefreshResult.Offline
            val sessionObj = obj.optJSONObject("session")
            val userObj = obj.optJSONObject("user")
            if (sessionObj == null && userObj == null) {
                return@withContext RefreshResult.SessionExpired
            }

            val updatedCookie = extractCookieHeader(res.headers, existingCookie = currentCookie)
                ?: currentCookie
            val headerJwt = findHeader(res.headers, "set-auth-jwt")
            val jwt = headerJwt?.takeIf { it.isNotBlank() } ?: fetchTokenFallback(updatedCookie)
                ?: return@withContext RefreshResult.Offline

            val expMillis = extractJwtExpMillis(jwt)
            val userId = userObj?.optString("id")?.takeIf { it.isNotBlank() }
                ?: extractJwtSub(jwt)

            RefreshResult.Ok(
                sessionCookie = updatedCookie,
                userId = userId,
                jwt = jwt,
                jwtExpiresAtMillis = expMillis
            )
        } catch (_: IOException) {
            RefreshResult.Offline
        } catch (_: Exception) {
            RefreshResult.Offline
        }
    }

    suspend fun signOut(cookie: String?) = withContext(Dispatchers.IO) {
        if (cookie.isNullOrBlank()) return@withContext
        runCatching {
            request("POST", "$baseUrl/sign-out", body = "{}", cookie = cookie)
        }
    }

    private fun postSimple(url: String, jsonBody: String): SimpleAuthResult {
        return try {
            val res = request("POST", url, jsonBody, cookie = null)
            if (res.code in 200..299) {
                SimpleAuthResult.Ok
            } else {
                val obj = runCatching { JSONObject(res.body) }.getOrNull()
                val code = obj?.optString("code")?.takeIf { it.isNotBlank() }
                val message = obj?.optString("message")?.takeIf { it.isNotBlank() }
                    ?: "HTTP ${res.code}"
                SimpleAuthResult.Error(code, message)
            }
        } catch (_: IOException) {
            SimpleAuthResult.Offline
        } catch (e: Exception) {
            SimpleAuthResult.Error(null, e.localizedMessage ?: "Request failed")
        }
    }

    private fun resolveJwtFromResponseOrSession(
        headers: Map<String, List<String>>,
        cookie: String
    ): Pair<String?, Long> {
        val directJwt = findHeader(headers, "set-auth-jwt")?.takeIf { it.isNotBlank() }
        if (directJwt != null) {
            return directJwt to extractJwtExpMillis(directJwt)
        }
        val sessionJwt = fetchJwtFromGetSession(cookie) ?: fetchTokenFallback(cookie)
        return if (sessionJwt != null) {
            sessionJwt to extractJwtExpMillis(sessionJwt)
        } else {
            null to 0L
        }
    }

    private fun fetchJwtFromGetSession(cookie: String): String? = runCatching {
        val res = request("GET", "$baseUrl/get-session", body = null, cookie = cookie)
        if (res.code in 200..299) {
            findHeader(res.headers, "set-auth-jwt")?.takeIf { it.isNotBlank() }
        } else null
    }.getOrNull()

    private fun fetchTokenFallback(cookie: String): String? = runCatching {
        val res = request("GET", "$baseUrl/token", body = null, cookie = cookie)
        if (res.code in 200..299) {
            JSONObject(res.body).optString("token").takeIf { it.isNotBlank() }
        } else null
    }.getOrNull()

    private val authOrigin: String by lazy {
        val u = URL(baseUrl)
        "${u.protocol}://${u.host}" + if (u.port > 0 && u.port != u.defaultPort) ":${u.port}" else ""
    }

    private fun request(
        method: String,
        urlString: String,
        body: String?,
        cookie: String?
    ): HttpResponse {
        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = TIMEOUT_MS
            readTimeout = TIMEOUT_MS
            instanceFollowRedirects = true
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Origin", authOrigin)
            setRequestProperty("User-Agent", "VehicleLedger/${BuildConfig.VERSION_NAME}")
            if (!cookie.isNullOrBlank()) {
                setRequestProperty("Cookie", cookie)
            }
            if (body != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
            }
        }
        return try {
            if (body != null) {
                conn.outputStream.use { out ->
                    out.write(body.toByteArray(Charsets.UTF_8))
                    out.flush()
                }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            val headerMap = conn.headerFields
                .filterKeys { it != null }
                .mapKeys { it.key!! }
            HttpResponse(code, text, headerMap)
        } finally {
            conn.disconnect()
        }
    }

    private fun parseAuthError(body: String, code: Int): AuthResult.Error {
        val obj = runCatching { JSONObject(body) }.getOrNull()
        val errCode = obj?.optString("code")?.takeIf { it.isNotBlank() }
        val message = obj?.optString("message")?.takeIf { it.isNotBlank() }
            ?: "HTTP $code"
        return AuthResult.Error(errCode, message)
    }

    private fun findHeader(headers: Map<String, List<String>>, name: String): String? {
        for ((k, v) in headers) {
            if (k.equals(name, ignoreCase = true)) {
                return v.firstOrNull { it.isNotBlank() }
            }
        }
        return null
    }

    private fun extractCookieHeader(
        headers: Map<String, List<String>>,
        existingCookie: String?
    ): String? {
        val jar = LinkedHashMap<String, String>()
        if (!existingCookie.isNullOrBlank()) {
            for (part in existingCookie.split(';')) {
                val pair = part.trim()
                val eq = pair.indexOf('=')
                if (eq > 0) {
                    jar[pair.substring(0, eq).trim()] = pair.substring(eq + 1).trim()
                }
            }
        }
        var sawSetCookie = false
        for ((k, values) in headers) {
            if (!k.equals("set-cookie", ignoreCase = true)) continue
            for (raw in values) {
                sawSetCookie = true
                val firstPart = raw.substringBefore(';').trim()
                val eq = firstPart.indexOf('=')
                if (eq <= 0) continue
                val name = firstPart.substring(0, eq).trim()
                val value = firstPart.substring(eq + 1).trim()
                val lower = raw.lowercase()
                if (value.isEmpty() || lower.contains("max-age=0")) {
                    jar.remove(name)
                } else {
                    jar[name] = value
                }
            }
        }
        if (jar.isEmpty()) return null
        if (!sawSetCookie && existingCookie.isNullOrBlank()) return null
        return jar.entries.joinToString("; ") { "${it.key}=${it.value}" }
    }

    companion object {
        private const val TIMEOUT_MS = 15_000

        private fun decodeJwtPayload(jwt: String): JSONObject? = runCatching {
            val parts = jwt.split('.')
            if (parts.size < 2) return@runCatching null
            val bytes = Base64.decode(
                parts[1],
                Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
            )
            JSONObject(String(bytes, Charsets.UTF_8))
        }.getOrNull()

        fun extractJwtExpMillis(jwt: String): Long {
            val expSeconds = decodeJwtPayload(jwt)?.optLong("exp", 0L) ?: 0L
            return if (expSeconds > 0L) {
                expSeconds * 1000L
            } else {
                System.currentTimeMillis() + 14 * 60_000L
            }
        }

        fun extractJwtSub(jwt: String): String? {
            return decodeJwtPayload(jwt)?.optString("sub")?.takeIf { it.isNotBlank() }
        }
    }
}
