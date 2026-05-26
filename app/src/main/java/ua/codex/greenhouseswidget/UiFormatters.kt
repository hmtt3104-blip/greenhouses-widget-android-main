package ua.codex.greenhouseswidget

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object UiFormatters {
    private const val snapshotAfterCommandGraceMs = 1500L
    private val optimisticCommandPath = listOf(
        "prepared_for_telegram",
        "sent_to_telegram",
        "sent_direct",
        "received_by_raspberry",
        "validated",
        "dispatched_to_http_control",
        "executing",
        "executed",
    )

    fun formatMetric(value: Double?): String {
        return if (value == null) "--" else String.format(Locale.US, "%.1f", value).removeSuffix(".0")
    }

    fun formatMetricWithUnit(value: Double?, unit: String): String {
        return value?.let { "${formatMetric(it)}$unit" } ?: "--"
    }

    fun prettySource(source: String): String {
        return when (source) {
            "telegram_bridge" -> "Telegram bridge"
            "legacy_http_bootstrap" -> "Резервний HTTP-bootstrap"
            "unknown" -> "Невідомо"
            else -> source.replace('_', ' ')
        }
    }

    fun formatUpdatedAt(updatedAtMs: Long): String {
        if (updatedAtMs <= 0L) return "Ще не оновлювалося"
        val formatter = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
        return "Оновлено ${formatter.format(Date(updatedAtMs))}"
    }

    fun formatSnapshotSummary(snapshot: CombinedSnapshot): String {
        return buildString {
            append("G1 Z1 ${formatMetric(snapshot.greenhouse1.zone1.temp)}°C / ${formatMetric(snapshot.greenhouse1.zone1.humidity)}%")
            append("   G1 Z2 ${formatMetric(snapshot.greenhouse1.zone2.temp)}°C / ${formatMetric(snapshot.greenhouse1.zone2.humidity)}%")
            append("   G2 ${formatMetric(snapshot.greenhouse2.temp)}°C / ${formatMetric(snapshot.greenhouse2.humidity)}%")
            if (snapshot.temperatureNode.hasData()) {
                append("   T3 ${formatMetric(snapshot.temperatureNode.sensor1.temp)}°C / ${formatMetric(snapshot.temperatureNode.sensor1.humidity)}%")
                append("   T3-2 ${formatMetric(snapshot.temperatureNode.sensor2.temp)}°C / ${formatMetric(snapshot.temperatureNode.sensor2.humidity)}%")
            }
        }
    }

    fun formatCommandSummary(state: BridgeCommandState?): String {
        if (state == null) return "Команд ще не було."
        val statusPart = prettyCommandStatus(state.status)
        val targetPart = state.target?.let { " • $it" } ?: ""
        val firmwarePart = state.firmwareCmd?.let { " ($it)" } ?: ""
        val detailPart = prettyCommandDetail(state.detail)?.let { "\n$it" } ?: ""
        val historyPart = formatCommandHistory(state)
        return "$statusPart$targetPart$firmwarePart$detailPart\n${formatUpdatedAt(state.updatedAtMs)}$historyPart"
    }

    fun formatCommandHistoryList(items: List<BridgeCommandState>): String {
        if (items.isEmpty()) return "Історія команд ще порожня."
        return items.joinToString("\n\n") { state ->
            buildString {
                append(prettyCommandStatus(state.status))
                state.target?.let { append(" • $it") }
                state.firmwareCmd?.let { append(" ($it)") }
                append("\n")
                append(formatUpdatedAt(state.updatedAtMs))
                append(formatCommandHistory(state))
            }
        }
    }

    fun formatTelegramSyncDebug(state: TelegramSyncDebugState?): String {
        if (state == null) return "Ще немає діагностики Telegram-синхронізації."
        val detailLine = state.detail?.takeIf { it.isNotBlank() } ?: "Без деталей."
        val packageLine = state.packageName?.let { "\nPkg: $it" } ?: ""
        val keyLine = state.notificationKey?.let { "\nKey: ${it.take(48)}" } ?: ""
        val candidateLine = "\nКандидати: ${state.candidateCount} ${state.candidateLengths}"
        val packetLine = "\nСхожі на пакет: ${state.packetCandidateCount} ${state.packetCandidateLengths}"
        return buildString {
            append("Етап: ${state.stage}\n")
            append(detailLine)
            append(packageLine)
            append(keyLine)
            append(candidateLine)
            append(packetLine)
            append("\n")
            append(formatUpdatedAt(state.updatedAtMs))
        }
    }

    fun formatTelegramReplyDebug(state: TelegramReplyDebugState?): String {
        if (state == null) return "Ще немає діагностики Telegram-reply."
        val detailLine = state.detail?.takeIf { it.isNotBlank() } ?: "Без деталей."
        val keyLine = state.notificationKey?.let { "\nKey: ${it.take(48)}" } ?: ""
        val actionLine = "\nДій: ${state.actionCount} | Remote inputs: ${state.remoteInputCount}"
        val titleLine = state.replyActionTitle?.let { "\nНазва reply: $it" } ?: ""
        return buildString {
            append("Етап: ${state.stage}\n")
            append(detailLine)
            append(keyLine)
            append(actionLine)
            append(titleLine)
            append("\n")
            append(formatUpdatedAt(state.updatedAtMs))
        }
    }

    fun formatBridgeHint(snapshot: CachedSnapshot?, commandState: BridgeCommandState?): String? {
        if (snapshot == null) return null
        if (snapshot.source == "legacy_http_bootstrap") {
            return "Поки що працює від резервного HTTP-bootstrap, доки не прийде свіжий пакет із Telegram bridge."
        }
        if (commandState == null) return null
        if (
            commandState.status in setOf("dispatched_to_http_control", "executing", "executed") &&
            snapshot.updatedAtMs + snapshotAfterCommandGraceMs < commandState.updatedAtMs
        ) {
            return "Після останньої команди ще доганяє свіжа телеметрія."
        }
        return null
    }

    fun prettyCommandStatus(status: String): String {
        return when (status) {
            "prepared_for_telegram" -> "Запит сформовано"
            "sent_to_telegram" -> "Надіслано в Telegram bridge"
            "sent_direct" -> "Надіслано напряму в Raspberry"
            "received_by_raspberry" -> "Доставлено контролеру"
            "validated" -> "Команду перевірено"
            "dispatched_to_http_control" -> "Передано в ESP32"
            "executing" -> "Виконується"
            "executed" -> "Команду виконано"
            "rejected" -> "Відхилено"
            "failed" -> "Помилка"
            else -> status
        }
    }

    fun prettyCommandDetail(detail: String?): String? {
        if (detail.isNullOrBlank()) return null
        return detail
            .replace(
                "HTTP /control returned success; physical motion may continue in background",
                "HTTP /control підтвердив успіх; фізичний рух може ще тривати у фоні",
            )
            .replace(
                "HTTP endpoint unavailable",
                "HTTP endpoint недоступний",
            )
            .replace(
                "Command validation failed",
                "Команда не пройшла перевірку",
            )
    }

    private fun formatCommandHistory(state: BridgeCommandState): String {
        val history = if (state.history.isEmpty()) {
            listOf(
                BridgeCommandStage(
                    status = state.status,
                    detail = state.detail,
                    updatedAtMs = state.updatedAtMs,
                ),
            )
        } else {
            state.history
        }
        if (history.isEmpty()) return ""
        val formatter = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
        val lines = normalizedCommandHistory(history, state.status).joinToString("\n") { (stage, implied) ->
            val timeText = if (implied) "--:--:--" else formatter.format(Date(stage.updatedAtMs))
            val suffix = if (implied) " (логічно)" else ""
            "$timeText  ${prettyCommandStatus(stage.status)}$suffix"
        }
        return "\n\nЕтапи:\n$lines"
    }

    private fun normalizedCommandHistory(
        history: List<BridgeCommandStage>,
        finalStatus: String,
    ): List<Pair<BridgeCommandStage, Boolean>> {
        if (finalStatus !in optimisticCommandPath) {
            return history.map { it to false }
        }

        val actualByStatus = history.associateBy { it.status }
        val finalIndex = optimisticCommandPath.indexOf(finalStatus)
        if (finalIndex < 0) return history.map { it to false }
        val firstActualIndex = history
            .mapNotNull { optimisticCommandPath.indexOf(it.status).takeIf { index -> index >= 0 } }
            .minOrNull()
            ?: finalIndex

        val normalized = mutableListOf<Pair<BridgeCommandStage, Boolean>>()
        optimisticCommandPath
            .subList(firstActualIndex, finalIndex + 1)
            .forEach { status ->
                val actual = actualByStatus[status]
                if (actual != null) {
                    normalized += actual to false
                } else {
                    normalized += BridgeCommandStage(
                        status = status,
                        detail = "Логічно випливає з пізнішого стану команди",
                        updatedAtMs = 0L,
                    ) to true
                }
            }

        history
            .filter { it.status !in optimisticCommandPath }
            .forEach { normalized += it to false }

        return normalized
    }
}
