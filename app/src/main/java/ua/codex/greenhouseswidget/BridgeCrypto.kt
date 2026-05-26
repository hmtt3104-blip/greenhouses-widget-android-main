package ua.codex.greenhouseswidget

import android.util.Base64
import org.json.JSONObject
import java.nio.charset.StandardCharsets
import java.security.SecureRandom
import java.time.Instant
import java.time.temporal.ChronoUnit
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

object BridgeCrypto {
    private const val COMPACT_PREFIX = "GHB1"
    data class PacketOrderKey(
        val directionPriority: Int,
        val sentAtEpochSec: Long,
        val seq: Int,
    )

    private val tokenToDirection = mapOf(
        "p2a" to "pi_to_app",
        "a2p" to "app_to_pi",
    )
    private val directionToToken = tokenToDirection.entries.associate { (token, direction) -> direction to token }

    fun packetDirection(packetText: String): String? {
        return runCatching { parseEnvelope(packetText).optString("dir").takeIf { it.isNotBlank() } }
            .getOrNull()
    }

    fun packetOrderKey(packetText: String): PacketOrderKey? {
        return runCatching {
            val envelope = parseEnvelope(packetText)
            val direction = envelope.optString("dir")
            val sentAtEpochSec = Instant.parse(envelope.getString("sent_at")).epochSecond
            val seq = envelope.optInt("seq", Int.MAX_VALUE)
            PacketOrderKey(
                directionPriority = when (direction) {
                    "app_to_pi" -> 0
                    "pi_to_app" -> 1
                    else -> 2
                },
                sentAtEpochSec = sentAtEpochSec,
                seq = seq,
            )
        }.getOrNull()
    }

    fun decryptPiToAppPacket(packetText: String, piToAppKeyB64: String): String {
        return decryptPacket(
            packetText = packetText,
            keyB64 = piToAppKeyB64,
            expectedDirection = "pi_to_app",
        )
    }

    fun decryptAppToPiPacket(packetText: String, appToPiKeyB64: String): String {
        return decryptPacket(
            packetText = packetText,
            keyB64 = appToPiKeyB64,
            expectedDirection = "app_to_pi",
        )
    }

    private fun decryptPacket(
        packetText: String,
        keyB64: String,
        expectedDirection: String,
    ): String {
        val keyLabel = if (expectedDirection == "pi_to_app") "Pi->app" else "App->Pi"
        require(keyB64.isNotBlank()) { "$keyLabel key is empty" }
        val envelope = parseEnvelope(packetText)
        val direction = envelope.optString("dir")
        require(direction == expectedDirection) { "Expected $expectedDirection packet, got: $direction" }

        val sentAt = Instant.parse(envelope.getString("sent_at"))
        val ttlSec = envelope.getLong("ttl_sec")
        require(Instant.now().isBefore(sentAt.plusSeconds(ttlSec))) { "Packet expired" }

        val key = decodeUrlSafeBase64(keyB64)
        require(key.size == 32) { "$keyLabel key must decode to 32 bytes" }

        val nonce = decodeUrlSafeBase64(envelope.getString("nonce_b64"))
        val ciphertext = decodeUrlSafeBase64(envelope.getString("ciphertext_b64"))
        val aad = canonicalAadJson(
            version = envelope.getInt("v"),
            direction = direction,
            algorithm = envelope.getString("alg"),
            sentAt = envelope.getString("sent_at"),
            ttlSec = ttlSec,
            seq = if (envelope.has("seq") && !envelope.isNull("seq")) envelope.getInt("seq") else null,
        ).toByteArray(StandardCharsets.UTF_8)

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(
            Cipher.DECRYPT_MODE,
            SecretKeySpec(key, "AES"),
            GCMParameterSpec(128, nonce),
        )
        cipher.updateAAD(aad)
        val plaintext = cipher.doFinal(ciphertext)
        return plaintext.toString(StandardCharsets.UTF_8)
    }

