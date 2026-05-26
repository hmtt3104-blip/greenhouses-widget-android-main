package ua.codex.greenhouseswidget

import org.json.JSONObject

object ConfigJson {
    fun parseDeviceConfigSnapshot(json: JSONObject): DeviceConfigSnapshot {
        return DeviceConfigSnapshot(
            ts = json.optStringOrNull("ts"),
            greenhouse1 = parseGreenhouse1Config(json.optJSONObject("g1") ?: JSONObject()),
            greenhouse2 = parseGreenhouse2Config(json.optJSONObject("g2") ?: JSONObject()),
        )
    }

    fun deviceConfigToJson(snapshot: DeviceConfigSnapshot): JSONObject {
        return JSONObject().apply {
            put("ts", snapshot.ts)
            put("g1", greenhouse1ToJson(snapshot.greenhouse1))
            put("g2", greenhouse2ToJson(snapshot.greenhouse2))
        }
    }

    private fun parseGreenhouse1Config(json: JSONObject): Greenhouse1ConfigModel {
        return Greenhouse1ConfigModel(
            zone1 = parseZoneConfig(json.optJSONObject("zone1") ?: JSONObject(), ZoneConfigModel.DEFAULT),
            zone2 = parseZoneConfig(json.optJSONObject("zone2") ?: JSONObject(), ZoneConfigModel.DEFAULT),
            system = parseSystemConfig(json.optJSONObject("system") ?: JSONObject()),
            serviceMotorSec = json.optJSONObject("serviceMotor")
                ?.optNullableDouble("serviceMotorMs")
                ?: Greenhouse1ConfigModel.DEFAULT.serviceMotorSec,
        )
    }

    private fun parseGreenhouse2Config(json: JSONObject): Greenhouse2ConfigModel {
        val defaults = Greenhouse2ConfigModel.DEFAULT
        return Greenhouse2ConfigModel(
            tempOpen = json.optNullableDouble("tempOpen") ?: defaults.tempOpen,
            tempStep = json.optNullableDouble("tempStep") ?: defaults.tempStep,
            hystClose = json.optNullableDouble("hystClose") ?: defaults.hystClose,
            maxTempCap = json.optNullableDouble("maxTempCap") ?: defaults.maxTempCap,
            sensorSec = json.optNullableDouble("sensorMs") ?: defaults.sensorSec,
            moveSec = json.optNullableDouble("moveMs") ?: defaults.moveSec,
            pauseSec = json.optNullableDouble("pauseMs") ?: defaults.pauseSec,
            initCloseSec = json.optNullableDouble("initCloseMs") ?: defaults.initCloseSec,
            switchSec = json.optNullableDouble("switchMs") ?: defaults.switchSec,
            extraCloseSec = json.optNullableDouble("extraCloseMs") ?: defaults.extraCloseSec,
        )
    }

    private fun parseZoneConfig(json: JSONObject, defaults: ZoneConfigModel): ZoneConfigModel {
        return ZoneConfigModel(
            tempOpen = json.optNullableDouble("tempOpen") ?: defaults.tempOpen,
            tempStep = json.optNullableDouble("tempStep") ?: defaults.tempStep,
            hystClose = json.optNullableDouble("hystClose") ?: defaults.hystClose,
            maxTempCap = json.optNullableDouble("maxTempCap") ?: defaults.maxTempCap,
        )
    }

    private fun parseSystemConfig(json: JSONObject): Greenhouse1SystemConfigModel {
        val defaults = Greenhouse1SystemConfigModel.DEFAULT
        return Greenhouse1SystemConfigModel(
            sensorSec = json.optNullableDouble("sensorMs") ?: defaults.sensorSec,
            moveSec = json.optNullableDouble("moveMs") ?: defaults.moveSec,
            pauseSec = json.optNullableDouble("pauseMs") ?: defaults.pauseSec,
            initCloseSec = json.optNullableDouble("initCloseMs") ?: defaults.initCloseSec,
            switchSec = json.optNullableDouble("switchMs") ?: defaults.switchSec,
            extraCloseSec = json.optNullableDouble("extraCloseMs") ?: defaults.extraCloseSec,
            fullTravelSec = json.optNullableDouble("fullTravelMs") ?: defaults.fullTravelSec,
            windEnabled = json.optBoolean("enableWind", defaults.windEnabled),
            windAlarmMps = json.optNullableDouble("windAlarmMps") ?: defaults.windAlarmMps,
            rainEnabled = json.optBoolean("enableRain", defaults.rainEnabled),
            rainAlarmPct = json.optNullableDouble("rainAlarmPct") ?: defaults.rainAlarmPct,
            waterEnabled = json.optBoolean("enableWater", defaults.waterEnabled),
        )
    }

    private fun greenhouse1ToJson(model: Greenhouse1ConfigModel): JSONObject {
        return JSONObject().apply {
            put("zone1", zoneConfigToJson(model.zone1))
            put("zone2", zoneConfigToJson(model.zone2))
            put("system", systemConfigToJson(model.system))
            put(
                "serviceMotor",
                JSONObject().apply {
                    put("serviceMotorMs", model.serviceMotorSec)
                },
            )
        }
    }

    private fun greenhouse2ToJson(model: Greenhouse2ConfigModel): JSONObject {
        return JSONObject().apply {
            put("tempOpen", model.tempOpen)
            put("tempStep", model.tempStep)
            put("hystClose", model.hystClose)
            put("maxTempCap", model.maxTempCap)
            put("sensorMs", model.sensorSec)
            put("moveMs", model.moveSec)
            put("pauseMs", model.pauseSec)
            put("initCloseMs", model.initCloseSec)
            put("switchMs", model.switchSec)
            put("extraCloseMs", model.extraCloseSec)
        }
    }

    private fun zoneConfigToJson(model: ZoneConfigModel): JSONObject {
        return JSONObject().apply {
            put("tempOpen", model.tempOpen)
            put("tempStep", model.tempStep)
            put("hystClose", model.hystClose)
            put("maxTempCap", model.maxTempCap)
        }
    }

    private fun systemConfigToJson(model: Greenhouse1SystemConfigModel): JSONObject {
        return JSONObject().apply {
            put("sensorMs", model.sensorSec)
            put("moveMs", model.moveSec)
            put("pauseMs", model.pauseSec)
            put("initCloseMs", model.initCloseSec)
            put("switchMs", model.switchSec)
            put("extraCloseMs", model.extraCloseSec)
            put("fullTravelMs", model.fullTravelSec)
            put("enableWind", model.windEnabled)
            put("windAlarmMps", model.windAlarmMps)
            put("enableRain", model.rainEnabled)
            put("rainAlarmPct", model.rainAlarmPct)
            put("enableWater", model.waterEnabled)
        }
    }
}
