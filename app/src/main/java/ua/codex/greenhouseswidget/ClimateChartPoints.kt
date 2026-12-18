package ua.codex.greenhouseswidget

internal val climateArchiveRanges = listOf(
    G1HistoryRange.Week, G1HistoryRange.Month, G1HistoryRange.Year, G1HistoryRange.TwoYears,
)

internal val G1HistoryRange.chartStepMinutes: Int
    get() = when (this) {
        G1HistoryRange.TenMinutes, G1HistoryRange.ThirtyMinutes -> 1
        G1HistoryRange.Hour -> 2
        G1HistoryRange.SixHours -> 15
        G1HistoryRange.Day -> 30
        G1HistoryRange.Week -> 180
        G1HistoryRange.Month -> 720
        G1HistoryRange.Year -> 1_440
        G1HistoryRange.TwoYears -> 10_080
    }

internal val G1HistoryRange.chartStepLabel: String
    get() = when (val minutes = chartStepMinutes) {
        10_080 -> "1 тиждень"
        1_440 -> "1 доба"
        720, 180 -> "${minutes / 60} год"
        else -> "$minutes хв"
    }

internal fun summarizeClimateHistory(
    points: List<G1HistoryPoint>,
    window: HistoryWindow,
    stepMs: Long,
): List<G1HistoryPoint> = points
    .filter { it.timestampMs in window.startMs..window.endMs }
    .groupBy { (it.timestampMs - window.startMs).coerceAtMost(window.endMs - window.startMs - 1) / stepMs }
    .mapNotNull { (bucket, samples) ->
        val firstTemperature = samples.summarize({ it.zone1TemperatureC }, { it.zone1TemperatureRange })
        val firstHumidity = samples.summarize({ it.zone1HumidityPct }, { it.zone1HumidityRange })
        val secondTemperature = samples.summarize({ it.zone2TemperatureC }, { it.zone2TemperatureRange })
        val secondHumidity = samples.summarize({ it.zone2HumidityPct }, { it.zone2HumidityRange })
        if (listOf(firstTemperature, firstHumidity, secondTemperature, secondHumidity).all { it == null }) {
            return@mapNotNull null
        }
        val start = window.startMs + bucket * stepMs
        val end = (start + stepMs).coerceAtMost(window.endMs)
        G1HistoryPoint(
            timestampMs = start + (end - start) / 2,
            zone1TemperatureC = firstTemperature?.mean,
            zone1HumidityPct = firstHumidity?.mean,
            zone1LevelPct = null,
            zone2TemperatureC = secondTemperature?.mean,
            zone2HumidityPct = secondHumidity?.mean,
            zone2LevelPct = null,
            zone1TemperatureRange = firstTemperature?.range,
            zone1HumidityRange = firstHumidity?.range,
            zone2TemperatureRange = secondTemperature?.range,
            zone2HumidityRange = secondHumidity?.range,
        )
    }

private data class MetricSummary(val mean: Double, val range: ClosedFloatingPointRange<Double>)

private inline fun List<G1HistoryPoint>.summarize(
    value: (G1HistoryPoint) -> Double?,
    range: (G1HistoryPoint) -> ClosedFloatingPointRange<Double>?,
): MetricSummary? {
    var count = 0
    var sum = 0.0
    var minimum = Double.POSITIVE_INFINITY
    var maximum = Double.NEGATIVE_INFINITY
    for (point in this) {
        val reading = value(point)?.takeIf(Double::isFinite) ?: continue
        val extremes = range(point)
        minimum = minOf(minimum, extremes?.start ?: reading)
        maximum = maxOf(maximum, extremes?.endInclusive ?: reading)
        sum += reading
        count++
    }
    if (count == 0) return null
    return MetricSummary(sum / count, minimum..maximum)
}
