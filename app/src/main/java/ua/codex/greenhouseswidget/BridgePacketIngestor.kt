package ua.codex.greenhouseswidget

import android.content.Context
import org.json.JSONObject
import java.util.regex.Pattern

object BridgePacketIngestor {
    private val compactPacketPattern = Pattern.compile(
        """GHB1\|(p2a|a2p)\|\d+\|\d+\|\d+\|[A-Za-z0-9_-]+\|[A-Za-z0-9_-]+""",
    )

    fun ingestAnyText(context: Context, rawText: String): String {
        val compactPackets = extractCompactPackets(rawText)
        if (compactPackets.isNotEmpty()) {
            val results = ingestPacketTexts(
                context = context,
                packetTexts = compactPackets,
            )
            return results.lastOrNull() ?: error("No compact packet could be imported")
        }

        val jsonText = extractJsonObject(rawText)
        val payload = JSONObject(jsonText)
        return if (payload.has("ciphertext_b64") && payload.has("nonce_b64")) {
            ingestEncryptedPacket(context, jsonText)
        } else {
            ingestPayloadText(context, jsonText, source = "shared_plain_payload")
        }
    }

    fun ingestEncryptedPacket(context: Context, packetText: String): String {
        val decrypted = BridgeCrypto.decryptPiToAppPacket(
            packetText = packetText,
            piToAppKeyB64 = WidgetPrefs.piToAppKeyB64(context),
        )
        return ingestPayloadText(context, decrypted, source = "telegram_bridge")
    }

    fun ingestNotificationPacket(context: Context, packetText: String): String {
        return when (BridgeCrypto.packetDirection(packetText)) {
            "pi_to_app" -> ingestEncryptedPacket(context, packetText)
            "app_to_pi" -> ingestOutgoingCommandEcho(context, packetText)
            else -> ingestEncryptedPacket(context, packetText)
        }
    }

    fun ingestPayloadText(context: Context, payloadText: String, source: String = "telegram_bridge"): String {
        val payload = JSONObject(payloadText)
        return ingestPayloadJson(context, payload, source)
    }

    fun extractPacketTexts(rawText: String): List<String> {
        val compactPackets = extractCompactPackets(rawText)
        if (compactPackets.isNotEmpty()) {
            return compactPackets
        }

        return runCatching { extractJsonObject(rawText) }
            .map { listOf(it) }
            .getOrDefault(emptyList())
    }

    fun sortPacketTexts(packetTexts: List<String>): List<String> {
        return packetTexts
            .distinct()
            .sortedWith(
                compareBy<String>(
                    { BridgeCrypto.packetOrderKey(it)?.directionPriority ?: Int.MAX_VALUE },
                    { BridgeCrypto.packetOrderKey(it)?.sentAtEpochSec ?: Long.MAX_VALUE },
                    { BridgeCrypto.packetOrderKey(it)?.seq ?: Int.MAX_VALUE },
                ),
            )
    }

    fun ingestPacketTexts(context: Context, packetTexts: List<String>): List<String> {
        val orderedPackets = sortPacketTexts(packetTexts)
        val results = mutableListOf<String>()
        var lastError: Throwable? = null
        for (packet in orderedPackets) {
            runCatching {
                ingestNotificationPacket(context, packet)
            }.onSuccess { result ->
                results += result
            }.onFailure { error ->
                lastError = error
            }
        }
        if (results.isNotEmpty()) {
            return results
        }
        throw (lastError ?: IllegalArgumentException("No packet could be imported"))
    }

    private fun ingestPayloadJson(context: Context, payload: JSONObject, source: String): String {
        return when (val type = payload.optString("type")) {
            "telemetry" -> {
                val snapshot = SnapshotJson.parseTelemetryPayload(payload)
                BridgeStore.saveSnapshot(context, snapshot, source)
                "Telemetry imported into cache."
            }

            "config_snapshot" -> {
                val configSnapshot = ConfigJson.parseDeviceConfigSnapshot(payload)
                BridgeStore.saveConfigSnapshot(context, configSnapshot, source)
                "Configuration snapshot imported into cache."
            }

            "ack", "result" -> {
                val state = SnapshotJson.parseCommandState(payload)
                BridgeStore.saveCommandState(context, state)
                "Command status ${state.status} saved."
            }

            else -> {
                error("Unsupported payload type: $type")
            }
        }
    }

    private fun ingestOutgoingCommandEcho(context: Context, packetText: String): String {
        val decrypted = BridgeCrypto.decryptAppToPiPacket(
            packetText = packetText,
            appToPiKeyB64 = WidgetPrefs.appToPiKeyB64(context),
        )
        val payload = JSONObject(decrypted)
        require(payload.optString("type") == "command") {
            "Unsupported app_to_pi payload type: ${payload.optString("type")}"
        }
        BridgeStore.saveCommandState(
            context,
            BridgeCommandState(
                cmdId = payload.optStringOrNull("cmd_id"),
                status = "sent_to_telegram",
                detail = "Command packet is visible in Telegram chat. Raspberry should pick it up shortly.",
                target = payload.optStringOrNull("target"),
                action = payload.optStringOrNull("action"),
                firmwareCmd = null,
                updatedAtMs = System.currentTimeMillis(),
            ),
        )
        return "Outgoing command packet seen in Telegram chat."
    }

    private fun extractJsonObject(rawText: String): String {
        val trimmed = rawText.trim()
        if (trimmed.startsWith("{") && trimmed.endsWith("}")) {
            return trimmed
        }

        val firstBrace = trimmed.indexOf('{')
        val lastBrace = trimmed.lastIndexOf('}')
        require(firstBrace >= 0 && lastBrace > firstBrace) {
            "No JSON packet found in text."
        }
        return trimmed.substring(firstBrace, lastBrace + 1)
    }

    private fun extractCompactPackets(rawText: String): List<String> {
        val matcher = compactPacketPattern.matcher(rawText)
        val packets = mutableListOf<String>()
        while (matcher.find()) {
            packets += matcher.group()
        }
        return packets.distinct()
    }
}
