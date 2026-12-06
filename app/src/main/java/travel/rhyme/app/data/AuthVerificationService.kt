package travel.rhyme.app.data

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import travel.rhyme.app.BuildConfig
import travel.rhyme.app.R
import java.security.SecureRandom
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

data class OtpDispatchResult(
    val sentViaEmailRelay: Boolean,
    val postedNotification: Boolean,
    val fallbackPreviewCode: String?
)

object AuthVerificationService {

    private const val CHANNEL_ID = "relax_verification_codes"
    private const val CODE_TTL_MILLIS = 10 * 60 * 1000L
    private val rng = SecureRandom()

    private data class PendingOtp(
        val code: String,
        val expiresAtMillis: Long
    )

    private val activeCodes = ConcurrentHashMap<String, PendingOtp>()

    fun isValidEmail(email: String): Boolean {
        val trimmed = email.trim()
        return trimmed.length in 5..120 &&
            Regex("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$").matches(trimmed)
    }

    suspend fun sendEmailVerificationCode(
        context: Context,
        rawEmail: String
    ): OtpDispatchResult = withContext(Dispatchers.IO) {
        val email = rawEmail.trim().lowercase(Locale.US)
        val code = String.format(Locale.US, "%06d", rng.nextInt(900_000) + 100_000)
        activeCodes[email] = PendingOtp(
            code = code,
            expiresAtMillis = System.currentTimeMillis() + CODE_TTL_MILLIS
        )

        var sentViaRelay = false
        val apiKey = BuildConfig.RELAX_RESEND_API_KEY.trim()
        if (apiKey.isNotBlank()) {
            sentViaRelay = runCatching {
                val payload = buildJsonObject {
                    put("from", BuildConfig.RELAX_EMAIL_FROM)
                    put("to", buildJsonArray { add(kotlinx.serialization.json.JsonPrimitive(email)) })
                    put("subject", "$code is your Relax verification code")
                    put(
                        "html",
                        """
                        <div style="font-family:sans-serif;max-width:440px;margin:0 auto;padding:24px;border-radius:18px;border:1px solid #e5e7eb;">
                          <h2 style="margin:0 0 8px;color:#111827;">Verify your email for Relax</h2>
                          <p style="color:#4b5563;font-size:15px;">Enter this 6-digit verification code in the Relax app:</p>
                          <div style="font-size:32px;font-weight:800;letter-spacing:8px;padding:16px;background:#f3f4f6;border-radius:12px;text-align:center;color:#00A3FF;">$code</div>
                          <p style="color:#6b7280;font-size:12px;margin-top:16px;">This code expires in 10 minutes.</p>
                        </div>
                        """.trimIndent()
                    )
                }.toString()

                val req = Request.Builder()
                    .url("https://api.resend.com/emails")
                    .header("Authorization", "Bearer $apiKey")
                    .header("Content-Type", "application/json")
                    .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
                    .build()
                WorldPlacesService.httpClient.newCall(req).execute().use { resp ->
                    resp.isSuccessful
                }
            }.getOrDefault(false)
        }

        val notifPosted = postVerificationNotification(context.applicationContext, email, code)
        OtpDispatchResult(
            sentViaEmailRelay = sentViaRelay,
            postedNotification = notifPosted,
            fallbackPreviewCode = if (!sentViaRelay && !notifPosted) code else if (!sentViaRelay) code else null
        )
    }

    fun verifyCode(rawEmail: String, enteredCode: String): Boolean {
        val email = rawEmail.trim().lowercase(Locale.US)
        val cleanCode = enteredCode.filter { it.isDigit() }
        if (cleanCode.length != 6) return false
        val pending = activeCodes[email] ?: return false
        if (System.currentTimeMillis() > pending.expiresAtMillis) {
            activeCodes.remove(email)
            return false
        }
        val matched = pending.code == cleanCode
        if (matched) {
            activeCodes.remove(email)
        }
        return matched
    }

    fun nameAndHandleFromEmail(email: String): Pair<String, String> {
        val localPart = email.substringBefore("@").trim()
        val words = localPart
            .split(Regex("[._+-]+"))
            .map { it.replace(Regex("\\d+$"), "").trim() }
            .filter { it.isNotBlank() }
        val displayName = if (words.isNotEmpty()) {
            words.joinToString(" ") { w -> w.replaceFirstChar { it.uppercase(Locale.US) } }
        } else {
            localPart.replaceFirstChar { it.uppercase(Locale.US) }.ifBlank { "Traveller" }
        }
        val slug = localPart.lowercase(Locale.US).replace(Regex("[^a-z0-9]"), "")
        val handle = if (slug.isNotBlank()) "@$slug" else "@traveller"
        return displayName to handle
    }

    private fun postVerificationNotification(context: Context, email: String, code: String): Boolean {
        return runCatching {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Verification Codes",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "One-time sign-in verification codes for Relax"
                }
                nm.createNotificationChannel(channel)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                return false
            }

            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_sparkle_ai)
                .setContentTitle("Relax Verification Code: $code")
                .setContentText("Enter $code in Relax to sign in as $email")
                .setStyle(
                    NotificationCompat.BigTextStyle()
                        .bigText("Your 6-digit Relax verification code for $email is $code. Valid for 10 minutes.")
                )
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .build()

            NotificationManagerCompat.from(context).notify(4082, notification)
            true
        }.getOrDefault(false)
    }
}
