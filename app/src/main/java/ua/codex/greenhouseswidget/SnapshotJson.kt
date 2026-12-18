package ua.codex.greenhouseswidget

import org.json.JSONArray
import org.json.JSONObject

object SnapshotJson {
    fun parseCombinedSnapshot(
        g1Json: JSONObject,
        g2Json: JSONObject,
        tempNodeJson: JSONObject = JSONObject(),
    ): CombinedSnapshot {
        return CombinedSnapshot(
            greenhouse1 = parseGreenhouse1(g1Json),
            greenhouse2 = parseGreenhouse2(g2Json),
            temperatureNode = parseTemperatureNode(tempNodeJson),
        )
    }

    fun parseTelemetryPayload(json: JSONObject): CombinedSnapshot {
        return parseCombinedSnapshot(
            g1Json = json.optJSONObject("g1") ?: JSONObject(),
            g2Json = json.optJSONObject("g2") ?: JSONObject(),
            tempNodeJson = json.optJSONObject("t3")
                ?: json.optJSONObject("temp_node")
                ?: json.optJSONObject("temperature_node")
                ?: JSONObject(),
        )
    }

    fun snapshotToJson(snapshot: CombinedSnapshot): JSONObject {
        return JSONObject().apply {
            put("greenhouse1", greenhouse1ToJson(snapshot.greenhouse1))
            put("greenhouse2", greenhouse2ToJson(snapshot.greenhouse2))
            put("temperature_node", temperatureNodeToJson(snapshot.temperatureNode))
        }
    }

    fun parseCommandState(json: JSONObject): BridgeCommandState {
        val deviceState = json.optJSONObject("device_state")
        return BridgeCommandState(
            cmdId = json.optStringOrNull("cmd_id"),
            status = json.optStringOrNull("status") ?: "unknown",
            detail = json.optStringOrNull("detail"),
            target = deviceState?.optStringOrNull("target"),
            action = json.optStringOrNull("action"),
            firmwareCmd = deviceState?.optStringOrNull("firmware_cmd"),
            settingsReadbackVerified = deviceState?.optNullableBoolean("settings_readback_verified"),
            effectiveSettings = deviceState
                ?.optJSONObject("effective_settings")
                ?.toMap()
                .orEmpty(),
            updatedAtMs = System.currentTimeMillis(),
            history = emptyList(),
        )
    }

    fun commandStateToJson(state: BridgeCommandState): JSONObject {
        return JSONObject().apply {
            put("cmd_id", state.cmdId)
            put("status", state.status)
            put("detail", state.detail)
            put("action", state.action)
            put("updated_at_ms", state.updatedAtMs)
            put("history", commandHistoryToJson(state.history))
            put(
                "device_state",
                JSONObject().apply {
                    put("target", state.target)
                    put("firmware_cmd", state.firmwareCmd)
                    put("settings_readback_verified", state.settingsReadbackVerified)
                    put("effective_settings", JSONObject(state.effectiveSettings))
                },
            )
        }
    }

    fun commandStateListToJson(items: List<BridgeCommandState>): JSONArray {
        return JSONArray().apply {
            items.forEach { put(commandStateToJson(it)) }
        }
    }

