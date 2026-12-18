package ua.codex.greenhouseswidget

data class ZoneSnapshot(
    val temp: Double?,
    val humidity: Double?,
    val state: String?,
    val level: Double?,
    val closeThreshold: Double?,
    val lastAction: String?,
) {
    companion object {
        val EMPTY = ZoneSnapshot(
            temp = null,
            humidity = null,
            state = null,
            level = null,
            closeThreshold = null,
            lastAction = null,
        )
    }
}

data class Greenhouse1Snapshot(
    val ts: String?,
    val zone1: ZoneSnapshot,
    val zone2: ZoneSnapshot,
    val mode: String?,
    val alarm: String?,
    val water: String?,
    val shadeState: String?,
    val wifiRssi: Int?,
    val routerStatus: String?,
    val routerUrl: String? = null,
) {
    companion object {
        val EMPTY = Greenhouse1Snapshot(
            ts = null,
            zone1 = ZoneSnapshot.EMPTY,
            zone2 = ZoneSnapshot.EMPTY,
            mode = null,
            alarm = null,
            water = null,
            shadeState = null,
            wifiRssi = null,
            routerStatus = null,
            routerUrl = null,
        )
    }
}

data class Greenhouse2Snapshot(
    val ts: String?,
    val temp: Double?,
    val humidity: Double?,
    val state: String?,
    val level: Double?,
    val closeThreshold: Double?,
    val mode: String?,
    val lastAction: String?,
    val sensorErrors: Int?,
    val wifiRssi: Int?,
    val routerStatus: String?,
    val routerUrl: String? = null,
    val seedlingTemp: Double? = null,
    val seedlingHumidity: Double? = null,
)

data class TemperatureProbeSnapshot(
    val label: String?,
    val temp: Double?,
    val humidity: Double? = null,
    val state: String? = null,
    val errors: Int? = null,
    val lastGoodAgo: String? = null,
)

data class TemperatureNodeSnapshot(
    val ts: String?,
    val title: String?,
    val sensor1: TemperatureProbeSnapshot,
    val sensor2: TemperatureProbeSnapshot,
    val routerStatus: String?,
    val routerUrl: String? = null,
    val wifiRssi: Int?,
    val note: String?,
    val outside: TemperatureProbeSnapshot = TemperatureProbeSnapshot(label = "Температура назовні", temp = null),
) {
    fun hasData(): Boolean {
        return sensor1.temp != null ||
            sensor1.humidity != null ||
            sensor2.temp != null ||
            sensor2.humidity != null ||
            outside.temp != null ||
            outside.humidity != null ||
            !note.isNullOrBlank() ||
            !routerStatus.isNullOrBlank()
    }

    companion object {
        val EMPTY = TemperatureNodeSnapshot(
            ts = null,
            title = null,
            sensor1 = TemperatureProbeSnapshot(label = "Термостат", temp = null),
            sensor2 = TemperatureProbeSnapshot(label = "Теплоносій", temp = null),
            routerStatus = null,
            wifiRssi = null,
            note = null,
        )
    }
}

data class CombinedSnapshot(
    val greenhouse1: Greenhouse1Snapshot,
    val greenhouse2: Greenhouse2Snapshot,
    val temperatureNode: TemperatureNodeSnapshot = TemperatureNodeSnapshot.EMPTY,
) {
    fun withInactiveGreenhouse1(): CombinedSnapshot = copy(greenhouse1 = Greenhouse1Snapshot.EMPTY)
}

data class CachedSnapshot(
    val snapshot: CombinedSnapshot,
    val source: String,
    val updatedAtMs: Long,
)

data class ZoneConfigModel(
    val tempOpen: Double,
    val tempStep: Double,
    val hystClose: Double,
    val maxTempCap: Double,
) {
    companion object {
        val DEFAULT = ZoneConfigModel(
            tempOpen = 23.0,
            tempStep = 0.5,
            hystClose = 2.0,
            maxTempCap = 26.0,
        )
    }
}