    fun encryptAppToPiPacket(
        payloadText: String,
        appToPiKeyB64: String,
        seq: Int,
        ttlSec: Long,
        sentAt: String = Instant.now().truncatedTo(ChronoUnit.SECONDS).toString(),
    ): String {
        require(appToPiKeyB64.isNotBlank()) { "App->Pi key is empty" }
        val key = decodeUrlSafeBase64(appToPiKeyB64)
        require(key.size == 32) { "App->Pi key must decode to 32 bytes" }

        val nonce = ByteArray(12).also { SecureRandom().nextBytes(it) }
        val aadJson = canonicalAadJson(
            version = 1,
            direction = "app_to_pi",
            algorithm = "AES-256-GCM",
            sentAt = sentAt,
            ttlSec = ttlSec,
            seq = seq,
        )

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(
            Cipher.ENCRYPT_MODE,
            SecretKeySpec(key, "AES"),
            GCMParameterSpec(128, nonce),
        )
        cipher.updateAAD(aadJson.toByteArray(StandardCharsets.UTF_8))
        val ciphertext = cipher.doFinal(payloadText.toByteArray(StandardCharsets.UTF_8))
        return buildCompactEnvelope(
            direction = "app_to_pi",
            sentAt = sentAt,
            ttlSec = ttlSec,
            seq = seq,
            nonceB64 = encodeUrlSafeBase64(nonce),
            ciphertextB64 = encodeUrlSafeBase64(ciphertext),
        )
    }

    private fun parseEnvelope(packetText: String): JSONObject {
        val trimmed = packetText.trim()
        if (!trimmed.startsWith("$COMPACT_PREFIX|")) {
            return JSONObject(trimmed)
        }

        val parts = trimmed.split('|', limit = 7)
        require(parts.size == 7) { "Invalid compact packet field count" }
        val direction = tokenToDirection[parts[1]] ?: error("Unknown compact direction token: ${parts[1]}")
        val sentAt = Instant.ofEpochSecond(parts[2].toLong()).truncatedTo(ChronoUnit.SECONDS).toString()
        return JSONObject()
            .put("v", 1)
            .put("dir", direction)
            .put("alg", "AES-256-GCM")
            .put("sent_at", sentAt)
            .put("ttl_sec", parts[3].toLong())
            .put("seq", parts[4].toInt())
            .put("nonce_b64", parts[5])
            .put("ciphertext_b64", parts[6])
    }

    private fun buildCompactEnvelope(
        direction: String,
        sentAt: String,
        ttlSec: Long,
        seq: Int,
        nonceB64: String,
        ciphertextB64: String,
    ): String {
        val directionToken = directionToToken[direction] ?: error("Unknown direction: $direction")
        val epochSeconds = Instant.parse(sentAt).epochSecond
        return listOf(
            COMPACT_PREFIX,
            directionToken,
            epochSeconds.toString(),
            ttlSec.toString(),
            seq.toString(),
            nonceB64,
            ciphertextB64,
        ).joinToString("|")
    }

    private fun canonicalAadJson(
        version: Int,
        direction: String,
        algorithm: String,
        sentAt: String,
        ttlSec: Long,
        seq: Int?,
    ): String {
        val seqPart = seq?.toString() ?: "null"
        return buildString {
            append('{')
            append("\"alg\":\"").append(algorithm).append("\",")
            append("\"dir\":\"").append(direction).append("\",")
            append("\"sent_at\":\"").append(sentAt).append("\",")
            append("\"seq\":").append(seqPart).append(',')
            append("\"ttl_sec\":").append(ttlSec).append(',')
            append("\"v\":").append(version)
            append('}')
        }
    }

    private fun decodeUrlSafeBase64(value: String): ByteArray {
        val padding = "=".repeat((4 - value.length % 4) % 4)
        return Base64.decode(value + padding, Base64.URL_SAFE or Base64.NO_WRAP)
    }

    private fun encodeUrlSafeBase64(value: ByteArray): String {
        return Base64.encodeToString(value, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    }
}