    fun parseCommandStateList(array: JSONArray?): List<BridgeCommandState> {
        if (array == null) return emptyList()
        return buildList {
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                add(parseCachedCommandState(item))
            }
        }
    }

    fun parseCachedCommandState(json: JSONObject): BridgeCommandState {
        val deviceState = json.optJSONObject("device_state")
        val updatedAtMs = json.optLong("updated_at_ms", System.currentTimeMillis())
        return BridgeCommandState(
            cmdId = json.optStringOrNull("cmd_id"),
            status = json.optStringOrNull("status") ?: "unknown",
            detail = json.optStringOrNull("detail"),
            target = deviceState?.optStringOrNull("target"),
            action = json.optStringOrNull("action"),
            firmwareCmd = deviceState?.optStringOrNull("firmware_cmd"),
            settingsReadbackVerified = deviceState?.optNullableBoolean("settings_readback_verified"),
            effectiveSettings = deviceState
                ?.optJSONObject("effective_settings")
                ?.toMap()
                .orEmpty(),
            updatedAtMs = updatedAtMs,
            history = parseCommandHistory(json.optJSONArray("history"), json, updatedAtMs),
        )
    }

    private fun commandHistoryToJson(history: List<BridgeCommandStage>): JSONArray {
        return JSONArray().apply {
            history.forEach { stage ->
                put(
                    JSONObject().apply {
                        put("status", stage.status)
                        put("detail", stage.detail)
                        put("updated_at_ms", stage.updatedAtMs)
                    },
                )
            }
        }
    }

    private fun parseCommandHistory(
        array: JSONArray?,
        stateJson: JSONObject,
        fallbackUpdatedAtMs: Long,
    ): List<BridgeCommandStage> {
        if (array == null || array.length() == 0) {
            return listOf(
                BridgeCommandStage(
                    status = stateJson.optStringOrNull("status") ?: "unknown",
                    detail = stateJson.optStringOrNull("detail"),
                    updatedAtMs = fallbackUpdatedAtMs,
                ),
            )
        }
        return buildList {
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                add(
                    BridgeCommandStage(
                        status = item.optStringOrNull("status") ?: "unknown",
                        detail = item.optStringOrNull("detail"),
                        updatedAtMs = item.optLong("updated_at_ms", fallbackUpdatedAtMs),
                    ),
                )
            }
        }
    }

    private fun JSONObject.toMap(): Map<String, Any?> = buildMap {
        keys().forEach { key ->
            put(key, opt(key).takeUnless { it == JSONObject.NULL })
        }
    }

    private fun JSONObject.optNullableBoolean(key: String): Boolean? {
        if (!has(key) || isNull(key)) return null
        return optBoolean(key)
    }

    private fun greenhouse1ToJson(snapshot: Greenhouse1Snapshot): JSONObject {
        return JSONObject().apply {
            put("ts", snapshot.ts)
            put("zone1", zoneToJson(snapshot.zone1))
            put("zone2", zoneToJson(snapshot.zone2))
            put("mode", snapshot.mode)
            put("alarm", snapshot.alarm)
            put("water", snapshot.water)
            put("shade_state", snapshot.shadeState)
            put("wifi_rssi", snapshot.wifiRssi)
            put("router_status", snapshot.routerStatus)
            put("router_url", snapshot.routerUrl)
        }
    }

    private fun greenhouse2ToJson(snapshot: Greenhouse2Snapshot): JSONObject {
        return JSONObject().apply {
            put("ts", snapshot.ts)
            put("temp", snapshot.temp)
            put("humidity", snapshot.humidity)
            put("seedling_temp", snapshot.seedlingTemp)
            put("seedling_humidity", snapshot.seedlingHumidity)
            put("state", snapshot.state)
            put("level", snapshot.level)
            put("close_threshold", snapshot.closeThreshold)
            put("mode", snapshot.mode)
            put("last_action", snapshot.lastAction)
            put("sensor_errors", snapshot.sensorErrors)
            put("wifi_rssi", snapshot.wifiRssi)
            put("router_status", snapshot.routerStatus)
            put("router_url", snapshot.routerUrl)
        }
    }

    private fun zoneToJson(zone: ZoneSnapshot): JSONObject {
        return JSONObject().apply {
            put("temp", zone.temp)
            put("humidity", zone.humidity)
            put("state", zone.state)
            put("level", zone.level)
            put("close_threshold", zone.closeThreshold)
            put("last_action", zone.lastAction)
        }
    }

    private fun temperatureNodeToJson(snapshot: TemperatureNodeSnapshot): JSONObject {
        return JSONObject().apply {
            put("ts", snapshot.ts)
            put("title", snapshot.title)
            put("sensor1", temperatureProbeToJson(snapshot.sensor1))
            put("sensor2", temperatureProbeToJson(snapshot.sensor2))
            put("sensor3", temperatureProbeToJson(snapshot.outside))
            put("router_status", snapshot.routerStatus)
            put("router_url", snapshot.routerUrl)
            put("wifi_rssi", snapshot.wifiRssi)
            put("note", snapshot.note)
        }
    }

    private fun temperatureProbeToJson(probe: TemperatureProbeSnapshot): JSONObject {
        return JSONObject().apply {
            put("label", probe.label)
            put("temp", probe.temp)
            put("humidity", probe.humidity)
            put("state", probe.state)
            put("errors", probe.errors)
            put("last_good_ago", probe.lastGoodAgo)
        }
    }

    private fun parseZone(json: JSONObject): ZoneSnapshot {
        val compact = json.optJSONArray("d")
        if (compact != null) {
            return ZoneSnapshot(
                temp = compact.optNullableDouble(0),
                humidity = compact.optNullableDouble(1),
                state = compact.optStringOrNull(2),
                level = null,
                closeThreshold = null,
                lastAction = compact.optStringOrNull(3),
            )
        }
        return ZoneSnapshot(
            temp = json.optNullableDouble("temp"),
            humidity = json.optNullableDouble("humidity"),
            state = json.optStringOrNull("state"),
            level = json.optNullableDouble("level"),
            closeThreshold = json.optNullableDouble("close_threshold"),
            lastAction = json.optStringOrNull("last_action")
                ?: json.optStringOrNull("lastAction"),
        )
    }

    private fun parseGreenhouse1(json: JSONObject): Greenhouse1Snapshot {
        val compactZone1 = json.optJSONArray("z1")
        val compactZone2 = json.optJSONArray("z2")
        return Greenhouse1Snapshot(
            ts = json.optStringOrNull("ts"),
            zone1 = compactZone1?.let(::parseCompactZone) ?: parseZone(json.optJSONObject("zone1") ?: JSONObject()),
            zone2 = compactZone2?.let(::parseCompactZone) ?: parseZone(json.optJSONObject("zone2") ?: JSONObject()),
            mode = json.optStringOrNull("mode") ?: json.optStringOrNull("m"),
            alarm = json.optStringOrNull("alarm") ?: json.optStringOrNull("a"),
            water = json.optStringOrNull("water"),
            shadeState = json.optStringOrNull("shade_state"),
            wifiRssi = json.optNullableInt("wifi_rssi"),
            routerStatus = json.optStringOrNull("router_status") ?: json.optStringOrNull("r"),
            routerUrl = json.optStringOrNull("router_url") ?: json.optStringOrNull("u"),
        )
    }

    private fun parseGreenhouse2(json: JSONObject): Greenhouse2Snapshot {
        val compact = json.optJSONArray("d")
        val seedling = json.optJSONArray("s")
        return Greenhouse2Snapshot(
            ts = json.optStringOrNull("ts"),
            temp = compact?.optNullableDouble(0) ?: json.optNullableDouble("temp"),
            humidity = compact?.optNullableDouble(1) ?: json.optNullableDouble("humidity"),
            seedlingTemp = seedling?.optNullableDouble(0) ?: json.optNullableDouble("seedling_temp"),
            seedlingHumidity = seedling?.optNullableDouble(1) ?: json.optNullableDouble("seedling_humidity"),
            state = compact?.optStringOrNull(2) ?: json.optStringOrNull("state"),
            level = json.optNullableDouble("level"),
            closeThreshold = json.optNullableDouble("close_threshold"),
            mode = json.optStringOrNull("mode") ?: json.optStringOrNull("m"),
            lastAction = json.optStringOrNull("last_action") ?: json.optStringOrNull("a"),
            sensorErrors = json.optNullableInt("sensor_errors"),
            wifiRssi = json.optNullableInt("wifi_rssi"),
            routerStatus = json.optStringOrNull("router_status") ?: json.optStringOrNull("r"),
            routerUrl = json.optStringOrNull("router_url") ?: json.optStringOrNull("u"),
        )
    }

    private fun parseCompactZone(values: JSONArray): ZoneSnapshot {
        return ZoneSnapshot(
            temp = values.optNullableDouble(0),
            humidity = values.optNullableDouble(1),
            state = values.optStringOrNull(2),
            level = null,
            closeThreshold = null,
            lastAction = values.optStringOrNull(3),
        )
    }

    private fun parseTemperatureNode(json: JSONObject): TemperatureNodeSnapshot {
        if (json.length() == 0) {
            return TemperatureNodeSnapshot.EMPTY
        }
        return TemperatureNodeSnapshot(
            ts = json.optStringOrNull("ts"),
            title = json.optStringOrNull("title") ?: json.optStringOrNull("t"),
            sensor1 = parseTemperatureProbe(
                json.optJSONObject("sensor1"),
                json.optJSONArray("s1"),
                defaultLabel = "Термостат",
            ),
            sensor2 = parseTemperatureProbe(
                json.optJSONObject("sensor2"),
                json.optJSONArray("s2"),
                defaultLabel = "Теплоносій",
            ),
            outside = parseTemperatureProbe(
                json.optJSONObject("sensor3") ?: json.optJSONObject("outside"),
                json.optJSONArray("s3") ?: json.optJSONArray("o"),
                defaultLabel = "Температура назовні",
            ),
            routerStatus = json.optStringOrNull("router_status") ?: json.optStringOrNull("r"),
            routerUrl = json.optStringOrNull("router_url") ?: json.optStringOrNull("u"),
            wifiRssi = json.optNullableInt("wifi_rssi"),
            note = json.optStringOrNull("note") ?: json.optStringOrNull("n"),
        )
    }

    private fun parseTemperatureProbe(
        json: JSONObject?,
        compact: JSONArray?,
        defaultLabel: String,
    ): TemperatureProbeSnapshot {
        if (compact != null) {
            return TemperatureProbeSnapshot(
                label = compact.optStringOrNull(0) ?: defaultLabel,
                temp = compact.optNullableDouble(1),
                humidity = compact.optNullableDouble(2),
                state = compact.optStringOrNull(3),
                errors = compact.optNullableInt(4),
                lastGoodAgo = compact.optStringOrNull(5),
            )
        }
        val safeJson = json ?: JSONObject()
        return TemperatureProbeSnapshot(
            label = safeJson.optStringOrNull("label") ?: defaultLabel,
            temp = safeJson.optNullableDouble("temp"),
            humidity = safeJson.optNullableDouble("humidity"),
            state = safeJson.optStringOrNull("state"),
            errors = safeJson.optNullableInt("errors"),
            lastGoodAgo = safeJson.optStringOrNull("last_good_ago")
                ?: safeJson.optStringOrNull("lastGoodAgo"),
        )
    }
}

fun JSONObject.optNullableDouble(key: String): Double? {
    if (isNull(key) || !has(key)) return null
    return optDouble(key)
}

fun JSONObject.optNullableInt(key: String): Int? {
    if (isNull(key) || !has(key)) return null
    return optInt(key)
}

fun JSONObject.optStringOrNull(key: String): String? {
    if (!has(key) || isNull(key)) return null
    return optString(key).takeIf { it.isNotBlank() }
}

fun JSONArray.optNullableDouble(index: Int): Double? {
    if (isNull(index) || index >= length()) return null
    return optDouble(index)
}

fun JSONArray.optStringOrNull(index: Int): String? {
    if (isNull(index) || index >= length()) return null
    return optString(index).takeIf { it.isNotBlank() }
}

fun JSONArray.optNullableInt(index: Int): Int? {
    if (isNull(index) || index >= length()) return null
    return optInt(index)
}
