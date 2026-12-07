package ua.codex.greenhouseswidget

import android.content.Context
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.ValueEventListener
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

object FirebaseG2CommandRepository {
    private const val COMMAND_SOURCE = "android"
    private const val REQUESTED_BY = "android_app"
    private const val DEFAULT_EXPIRE_SEC = 90L
    private class WriteConfirmationTimeout : RuntimeException("Firebase ще не підтвердила отримання команди")

    data class Subscription(
        private val closers: List<() -> Unit>,
    ) {
        fun close() {
            closers.forEach { it.invoke() }
        }
    }

    data class EnqueueResult(
        val ok: Boolean,
        val state: BridgeCommandState,
    )

    fun enqueue(
        context: Context,
        prepared: PreparedCommand,
        mode: String?,
        extraParams: Map<String, Any?> = emptyMap(),
    ): EnqueueResult {
        val greenhouseKey = greenhouseKeyForTarget(prepared.target)
        val pendingRef = pendingReference(context, greenhouseKey) ?: return EnqueueResult(
            ok = false,
            state = buildLocalFailureState(
                prepared = prepared,
                detail = "Firebase не налаштований або база недоступна.",
            ),
        )

        val now = prepared.createdAt
        val expiresAt = now.plusSeconds(if (prepared.action == "update_config") DEFAULT_EXPIRE_SEC else 20L)
        val firebaseAction = mapAction(prepared.action, mode) ?: return EnqueueResult(
            ok = false,
            state = buildLocalFailureState(
                prepared = prepared,
                detail = "Команду ${prepared.action} не вдалося зіставити з Firebase lifecycle.",
            ),
        )

        val paramsJson = JSONObject().apply {
            extraParams.forEach { (key, value) ->
                putOpt(key, normalizeValue(value))
            }
            if (!mode.isNullOrBlank() && prepared.action != "set_mode") {
                put("mode", mode)
            }
            put("android_action", prepared.action)
        }

        val history = JSONArray().put(
            JSONObject().apply {
                put("status", "pending")
                put("detail", "Команду поставлено в чергу Firebase з Android.")
                put("ts", now.toString())
            },
        )

        val payload = JSONObject().apply {
            put("command_id", prepared.cmdId)
            put("target", prepared.target)
            put("action", firebaseAction)
            put("source", COMMAND_SOURCE)
            put("requested_by", REQUESTED_BY)
            put("created_at", now.toString())
            put("expires_at", expiresAt.toString())
            put("updated_at", now.toString())
            put("status", "pending")
            put("params", paramsJson)
            put("history", history)
        }

        return runCatching {
            awaitWrite(pendingRef.child(prepared.cmdId), payload.toMap())
            val state = BridgeCommandState(
                cmdId = prepared.cmdId,
                status = "pending",
                detail = "Команду поставлено в Firebase-чергу для Raspberry bridge.",
                target = prepared.target,
                action = firebaseAction,
                firmwareCmd = null,
                updatedAtMs = System.currentTimeMillis(),
                history = listOf(
                    BridgeCommandStage(
                        status = "pending",
                        detail = "Команду поставлено в Firebase-чергу для Raspberry bridge.",
                        updatedAtMs = System.currentTimeMillis(),
                    ),
                ),
            )
            BridgeStore.saveCommandState(context, state)
            EnqueueResult(ok = true, state = state)
        }.getOrElse { error ->
            val failure = buildLocalFailureState(
                prepared = prepared,
                detail = error.message ?: "Не вдалося записати команду у Firebase.",
            )
            val state = if (error is WriteConfirmationTimeout) {
                failure.copy(status = "unknown", history = emptyList())
            } else failure
            BridgeStore.saveCommandState(context, state)
            EnqueueResult(ok = false, state = state)
        }
    }

    private fun awaitWrite(reference: DatabaseReference, value: Any?) {
        val latch = CountDownLatch(1)
        var failure: Throwable? = null
        reference.setValue(value)
            .addOnSuccessListener { latch.countDown() }
            .addOnFailureListener { error ->
                failure = error
                latch.countDown()
            }

        if (!latch.await(8, TimeUnit.SECONDS)) {
            throw WriteConfirmationTimeout()
        }
        failure?.let { throw it }
    }