data class Greenhouse1SystemConfigModel(
    val sensorSec: Double,
    val moveSec: Double,
    val pauseSec: Double,
    val initCloseSec: Double,
    val switchSec: Double,
    val extraCloseSec: Double,
    val fullTravelSec: Double,
    val windEnabled: Boolean,
    val windAlarmMps: Double,
    val rainEnabled: Boolean,
    val rainAlarmPct: Double,
    val waterEnabled: Boolean,
) {
    companion object {
        val DEFAULT = Greenhouse1SystemConfigModel(
            sensorSec = 2.0,
            moveSec = 2.0,
            pauseSec = 10.0,
            initCloseSec = 10.0,
            switchSec = 1.0,
            extraCloseSec = 30.0,
            fullTravelSec = 120.0,
            windEnabled = false,
            windAlarmMps = 12.0,
            rainEnabled = false,
            rainAlarmPct = 30.0,
            waterEnabled = false,
        )
    }
}

data class Greenhouse1ConfigModel(
    val zone1: ZoneConfigModel,
    val zone2: ZoneConfigModel,
    val system: Greenhouse1SystemConfigModel,
    val serviceMotorSec: Double,
) {
    companion object {
        val DEFAULT = Greenhouse1ConfigModel(
            zone1 = ZoneConfigModel.DEFAULT,
            zone2 = ZoneConfigModel.DEFAULT,
            system = Greenhouse1SystemConfigModel.DEFAULT,
            serviceMotorSec = 10.0,
        )
    }
}

data class Greenhouse2ConfigModel(
    val tempOpen: Double,
    val tempStep: Double,
    val hystClose: Double,
    val maxTempCap: Double,
    val sensorSec: Double,
    val moveSec: Double,
    val pauseSec: Double,
    val initCloseSec: Double,
    val switchSec: Double,
    val extraCloseSec: Double,
) {
    companion object {
        val DEFAULT = Greenhouse2ConfigModel(
            tempOpen = 23.0,
            tempStep = 0.5,
            hystClose = 2.0,
            maxTempCap = 26.0,
            sensorSec = 2.0,
            moveSec = 2.0,
            pauseSec = 10.0,
            initCloseSec = 10.0,
            switchSec = 1.0,
            extraCloseSec = 30.0,
        )
    }
}

data class DeviceConfigSnapshot(
    val ts: String?,
    val greenhouse1: Greenhouse1ConfigModel,
    val greenhouse2: Greenhouse2ConfigModel,
)

data class CachedConfigSnapshot(
    val config: DeviceConfigSnapshot,
    val source: String,
    val updatedAtMs: Long,
)

data class G1ZoneSettingsModel(
    val openStartTemp: Double,
    val tempStep: Double,
    val closeHysteresis: Double,
    val maxTemp: Double,
)

data class G1GeneralSettingsModel(
    val dhtReadSec: Double,
    val moveSec: Double,
    val pauseSec: Double,
    val startupCloseSec: Double,
    val switchSec: Double,
    val extraCloseSec: Double,
    val fullTravelSec: Double,
    val serviceMotorSec: Double,
)

data class G1SettingsUnits(
    val temperature: String,
    val timers: String,
)

data class G1SettingsSupport(
    val zone1: Boolean,
    val zone2: Boolean,
    val general: Boolean,
    val serviceMotor: Boolean,
    val wind: Boolean,
    val rain: Boolean,
    val water: Boolean,
)

data class G1SettingsSnapshot(
    val schemaVersion: Int,
    val source: String,
    val controllerId: String,
    val controllerHardware: String?,
    val routerUrl: String,
    val updatedAtIso: String,
    val updatedAtMs: Long,
    val staleAfterSec: Long,
    val units: G1SettingsUnits,
    val supported: G1SettingsSupport,
    val zone1: G1ZoneSettingsModel,
    val zone2: G1ZoneSettingsModel,
    val general: G1GeneralSettingsModel,
) {
    fun isUsable(nowMs: Long = System.currentTimeMillis()): Boolean {
        val ageMs = nowMs - updatedAtMs
        return schemaVersion == 1 &&
            source.isNotBlank() &&
            controllerId == "g1" &&
            routerUrl.startsWith("http://") &&
            updatedAtMs > 0L &&
            ageMs in 0..(staleAfterSec.coerceAtLeast(1L) * 1000L) &&
            units.temperature == "celsius" &&
            units.timers == "seconds" &&
            supported.zone1 &&
            supported.zone2 &&
            supported.general &&
            supported.serviceMotor
    }
}

