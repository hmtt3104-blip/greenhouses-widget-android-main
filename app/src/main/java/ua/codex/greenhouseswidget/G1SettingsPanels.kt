package ua.codex.greenhouseswidget

import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.platform.ComposeView
import java.text.DecimalFormat
import java.util.Locale
import kotlin.math.abs

/** UI controller for the live, read-back-verified G1 settings contract. */
class G1SettingsPanelCoordinator(
    private val activity: ComponentActivity,
) {
    private val panels = mutableListOf<ApplyPanel>()
    private var snapshot: G1SettingsSnapshot? = null
    private var snapshotGeneration = 0L

    fun buildZonePanel(zone: Int): View {
        val target = "g1.zone$zone"
        val fields = listOf(
            FieldSpec("openStartTemp", "Температура початку відкриття", "°C"),
            FieldSpec("tempStep", "Крок температури", "°C"),
            FieldSpec("closeHysteresis", "Гістерезис закриття", "°C"),
            FieldSpec("maxTemp", "Максимальна температура", "°C"),
        )
        return buildApplyPanel(
            target = target,
            fields = fields,
            automationNote = "Автоматично: 06:00 → 17°C; 15:00 → 20°C. Ручна зміна діє до наступної події розкладу.",
            values = { current ->
                val values = if (zone == 1) current.zone1 else current.zone2
                linkedMapOf(
                    "openStartTemp" to values.openStartTemp,
                    "tempStep" to values.tempStep,
                    "closeHysteresis" to values.closeHysteresis,
                    "maxTemp" to values.maxTemp,
                )
            },
        )
    }

    fun buildGeneralPanel(): View {
        val root = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(match(), wrap()).apply {
                topMargin = dp(8)
            }
        }
        root.addView(
            buildApplyPanel(
                target = "g1.system",
                fields = listOf(
                    FieldSpec("dhtReadMs", "Опитування датчиків", "с"),
                    FieldSpec("moveMs", "Час кроку", "с"),
                    FieldSpec("pauseMs", "Пауза між кроками", "с"),
                    FieldSpec("startupCloseMs", "Початкове закриття", "с"),
                    FieldSpec("switchMs", "Пауза зміни напрямку", "с"),
                    FieldSpec("extraCloseMs", "Час дотяжки", "с"),
                    FieldSpec("fullTravelMs", "Повний ручний хід", "с"),
                ),
                values = { current ->
                    linkedMapOf(
                        "dhtReadMs" to current.general.dhtReadSec,
                        "moveMs" to current.general.moveSec,
                        "pauseMs" to current.general.pauseSec,
                        "startupCloseMs" to current.general.startupCloseSec,
                        "switchMs" to current.general.switchSec,
                        "extraCloseMs" to current.general.extraCloseSec,
                        "fullTravelMs" to current.general.fullTravelSec,
                    )
                },
                automationNote = "Bridge контролює значення дотяжки: 150 с. Команда руху автоматично не запускається.",
                nested = true,
            ),
        )
        root.addView(sectionLabel("СЕРВІСНИЙ МОТОР"))
        root.addView(
            buildApplyPanel(
                target = "g1.service_motor",
                fields = listOf(FieldSpec("serviceMotorMs", "Час руху штори", "с")),
                values = { current ->
                    linkedMapOf("serviceMotorMs" to current.general.serviceMotorSec)
                },
                nested = true,
            ),
        )
        root.addView(sectionLabel("АПАРАТНІ ЗАХИСТИ"))
        listOf("Вітер", "Дощ", "Вода").forEach { label ->
            root.addView(unsupportedRow(label))
        }
        root.addView(TextView(activity).apply {
            text = "Налаштування можуть скинутися після перезапуску контролера."
            setTextColor(SECONDARY)
            textSize = 12f
            setPadding(dp(4), dp(10), dp(4), dp(4))
        })
        return root
    }

    fun updateSnapshot(value: G1SettingsSnapshot?) {
        snapshotGeneration += 1
        val generation = snapshotGeneration
        snapshot = value?.takeIf { it.isUsable() }
        panels.forEach(::bindSnapshot)
        if (snapshot != null && value != null) {
            val expiresAt = value.updatedAtMs + value.staleAfterSec * 1_000L
            val delayMs = (expiresAt - System.currentTimeMillis() + 100L).coerceAtLeast(100L)
            activity.window.decorView.postDelayed({
                if (snapshotGeneration == generation) updateSnapshot(value)
            }, delayMs)
        }
    }

    fun updateCommandFeed(latest: BridgeCommandState?, history: List<BridgeCommandState>) {
        val candidates = buildList {
            latest?.let(::add)
            addAll(history)
        }
        panels.forEach { panel ->
            val commandId = panel.commandId ?: return@forEach
            candidates.firstOrNull { it.cmdId == commandId }?.let { state ->
                renderCommandState(panel, state)
            }
        }
    }

    private fun buildApplyPanel(
        target: String,
        fields: List<FieldSpec>,
        values: (G1SettingsSnapshot) -> Map<String, Double>,
        automationNote: String? = null,
        nested: Boolean = false,
    ): View {
        val root = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            visibility = if (nested) View.VISIBLE else View.GONE
            background = rounded(ELEVATED, 16f, FRAME, 1)
            setPadding(dp(12), dp(10), dp(12), dp(12))
            layoutParams = LinearLayout.LayoutParams(match(), wrap()).apply {
                topMargin = dp(if (nested) 4 else 8)
            }
        }
        val metadata = TextView(activity).apply {
            setTextColor(SECONDARY)
            textSize = 11f
        }
        root.addView(metadata)
        automationNote?.let { note ->
            root.addView(TextView(activity).apply {
                text = note
                setTextColor(ACCENT)
                textSize = 12f
                setPadding(0, dp(8), 0, dp(2))
            })
        }

        val inputs = linkedMapOf<String, EditText>()
        fields.forEach { spec ->
            val input = EditText(activity).apply {
                setTextColor(TEXT)
                setHintTextColor(SECONDARY)
                textSize = 15f
                gravity = Gravity.CENTER_VERTICAL
                isSingleLine = true
                inputType = InputType.TYPE_CLASS_NUMBER or
                    InputType.TYPE_NUMBER_FLAG_DECIMAL or
                    InputType.TYPE_NUMBER_FLAG_SIGNED
                background = rounded(SURFACE, 12f, FRAME, 1)
                setPadding(dp(12), 0, dp(12), 0)
                layoutParams = LinearLayout.LayoutParams(0, dp(46), 0.38f)
            }
            inputs[spec.key] = input
            root.addView(LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = LinearLayout.LayoutParams(match(), wrap()).apply {
                    topMargin = dp(8)
                }
                addView(TextView(activity).apply {
                    text = spec.label
                    setTextColor(TEXT)
                    textSize = 13f
                    layoutParams = LinearLayout.LayoutParams(0, wrap(), 0.62f)
                })
                addView(input)
                addView(TextView(activity).apply {
                    text = spec.unit
                    setTextColor(SECONDARY)
                    textSize = 12f
                    gravity = Gravity.CENTER
                    layoutParams = LinearLayout.LayoutParams(dp(34), wrap())
                })
            })
        }

        val status = TextView(activity).apply {
            setTextColor(SECONDARY)
            textSize = 12f
            layoutParams = LinearLayout.LayoutParams(match(), wrap()).apply { topMargin = dp(9) }
        }
        val applyState = mutableStateOf(SettingsActionState.Idle)
        val applyEnabled = mutableStateOf(false)
        lateinit var panel: ApplyPanel
        val apply = ComposeView(activity).apply {
            layoutParams = LinearLayout.LayoutParams(match(), wrap()).apply { topMargin = dp(8) }
            setContent {
                SettingsActionButton(
                    state = applyState.value,
                    enabled = applyEnabled.value,
                    onClick = { submit(panel) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        root.addView(status)
        root.addView(apply)

        panel = ApplyPanel(
            target,
            root,
            metadata,
            status,
            applyState,
            applyEnabled,
            inputs,
            values,
        )
        panels += panel
        bindSnapshot(panel)
        return root
    }

    private fun bindSnapshot(panel: ApplyPanel) {
        if (
            panel.phase == Phase.Sending ||
            panel.phase == Phase.Verifying ||
            panel.phase == Phase.Applied ||
            panel.phase == Phase.Error
        ) {
            return
        }
        val current = snapshot
        if (current == null || !isTargetSupported(panel.target, current)) {
            panel.inputs.values.forEach {
                if (!it.hasFocus()) it.setText("")
                it.isEnabled = false
            }
            panel.metadata.text = "Немає актуальних даних"
            panel.status.text = "Немає актуальних даних"
            setPhase(panel, Phase.Unavailable)
            return
        }
        panel.values(current).forEach { (key, value) ->
            panel.inputs[key]?.let { input ->
                if (!input.hasFocus()) input.setText(formatNumber(value))
                input.isEnabled = true
            }
        }
        panel.metadata.text = "${current.controllerId} • ${current.source} • ${current.updatedAtIso}"
        panel.status.text = "Дані контролера актуальні"
        setPhase(panel, Phase.Idle)
    }

    private fun submit(panel: ApplyPanel) {
        val current = snapshot
        if (current == null || !isTargetSupported(panel.target, current)) {
            panel.status.text = "Немає актуальних даних"
            setPhase(panel, Phase.Unavailable)
            return
        }
        val requested = linkedMapOf<String, Any?>()
        for ((key, input) in panel.inputs) {
            val number = input.text.toString().trim().replace(',', '.').toDoubleOrNull()
            if (number == null || !number.isFinite()) {
                panel.status.text = "Перевірте числові значення"
                setPhase(panel, Phase.Error)
                return
            }
            requested[key] = number
        }
        val prepared = runCatching {
            BridgeCommandComposer.prepare(
                context = activity,
                target = panel.target,
                action = "update_config",
                mode = null,
                extraParams = requested,
            )
        }.getOrElse {
            panel.status.text = it.message ?: "Не вдалося підготувати команду"
            setPhase(panel, Phase.Error)
            return
        }
        panel.commandId = prepared.cmdId
        panel.requested = requested
        setPhase(panel, Phase.Sending)

        Thread {
            val result = FirebaseG2CommandRepository.enqueue(
                context = activity,
                prepared = prepared,
                mode = null,
                extraParams = requested,
            )
            BridgeStore.saveCommandState(activity, result.state)
            activity.runOnUiThread {
                if (result.ok) {
                    renderCommandState(panel, result.state)
                } else {
                    panel.status.text = result.state.detail ?: "Команду не прийнято"
                    setPhase(panel, Phase.Error)
                }
            }
        }.start()
    }

    private fun renderCommandState(panel: ApplyPanel, state: BridgeCommandState) {
        if (state.cmdId != panel.commandId) return
        when (state.status.trim().lowercase(Locale.ROOT)) {
            "pending", "queued", "prepared_for_telegram", "sent_to_telegram", "sent_direct" -> {
                setPhase(panel, Phase.Sending)
            }
            "processing",
            "received_by_raspberry",
            "validated",
            "accepted",
            "dispatched_to_http_control",
            "sent_to_esp",
            "esp_ack",
            "executing" -> setPhase(panel, Phase.Verifying)
            "done", "executed" -> {
                val matches = state.settingsReadbackVerified == true &&
                    requestedMatches(panel.requested, state.effectiveSettings)
                if (matches) {
                    state.effectiveSettings.forEach { (key, value) ->
                        (value as? Number)?.toDouble()?.let { effective ->
                            panel.inputs[key]?.setText(formatNumber(effective))
                        }
                    }
                    panel.status.text = "Підтверджено зворотним читанням контролера"
                    setPhase(panel, Phase.Applied)
                    panel.root.postDelayed({
                        if (panel.phase == Phase.Applied) {
                            panel.commandId = null
                            panel.requested = emptyMap()
                            panel.phase = Phase.Idle
                            bindSnapshot(panel)
                        }
                    }, APPLIED_HOLD_MS)
                } else {
                    panel.status.text = state.detail ?: "Зворотна перевірка не збіглася"
                    setPhase(panel, Phase.Error)
                }
            }
            "rejected", "failed", "error", "expired", "timeout", "timed_out" -> {
                panel.status.text = state.detail ?: "Контролер не зберіг налаштування"
                setPhase(panel, Phase.Error)
            }
        }
    }

    private fun requestedMatches(requested: Map<String, Any?>, effective: Map<String, Any?>): Boolean {
        if (requested.isEmpty()) return false
        return requested.all { (key, requestedValue) ->
            val a = (requestedValue as? Number)?.toDouble() ?: return@all false
            val b = when (val raw = effective[key]) {
                is Number -> raw.toDouble()
                is String -> raw.toDoubleOrNull()
                else -> null
            } ?: return@all false
            abs(a - b) <= 0.0001
        }
    }

    private fun setPhase(panel: ApplyPanel, phase: Phase) {
        panel.phase = phase
        val (actionState, enabled) = when (phase) {
            Phase.Idle -> SettingsActionState.Idle to true
            Phase.Sending -> SettingsActionState.Sending to false
            Phase.Verifying -> SettingsActionState.Verifying to false
            Phase.Applied -> SettingsActionState.Applied to false
            Phase.Error -> SettingsActionState.Error to false
            Phase.Unavailable -> SettingsActionState.Idle to false
        }
        panel.applyState.value = actionState
        panel.applyEnabled.value = enabled
        val inputsEnabled = phase == Phase.Idle || phase == Phase.Error
        panel.inputs.values.forEach { it.isEnabled = inputsEnabled && snapshot != null }
        if (phase == Phase.Error) {
            panel.root.postDelayed({
                if (panel.phase == Phase.Error) {
                    panel.commandId = null
                    panel.requested = emptyMap()
                    panel.phase = Phase.Idle
                    bindSnapshot(panel)
                }
            }, ERROR_HOLD_MS)
        }
    }

    private fun isTargetSupported(target: String, current: G1SettingsSnapshot): Boolean = when (target) {
        "g1.zone1" -> current.supported.zone1
        "g1.zone2" -> current.supported.zone2
        "g1.system" -> current.supported.general
        "g1.service_motor" -> current.supported.serviceMotor
        else -> false
    }

    private fun unsupportedRow(label: String): View = TextView(activity).apply {
        text = "$label — не підтримується актуальною апаратною гілкою"
        setTextColor(SECONDARY)
        textSize = 13f
        background = rounded(SURFACE, 12f, FRAME, 1)
        setPadding(dp(12), dp(11), dp(12), dp(11))
        isEnabled = false
        layoutParams = LinearLayout.LayoutParams(match(), wrap()).apply { topMargin = dp(6) }
    }

    private fun sectionLabel(value: String): View = TextView(activity).apply {
        text = value
        setTextColor(ACCENT)
        textSize = 10f
        setTypeface(Typeface.DEFAULT_BOLD)
        letterSpacing = 0.10f
        setPadding(dp(3), dp(12), dp(3), dp(3))
    }

    private fun rounded(fill: Int, radiusDp: Float, stroke: Int, strokeDp: Int) =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(fill)
            cornerRadius = radiusDp * activity.resources.displayMetrics.density
            setStroke(dp(strokeDp), stroke)
        }

    private fun formatNumber(value: Double): String = DecimalFormat("0.###").format(value)
    private fun dp(value: Int) = (value * activity.resources.displayMetrics.density).toInt()
    private fun match() = ViewGroup.LayoutParams.MATCH_PARENT
    private fun wrap() = ViewGroup.LayoutParams.WRAP_CONTENT

    private data class FieldSpec(val key: String, val label: String, val unit: String)
    private data class ApplyPanel(
        val target: String,
        val root: View,
        val metadata: TextView,
        val status: TextView,
        val applyState: MutableState<SettingsActionState>,
        val applyEnabled: MutableState<Boolean>,
        val inputs: Map<String, EditText>,
        val values: (G1SettingsSnapshot) -> Map<String, Double>,
        var phase: Phase = Phase.Unavailable,
        var commandId: String? = null,
        var requested: Map<String, Any?> = emptyMap(),
    )

    private enum class Phase { Idle, Sending, Verifying, Applied, Error, Unavailable }

    private companion object {
        const val APPLIED_HOLD_MS = 3_000L
        const val ERROR_HOLD_MS = 1_500L
        val SURFACE = Color.parseColor("#151816")
        val ELEVATED = Color.parseColor("#1B1F1C")
        val FRAME = Color.parseColor("#343A34")
        val PRIMARY = Color.parseColor("#C87532")
        val ACCENT = Color.parseColor("#98A66A")
        val SUCCESS = Color.parseColor("#7F9B62")
        val ERROR = Color.parseColor("#D95C52")
        val AMBER = Color.parseColor("#E5A93A")
        val TEXT = Color.parseColor("#ECE9E3")
        val SECONDARY = Color.parseColor("#AAA8A2")
    }
}
