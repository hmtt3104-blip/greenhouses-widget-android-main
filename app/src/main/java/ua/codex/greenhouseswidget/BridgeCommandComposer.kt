package ua.codex.greenhouseswidget

import android.content.Context
import org.json.JSONObject
import java.time.Instant
import java.time.temporal.ChronoUnit

data class PreparedCommand(
    val cmdId: String,
    val packet: String,
    val target: String,
    val action: String,
)

object BridgeCommandComposer {
    private const val DEFAULT_TTL_SEC = 90L

    fun prepare(
        context: Context,
        target: String,
        action: String,
        mode: String?,
        extraParams: Map<String, Any?> = emptyMap(),
    ): PreparedCommand {
        val actionOption = CommandCatalog.actionsFor(target).firstOrNull { it.value == action }
            ?: error("Unsupported action for target: $target / $action")

        if (actionOption.requiresMode && mode !in setOf("auto", "manual")) {
            error("set_mode requires auto or manual mode")
        }

        val seq = WidgetPrefs.nextCommandSeq(context)
        val now = Instant.now().truncatedTo(ChronoUnit.SECONDS)
        val cmdId = "cmd-${now.epochSecond}-$seq"
        val payload = JSONObject().apply {
            put("type", "command")
            put("cmd_id", cmdId)
            put("seq", seq)
            put("ts", now.toString())
            put("ttl_sec", DEFAULT_TTL_SEC)
            put("target", target)
            put("action", action)
            put(
                "params",
                JSONObject().apply {
                    if (actionOption.requiresMode) {
                        put("mode", mode)
                    }
                    extraParams.forEach { (key, value) ->
                        if (value != null) {
                            put(key, value)
                        }
                    }
                },
            )
        }

        val packet = BridgeCrypto.encryptAppToPiPacket(
            payloadText = payload.toString(),
            appToPiKeyB64 = WidgetPrefs.appToPiKeyB64(context),
            seq = seq,
            ttlSec = DEFAULT_TTL_SEC,
            sentAt = now.toString(),
        )

        BridgeStore.saveCommandState(
            context,
            BridgeCommandState(
                cmdId = cmdId,
                status = "prepared_for_telegram",
                detail = "Зашифрований пакет підготовлено для Telegram-мосту.",
                target = target,
                action = action,
                firmwareCmd = null,
                updatedAtMs = System.currentTimeMillis(),
            ),
        )

        return PreparedCommand(
            cmdId = cmdId,
            packet = packet,
            target = target,
            action = action,
        )
    }
}