    fun observeCommandFeed(
        context: Context,
        onFeed: (BridgeCommandState?, List<BridgeCommandState>) -> Unit,
        onError: (Throwable) -> Unit = {},
    ): Subscription? {
        val g1Reference = commandsRootReference(context, "g1") ?: return null
        val g2Reference = commandsRootReference(context, "g2") ?: return null

        var g1States: List<BridgeCommandState> = emptyList()
        var g2States: List<BridgeCommandState> = emptyList()

        fun emit() {
            val merged = (g1States + g2States)
                .sortedByDescending { it.updatedAtMs }
                .take(5)
            BridgeStore.saveCommandFeed(context, merged)
            val combined = BridgeStore.loadCommandHistory(context)
            onFeed(combined.firstOrNull(), combined)
        }

        val g1Listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                g1States = parseCommandStates(snapshot)
                emit()
            }

            override fun onCancelled(error: DatabaseError) {
                onError(RuntimeException(error.message))
            }
        }
        val g2Listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                g2States = parseCommandStates(snapshot)
                emit()
            }

            override fun onCancelled(error: DatabaseError) {
                onError(RuntimeException(error.message))
            }
        }

        g1Reference.addValueEventListener(g1Listener)
        g2Reference.addValueEventListener(g2Listener)
        return Subscription(
            closers = listOf(
                { g1Reference.removeEventListener(g1Listener) },
                { g2Reference.removeEventListener(g2Listener) },
            ),
        )
    }

    private fun parseCommandStates(snapshot: DataSnapshot): List<BridgeCommandState> {
        val pendingItems = snapshot.child("pending").children.mapNotNull { parseCommandState(it) }
        val historyItems = snapshot.child("history").children.mapNotNull { parseCommandState(it) }
        return (pendingItems + historyItems)
            .sortedByDescending { it.updatedAtMs }
            .take(5)
    }

    private fun parseCommandState(snapshot: DataSnapshot): BridgeCommandState? {
        val json = snapshot.toJsonObject()
        if (json.length() == 0) return null

        val cmdId = json.optStringOrNull("command_id") ?: snapshot.key ?: return null
        val status = json.optStringOrNull("status") ?: return null
        val target = json.optStringOrNull("target")
        val action = json.optStringOrNull("action")
        val detail = json.optStringOrNull("detail")
            ?: json.optStringOrNull("error_message")
            ?: json.optJSONArray("history")
                ?.optJSONObject((json.optJSONArray("history")?.length() ?: 1) - 1)
                ?.optStringOrNull("detail")

        val deviceState = json.optJSONObject("device_state")
        val updatedAtMs = parseIsoToMillis(
            json.optStringOrNull("updated_at")
                ?: json.optStringOrNull("processing_at")
                ?: json.optStringOrNull("executed_at")
                ?: json.optStringOrNull("created_at"),
        )

        val history = parseHistory(json.optJSONArray("history"))
        return BridgeCommandState(
            cmdId = cmdId,
            status = status,
            detail = detail,
            target = target,
            action = action,
            firmwareCmd = deviceState?.optStringOrNull("firmware_cmd"),
            settingsReadbackVerified = deviceState?.optNullableBoolean("settings_readback_verified"),
            effectiveSettings = deviceState
                ?.optJSONObject("effective_settings")
                ?.toMap()
                .orEmpty(),
            updatedAtMs = updatedAtMs,
            history = history,
        )
    }

    private fun parseHistory(array: JSONArray?): List<BridgeCommandStage> {
        if (array == null || array.length() == 0) return emptyList()
        return buildList {
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                add(
                    BridgeCommandStage(
                        status = item.optStringOrNull("status") ?: "unknown",
                        detail = item.optStringOrNull("detail"),
                        updatedAtMs = parseIsoToMillis(item.optStringOrNull("ts")),
                    ),
                )
            }
        }
    }

    private fun buildLocalFailureState(
        prepared: PreparedCommand,
        detail: String,
    ): BridgeCommandState {
        return BridgeCommandState(
            cmdId = prepared.cmdId,
            status = "error",
            detail = detail,
            target = prepared.target,
            action = prepared.action,
            firmwareCmd = null,
            updatedAtMs = System.currentTimeMillis(),
            history = listOf(
                BridgeCommandStage(
                    status = "error",
                    detail = detail,
                    updatedAtMs = System.currentTimeMillis(),
                ),
            ),
        )
    }

    private fun mapAction(action: String, mode: String?): String? {
        return when (action) {
            "set_mode" -> when (mode) {
                "auto" -> "auto"
                "manual" -> "manual"
                else -> null
            }
            "step_open" -> "open_step"
            "step_close" -> "close_step"
            "full_open" -> "full_open"
            "full_close" -> "full_close"
            "extra_close" -> "extra_close"
            "stop" -> "stop"
            "clear_wifi" -> "clear_wifi"
            "aux_open" -> "aux_open"
            "aux_close" -> "aux_close"
            "aux_stop" -> "aux_stop"
            "reset_alarm" -> "reset_alarm"
            "update_config" -> "update_config"
            else -> action
        }
    }

    private fun normalizeValue(value: Any?): Any? {
        return when (value) {
            null -> null
            is Map<*, *> -> value.entries.associate { (key, nestedValue) ->
                key.toString() to normalizeValue(nestedValue)
            }
            is Iterable<*> -> value.map { normalizeValue(it) }
            is Number, is Boolean, is String -> value
            else -> value.toString()
        }
    }

    private fun commandsRootReference(context: Context, greenhouseKey: String): DatabaseReference? {
        val database = FirebaseRuntime.database(context) ?: return null
        val pendingPath = when (greenhouseKey) {
            "g1" -> WidgetPrefs.firebaseG1CommandsPendingPath(context)
            else -> WidgetPrefs.firebaseG2CommandsPendingPath(context)
        }
        val rootPath = if (pendingPath.endsWith("/pending")) {
            pendingPath.removeSuffix("/pending")
        } else {
            "greenhouses/$greenhouseKey/commands"
        }
        return database.getReference(rootPath)
    }

    private fun pendingReference(context: Context, greenhouseKey: String): DatabaseReference? {
        val database = FirebaseRuntime.database(context) ?: return null
        val path = when (greenhouseKey) {
            "g1" -> WidgetPrefs.firebaseG1CommandsPendingPath(context)
            else -> WidgetPrefs.firebaseG2CommandsPendingPath(context)
        }
        return database.getReference(path)
    }

    private fun greenhouseKeyForTarget(target: String): String {
        return if (target.startsWith("g1")) "g1" else "g2"
    }

    private fun DataSnapshot.toJsonObject(): JSONObject {
        val value = value ?: return JSONObject()
        return (JSONObject.wrap(value) as? JSONObject) ?: JSONObject()
    }

    private fun JSONObject.toMap(): Map<String, Any?> {
        val result = linkedMapOf<String, Any?>()
        keys().forEach { key ->
            result[key] = when (val value = opt(key)) {
                is JSONObject -> value.toMap()
                is JSONArray -> value.toList()
                JSONObject.NULL -> null
                else -> value
            }
        }
        return result
    }

    private fun JSONObject.optNullableBoolean(key: String): Boolean? {
        if (!has(key) || isNull(key)) return null
        return optBoolean(key)
    }

    private fun JSONArray.toList(): List<Any?> {
        return buildList {
            for (index in 0 until length()) {
                add(
                    when (val value = opt(index)) {
                        is JSONObject -> value.toMap()
                        is JSONArray -> value.toList()
                        JSONObject.NULL -> null
                        else -> value
                    },
                )
            }
        }
    }

    private fun parseIsoToMillis(value: String?): Long {
        return runCatching { Instant.parse(value).toEpochMilli() }
            .getOrElse { System.currentTimeMillis() }
    }
}
