package ua.codex.greenhouseswidget

import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import java.text.DecimalFormat
import java.util.Locale
import kotlin.math.abs

/** UI controller for the independent single-zone G2 settings contract. */
class G2SettingsPanelCoordinator(
    private val activity: ComponentActivity,
) {
    private val panels = mutableListOf<ApplyPanel>()
    private var snapshot: G2SettingsSnapshot? = null
    private var snapshotGeneration = 0L

    fun buildZonePanel(): View = buildPanel(
        kind = PanelKind.Zone,
        fields = listOf(
            FieldSpec("tempOpen", "Температура відкривання", "°C"),
            FieldSpec("tempStep", "Крок температури", "°C"),
            FieldSpec("hystClose", "Гістерезис закривання", "°C"),
            FieldSpec("maxTempCap", "Максимальна температура", "°C"),
        ),
        values = { current ->
            linkedMapOf(
                "tempOpen" to current.zone.tempOpen,
                "tempStep" to current.zone.tempStep,
                "hystClose" to current.zone.hystClose,
                "maxTempCap" to current.zone.maxTempCap,
            )
        },
    )

    fun buildGeneralPanel(): View = buildPanel(
        kind = PanelKind.General,
        fields = listOf(
            FieldSpec("sensorMs", "Опитування датчиків", "с"),
            FieldSpec("moveMs", "Час кроку", "с"),
            FieldSpec("pauseMs", "Пауза між кроками", "с"),
            FieldSpec("initCloseMs", "Початкове закриття", "с"),
            FieldSpec("switchMs", "Пауза зміни напрямку", "с"),
            FieldSpec("extraCloseMs", "Час дотяжки", "с"),
        ),
        values = { current ->
            linkedMapOf(
                "sensorMs" to current.general.sensorSec,
                "moveMs" to current.general.moveSec,
                "pauseMs" to current.general.pauseSec,
                "initCloseMs" to current.general.initCloseSec,
                "switchMs" to current.general.switchSec,
                "extraCloseMs" to current.general.extraCloseSec,
            )
        },
        note = "Збереження G2 може зупинити мотор і перевести контролер у ПАУЗУ.",
    )

    fun updateSnapshot(value: G2SettingsSnapshot?) {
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

    private fun buildPanel(
        kind: PanelKind,
        fields: List<FieldSpec>,
        values: (G2SettingsSnapshot) -> Map<String, Double>,
        note: String? = null,
    ): View {
        val root = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            background = rounded(ELEVATED, 16f, FRAME, 1)
            setPadding(dp(12), dp(10), dp(12), dp(12))
            layoutParams = LinearLayout.LayoutParams(match(), wrap()).apply { topMargin = dp(8) }
        }
        val metadata = TextView(activity).apply {
            setTextColor(SECONDARY)
            textSize = 11f
        }
        root.addView(metadata)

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
                layoutParams = LinearLayout.LayoutParams(match(), wrap()).apply { topMargin = dp(8) }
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

        note?.let {
            root.addView(TextView(activity).apply {
                text = it
                setTextColor(SECONDARY)
                textSize = 12f
                layoutParams = LinearLayout.LayoutParams(match(), wrap()).apply { topMargin = dp(10) }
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
            // Keep the reusable physical button measurable when its Android parent starts collapsed.
            layoutParams = LinearLayout.LayoutParams(match(), dp(76)).apply { topMargin = dp(8) }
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

        panel = ApplyPanel(kind, root, metadata, status, applyState, applyEnabled, inputs, values)
        panels += panel
        bindSnapshot(panel)
        return root
    }

    private fun bindSnapshot(panel: ApplyPanel) {
        if (panel.phase in setOf(Phase.Sending, Phase.Verifying, Phase.Applied, Phase.Error)) return
        val current = snapshot
        if (current == null || !isSupported(panel.kind, current)) {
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
        panel.status.text = if (current.persistent) {
            "Дані контролера актуальні • збереження NVS"
        } else {
            "Дані контролера актуальні"
        }
        setPhase(panel, Phase.Idle)
    }

    private fun submit(panel: ApplyPanel) {
        val current = snapshot
        if (current == null || !isSupported(panel.kind, current)) {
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
                target = "g2",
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
            "pending", "processing", "prepared_for_telegram" -> setPhase(panel, Phase.Sending)
            "sent_to_esp", "esp_ack", "executing" -> setPhase(panel, Phase.Verifying)
            "done", "executed" -> {
                val matches = state.settingsReadbackVerified == true &&
                    requestedMatches(panel.requested, state.effectiveSettings)
                if (matches) {
                    state.effectiveSettings.forEach { (key, value) ->
                        (value as? Number)?.toDouble()?.let { panel.inputs[key]?.setText(formatNumber(it)) }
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
            val requestedNumber = (requestedValue as? Number)?.toDouble() ?: return@all false
            val effectiveNumber = when (val raw = effective[key]) {
                is Number -> raw.toDouble()
                is String -> raw.toDoubleOrNull()
                else -> null
            } ?: return@all false
            abs(requestedNumber - effectiveNumber) <= 0.0001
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
        val inputsEnabled = phase == Phase.Idle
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

    private fun isSupported(kind: PanelKind, current: G2SettingsSnapshot): Boolean = when (kind) {
        PanelKind.Zone -> current.zoneSupported
        PanelKind.General -> current.generalSupported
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

    private enum class PanelKind { Zone, General }
    private enum class Phase { Idle, Sending, Verifying, Applied, Error, Unavailable }
    private data class FieldSpec(val key: String, val label: String, val unit: String)
    private data class ApplyPanel(
        val kind: PanelKind,
        val root: View,
        val metadata: TextView,
        val status: TextView,
        val applyState: MutableState<SettingsActionState>,
        val applyEnabled: MutableState<Boolean>,
        val inputs: Map<String, EditText>,
        val values: (G2SettingsSnapshot) -> Map<String, Double>,
        var phase: Phase = Phase.Unavailable,
        var commandId: String? = null,
        var requested: Map<String, Any?> = emptyMap(),
    )

    private companion object {
        const val APPLIED_HOLD_MS = 3_000L
        const val ERROR_HOLD_MS = 1_500L
        val SURFACE = Color.parseColor("#151816")
        val ELEVATED = Color.parseColor("#1B1F1C")
        val FRAME = Color.parseColor("#343A34")
        val TEXT = Color.parseColor("#ECE9E3")
        val SECONDARY = Color.parseColor("#AAA8A2")
    }
}