data class G2ZoneSettingsModel(
    val tempOpen: Double,
    val tempStep: Double,
    val hystClose: Double,
    val maxTempCap: Double,
)

data class G2GeneralSettingsModel(
    val sensorSec: Double,
    val moveSec: Double,
    val pauseSec: Double,
    val initCloseSec: Double,
    val switchSec: Double,
    val extraCloseSec: Double,
)

data class G2SettingsSnapshot(
    val schemaVersion: Int,
    val source: String,
    val controllerId: String,
    val controllerHardware: String?,
    val routerUrl: String,
    val updatedAtIso: String,
    val updatedAtMs: Long,
    val staleAfterSec: Long,
    val temperatureUnit: String,
    val timerUnit: String,
    val zoneSupported: Boolean,
    val generalSupported: Boolean,
    val persistent: Boolean,
    val zone: G2ZoneSettingsModel,
    val general: G2GeneralSettingsModel,
) {
    fun isUsable(nowMs: Long = System.currentTimeMillis()): Boolean {
        val ageMs = nowMs - updatedAtMs
        return schemaVersion == 1 &&
            source.isNotBlank() &&
            controllerId == "g2" &&
            routerUrl.startsWith("http://") &&
            updatedAtMs > 0L &&
            ageMs in 0..(staleAfterSec.coerceAtLeast(1L) * 1_000L) &&
            temperatureUnit == "celsius" &&
            timerUnit == "seconds" &&
            zoneSupported &&
            generalSupported
    }
}

data class WatchdogStatus(
    val online: Boolean? = null,
    val mqttConnected: Boolean? = null,
    val activeAlertsCount: Int? = null,
    val updatedAt: String? = null,
)

data class WatchdogAlert(
    val severity: String? = null,
    val title: String? = null,
    val message: String? = null,
    val device: String? = null,
)

data class AdvisorStatus(
    val source: String? = null,
    val severity: String? = null,
    val openaiEnabled: Boolean? = null,
    val updatedAt: String? = null,
)

data class AdvisorReport(
    val updatedAt: String? = null,
    val source: String? = null,
    val weatherAvailable: Boolean? = null,
    val greenhouseStateAvailable: Boolean? = null,
    val recommendations: List<String> = emptyList(),
    val warnings: List<String> = emptyList(),
    val findings: List<String> = emptyList(),
)

data class SystemStatusSnapshot(
    val watchdogStatus: WatchdogStatus? = null,
    val watchdogAlerts: List<WatchdogAlert>? = null,
    val advisorStatus: AdvisorStatus? = null,
    val advisorReport: AdvisorReport? = null,
)

data class BridgeCommandState(
    val cmdId: String?,
    val status: String,
    val detail: String?,
    val target: String?,
    val action: String?,
    val firmwareCmd: String?,
    val settingsReadbackVerified: Boolean? = null,
    val effectiveSettings: Map<String, Any?> = emptyMap(),
    val updatedAtMs: Long,
    val history: List<BridgeCommandStage> = emptyList(),
)

data class BridgeCommandStage(
    val status: String,
    val detail: String?,
    val updatedAtMs: Long,
)

data class TelegramSyncDebugState(
    val stage: String,
    val detail: String?,
    val packageName: String?,
    val notificationKey: String?,
    val candidateCount: Int,
    val packetCandidateCount: Int,
    val candidateLengths: List<Int>,
    val packetCandidateLengths: List<Int>,
    val updatedAtMs: Long,
)
