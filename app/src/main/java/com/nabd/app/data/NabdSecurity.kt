package com.nabd.app.data

import android.util.Base64
import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import org.json.JSONArray
import org.json.JSONObject
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

enum class OperationType(val value: String) {
    CREATE("create"),
    UPDATE("update"),
    DELETE("delete"),
    LIST("list"),
    GET("get"),
    WRITE("write"),
}

fun handleFirestoreError(
    exception: Throwable,
    operationType: OperationType,
    path: String?,
): String {
    val causes = generateSequence(exception) { it.cause }
    val rootError = causes.firstOrNull { it is FirebaseFirestoreException }
        ?: causes.firstOrNull { it !is CancellationException }
        ?: exception

    val auth = FirebaseAuth.getInstance()
    val currentUser = auth.currentUser

    val providerInfoList = currentUser?.providerData?.map { provider ->
        JSONObject().apply {
            put("providerId", provider.providerId)
            put("email", provider.email)
        }
    } ?: emptyList()

    val authInfoJson = JSONObject().apply {
        put("userId", currentUser?.uid)
        put("email", currentUser?.email)
        put("emailVerified", currentUser?.isEmailVerified)
        put("tenantId", currentUser?.tenantId)
        put("providerInfo", JSONArray(providerInfoList))
    }

    val errorInfoJson = JSONObject().apply {
        put("error", rootError.message ?: rootError.toString())
        put("operationType", operationType.value)
        put("path", path)
        put("authInfo", authInfoJson)
    }

    val jsonString = errorInfoJson.toString()
    Log.e("FirestoreError", "Firestore Error: $jsonString")
    return jsonString
}

data class EncryptedPayload(
    val ciphertext: String,
    val iv: String,
)

/**
 * Client-side AES-256-GCM encryption for private chat messages stored in Cloud Firestore.
 * Each message uses a fresh random 12-byte IV and a conversation-scoped 256-bit key
 * derived from the sorted participant IDs + app domain salt via SHA-256.
 * This provides encrypted payload storage on top of Google Cloud TLS & AES-256 at-rest encryption.
 */
object NabdCrypto {
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val KEY_ALGORITHM = "AES"
    private const val GCM_TAG_BITS = 128
    private const val IV_LENGTH_BYTES = 12
    private const val DOMAIN_SEPARATOR = "nabd_v2_chat_aes256gcm"
    private val secureRandom = SecureRandom()

    private fun deriveChatKey(chatId: String, participantIds: List<String>): SecretKeySpec {
        val sortedIds = participantIds.sorted().joinToString(":")
        val material = "$DOMAIN_SEPARATOR|$chatId|$sortedIds"
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(material.toByteArray(StandardCharsets.UTF_8))
        return SecretKeySpec(digest, KEY_ALGORITHM)
    }

    fun encryptForChat(
        chatId: String,
        participantIds: List<String>,
        plaintext: String,
    ): EncryptedPayload {
        val iv = ByteArray(IV_LENGTH_BYTES).also { secureRandom.nextBytes(it) }
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(
            Cipher.ENCRYPT_MODE,
            deriveChatKey(chatId, participantIds),
            GCMParameterSpec(GCM_TAG_BITS, iv),
        )
        val encrypted = cipher.doFinal(plaintext.toByteArray(StandardCharsets.UTF_8))
        return EncryptedPayload(
            ciphertext = Base64.encodeToString(encrypted, Base64.NO_WRAP),
            iv = Base64.encodeToString(iv, Base64.NO_WRAP),
        )
    }

    fun decryptForChat(
        chatId: String,
        participantIds: List<String>,
        ciphertext: String,
        iv: String,
    ): String {
        if (ciphertext.isBlank() || iv.isBlank()) return ""
        return try {
            val cipherBytes = Base64.decode(ciphertext, Base64.NO_WRAP)
            val ivBytes = Base64.decode(iv, Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(
                Cipher.DECRYPT_MODE,
                deriveChatKey(chatId, participantIds),
                GCMParameterSpec(GCM_TAG_BITS, ivBytes),
            )
            String(cipher.doFinal(cipherBytes), StandardCharsets.UTF_8)
        } catch (t: Throwable) {
            Log.w("NabdCrypto", "Could not decrypt message", t)
            "رسالة مشفّرة"
        }
    }

    fun buildChatId(uidA: String, uidB: String): String =
        listOf(uidA.trim(), uidB.trim()).sorted().joinToString("_")

    fun buildSearchTokens(username: String, displayName: String): List<String> {
        val tokens = LinkedHashSet<String>()
        val cleanUser = username.trim().removePrefix("@").lowercase()
        val cleanName = displayName.trim().lowercase()

        for (i in 1..cleanUser.length.coerceAtMost(10)) {
            tokens += cleanUser.substring(0, i)
        }
        if (cleanUser.isNotEmpty()) tokens += cleanUser

        cleanName.split(Regex("\\s+")).filter { it.isNotBlank() }.forEach { part ->
            val limit = part.length.coerceAtMost(6)
            for (i in 1..limit) {
                if (tokens.size >= 20) break
                tokens += part.substring(0, i)
            }
        }
        return tokens.take(20)
    }
}
