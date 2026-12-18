package ua.codex.greenhouseswidget

import android.content.Intent
import android.app.AlertDialog
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.text.Spannable
import android.text.SpannableStringBuilder
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.text.style.StyleSpan
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.ValueEventListener
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {

    private lateinit var container: FrameLayout

    private lateinit var homeScreen: View
    private lateinit var zonesScreen: View
    private lateinit var commandsScreen: View
    private lateinit var moreScreen: View

    private lateinit var navHome: RaisedBottomNavItem
    private lateinit var navZones: RaisedBottomNavItem
    private lateinit var navCommands: RaisedBottomNavItem
    private lateinit var navMore: RaisedBottomNavItem
    private lateinit var bottomNavBackground: RaisedBottomNavBackground

    private lateinit var zonesContent: LinearLayout
    private lateinit var zonesTitle: TextView
    private lateinit var zonesTabsCard: LinearLayout
    private lateinit var tabG1: TextView
    private lateinit var tabG2: TextView
    private lateinit var tabTuya: TextView
    private lateinit var tabTemp: TextView

    private lateinit var homeStatusChip: TextView
    private lateinit var homeSourceLabel: TextView
    private lateinit var homeUpdatedChip: TextView
    private lateinit var homeBridgeChip: TextView
    private lateinit var homeG1Card: OverviewCardRefs
    private lateinit var homeG2Card: OverviewCardRefs
    private lateinit var homeTempCard: OverviewCardRefs
    private lateinit var homeWatchdogCard: OverviewCardRefs
    private lateinit var homeAdvisorCard: OverviewCardRefs

    private lateinit var latestCommandText: TextView
    private lateinit var lastFiveText: TextView
    private var inlineCommandText: TextView? = null
    private var g1PanelRefs: G1PanelRefs? = null
    private var g1SettingsCoordinator: G1SettingsPanelCoordinator? = null
    private var g2PanelRefs: G2PanelRefs? = null
    private var g2SettingsCoordinator: G2SettingsPanelCoordinator? = null
    private var g2LightingLines: G2LightingLineController? = null
    private var g2LightingLineViews: G2LightingLineViews? = null
    private val g1ModeIsManualState = mutableStateOf(false)
    private val g2ModeIsManualState = mutableStateOf(false)
    private val timedCommandFeedState = mutableStateOf<List<BridgeCommandState>>(emptyList())

    private data class G2LightingLineViews(val status: TextView, val left: TextView, val right: TextView)

    private lateinit var bridgeCardText: TextView
    private lateinit var moreSystemAccordion: AccordionRefs
    private lateinit var moreUrlsAccordion: AccordionRefs
    private lateinit var moreKeysAccordion: AccordionRefs
    private lateinit var moreCacheAccordion: AccordionRefs
    private lateinit var moreDebugAccordion: AccordionRefs

    private var currentMainScreen = "home"
    private var currentZoneTab = "g1"
    private var tuyaController: TuyaZoneController? = null
    private val expandedSettingsAccordions = mutableSetOf<String>()

    private var latestSnapshot: CachedSnapshot? = null
    private var latestConfig: CachedConfigSnapshot? = null
    private var latestCommand: BridgeCommandState? = null
    private var commandHistory: List<BridgeCommandState> = emptyList()
    private var firebaseSubscription: FirebaseG2Repository.Subscription? = null
    private var firebaseCommandSubscription: FirebaseG2CommandRepository.Subscription? = null
    private var firebaseSystemStatusSubscription: FirebaseSystemStatusRepository.Subscription? = null
    private var firebaseG1SettingsSubscription: FirebaseG1SettingsRepository.Subscription? = null
    private var firebaseG2SettingsSubscription: FirebaseG2SettingsRepository.Subscription? = null
    private var firebaseG1HistorySubscription: FirebaseG1HistoryRepository.Subscription? = null
    private var latestSystemStatus: SystemStatusSnapshot? = null
    private var latestG1Settings: G1SettingsSnapshot? = null
    private var latestG2Settings: G2SettingsSnapshot? = null
    private var cloudConnected = false
    private var cloudHeartbeatMs = 0L
    private var cloudConnectionListener: Pair<DatabaseReference, ValueEventListener>? = null
    private var cloudG1Settings: G1SettingsSnapshot? = null
    private var cloudG2Settings: G2SettingsSnapshot? = null
    private var cloudSystemStatus: SystemStatusSnapshot? = null
    private var localSystemCachedAt: String? = null
    private var localHistoryLoadedAt = 0L
    private var localHistoryRequest = 0
    private var localResultCheckInProgress = false
    private var localMonitor: LocalRouteMonitor? = null
    private var localReadOnly = false
    private var g1HistoryPanelRefs: G1HistoryPanelRefs? = null
    private var selectedG1HistoryRange = G1HistoryRange.Day

    private val bg = Color.parseColor("#F3FAF4")
    private val card = Color.WHITE
    private val cardSoft = Color.parseColor("#F7FBF8")
    private val dark = Color.parseColor("#10231D")
    private val gray = Color.parseColor("#6E827A")
    private val line = Color.parseColor("#DBE9DE")
    private val green = Color.parseColor("#2B8A57")
    private val greenDark = Color.parseColor("#1F6A42")
    private val greenSoft = Color.parseColor("#E9F6EE")
    private val blue = Color.parseColor("#1F73D8")
    private val purple = Color.parseColor("#5C547B")
    private val purpleSoft = Color.parseColor("#EEE8FF")
    private val orange = Color.parseColor("#E28743")
    private val orangeSoft = Color.parseColor("#FFF1E5")
    private val red = Color.parseColor("#B54731")
    private val redSoft = Color.parseColor("#FDEBEC")

    private val homeBackground = Color.parseColor("#0D0F0E")
    private val homeSurface = Color.parseColor("#151816")
    private val homeElevated = Color.parseColor("#1B1F1C")
    private val homePrimary = Color.parseColor("#C87532")
    private val homeAccent = Color.parseColor("#98A66A")
    private val homeSuccess = Color.parseColor("#7F9B62")
    private val homeError = Color.parseColor("#D95C52")
    private val homeText = Color.parseColor("#ECE9E3")
    private val homeSecondary = Color.parseColor("#AAA8A2")
    private val homeInactive = Color.parseColor("#AAA8A2")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WidgetPrefs.ensureDefaults(this)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(homeBackground)
            layoutParams = LinearLayout.LayoutParams(match(), match())
        }

        container = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(match(), 0, 1f)
        }

        homeScreen = buildHomeScreen()
        zonesScreen = buildZonesScreen()
        commandsScreen = buildCommandsScreen()
        moreScreen = buildMoreScreen()

        container.addView(homeScreen)
        container.addView(zonesScreen)
        container.addView(commandsScreen)
        container.addView(moreScreen)

        root.addView(container)
        val bottomNav = buildBottomNav()
        root.addView(bottomNav)
        setContentView(root)
        styleSystemBars()
        applySystemInsets(root, bottomNav)

        showMainScreen("home")
        showZoneTab("g1")
        startFirebaseObservation()
        refreshLiveState(allowBootstrap = false)
    }

    override fun onResume() {
        super.onResume()
        if (localMonitor == null) {
            localMonitor = LocalRouteMonitor(this, ::applyLocalSnapshot, ::restoreCloudDisplay)
        }
        localMonitor?.start()
        if (currentMainScreen == "zones" && currentZoneTab == "tuya") tuyaController?.start()
        if (currentMainScreen == "zones" && currentZoneTab == "g2") g2LightingLines?.start()
        startFirebaseObservation()
        refreshLiveState(allowBootstrap = false)
    }

    override fun onStop() {
        super.onStop()
        localMonitor?.stop()
        tuyaController?.stop()
        g2LightingLines?.stop()
        localHistoryRequest++
        localHistoryLoadedAt = 0
        stopFirebaseObservation()
    }

    override fun onDestroy() {
        localMonitor?.close()
        localMonitor = null
        tuyaController?.close()
        g2LightingLines?.close()
        super.onDestroy()
    }

    private fun buildHomeScreen(): View {
        val box = homeScreenColumn()

        addHomeTitle(box, "SOV.greenhouse V2")

        val statusCard = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = rounded(homeSurface, 16f, homeElevated, 1)
            setPadding(dp(14), dp(12), dp(12), dp(12))
            layoutParams = LinearLayout.LayoutParams(match(), wrap()).apply { topMargin = dp(12) }
        }

        val left = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, wrap(), 1f)
        }
        homeSourceLabel = TextView(this).apply {
            text = "FIREBASE / RTDB"
            setTextColor(homeSecondary)
            textSize = 10f
            setTypeface(Typeface.DEFAULT_BOLD)
            letterSpacing = 0.12f
        }
        left.addView(homeSourceLabel)
        homeStatusChip = TextView(this).apply {
            setTextColor(homeSuccess)
            textSize = 14f
            setTypeface(Typeface.DEFAULT_BOLD)
            layoutParams = LinearLayout.LayoutParams(match(), wrap()).apply { topMargin = dp(3) }
        }
        homeUpdatedChip = TextView(this).apply {
            setTextColor(homeSecondary)
            textSize = 12f
            layoutParams = LinearLayout.LayoutParams(match(), wrap()).apply { topMargin = dp(4) }
        }
        left.addView(homeStatusChip)
        left.addView(homeUpdatedChip)

        homeBridgeChip = statusChip("Bridge OK", homeElevated, homeSuccess).apply {
            textSize = 11f
            setPadding(dp(10), dp(7), dp(10), dp(7))
        }

        statusCard.addView(left)
        statusCard.addView(homeBridgeChip)
        box.addView(statusCard)

        addHomeSection(box, "Огляд")

        homeG1Card = overviewTile("G1", "Ручний", homePrimary)
        homeG2Card = overviewTile("G2", "Ручний", homeAccent)
        homeTempCard = overviewTile("Темп. вузол", "—", homeAccent)
        homeWatchdogCard = overviewTile("Спостерігач", "—", homeSuccess)
        homeAdvisorCard = overviewTile("Кліматичний радник", "openai", homeAccent)

        box.addView(homeG1Card.root)
        box.addView(homeG2Card.root)
        box.addView(homeTempCard.root)
        box.addView(homeWatchdogCard.root)
        box.addView(homeAdvisorCard.root)
        renderSystemStatusCards()

        addHomeSection(box, "Швидкі дії")

        box.addView(ComposeView(this).apply {
            layoutParams = LinearLayout.LayoutParams(match(), wrap()).apply {
                topMargin = dp(8)
                bottomMargin = dp(12)
            }
            setContent {
                HomeQuickActions(
                    commandFeed = timedCommandFeedState.value,
                    fullDurationSec = { liveG1Duration { it.general.fullTravelSec } },
                    onOpenAll = { dispatchCommand("g1", "full_open", "Відкрити всі зони G1") },
                    onCloseAll = { dispatchCommand("g1", "full_close", "Закрити всі зони G1") },
                    onStopAll = { dispatchCommand("g1", "stop", "Зупинити всі зони G1") },
                )
            }
        })

        return homeScrollWrap(box)
    }

    private fun buildZonesScreen(): View {
        val box = screenColumn()
        zonesTitle = TextView(this).apply {
            text = "Зони / Контроль"
            setTextColor(dark)
            textSize = 22f
            setTypeface(Typeface.DEFAULT_BOLD)
        }
        box.addView(zonesTitle)

        zonesTabsCard = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            background = rounded(card, 24f, line, 1)
            setPadding(dp(6), dp(6), dp(6), dp(6))
            layoutParams = LinearLayout.LayoutParams(match(), wrap()).apply {
                topMargin = dp(10)
                bottomMargin = dp(10)
            }
        }

        tabG1 = tabButton("G1")
        tabG2 = tabButton("G2")
        tabTuya = tabButton("Туя")
        tabTemp = tabButton("Темп. вузол").apply {
            (layoutParams as LinearLayout.LayoutParams).weight = 1.65f
        }

        zonesTabsCard.addView(tabG1)
        zonesTabsCard.addView(tabG2)
        zonesTabsCard.addView(tabTuya)
        zonesTabsCard.addView(tabTemp)
        box.addView(zonesTabsCard)

        zonesContent = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(match(), wrap())
        }
        box.addView(zonesContent)

        tabG1.setOnClickListener { showZoneTab("g1") }
        tabG2.setOnClickListener { showZoneTab("g2") }
        tabTuya.setOnClickListener { showZoneTab("tuya") }
        tabTemp.setOnClickListener { showZoneTab("temp") }

        return scrollWrap(box)
    }

    private fun buildCommandsScreen(): View {
        val box = homeScreenColumn()
        addHomeTitle(box, "Команди")

        val latestCard = g1InfoCard("Остання команда")
        latestCommandText = latestCard.body.apply {
            text = "Команд ще не було."
            background = rounded(homeElevated, 14f, homePrimary, 1)
        }
        box.addView(latestCard.root)

        val historyCard = g1InfoCard("Останні 5")
        lastFiveText = historyCard.body.apply {
            text = "Історія команд ще порожня."
        }
        box.addView(historyCard.root)

        return homeScrollWrap(box)
    }

    private fun buildMoreScreen(): View {
        val box = homeScreenColumn()
        addHomeTitle(box, "Ще / Розширено")

        val bridgeCard = g1InfoCard("Telegram bridge")
        bridgeCardText = bridgeCard.body.apply {
            background = rounded(homeElevated, 14f, homeAccent, 1)
        }

        bridgeCard.root.addView(
            g1CommandButton("Оновити snapshot зараз", homePrimary, 1f) {
                refreshSnapshotNow()
            }.apply {
                layoutParams = LinearLayout.LayoutParams(match(), dp(48)).apply { topMargin = dp(10) }
            },
        )

        bridgeCard.root.addView(
            g1CommandButton("Відкрити legacy веб-вид", homeAccent, 1f) {
                openLegacyWeb()
            }.apply {
                layoutParams = LinearLayout.LayoutParams(match(), dp(48)).apply { topMargin = dp(8) }
            },
        )

        box.addView(bridgeCard.root)
        val localCard = g1InfoCard("Локальний доступ").apply {
            body.text = "Локальна мережа має пріоритет. Для першого з’єднання потрібен код Raspberry."
            root.addView(g1CommandButton("Сполучити телефон з Raspberry", homePrimary, 1f) {
                showLocalPairingDialog()
            }.apply { layoutParams = LinearLayout.LayoutParams(match(), dp(48)) })
        }
        box.addView(localCard.root)

        moreSystemAccordion = moreAccordion("Параметри G1 / система")
        moreUrlsAccordion = moreAccordion("Резервний URL")
        moreKeysAccordion = moreAccordion("Ключі")
        moreCacheAccordion = moreAccordion("Кеш і імпорт")
        moreDebugAccordion = moreAccordion("Debug")

        box.addView(
            moreAccordion(
                "Розширене керування",
                listOf("На об’єкті використовується локальна Raspberry. Звіддаля команди йдуть через Firebase."),
            ).root,
        )
        box.addView(moreSystemAccordion.root)
        box.addView(moreUrlsAccordion.root)
        box.addView(moreKeysAccordion.root)
        box.addView(moreCacheAccordion.root)
        box.addView(moreDebugAccordion.root)

        return homeScrollWrap(box)
    }

    private fun refreshSnapshotNow() {
        val monitor = localMonitor
        monitor?.probeNow()
        if (monitor?.network != null) return

        Thread {
            val refreshed = runCatching { BridgeRepository.bootstrapFromFirebase(applicationContext) }.getOrNull()
            container.post {
                if (isDestroyed || localMonitor?.network != null) return@post
                if (refreshed != null) {
                    refreshLiveState(allowBootstrap = false)
                } else {
                    Toast.makeText(this, "Не вдалося оновити дані через Firebase.", Toast.LENGTH_SHORT).show()
                }
            }
        }.start()
    }

    private fun showLocalPairingDialog() {
        val input = EditText(this).apply {
            hint = "Код сполучення"
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
            isSingleLine = true
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle("Сполучення з Raspberry")
            .setView(input)
            .setNegativeButton("Скасувати", null)
            .setPositiveButton("Зберегти", null)
            .create()
        dialog.show()
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            runCatching { LocalPairing.save(this, input.text.toString()) }
                .onSuccess {
                    input.text?.clear()
                    dialog.dismiss()
                    localMonitor?.probeNow()
                }
                .onFailure { input.error = it.message ?: "Код не вдалося зберегти" }
        }
    }

    private fun showMainScreen(screen: String) {
        currentMainScreen = screen
        homeScreen.visibility = if (screen == "home") View.VISIBLE else View.GONE
        zonesScreen.visibility = if (screen == "zones") View.VISIBLE else View.GONE
        commandsScreen.visibility = if (screen == "commands") View.VISIBLE else View.GONE
        moreScreen.visibility = if (screen == "more") View.VISIBLE else View.GONE

        updateNavSelection(navHome, screen == "home")
        updateNavSelection(navZones, screen == "zones")
        updateNavSelection(navCommands, screen == "commands")
        updateNavSelection(navMore, screen == "more")
        bottomNavBackground.select(
            when (screen) {
                "zones" -> 1
                "commands" -> 2
                "more" -> 3
                else -> 0
            },
            animate = bottomNavBackground.isLaidOut,
        )

        if (screen == "zones") {
            showZoneTab(currentZoneTab)
        } else {
            tuyaController?.stop()
            g2LightingLines?.stop()
        }
    }

    private fun showZoneTab(tab: String) {
        if (tab != "tuya") tuyaController?.stop()
        if (tab != "g2") g2LightingLines?.stop()
        resetG1HistoryObservation()
        g1HistoryPanelRefs = null
        currentZoneTab = tab
        latestSnapshot = BridgeStore.loadSnapshot(this, local = localMonitor?.network != null) ?: latestSnapshot
        latestConfig = BridgeStore.loadConfigSnapshot(this) ?: latestConfig
        latestCommand = BridgeStore.loadCommandState(this) ?: latestCommand
        commandHistory = BridgeStore.loadCommandHistory(this).ifEmpty { commandHistory }
        updateTimedCommandFeed(latestCommand, commandHistory)
        g1PanelRefs = null
        g1SettingsCoordinator = null
        g2PanelRefs = null
        g2SettingsCoordinator = null
        g2LightingLineViews = null
        inlineCommandText = null
        zonesContent.removeAllViews()

        val darkControlTab = tab == "g1" || tab == "g2" || tab == "tuya" || tab == "temp"
        applyZonesScreenTheme(darkControlTab)
        updateTabSelection(tabG1, tab == "g1", darkControlTab)
        updateTabSelection(tabG2, tab == "g2", darkControlTab)
        updateTabSelection(tabTemp, tab == "temp", darkControlTab)
        updateTabSelection(tabTuya, tab == "tuya", darkControlTab)

        when (tab) {
            "g1" -> buildG1Zones()
            "g2" -> buildG2Zones()
            "temp" -> buildTempNodeZones()
            "tuya" -> {
                val controller = tuyaController ?: TuyaZoneController(
                    this, { localMonitor?.network }, ::cloudReady, ::renderTuyaZones,
                ).also { tuyaController = it }
                renderTuyaZones()
                controller.start()
            }
        }
    }

    private fun renderTuyaZones() {
        if (currentMainScreen != "zones" || currentZoneTab != "tuya" || isDestroyed) return
        val controller = tuyaController ?: return
        val snapshot = controller.snapshot
        val isLive = snapshot?.isLive() == true
        zonesContent.removeAllViews()
        val connection = g1InfoCard(if (isLive) requireNotNull(snapshot).route.label else "Зв’язок із Туя")
        connection.body.text = controller.message ?: when {
            !isLive -> "Очікуємо дані від Raspberry"
            snapshot?.readOnly == true -> "Тільки перегляд"
            snapshot?.devices.isNullOrEmpty() -> "Підключених пристроїв немає"
            else -> "Оновлено " + java.text.DateFormat.getTimeInstance().format(java.util.Date(requireNotNull(snapshot).updatedAtMs))
        }
        zonesContent.addView(connection.root)
        snapshot?.devices.orEmpty().forEach { device ->
            val card = g1InfoCard(device.name)
            val enabled = isLive && device.isLive() && !controller.working && snapshot?.readOnly == false
            val relay = device.relay
            val run = device.relayCycle
            val legacyCycle = device.cycles.firstOrNull { it.enabled }
            val cycleRunning = run?.active == true || legacyCycle != null
            val countdown = device.countdown ?: 0
            card.body.text = buildList {
                if (!device.isLive() || !isLive) add("Останні показання · пристрій недоступний")
                if (relay != null) add(if (relay) "Реле увімкнено" else "Реле вимкнено")
                device.temperatureC?.let { add(String.format("Температура · %.1f °C", it)) }
                device.humidityPct?.let { add(String.format("Вологість · %.1f %%", it)) }
                val metrics = listOfNotNull(
                    device.power?.let { String.format("%.1f Вт", it) },
                    device.voltage?.let { String.format("%.1f В", it) },
                    device.current?.let { String.format("%.0f мА", it) },
                )
                if (metrics.isNotEmpty()) add(metrics.joinToString("  ·  "))
                if (countdown > 0) add("Заданий відлік · $countdown с")
                if (device.updatedAtMs > 0) add("Дані на " + java.text.DateFormat.getTimeInstance().format(java.util.Date(device.updatedAtMs)))
            }.joinToString("\n")
            if (relay != null) {
                val relayActions = g1ActionRow()
                val manual = enabled && !cycleRunning && countdown == 0
                relayActions.addView(tuyaButton("Увімкнути", manual && !relay) {
                    controller.send(device, "relay_set", mapOf("on" to true))
                })
                relayActions.addView(tuyaButton("Вимкнути", manual && relay) {
                    controller.send(device, "relay_set", mapOf("on" to false))
                })
                card.root.addView(relayActions)
            }
            if (device.countdown != null && relay != null) {
                val row = g1ActionRow()
                row.addView(tuyaButton(if (countdown > 0) "Скасувати відлік" else "Зворотний відлік", enabled && !cycleRunning) {
                    if (countdown > 0) controller.send(device, "countdown_set", mapOf("seconds" to 0))
                    else TuyaDialogs.countdown(this, relay) { seconds ->
                        controller.send(device, "countdown_set", mapOf("seconds" to seconds))
                    }
                })
                card.root.addView(row)
            }
            if (legacyCycle != null) {
                val start = TuyaDialogs.clock(legacyCycle.startMinute)
                val end = TuyaDialogs.clock(legacyCycle.endMinute)
                val nextDay = if (legacyCycle.endMinute < legacyCycle.startMinute) " (+1 доба)" else ""
                card.root.addView(tuyaCycleLabel(
                    "Розклад у розетці · ${legacyCycle.onMinutes}/${legacyCycle.offMinutes} хв\n" +
                        "$start–$end$nextDay · ${TuyaDialogs.dayLabels(legacyCycle.days)}",
                ))
            }
            if (run?.active == true) {
                card.root.addView(tuyaCycleStatus(run, relay, isLive && device.isLive()))
            }
            if (device.canRunCycle) {
                val launch = if (run?.active == true) "Перезапустити цикл" else "Запустити цикл"
                card.root.addView(g1ActionRow().apply {
                    addView(tuyaButton(launch, enabled && countdown == 0 && run?.phase != "stopping") {
                        TuyaDialogs.relayCycle(this@MainActivity, run, legacyCycle ?: device.cycles.firstOrNull()) { params ->
                            controller.send(device, "cycle_run_start", params)
                        }
                    })
                })
            }
            if (cycleRunning) {
                val action = if (run?.active == true) "cycle_run_stop" else "cycle_stop"
                card.root.addView(g1ActionRow().apply {
                    addView(tuyaButton("Зупинити цикл", enabled && run?.phase != "stopping") {
                        controller.send(device, action, emptyMap())
                    })
                })
            }
            zonesContent.addView(card.root)
        }
    }

    private fun tuyaCycleLabel(value: String) = TextView(this).apply {
        setTextColor(homeSecondary)
        setPadding(dp(6), dp(6), dp(6), 0)
        text = value
    }

    private fun tuyaCycleStatus(run: TuyaRelayCycle, relay: Boolean?, live: Boolean): TextView {
        val schedule = if (run.quietStart != null && run.quietEnd != null) {
            "Вимкнено щодня ${TuyaDialogs.clock(run.quietStart)}–${TuyaDialogs.clock(run.quietEnd)}"
        } else "Цілодобово"
        val summary = "Цикл · ${run.onMinutes}/${run.offMinutes} хв\n$schedule"
        val view = tuyaCycleLabel(summary)
        val tick = object : Runnable {
            override fun run() {
                val remaining = run.nextAtMs?.minus(System.currentTimeMillis())
                val phase = when {
                    !live -> "Очікуємо зв’язок із розеткою"
                    run.phase == "starting" -> "Очікуємо запуск"
                    run.phase == "stopping" -> "Очікуємо вимкнення"
                    relay != run.expectedOn || remaining != null && remaining <= 0 -> "Очікуємо підтвердження перемикання"
                    run.phase == "quiet" -> "Перерва за годинами"
                    run.phase == "on" -> "Робота"
                    else -> "Пауза"
                }
                val seconds = remaining?.takeIf { it > 0 && live && relay == run.expectedOn }?.let { (it + 999) / 1000 }
                view.text = if (seconds == null) "$summary\n$phase" else {
                    val timer = String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60)
                    "$summary\n$phase · $timer"
                }
                if (seconds != null) view.postDelayed(this, 1000)
            }
        }
        view.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) { tick.run() }
            override fun onViewDetachedFromWindow(v: View) { v.removeCallbacks(tick) }
        })
        return view
    }

    private fun tuyaButton(label: String, available: Boolean, onClick: () -> Unit): TextView =
        g1CommandButton(label, homePrimary, 1f, onClick).apply {
            isEnabled = available
            alpha = if (available) 1f else 0.50f
        }

    private fun buildG1Zones() {
        val settingsCoordinator = G1SettingsPanelCoordinator(this, ::dispatchSettingsUpdate)
        g1SettingsCoordinator = settingsCoordinator

        val zone1 = g1ZoneStatusCard("Зона 1", expanded = true)

        zone1.root.addView(ComposeView(this).apply {
            layoutParams = LinearLayout.LayoutParams(match(), wrap()).apply { topMargin = dp(12) }
            setContent {
                G1PhysicalControls(
                    controlTarget = "g1.zone1",
                    commandFeed = timedCommandFeedState.value,
                    stepDurationSec = { liveG1Duration { it.general.moveSec } },
                    fullDurationSec = { liveG1Duration { it.general.fullTravelSec } },
                    tightenDurationSec = { liveG1Duration { it.general.extraCloseSec } },
                    onOpen = { dispatchCommand("g1.zone1", "step_open", "Відкрити Z1") },
                    onClose = { dispatchCommand("g1.zone1", "step_close", "Закрити Z1") },
                    onFullOpen = { dispatchCommand("g1.zone1", "full_open", "Відкрити Z1 повністю") },
                    onFullClose = { dispatchCommand("g1.zone1", "full_close", "Закрити Z1 повністю") },
                    onTighten = { dispatchCommand("g1.zone1", "extra_close", "Зробити дотяжку Z1") },
                    onStop = { dispatchCommand("g1", "stop", "Зупинити G1") },
                    sideDrawerForExtraActions = true,
                )
            }
        })
        zone1.root.addView(
            darkSettingsAccordion(
                "Налаштування Зони 1",
                settingsCoordinator.buildZonePanel(1),
            ),
        )

        val zone2 = g1ZoneStatusCard("Зона 2", expanded = true)
        zone2.root.addView(ComposeView(this).apply {
            layoutParams = LinearLayout.LayoutParams(match(), wrap()).apply { topMargin = dp(12) }
            setContent {
                G1PhysicalControls(
                    controlTarget = "g1.zone2",
                    commandFeed = timedCommandFeedState.value,
                    stepDurationSec = { liveG1Duration { it.general.moveSec } },
                    fullDurationSec = { liveG1Duration { it.general.fullTravelSec } },
                    tightenDurationSec = { liveG1Duration { it.general.extraCloseSec } },
                    onOpen = { dispatchCommand("g1.zone2", "step_open", "Відкрити Z2") },
                    onClose = { dispatchCommand("g1.zone2", "step_close", "Закрити Z2") },
                    onFullOpen = { dispatchCommand("g1.zone2", "full_open", "Відкрити Z2 повністю") },
                    onFullClose = { dispatchCommand("g1.zone2", "full_close", "Закрити Z2 повністю") },
                    onTighten = { dispatchCommand("g1.zone2", "extra_close", "Зробити дотяжку Z2") },
                    onStop = { dispatchCommand("g1", "stop", "Зупинити G1") },
                    sideDrawerForExtraActions = true,
                )
            }
        })
        zone2.root.addView(
            darkSettingsAccordion(
                "Налаштування Зони 2",
                settingsCoordinator.buildZonePanel(2),
            ),
        )

        val shade = g1ShadeCard()
        val controller = g1ControllerCard()
        g1PanelRefs = G1PanelRefs(zone1, zone2, shade.body, controller.body)

        zonesContent.addView(zone1.root)
        zonesContent.addView(zone2.root)
        zonesContent.addView(
            darkSettingsAccordion(
                "Загальні параметри",
                settingsCoordinator.buildGeneralPanel(),
            ),
        )
        zonesContent.addView(
            darkSettingsAccordion(
                "Графік температур G1",
                buildG1HistoryPanel(),
                stateKey = "g1.temperature.history",
            ),
        )
        zonesContent.addView(climateHistoryCard(g2 = false))
        zonesContent.addView(g1CommandProgressCard())
        zonesContent.addView(shade.root)
        zonesContent.addView(controller.root)
        settingsCoordinator.updateSnapshot(latestG1Settings)
        settingsCoordinator.updateCommandFeed(latestCommand, commandHistory)
        renderG1Panel()
        startG1HistoryObservation()
    }

    private fun buildG1HistoryPanel(): View {
        val status = TextView(this).apply {
            text = "Завантаження історії…"
            setTextColor(homeSecondary)
            textSize = 12f
        }
        val chart = G1HistoryChartView(this).apply {
            layoutParams = LinearLayout.LayoutParams(match(), dp(220)).apply {
                topMargin = dp(12)
            }
        }
        val rangeButtons = linkedMapOf<G1HistoryRange, TextView>()
        fun selectRange(range: G1HistoryRange) {
            if (selectedG1HistoryRange == range) return
            selectedG1HistoryRange = range
            updateG1HistoryRangeButtons()
            status.text = "Завантаження історії…"
            chart.setHistory(emptyList(), range)
            restartG1HistoryObservation()
        }
        fun rangeButton(label: String) = TextView(this).apply {
            text = label
            gravity = Gravity.CENTER
            textSize = 13f
            setTypeface(Typeface.DEFAULT_BOLD)
            layoutParams = LinearLayout.LayoutParams(0, match(), 1f).apply {
                marginStart = dp(3)
                marginEnd = dp(3)
            }
        }
        fun rangeRow(vararg periods: G1HistoryRange) = LinearLayout(this).apply {
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(match(), dp(44)).apply { topMargin = dp(6) }
            for (period in periods) {
                val button = rangeButton(period.label).apply { setOnClickListener { selectRange(period) } }
                rangeButtons[period] = button
                addView(button)
            }
        }
        val shortRanges = rangeRow(
            G1HistoryRange.TenMinutes, G1HistoryRange.ThirtyMinutes, G1HistoryRange.Hour, G1HistoryRange.SixHours,
        )
        val archiveButton = rangeButton("Архів ▾").apply {
            setOnClickListener { showClimateArchive(this, selectedG1HistoryRange, ::selectRange) }
        }
        val dayAndArchive = rangeRow(G1HistoryRange.Day).apply { addView(archiveButton) }

        val legend = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(match(), wrap()).apply {
                topMargin = dp(10)
            }
            addView(historyLegendItem("Зона 1", Color.parseColor("#E38A42")))
            addView(historyLegendItem("Зона 2", Color.parseColor("#55D6FF")))
        }

        g1HistoryPanelRefs = G1HistoryPanelRefs(
            status = status,
            chart = chart,
            rangeButtons = rangeButtons,
            archiveButton = archiveButton,
        )
        updateG1HistoryRangeButtons()

        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(homeElevated, 16f, Color.parseColor("#343B36"), 1)
            setPadding(dp(12), dp(12), dp(12), dp(12))
            layoutParams = LinearLayout.LayoutParams(match(), wrap()).apply {
                topMargin = dp(8)
            }
            addView(status)
            addView(shortRanges)
            addView(dayAndArchive)
            addView(legend)
            addView(chart)
        }
    }

    private fun historyLegendItem(label: String, color: Int): View =
        LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, wrap(), 1f)
            addView(View(this@MainActivity).apply {
                background = rounded(color, 4f, color, 0)
                layoutParams = LinearLayout.LayoutParams(dp(18), dp(4)).apply {
                    rightMargin = dp(7)
                }
            })
            addView(TextView(this@MainActivity).apply {
                text = label
                setTextColor(homeText)
                textSize = 12f
            })
        }

    private fun updateG1HistoryRangeButtons() {
        val refs = g1HistoryPanelRefs ?: return
        fun paint(button: TextView, selected: Boolean) {
            button.isSelected = selected
            button.setTextColor(if (selected) homeText else homeSecondary)
            button.background = if (selected) {
                rounded(homePrimary, 14f, homePrimary, 0)
            } else {
                rounded(homeSurface, 14f, Color.parseColor("#343B36"), 1)
            }
        }
        refs.rangeButtons.forEach { (range, button) -> paint(button, range == selectedG1HistoryRange) }
        paint(refs.archiveButton, selectedG1HistoryRange in climateArchiveRanges)
    }

    private fun restartG1HistoryObservation() {
        resetG1HistoryObservation()
        startG1HistoryObservation()
    }

    private fun resetG1HistoryObservation() {
        firebaseG1HistorySubscription?.close()
        firebaseG1HistorySubscription = null
        localHistoryLoadedAt = 0
        localHistoryRequest++
    }

    private fun startG1HistoryObservation() {
        if (currentZoneTab != "g1" || g1HistoryPanelRefs == null) return
        val local = localMonitor?.network
        if (local != null) {
            if (System.currentTimeMillis() - localHistoryLoadedAt >= g1HistoryPollInterval()) {
                loadLocalHistory(local)
            }
            return
        }
        if (firebaseG1HistorySubscription != null) return
        if (!FirebaseRuntime.isConfigured(this)) {
            g1HistoryPanelRefs?.status?.text = "Firebase не налаштовано"
            return
        }
        val requestedRange = selectedG1HistoryRange
        firebaseG1HistorySubscription = FirebaseG1HistoryRepository.observe(
            context = this,
            range = requestedRange,
            onPoints = { points ->
                container.post {
                    if (localMonitor?.network != null || currentZoneTab != "g1" || selectedG1HistoryRange != requestedRange) {
                        return@post
                    }
                    renderG1History(points, requestedRange)
                }
            },
            onError = { error ->
                container.post {
                    if (localMonitor?.network == null && selectedG1HistoryRange == requestedRange) {
                        g1HistoryPanelRefs?.status?.text =
                            error.message?.let { "Не вдалося завантажити: $it" }
                                ?: "Не вдалося завантажити історію"
                    }
                }
            },
        )
        if (firebaseG1HistorySubscription == null) {
            g1HistoryPanelRefs?.status?.text = "Firebase не налаштовано"
        }
    }

    private fun loadLocalHistory(network: android.net.Network) {
        localHistoryLoadedAt = System.currentTimeMillis()
        val request = ++localHistoryRequest
        val range = selectedG1HistoryRange
        Thread {
            val result = runCatching { LocalClimateApi.history(applicationContext, network, range) }
            container.post {
                if (request != localHistoryRequest || localMonitor?.network != network ||
                    currentZoneTab != "g1" || selectedG1HistoryRange != range
                ) return@post
                result.onSuccess { renderG1History(it, range) }.onFailure {
                    g1HistoryPanelRefs?.status?.text = "Не вдалося оновити локальну історію"
                    localHistoryLoadedAt = System.currentTimeMillis() - g1HistoryPollInterval() + 20_000L
                }
            }
        }.start()
    }

    private fun g1HistoryPollInterval() = if (selectedG1HistoryRange.usesMinuteSamples) 30_000L else 300_000L

    private fun renderG1History(points: List<G1HistoryPoint>, range: G1HistoryRange) {
        val refs = g1HistoryPanelRefs ?: return
        val now = System.currentTimeMillis()
        val window = HistoryWindow(now - range.durationMs, now)
        val stepMs = range.chartStepMinutes * 60_000L
        val chartPoints = if (range.chartStepMinutes > 1) summarizeClimateHistory(points, window, stepMs) else points
        refs.chart.setHistory(chartPoints, range, window, stepMs)
        val caption = "${range.label} · крок ${range.chartStepLabel}"
        refs.status.text = if (chartPoints.isEmpty()) "$caption · За вибраний період даних ще немає" else {
            val lastTime = SimpleDateFormat("dd.MM HH:mm", Locale("uk", "UA")).apply {
                timeZone = java.util.TimeZone.getTimeZone("Europe/Kyiv")
            }.format(Date(points.last().timestampMs))
            "$caption · Точок: ${chartPoints.size} · Остання: $lastTime"
        }
    }

    private fun g1ZoneStatusCard(title: String, expanded: Boolean, sensorLabel: String? = null): G1ZoneCardRefs {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(homeSurface, 20f, homeElevated, 1)
            elevation = dp(if (expanded) 3 else 1).toFloat()
            setPadding(dp(12), dp(12), dp(12), dp(12))
            layoutParams = LinearLayout.LayoutParams(match(), wrap()).apply { topMargin = dp(8) }
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(match(), wrap())
        }
        header.addView(TextView(this).apply {
            text = title
            setTextColor(homeText)
            textSize = if (expanded) 18f else 16f
            setTypeface(Typeface.DEFAULT_BOLD)
            layoutParams = LinearLayout.LayoutParams(0, wrap(), 1f)
        })
        val modeChip = TextView(this).apply {
            gravity = Gravity.CENTER
            setTextColor(homePrimary)
            textSize = 10f
            setTypeface(Typeface.DEFAULT_BOLD)
            background = rounded(homeElevated, 14f, homePrimary, 1)
            setPadding(dp(9), dp(5), dp(9), dp(5))
        }
        header.addView(modeChip)
        root.addView(header)

        val status = TextView(this).apply {
            setTextColor(homeSecondary)
            textSize = 11f
            layoutParams = LinearLayout.LayoutParams(match(), wrap()).apply { topMargin = dp(4) }
        }
        root.addView(status)

        sensorLabel?.let { name ->
            root.addView(TextView(this).apply {
                text = name
                textSize = 14f
                setTextColor(homeText)
                setTypeface(Typeface.DEFAULT_BOLD)
                layoutParams = LinearLayout.LayoutParams(match(), wrap()).apply { topMargin = dp(9) }
            })
        }

        val metrics = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(match(), wrap()).apply { topMargin = dp(10) }
        }
        val temperature = g1MetricTile("ТЕМП.", G1MetricIconKind.Thermometer)
        val humidity = g1MetricTile("ВОЛОГ.", G1MetricIconKind.Droplet)
        val lastAction = g1MetricTile(
            "ОСТАННЯ ДІЯ",
            G1MetricIconKind.Status,
            longValue = true,
        )
        val level = g1MetricTile("РІВЕНЬ ЛЮКА", G1MetricIconKind.Thermometer)
        metrics.addView(temperature.root)
        metrics.addView(humidity.root)
        metrics.addView(lastAction.root)
        metrics.addView(level.root)
        root.addView(metrics)

        return G1ZoneCardRefs(
            root = root,
            modeChip = modeChip,
            status = status,
            temperature = temperature.value,
            humidity = humidity.value,
            lastAction = lastAction.value,
            level = level.value,
        )
    }

    private fun g1MetricTile(
        label: String,
        iconKind: G1MetricIconKind,
        longValue: Boolean = false,
    ): G1MetricTileRefs {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = rounded(homeElevated, 12f, homeElevated, 1)
            setPadding(dp(4), dp(8), dp(4), dp(7))
            layoutParams = LinearLayout.LayoutParams(0, wrap(), 1f).apply {
                leftMargin = dp(3)
                rightMargin = dp(3)
            }
        }
        val valueRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(match(), wrap())
        }
        val icon = G1MetricIconView(this, iconKind).apply {
            layoutParams = LinearLayout.LayoutParams(dp(16), dp(16)).apply {
                rightMargin = dp(3)
            }
        }
        val value = TextView(this).apply {
            gravity = Gravity.CENTER
            setTextColor(homeText)
            textSize = if (longValue) 10f else 13f
            setTypeface(Typeface.DEFAULT_BOLD)
            maxLines = if (longValue) 3 else 1
        }
        valueRow.addView(icon)
        valueRow.addView(value)
        root.addView(valueRow)
        root.addView(TextView(this).apply {
            text = label
            gravity = Gravity.CENTER
            setTextColor(homeSecondary)
            textSize = 9f
            letterSpacing = 0.06f
            layoutParams = LinearLayout.LayoutParams(match(), wrap()).apply { topMargin = dp(2) }
        })
        return G1MetricTileRefs(root, value, icon)
    }

    private fun g1CollapsedHeader(title: String, nested: Boolean = false): View =
        LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = rounded(
                if (nested) homeElevated else homeSurface,
                16f,
                if (nested) homePrimary else homeElevated,
                1,
            )
            setPadding(dp(13), dp(13), dp(13), dp(13))
            layoutParams = LinearLayout.LayoutParams(match(), wrap()).apply { topMargin = dp(8) }
            addView(TextView(this@MainActivity).apply {
                text = title
                setTextColor(homeText)
                textSize = 15f
                setTypeface(Typeface.DEFAULT_BOLD)
                layoutParams = LinearLayout.LayoutParams(0, wrap(), 1f)
            })
            addView(TextView(this@MainActivity).apply {
                text = "›"
                setTextColor(homeAccent)
                textSize = 20f
                gravity = Gravity.CENTER
            })
        }

    private fun g1CommandProgressCard(): View =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(homeSurface, 18f, homeElevated, 1)
            setPadding(dp(12), dp(11), dp(12), dp(12))
            layoutParams = LinearLayout.LayoutParams(match(), wrap()).apply { topMargin = dp(8) }
            addView(TextView(this@MainActivity).apply {
                text = "ПРОГРЕС КОМАНДИ"
                setTextColor(homeSecondary)
                textSize = 10f
                setTypeface(Typeface.DEFAULT_BOLD)
                letterSpacing = 0.10f
            })
            inlineCommandText = TextView(this@MainActivity).apply {
                text = formatCompactCommandState(latestCommand)
                setTextColor(homeText)
                textSize = 11f
                setLineSpacing(dpF(2), 1f)
                background = rounded(homeElevated, 14f, homePrimary, 1)
                setPadding(dp(12), dp(9), dp(12), dp(9))
                layoutParams = LinearLayout.LayoutParams(match(), wrap()).apply { topMargin = dp(6) }
            }
            addView(inlineCommandText)
        }

    private fun g1ShadeCard(): G1InfoCardRefs {
        val refs = g1InfoCard("Штора G1")
        refs.root.addView(ComposeView(this).apply {
            layoutParams = LinearLayout.LayoutParams(match(), wrap()).apply { topMargin = dp(8) }
            setContent {
                G1ShadePhysicalControls(
                    commandFeed = timedCommandFeedState.value,
                    durationSec = { liveG1Duration { it.general.serviceMotorSec } },
                    onOpen = { dispatchCommand("g1.aux", "aux_open", "Відкрити штору G1") },
                    onClose = { dispatchCommand("g1.aux", "aux_close", "Закрити штору G1") },
                    onStop = { dispatchCommand("g1.aux", "aux_stop", "Зупинити штору G1") },
                )
            }
        })
        return refs
    }

    private fun g2SettingsAccordion(config: Greenhouse2ConfigModel): View {
        val panel = buildG2ConfigPanel(config) { params ->
            dispatchCommand("g2", "update_config", "Застосувати параметри G2", extraParams = params)
        }
        return darkSettingsAccordion("Налаштування G2", panel)
    }

    private fun darkSettingsAccordion(
        title: String,
        panel: View,
        stateKey: String? = null,
    ): View {
        val initiallyExpanded = stateKey != null && stateKey in expandedSettingsAccordions
        panel.visibility = if (initiallyExpanded) View.VISIBLE else View.GONE
        val arrow = TextView(this).apply {
            text = if (initiallyExpanded) "⌄" else "›"
            setTextColor(homeAccent)
            textSize = 20f
            gravity = Gravity.CENTER
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = rounded(homeElevated, 16f, homePrimary, 1)
            setPadding(dp(13), dp(13), dp(13), dp(13))
            layoutParams = LinearLayout.LayoutParams(match(), wrap()).apply { topMargin = dp(8) }
            addView(TextView(this@MainActivity).apply {
                text = title
                setTextColor(homeText)
                textSize = 15f
                setTypeface(Typeface.DEFAULT_BOLD)
                layoutParams = LinearLayout.LayoutParams(0, wrap(), 1f)
            })
            addView(arrow)
            setOnClickListener {
                val expanded = panel.visibility != View.VISIBLE
                panel.visibility = if (expanded) View.VISIBLE else View.GONE
                arrow.text = if (expanded) "⌄" else "›"
                stateKey?.let { key ->
                    if (expanded) expandedSettingsAccordions += key
                    else expandedSettingsAccordions -= key
                }
            }
        }
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(match(), wrap())
            addView(header)
            addView(panel)
        }
    }

    private fun g2ControllerCard(snapshot: Greenhouse2Snapshot?): G1InfoCardRefs {
        val refs = g1InfoCard("G2 / Контролер")
        refs.body.text = buildString {
            appendLine("Режим: ${prettyMode(snapshot?.mode)}")
            appendLine("Стан: ${prettyState(snapshot?.state)}")
            appendLine("Остання дія: ${snapshot?.lastAction?.takeIf { it.isNotBlank() } ?: "—"}")
            appendLine("Маршрутизатор: ${prettyRouter(snapshot?.routerStatus)}")
            append("URL: ${snapshot?.routerUrl ?: "—"}")
        }
        refs.root.addView(ComposeView(this).apply {
            layoutParams = LinearLayout.LayoutParams(match(), wrap()).apply { topMargin = dp(8) }
            setContent {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    PhysicalModeToggle(
                        isManual = g2ModeIsManualState.value,
                        onModeChange = { manual ->
                            g2ModeIsManualState.value = manual
                            if (manual) {
                                dispatchCommand(
                                    "g2",
                                    "set_mode",
                                    "Перемкнути G2 у ручний режим",
                                    mode = "manual",
                                )
                            } else {
                                dispatchCommand(
                                    "g2",
                                    "set_mode",
                                    "Перемкнути G2 в авто",
                                    mode = "auto",
                                )
                            }
                        },
                    )
                }
            }
        })

        val stopAction = g1ActionRow()
        stopAction.addView(
            g1CommandButton("Стоп", homeError, 1f) {
                dispatchCommand("g2", "stop", "Зупинити G2")
            },
        )
        refs.root.addView(stopAction)

        val secondaryActions = g1ActionRow()
        secondaryActions.addView(
            g1CommandButton("Оновити статус", homeAccent, 1f) {
                refreshLiveState(allowBootstrap = true)
            },
        )
        refs.root.addView(secondaryActions)
        return refs
    }

    private fun g1ControllerCard(): G1InfoCardRefs {
        val refs = g1InfoCard("G1 / Контролер")
        refs.root.addView(ComposeView(this).apply {
            layoutParams = LinearLayout.LayoutParams(match(), wrap()).apply { topMargin = dp(8) }
            setContent {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    PhysicalModeToggle(
                        isManual = g1ModeIsManualState.value,
                        onModeChange = { manual ->
                            g1ModeIsManualState.value = manual
                            if (manual) {
                                dispatchCommand(
                                    "g1",
                                    "set_mode",
                                    "Перемкнути G1 у ручний режим",
                                    mode = "manual",
                                )
                            } else {
                                dispatchCommand(
                                    "g1",
                                    "set_mode",
                                    "Перемкнути G1 в авто",
                                    mode = "auto",
                                )
                            }
                        },
                    )
                }
            }
        })

        val stopAction = g1ActionRow()
        stopAction.addView(
            g1CommandButton("Стоп", homeError, 1f) {
                dispatchCommand("g1", "stop", "Зупинити G1")
            },
        )
        refs.root.addView(stopAction)

        val secondaryActions = g1ActionRow()
        secondaryActions.addView(
            g1CommandButton("Скинути тривогу", homePrimary, 1f) {
                dispatchCommand("g1", "reset_alarm", "Скинути тривогу G1")
            },
        )
        refs.root.addView(secondaryActions)
        return refs
    }

    private fun g1InfoCard(title: String): G1InfoCardRefs {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(homeSurface, 18f, homeElevated, 1)
            setPadding(dp(12), dp(12), dp(12), dp(12))
            layoutParams = LinearLayout.LayoutParams(match(), wrap()).apply { topMargin = dp(8) }
        }
        root.addView(TextView(this).apply {
            text = title
            setTextColor(homeText)
            textSize = 16f
            setTypeface(Typeface.DEFAULT_BOLD)
        })
        val body = TextView(this).apply {
            setTextColor(homeSecondary)
            textSize = 11.5f
            setLineSpacing(dpF(2), 1f)
            background = rounded(homeElevated, 14f, homeElevated, 1)
            setPadding(dp(11), dp(9), dp(11), dp(9))
            layoutParams = LinearLayout.LayoutParams(match(), wrap()).apply { topMargin = dp(8) }
        }
        root.addView(body)
        return G1InfoCardRefs(root, body)
    }

    private fun g1ActionRow(): LinearLayout =
        LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(match(), wrap()).apply { topMargin = dp(8) }
        }

    private fun g1CommandButton(
        label: String,
        accent: Int,
        weight: Float,
        onClick: () -> Unit,
    ): TextView =
        TextView(this).apply {
            text = label
            gravity = Gravity.CENTER
            setTextColor(lightButtonText(accent))
            textSize = 13f
            setTypeface(Typeface.DEFAULT_BOLD)
            maxLines = 2
            background = g1ReliefButtonBackground(accent)
            elevation = dp(7).toFloat()
            layoutParams = LinearLayout.LayoutParams(0, dp(46), weight).apply {
                leftMargin = dp(3)
                rightMargin = dp(3)
            }
            setOnClickListener { onClick() }
        }

    private fun g1ReliefButtonBackground(accent: Int): StateListDrawable =
        StateListDrawable().apply {
            addState(
                intArrayOf(android.R.attr.state_pressed),
                GradientDrawable(
                    GradientDrawable.Orientation.TOP_BOTTOM,
                    intArrayOf(
                        Color.parseColor("#242A25"),
                        Color.parseColor("#1B201C"),
                        Color.parseColor("#101411"),
                    ),
                ).apply {
                    cornerRadius = dpF(14)
                    setStroke(dp(1), accent)
                },
            )
            addState(
                intArrayOf(),
                GradientDrawable(
                    GradientDrawable.Orientation.TOP_BOTTOM,
                    intArrayOf(
                        Color.parseColor("#394239"),
                        Color.parseColor("#252A26"),
                        Color.parseColor("#171C18"),
                    ),
                ).apply {
                    cornerRadius = dpF(14)
                    setStroke(dp(1), accent)
                },
            )
        }

    private fun renderG1Panel() {
        val refs = g1PanelRefs ?: return
        val snapshot = latestSnapshot?.snapshot?.greenhouse1
        when (snapshot?.mode?.trim()?.lowercase(Locale.ROOT)) {
            "manual", "ручний" -> g1ModeIsManualState.value = true
            "auto", "авто" -> g1ModeIsManualState.value = false
        }
        updateG1ZoneCard(refs.zone1, snapshot?.zone1, snapshot?.mode)
        updateG1ZoneCard(refs.zone2, snapshot?.zone2, snapshot?.mode)
        refs.shadeBody.text = buildString {
            appendLine("Стан штори: ${prettyState(snapshot?.shadeState)}")
            append(latestSnapshot?.updatedAtMs?.let(::formatUpdated) ?: "Оновлень ще не було")
        }
        refs.controllerBody.text = buildString {
            appendLine("Режим: ${prettyMode(snapshot?.mode)}")
            appendLine("Тривога: ${prettyAlarm(snapshot?.alarm)}")
            appendLine("Вода: ${snapshot?.water?.takeIf { it.isNotBlank() } ?: "—"}")
            appendLine("Маршрутизатор: ${prettyRouter(snapshot?.routerStatus)}")
            append("URL: ${snapshot?.routerUrl ?: "—"}")
        }
        g1SettingsCoordinator?.updateSnapshot(latestG1Settings)
        g1SettingsCoordinator?.updateCommandFeed(latestCommand, commandHistory)
    }

    private fun modeBadgeColor(mode: String?): Int = when (mode?.trim()?.lowercase(Locale.ROOT)) {
        "manual", "ручний" -> homeError
        "auto", "авто" -> homeSuccess
        else -> homeSecondary
    }

    private fun updateG1ZoneCard(
        refs: G1ZoneCardRefs,
        zone: ZoneSnapshot?,
        mode: String?,
    ) {
        val modeLabel = prettyMode(mode)
        val stateLabel = prettyState(zone?.state)
        applyHomeChipStyle(refs.modeChip, modeLabel, modeBadgeColor(mode))
        refs.status.text = "Стан: $stateLabel"
        refs.temperature.text = formatMetricC(zone?.temp)
        refs.humidity.text = formatPercent(zone?.humidity)
        refs.lastAction.text = zone?.lastAction?.takeIf { it.isNotBlank() } ?: "—"
        refs.level.text = formatMetricC(zone?.level)
    }

    private fun refreshVisibleZoneContent() {
        if (currentZoneTab == "tuya") return
        if (currentZoneTab == "g1" && g1PanelRefs != null) {
            renderG1Panel()
        } else if (currentZoneTab == "g2" && g2PanelRefs != null) {
            renderG2Panel()
        } else {
            showZoneTab(currentZoneTab)
        }
    }

    private fun liveG1Duration(select: (G1SettingsSnapshot) -> Double): Double? =
        latestG1Settings
            ?.takeIf { it.isUsable() }
            ?.let(select)
            ?.takeIf { it.isFinite() && it > 0.0 }

    private fun liveG2Duration(select: (G2SettingsSnapshot) -> Double): Double? =
        latestG2Settings
            ?.takeIf { it.isUsable() }
            ?.let(select)
            ?.takeIf { it.isFinite() && it > 0.0 }

    private fun updateTimedCommandFeed(
        latest: BridgeCommandState?,
        history: List<BridgeCommandState>,
    ) {
        val unique = linkedMapOf<String, BridgeCommandState>()
        buildList {
            latest?.let(::add)
            addAll(history)
        }.sortedByDescending { it.updatedAtMs }.forEach { state ->
            val key = state.cmdId ?: "${state.target}:${state.action}:${state.updatedAtMs}"
            if (key !in unique) unique[key] = state
        }
        timedCommandFeedState.value = unique.values.toList()
    }

    private fun buildG2Zones() {
        val snapshot = latestSnapshot?.snapshot?.greenhouse2
        val settingsCoordinator = G2SettingsPanelCoordinator(this, ::dispatchSettingsUpdate)
        g2SettingsCoordinator = settingsCoordinator

        when (snapshot?.mode?.trim()?.lowercase(Locale.ROOT)) {
            "manual", "ручний" -> g2ModeIsManualState.value = true
            "auto", "авто" -> g2ModeIsManualState.value = false
        }

        val hatch = g1ZoneStatusCard("G2 / Люки", expanded = true, sensorLabel = "Розсадник · автоматика люків")
        val modeLabel = prettyMode(snapshot?.mode)
        val stateLabel = prettyState(snapshot?.state)
        applyHomeChipStyle(hatch.modeChip, modeLabel, modeBadgeColor(snapshot?.mode))
        hatch.status.text = "Стан: $stateLabel"
        hatch.temperature.text = formatMetricC(snapshot?.seedlingTemp)
        hatch.humidity.text = formatPercent(snapshot?.seedlingHumidity)
        hatch.lastAction.text = snapshot?.lastAction?.takeIf { it.isNotBlank() } ?: "—"
        hatch.level.text = formatMetricC(snapshot?.level)

        hatch.root.addView(ComposeView(this).apply {
            layoutParams = LinearLayout.LayoutParams(match(), wrap()).apply { topMargin = dp(12) }
            setContent {
                G1PhysicalControls(
                    controlTarget = "g2",
                    commandFeed = timedCommandFeedState.value,
                    stepDurationSec = { liveG2Duration { it.general.moveSec } },
                    // G2 firmware uses a fixed 120 s full-travel constant that is not
                    // exposed by the confirmed live settings contract.
                    fullDurationSec = { null },
                    tightenDurationSec = { liveG2Duration { it.general.extraCloseSec } },
                    onOpen = { dispatchCommand("g2", "step_open", "Відкрити G2") },
                    onClose = { dispatchCommand("g2", "step_close", "Закрити G2") },
                    onFullOpen = { dispatchCommand("g2", "full_open", "Відкрити G2 повністю") },
                    onFullClose = { dispatchCommand("g2", "full_close", "Закрити G2 повністю") },
                    onTighten = { dispatchCommand("g2", "extra_close", "Зробити дотяжку G2") },
                    onStop = { dispatchCommand("g2", "stop", "Зупинити G2") },
                    sideDrawerForExtraActions = true,
                )
            }
        })
        hatch.root.addView(
            darkSettingsAccordion(
                "Налаштування G2",
                settingsCoordinator.buildZonePanel(),
                stateKey = "g2.zone.settings",
            ),
        )
        hatch.root.addView(
            darkSettingsAccordion(
                "Загальні параметри",
                settingsCoordinator.buildGeneralPanel(),
                stateKey = "g2.general.settings",
            ),
        )

        val controller = g2ControllerCard(snapshot)
        val fridge = g1InfoCard("Холодильник")
        fridge.body.text = g2FridgeReadings(snapshot)
        g2PanelRefs = G2PanelRefs(hatch, controller.body, fridge.body)
        zonesContent.addView(hatch.root)
        zonesContent.addView(fridge.root)
        zonesContent.addView(climateHistoryCard(g2 = true))
        val lighting = g1InfoCard("Освітлення")
        val line1 = lightingLineButton(1, "тариф 4.2")
        val line2 = lightingLineButton(2, "тариф 15")
        g2LightingLineViews = G2LightingLineViews(lighting.body, line1, line2)
        lighting.root.addView(g1ActionRow().apply {
            layoutDirection = View.LAYOUT_DIRECTION_LTR
            addView(line1)
            addView(line2)
        })
        val openLighting = {
            startActivity(Intent(this, G2LightingPreviewActivity::class.java))
        }
        lighting.root.setOnClickListener { openLighting() }
        lighting.root.addView(g1ActionRow().apply {
            addView(g1CommandButton("Відкрити освітлення G2", homeAccent, 1f, openLighting))
        })
        zonesContent.addView(lighting.root)
        val lines = g2LightingLines ?: G2LightingLineController(this, ::renderLightingLines).also {
            g2LightingLines = it
        }
        renderLightingLines()
        lines.start()
        val ventilation = g1InfoCard("Вентиляція")
        ventilation.body.text = "Робота й пауза · ручне керування"
        ventilation.root.addView(g1ActionRow().apply {
            addView(g1CommandButton("Відкрити вентиляцію G2", homeAccent, 1f) {
                startActivity(Intent(this@MainActivity, G2VentilationActivity::class.java))
            })
        })
        zonesContent.addView(ventilation.root)
        val heating = g1InfoCard("Підігрів холодильника")
        heating.body.text = "Робота й пауза · ручне керування"
        heating.root.addView(g1ActionRow().apply {
            addView(g1CommandButton("Відкрити підігрів", homeAccent, 1f) {
                startActivity(Intent(this@MainActivity, G2VentilationActivity::class.java)
                    .putExtra(G2VentilationActivity.EXTRA_HEATING, true))
            })
        })
        zonesContent.addView(heating.root)
        zonesContent.addView(g1CommandProgressCard())
        zonesContent.addView(controller.root)
        settingsCoordinator.updateSnapshot(latestG2Settings)
        settingsCoordinator.updateCommandFeed(latestCommand, commandHistory)
    }

    private fun climateHistoryCard(g2: Boolean): View {
        val history = g1InfoCard("Графіки")
        history.body.text = if (g2) "Температура і вологість · Розсадник і Холодильник"
            else "Температура і вологість · Зона 1 і Зона 2"
        history.root.addView(g1ActionRow().apply {
            addView(g1CommandButton("Відкрити графіки ${if (g2) "G2" else "G1"}", homeAccent, 1f) {
                startActivity(Intent(this@MainActivity, ClimateHistoryActivity::class.java)
                    .putExtra(ClimateHistoryActivity.EXTRA_G1, !g2))
            })
        })
        return history.root
    }

    private fun lightingLineButton(line: Int, tariff: String): TextView =
        g1CommandButton("Лінія $line", homeAccent, 1f) { confirmLightingLine(line) }.apply {
            val title = "Лінія $line"
            text = SpannableStringBuilder("$title\n$tariff").apply {
                val start = title.length + 1
                setSpan(RelativeSizeSpan(.78f), start, length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
                setSpan(StyleSpan(Typeface.NORMAL), start, length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            contentDescription = "$title, $tariff"
            isFocusable = true
        }

    private fun confirmLightingLine(line: Int) {
        val controller = g2LightingLines ?: return
        val status = controller.status ?: return
        if (!controller.canSelect(line)) return
        AlertDialog.Builder(this)
            .setTitle("Перемкнути на лінію $line?")
            .setMessage(if (line == 1) "Тариф 4.2" else "Тариф 15")
            .setNegativeButton("Скасувати", null)
            .setPositiveButton("Підтвердити") { _, _ -> controller.confirm(line, status.revision) }
            .show()
    }

    private fun renderLightingLines() {
        val views = g2LightingLineViews ?: return
        val controller = g2LightingLines ?: return
        val status = controller.status
        views.status.text = controller.message ?: when {
            controller.firstReadPending -> "Зчитуємо вибрану лінію…"
            status?.online != true -> "ESP32 недоступна"
            !status.supportsLineSelection -> "Потрібне оновлення ESP32"
            status.selector in 1..2 -> "Вибрано лінію ${status.selector}"
            else -> "Лінію живлення не вибрано"
        }
        listOf(views.left, views.right).forEachIndexed { index, button ->
            val line = index + 1
            val selected = status?.online == true && status.selector == line
            if (button.isSelected != selected) {
                val accent = if (selected) homePrimary else homeAccent
                button.background = g1ReliefButtonBackground(accent)
                button.setTextColor(lightButtonText(accent))
                button.isSelected = selected
            }
            button.isEnabled = controller.canSelect(line)
            button.alpha = if (button.isEnabled || selected) 1f else .55f
        }
    }

    private fun g2FridgeReadings(snapshot: Greenhouse2Snapshot?): String =
        if (snapshot?.temp == null && snapshot?.humidity == null) {
            "Немає показань"
        } else {
            "Темп. ${formatMetricC(snapshot?.temp)}  ·  Волог. ${formatPercent(snapshot?.humidity)}"
        }

    private fun renderG2Panel() {
        val refs = g2PanelRefs ?: return
        val snapshot = latestSnapshot?.snapshot?.greenhouse2
        when (snapshot?.mode?.trim()?.lowercase(Locale.ROOT)) {
            "manual", "ручний" -> g2ModeIsManualState.value = true
            "auto", "авто" -> g2ModeIsManualState.value = false
        }
        val modeLabel = prettyMode(snapshot?.mode)
        val stateLabel = prettyState(snapshot?.state)
        applyHomeChipStyle(refs.zone.modeChip, modeLabel, modeBadgeColor(snapshot?.mode))
        refs.zone.status.text = "Стан: $stateLabel"
        refs.zone.temperature.text = formatMetricC(snapshot?.seedlingTemp)
        refs.zone.humidity.text = formatPercent(snapshot?.seedlingHumidity)
        refs.zone.lastAction.text = snapshot?.lastAction?.takeIf { it.isNotBlank() } ?: "—"
        refs.zone.level.text = formatMetricC(snapshot?.level)
        refs.fridgeBody.text = g2FridgeReadings(snapshot)
        refs.controllerBody.text = buildString {
            appendLine("Режим: ${prettyMode(snapshot?.mode)}")
            appendLine("Стан: ${prettyState(snapshot?.state)}")
            appendLine("Остання дія: ${snapshot?.lastAction?.takeIf { it.isNotBlank() } ?: "—"}")
            appendLine("Маршрутизатор: ${prettyRouter(snapshot?.routerStatus)}")
            append("URL: ${snapshot?.routerUrl ?: "—"}")
        }
        g2SettingsCoordinator?.updateSnapshot(latestG2Settings)
        g2SettingsCoordinator?.updateCommandFeed(latestCommand, commandHistory)
    }

    private fun buildTempNodeZones() {
        val snapshot = latestSnapshot?.snapshot?.temperatureNode

        zonesContent.addView(darkTempProbeCard("Зона 1", snapshot?.sensor1))
        zonesContent.addView(darkTempProbeCard("Зона 2", snapshot?.sensor2))
        zonesContent.addView(darkTempProbeCard("Температура зовні", snapshot?.outside))
        val nodeCard = g1InfoCard("Температурний вузол")
        nodeCard.body.text = buildString {
            appendLine("Маршрутизатор: ${prettyRouter(snapshot?.routerStatus)}")
            appendLine("URL: ${snapshot?.routerUrl ?: "—"}")
            snapshot?.wifiRssi?.let { appendLine("RSSI: $it") }
            append("Примітка: ${snapshot?.note ?: "—"}")
        }
        zonesContent.addView(nodeCard.root)
    }

    private fun cloudReady(): Boolean =
        cloudConnected && (System.currentTimeMillis() - cloudHeartbeatMs in -10_000L..45_000L)

    private fun applyLocalSnapshot(payload: org.json.JSONObject) {
        val entering = latestSnapshot?.source != LocalClimateApi.SOURCE
        localReadOnly = payload.optBoolean("read_only", false)
        LocalClimateApi.cacheSnapshot(this, payload)
        latestG1Settings = G1SettingsSnapshotMapper.parse(payload.optJSONObject("g1_settings"))
        latestG2Settings = G2SettingsSnapshotMapper.parse(payload.optJSONObject("g2_settings"))
        g1SettingsCoordinator?.updateSnapshot(latestG1Settings)
        g2SettingsCoordinator?.updateSnapshot(latestG2Settings)
        val system = payload.optJSONObject("system")
        localSystemCachedAt = system?.optStringOrNull("cached_at")
        latestSystemStatus = system?.let(FirebaseSystemStatusRepository::parseLocal) ?: cloudSystemStatus
        refreshLiveState(allowBootstrap = false)
        if (entering) {
            restartG1HistoryObservation()
            GreenhousesWidgetUpdater.refreshAll(applicationContext, preferFresh = false, preferLocalCached = true)
        } else {
            startG1HistoryObservation()
        }
        reconcileUnknownLocalCommand()
    }

    private fun reconcileUnknownLocalCommand() {
        if (localResultCheckInProgress) return
        val network = localMonitor?.network ?: return
        val uncertain = BridgeStore.loadCommandHistory(this).filter {
            it.cmdId != null && it.status == "unknown" && System.currentTimeMillis() - it.updatedAtMs < 120_000
        }
        if (uncertain.isEmpty()) return
        localResultCheckInProgress = true
        Thread {
            val results = uncertain.mapNotNull { item ->
                runCatching { LocalClimateApi.commandResult(applicationContext, network, requireNotNull(item.cmdId)) }
                    .getOrNull()?.takeUnless { it.status == "unknown" }
            }
            container.post {
                localResultCheckInProgress = false
                results.forEach { BridgeStore.saveCommandState(this, it) }
                if (results.isNotEmpty() && !isDestroyed) refreshLiveState(allowBootstrap = false)
            }
        }.start()
    }

    private fun restoreCloudDisplay() {
        val leaving = latestSnapshot?.source == LocalClimateApi.SOURCE
        localReadOnly = false
        latestG1Settings = cloudG1Settings
        latestG2Settings = cloudG2Settings
        latestSystemStatus = cloudSystemStatus
        localSystemCachedAt = null
        g1SettingsCoordinator?.updateSnapshot(latestG1Settings)
        g2SettingsCoordinator?.updateSnapshot(latestG2Settings)
        refreshLiveState(allowBootstrap = false)
        if (leaving) restartG1HistoryObservation()
    }

    private fun refreshLiveState(allowBootstrap: Boolean) {
        latestSnapshot = BridgeStore.loadSnapshot(this, local = localMonitor?.network != null)
            ?: BridgeStore.loadSnapshot(this, local = true)
        latestConfig = BridgeStore.loadConfigSnapshot(this)
        latestCommand = BridgeStore.loadCommandState(this)
        commandHistory = BridgeStore.loadCommandHistory(this)
        updateTimedCommandFeed(latestCommand, commandHistory)

        renderHome()
        renderBridgeCard()
        renderCommands()
        if (currentMainScreen == "zones") {
            refreshVisibleZoneContent()
        }

        if (latestSnapshot == null && allowBootstrap) {
            Thread {
                runCatching { BridgeRepository.loadLatest(this) }
                    .onSuccess { loaded ->
                        container.post {
                            latestSnapshot = loaded
                            renderHome()
                            renderBridgeCard()
                            renderCommands()
                            if (currentMainScreen == "zones") {
                                refreshVisibleZoneContent()
                            }
                        }
                    }
            }.start()
        }
    }

    private fun startFirebaseObservation() {
        if (!FirebaseRuntime.isConfigured(this)) return

        if (cloudConnectionListener == null) {
            FirebaseRuntime.database(this)?.getReference(".info/connected")?.let { reference ->
                val listener = object : ValueEventListener {
                    override fun onDataChange(snapshot: DataSnapshot) {
                        cloudConnected = snapshot.getValue(Boolean::class.java) == true
                        if (localMonitor?.network == null) renderHome()
                    }

                    override fun onCancelled(error: DatabaseError) {
                        cloudConnected = false
                        if (localMonitor?.network == null) renderHome()
                    }
                }
                cloudConnectionListener = reference to listener
                reference.addValueEventListener(listener)
            }
        }
        if (firebaseSubscription == null) {
            firebaseSubscription = FirebaseG2Repository.observeLatest(
                context = this,
                onSnapshot = { snapshot ->
                    container.post {
                        if (localMonitor?.network != null) return@post
                        latestSnapshot = snapshot
                        renderHome()
                        renderBridgeCard()
                        renderCommands()
                        GreenhousesWidgetUpdater.refreshAll(
                            applicationContext,
                            preferFresh = false,
                        )
                        if (currentMainScreen == "zones") {
                            refreshVisibleZoneContent()
                        }
                    }
                },
                onHeartbeat = { cloudHeartbeatMs = it },
                onError = { error ->
                    container.post {
                        if (localMonitor?.network != null) return@post
                        Toast.makeText(
                            this,
                            error.message ?: "Firebase sync failed",
                            Toast.LENGTH_SHORT,
                        ).show()
                    }
                },
            )
        }

        if (firebaseCommandSubscription == null) {
            firebaseCommandSubscription = FirebaseG2CommandRepository.observeCommandFeed(
                context = this,
                onFeed = { latest, history ->
                    container.post {
                        latestCommand = latest
                        commandHistory = history
                        updateTimedCommandFeed(latest, history)
                        renderCommands()
                        g1SettingsCoordinator?.updateCommandFeed(latest, history)
                        g2SettingsCoordinator?.updateCommandFeed(latest, history)
                    }
                },
                onError = { error ->
                    container.post {
                        Toast.makeText(
                            this,
                            error.message ?: "Firebase command sync failed",
                            Toast.LENGTH_SHORT,
                        ).show()
                    }
                },
            )
        }

        if (firebaseSystemStatusSubscription == null) {
            firebaseSystemStatusSubscription = FirebaseSystemStatusRepository.observe(
                context = this,
                onSnapshot = { snapshot ->
                    container.post {
                        cloudSystemStatus = snapshot
                        if (localMonitor?.network == null) {
                            latestSystemStatus = snapshot
                            renderSystemStatusCards()
                        }
                    }
                },
                onError = { error ->
                    container.post {
                        Toast.makeText(
                            this,
                            error.message ?: "Firebase system status sync failed",
                            Toast.LENGTH_SHORT,
                        ).show()
                    }
                },
            )
        }

        if (firebaseG1SettingsSubscription == null) {
            firebaseG1SettingsSubscription = FirebaseG1SettingsRepository.observe(
                context = this,
                onSnapshot = { snapshot ->
                    container.post {
                        cloudG1Settings = snapshot
                        if (localMonitor?.network == null) {
                            latestG1Settings = snapshot
                            g1SettingsCoordinator?.updateSnapshot(snapshot)
                        }
                    }
                },
                onError = {
                    container.post {
                        cloudG1Settings = null
                        if (localMonitor?.network == null) {
                            latestG1Settings = null
                            g1SettingsCoordinator?.updateSnapshot(null)
                        }
                    }
                },
            )
        }

        if (firebaseG2SettingsSubscription == null) {
            firebaseG2SettingsSubscription = FirebaseG2SettingsRepository.observe(
                context = this,
                onSnapshot = { snapshot ->
                    container.post {
                        cloudG2Settings = snapshot
                        if (localMonitor?.network == null) {
                            latestG2Settings = snapshot
                            g2SettingsCoordinator?.updateSnapshot(snapshot)
                        }
                    }
                },
                onError = {
                    container.post {
                        cloudG2Settings = null
                        if (localMonitor?.network == null) {
                            latestG2Settings = null
                            g2SettingsCoordinator?.updateSnapshot(null)
                        }
                    }
                },
            )
        }

        startG1HistoryObservation()
    }

    private fun stopFirebaseObservation() {
        cloudConnectionListener?.let { (reference, listener) -> reference.removeEventListener(listener) }
        cloudConnectionListener = null
        cloudConnected = false
        cloudHeartbeatMs = 0
        firebaseSubscription?.close()
        firebaseSubscription = null
        firebaseCommandSubscription?.close()
        firebaseCommandSubscription = null
        firebaseSystemStatusSubscription?.close()
        firebaseSystemStatusSubscription = null
        firebaseG1SettingsSubscription?.close()
        firebaseG1SettingsSubscription = null
        firebaseG2SettingsSubscription?.close()
        firebaseG2SettingsSubscription = null
        firebaseG1HistorySubscription?.close()
        firebaseG1HistorySubscription = null
    }

    private fun renderHome() {
        val cached = latestSnapshot
        val snapshot = cached?.snapshot
        homeSourceLabel.text = if (cached?.source == LocalClimateApi.SOURCE) {
            "ЛОКАЛЬНА МЕРЕЖА"
        } else {
            "FIREBASE / RTDB"
        }

        when (cached?.source) {
            LocalClimateApi.SOURCE -> {
                val live = localMonitor?.network != null
                homeStatusChip.text = if (live) "● Локально" else "● Немає зв’язку"
                homeStatusChip.setTextColor(if (live) homeSuccess else homeAccent)
                homeUpdatedChip.text = formatUpdated(cached.updatedAtMs)
                val bridgeLabel = when {
                    !live -> "Останні локальні дані"
                    localReadOnly -> "Лише перегляд"
                    else -> "Wi-Fi Raspberry"
                }
                applyHomeChipStyle(homeBridgeChip, bridgeLabel, if (live) homeSuccess else homeAccent)
            }
            "telegram_bridge" -> {
                homeStatusChip.text = "● Підключено"
                homeStatusChip.setTextColor(homeSuccess)
                homeUpdatedChip.text = formatUpdated(cached.updatedAtMs)
                applyHomeChipStyle(homeBridgeChip, "Bridge OK", homeSuccess)
            }
            "firebase_rtdb" -> {
                if (!cloudReady() || isSnapshotStale(cached)) {
                    homeStatusChip.text = "● Немає зв’язку"
                    homeStatusChip.setTextColor(homeAccent)
                    homeUpdatedChip.text = "${formatUpdated(cached.updatedAtMs)} • Дані застарілі"
                    applyHomeChipStyle(homeBridgeChip, "RTDB stale", homeAccent)
                } else {
                    homeStatusChip.text = "● Firebase"
                    homeStatusChip.setTextColor(homeSuccess)
                    homeUpdatedChip.text = formatUpdated(cached.updatedAtMs)
                    applyHomeChipStyle(homeBridgeChip, "RTDB live", homeSuccess)
                }
            }
            "legacy_http_bootstrap" -> {
                homeStatusChip.text = "● Локально"
                homeStatusChip.setTextColor(homeAccent)
                homeUpdatedChip.text = formatUpdated(cached.updatedAtMs)
                applyHomeChipStyle(homeBridgeChip, "HTTP fallback", homeAccent)
            }
            else -> {
                val hasAccess = TelegramNotificationSync.hasAccess(this)
                homeStatusChip.text = if (hasAccess) "● Очікуємо міст" else "● Немає доступу"
                homeStatusChip.setTextColor(if (hasAccess) homeSecondary else homeError)
                homeUpdatedChip.text = "Оновлення ще не було"
                applyHomeChipStyle(
                    homeBridgeChip,
                    if (hasAccess) "Чекаю snapshot" else "Telegram off",
                    if (hasAccess) homeSecondary else homeError,
                )
            }
        }

        renderSystemStatusCards()

        if (snapshot == null) {
            homeG1Card.chip?.let { applyHomeChipStyle(it, "—", homeSecondary) }
            homeG1Card.line1.text = "Ще немає даних."
            homeG1Card.line2.visibility = View.GONE
            homeG1Card.footer.text = "Стан: —    Аларм: —"

            homeG2Card.chip?.let { applyHomeChipStyle(it, "—", homeSecondary) }
            homeG2Card.line1.text = "Ще немає даних."
            homeG2Card.line2.visibility = View.GONE
            homeG2Card.footer.text = "Стан: —    Аларм: —"

            homeTempCard.chip?.let { applyHomeChipStyle(it, "—", homeSecondary) }
            homeTempCard.line1.text = "Ще немає даних."
            homeTempCard.line2.visibility = View.GONE
            homeTempCard.footer.text = "Стан: —    Помилок: —"
            return
        }

        homeG1Card.chip?.let { applyHomeChipStyle(it, prettyMode(snapshot.greenhouse1.mode), modeBadgeColor(snapshot.greenhouse1.mode)) }
        homeG1Card.line1.text = homeMetricLine(
            "Z1",
            formatMetricC(snapshot.greenhouse1.zone1.temp),
            formatPercent(snapshot.greenhouse1.zone1.humidity),
        )
        homeG1Card.line2.text = homeMetricLine(
            "Z2",
            formatMetricC(snapshot.greenhouse1.zone2.temp),
            formatPercent(snapshot.greenhouse1.zone2.humidity),
        )
        homeG1Card.line2.visibility = View.VISIBLE
        homeG1Card.footer.text = "Стан: ${prettyState(snapshot.greenhouse1.zone1.state)} / ${prettyState(snapshot.greenhouse1.zone2.state)}    Аларм: ${prettyAlarm(snapshot.greenhouse1.alarm)}"
        val g1HasAlarm = !snapshot.greenhouse1.alarm.isNullOrBlank() && !isAlarmNormal(snapshot.greenhouse1.alarm)
        homeG1Card.footer.setTextColor(if (g1HasAlarm) homeError else homeSecondary)

        homeG2Card.chip?.let { applyHomeChipStyle(it, prettyMode(snapshot.greenhouse2.mode), modeBadgeColor(snapshot.greenhouse2.mode)) }
        homeG2Card.line1.text = homeMetricLine(
            "Холодильник",
            formatMetricC(snapshot.greenhouse2.temp),
            formatPercent(snapshot.greenhouse2.humidity),
        )
        homeG2Card.line2.visibility = View.GONE
        val g2HasErrors = (snapshot.greenhouse2.sensorErrors ?: 0) > 0
        homeG2Card.footer.text = "Стан: ${prettyState(snapshot.greenhouse2.state)}    Аларм: ${if (g2HasErrors) "Помилка" else "Норма ✅"}"
        homeG2Card.footer.setTextColor(if (g2HasErrors) homeError else homeSecondary)

        homeTempCard.line1.text = homeMetricLine(
            "Зона 1",
            formatMetricC(snapshot.temperatureNode.sensor1.temp),
            formatPercent(snapshot.temperatureNode.sensor1.humidity),
        )
        homeTempCard.line2.text = android.text.TextUtils.concat(
            homeMetricLine(
                "Зона 2",
                formatMetricC(snapshot.temperatureNode.sensor2.temp),
                formatPercent(snapshot.temperatureNode.sensor2.humidity),
            ),
            "\n",
            homeMetricLine(
                "Температура зовні",
                formatMetricC(snapshot.temperatureNode.outside.temp),
                formatPercent(snapshot.temperatureNode.outside.humidity),
            ),
        )
        homeTempCard.line2.visibility = View.VISIBLE
        val probes = with(snapshot.temperatureNode) { listOf(sensor1, sensor2, outside) }
        val errors = probes.sumOf { it.errors ?: 0 }
        val available = probes.count { it.temp != null && it.humidity != null }
        val probeStatus = when {
            errors > 0 -> "Помилка читання"
            available == probes.size -> "Норма"
            available > 0 -> "Неповні дані"
            else -> "Немає даних"
        }
        homeTempCard.footer.text = "Стан: $probeStatus    Помилок: $errors"
        homeTempCard.chip?.let {
            when {
                errors > 0 -> applyHomeChipStyle(it, "$errors пом.", homeError)
                available == probes.size -> applyHomeChipStyle(it, "OK", homeSuccess)
                else -> applyHomeChipStyle(it, "—", homeSecondary)
            }
        }
        homeTempCard.footer.setTextColor(if (errors == 0) homeSecondary else homeError)
    }

    private fun renderSystemStatusCards() {
        renderWatchdogCard(latestSystemStatus?.watchdogStatus, latestSystemStatus?.watchdogAlerts)
        renderAdvisorCard(latestSystemStatus?.advisorStatus, latestSystemStatus?.advisorReport)
    }

    private fun renderWatchdogCard(status: WatchdogStatus?, alerts: List<WatchdogAlert>?) {
        if (status == null && alerts == null) {
            homeWatchdogCard.chip?.let { applyHomeChipStyle(it, "—", homeSecondary) }
            setHomeCardAccent(homeWatchdogCard, homeSecondary)
            homeWatchdogCard.line1.text = "Дані ще не отримані"
            homeWatchdogCard.line2.visibility = View.GONE
            homeWatchdogCard.footer.text = "Очікуємо Firebase snapshot."
            homeWatchdogCard.footer.setTextColor(homeSecondary)
            return
        }

        val onlineLabel = when (status?.online) {
            true -> "online"
            false -> "offline"
            null -> "—"
        }
        val onlineAccent = when (status?.online) {
            true -> homeSuccess
            false -> homeError
            null -> homeSecondary
        }
        homeWatchdogCard.chip?.let { applyHomeChipStyle(it, onlineLabel, onlineAccent) }
        homeWatchdogCard.line1.text = "online: ${booleanLabel(status?.online)}    MQTT: ${booleanLabel(status?.mqttConnected)}"
        val activeCount = status?.activeAlertsCount ?: alerts.orEmpty().size
        homeWatchdogCard.line2.text = "active_alerts_count: $activeCount"
        homeWatchdogCard.line2.visibility = View.VISIBLE
        val alertAccent = if (activeCount > 0) homeError else homeSecondary
        setHomeCardAccent(homeWatchdogCard, alertAccent)
        homeWatchdogCard.line2.setTextColor(if (activeCount > 0) alertAccent else homeText)
        homeWatchdogCard.footer.text = if (alerts.isNullOrEmpty()) {
            "Аварій не виявлено"
        } else {
            alerts.take(3).joinToString("\n") { alert ->
                val summary = alert.title ?: alert.message ?: "Без опису"
                val severity = alert.severity ?: "—"
                val device = alert.device ?: "—"
                "$severity · $summary · $device"
            }
        }
        homeWatchdogCard.footer.setTextColor(if (activeCount > 0) alertAccent else homeSecondary)
    }

    private fun renderAdvisorCard(status: AdvisorStatus?, report: AdvisorReport?) {
        if (status == null && report == null) {
            homeAdvisorCard.chip?.let { applyHomeChipStyle(it, "openai", homeAccent) }
            homeAdvisorCard.line1.text = "Дані ще не отримані"
            homeAdvisorCard.line2.visibility = View.GONE
            homeAdvisorCard.footer.text = "Очікуємо Firebase snapshot."
            return
        }

        val source = report?.source ?: status?.source ?: "—"
        homeAdvisorCard.chip?.let { applyHomeChipStyle(it, "openai", homeAccent) }
        val advisorUpdated = report?.updatedAt ?: status?.updatedAt ?: localSystemCachedAt ?: "—"
        homeAdvisorCard.line1.text = "Статус: ${status?.severity ?: source}    Оновлено: $advisorUpdated"
        if (localMonitor?.network != null) {
            homeAdvisorCard.line1.append("\nОстанній звіт із хмари")
        }
        homeAdvisorCard.line2.text =
            "weather: ${booleanLabel(report?.weatherAvailable)}    greenhouse: ${booleanLabel(report?.greenhouseStateAvailable)}"
        homeAdvisorCard.line2.visibility = View.VISIBLE

        val warnings = report?.warnings.orEmpty()
        val findings = report?.findings.orEmpty()
        val recommendations = report?.recommendations.orEmpty()
        val lines = buildList {
            if (warnings.isEmpty() && findings.isEmpty()) {
                add("Критичних кліматичних ризиків не виявлено")
            }
            addAll(warnings.map { "warning: $it" })
            addAll(findings.map { "finding: $it" })
            addAll(recommendations.map { "recommendation: $it" })
        }.take(3)
        homeAdvisorCard.footer.text = if (lines.isEmpty()) {
            "Критичних кліматичних ризиків не виявлено"
        } else {
            lines.joinToString("\n")
        }
        homeAdvisorCard.footer.setTextColor(if (warnings.isEmpty()) homeSecondary else homeAccent)
    }

    private fun renderBridgeCard() {
        val hasAccess = TelegramNotificationSync.hasAccess(this)
        val replyReady = TelegramQuickReplySender.hasReadyReplyChannel()
        val cached = latestSnapshot
        val config = latestConfig

        bridgeCardText.text = buildString {
            appendLine(
                if (hasAccess) {
                    "Сповіщення Telegram підключені."
                } else {
                    "Доступ до Telegram-сповіщень ще не надано."
                },
            )
            appendLine(
                if (replyReady) {
                    "Канал швидкої відповіді готовий."
                } else {
                    "Bridge-чат ще не віддав reply-канал. Дочекайся свіжого сповіщення."
                },
            )
            appendLine()
            appendLine(
                if (cached != null) {
                    "Джерело: ${prettySource(cached.source)}"
                } else {
                    "Snapshot ще не прийшов."
                },
            )
            if (cached != null) {
                appendLine(formatUpdated(cached.updatedAtMs))
            }
            appendLine()
            appendLine("G1 URL: ${cached?.snapshot?.greenhouse1?.routerUrl ?: "--"}")
            appendLine("G2 URL: ${cached?.snapshot?.greenhouse2?.routerUrl ?: "--"}")
            append("T3 URL: ${cached?.snapshot?.temperatureNode?.routerUrl ?: "--"}")
        }

        updateAccordionBody(
            moreSystemAccordion,
            buildString {
                val system = config?.config?.greenhouse1?.system
                val serviceMotor = config?.config?.greenhouse1?.serviceMotorSec
                appendLine("SensorMs: ${formatMetric(system?.sensorSec)}")
                appendLine("MoveMs: ${formatMetric(system?.moveSec)}")
                appendLine("PauseMs: ${formatMetric(system?.pauseSec)}")
                appendLine("InitCloseMs: ${formatMetric(system?.initCloseSec)}")
                appendLine("SwitchMs: ${formatMetric(system?.switchSec)}")
                appendLine("ExtraCloseMs: ${formatMetric(system?.extraCloseSec)}")
                appendLine("FullTravelMs: ${formatMetric(system?.fullTravelSec)}")
                appendLine("EnableWind: ${booleanLabel(system?.windEnabled)}")
                appendLine("WindAlarmMps: ${formatMetric(system?.windAlarmMps)}")
                appendLine("EnableRain: ${booleanLabel(system?.rainEnabled)}")
                appendLine("RainAlarmPct: ${formatMetric(system?.rainAlarmPct)}")
                appendLine("EnableWater: ${booleanLabel(system?.waterEnabled)}")
                append("ServiceMotorMs: ${formatMetric(serviceMotor)}")
            },
        )
        updateAccordionBody(
            moreUrlsAccordion,
            buildString {
                appendLine("Dashboard: ${WidgetPrefs.dashboardUrl(this@MainActivity)}")
                appendLine("G1: ${cached?.snapshot?.greenhouse1?.routerUrl ?: "--"}")
                appendLine("G2: ${cached?.snapshot?.greenhouse2?.routerUrl ?: "--"}")
                append("T3: ${cached?.snapshot?.temperatureNode?.routerUrl ?: "--"}")
            },
        )
        updateAccordionBody(
            moreKeysAccordion,
            buildString {
                appendLine("Pi → app: ${maskKey(WidgetPrefs.piToAppKeyB64(this@MainActivity))}")
                append("App → Pi: ${maskKey(WidgetPrefs.appToPiKeyB64(this@MainActivity))}")
            },
        )
        updateAccordionBody(
            moreCacheAccordion,
            buildString {
                appendLine("Snapshot: ${cached?.let { prettySource(it.source) } ?: "порожньо"}")
                appendLine("Оновлено: ${cached?.updatedAtMs?.let(::formatUpdated) ?: "ще не було"}")
                appendLine("Config: ${config?.source ?: "порожньо"}")
                append("Команд у кеші: ${commandHistory.size}")
            },
        )
        updateAccordionBody(
            moreDebugAccordion,
            buildString {
                appendLine("Notification access: ${booleanLabel(hasAccess)}")
                appendLine("Reply ready: ${booleanLabel(replyReady)}")
                appendLine("Main screen: $currentMainScreen")
                append("Zone tab: $currentZoneTab")
            },
        )
    }

    private fun renderCommands() {
        latestCommandText.text = formatCommandState(latestCommand)
        lastFiveText.text = if (commandHistory.isEmpty()) {
            "Історія команд ще порожня."
        } else {
            commandHistory.joinToString("\n\n") { formatCommandState(it) }
        }
        inlineCommandText?.text = formatCompactCommandState(latestCommand)
    }

    private fun dispatchSettingsUpdate(target: String, params: Map<String, Any?>): String? =
        dispatchCommand(target, "update_config", "Застосувати налаштування", extraParams = params)

    private fun dispatchCommand(
        target: String,
        action: String,
        label: String,
        mode: String? = null,
        extraParams: Map<String, Any?> = emptyMap(),
    ): String? {
        val local = localMonitor?.network
        val cloudAvailable = cloudReady()
        val greenhouseCommand = target.startsWith("g1") || target.startsWith("g2")
        if (local != null && localReadOnly && greenhouseCommand) {
            Toast.makeText(this, "Локальний режим відкритий лише для перегляду", Toast.LENGTH_SHORT).show()
            return null
        }
        var preparedCommandId: String? = null
        runCatching {
            val prepared = BridgeCommandComposer.prepare(
                context = this,
                target = target,
                action = action,
                mode = mode,
                extraParams = extraParams,
                buildLegacyPacket = !greenhouseCommand && local == null,
            )
            preparedCommandId = prepared.cmdId
            Thread {
                if (local != null && (greenhouseCommand || target == "bridge")) {
                    val result = runCatching {
                        LocalClimateApi.command(
                            applicationContext, local, LocalClimateApi.commandPayload(prepared, mode, extraParams),
                        )
                    }.getOrElse {
                        BridgeCommandState(
                            cmdId = prepared.cmdId, target = target, action = action,
                            status = "unknown", firmwareCmd = null,
                            detail = "Відповідь не отримано. Перевіряємо стан. Команду повторно не надсилаємо.",
                            updatedAtMs = System.currentTimeMillis(),
                        )
                    }
                    BridgeStore.saveCommandState(applicationContext, result)
                    container.post {
                        if (isDestroyed) return@post
                        if (result.status != "done") {
                            Toast.makeText(this, result.detail, Toast.LENGTH_SHORT).show()
                        }
                        refreshLiveState(allowBootstrap = false)
                        localMonitor?.probeNow()
                    }
                    return@Thread
                }

                if (greenhouseCommand && cloudAvailable) {
                    val firebaseResult = FirebaseG2CommandRepository.enqueue(
                        context = this,
                        prepared = prepared,
                        mode = mode,
                        extraParams = extraParams,
                    )
                    BridgeStore.saveCommandState(this, firebaseResult.state)
                    container.post {
                        refreshLiveState(allowBootstrap = false)
                        if (!firebaseResult.ok) {
                            Toast.makeText(
                                this,
                                firebaseResult.state.detail ?: "Firebase queue rejected command.",
                                Toast.LENGTH_LONG,
                            ).show()
                        } else {
                            Toast.makeText(this, label, Toast.LENGTH_SHORT).show()
                            scheduleLiveRefreshes()
                        }
                    }
                    return@Thread
                }

                if (greenhouseCommand) {
                    val detail = "Немає зв’язку з Raspberry через Wi-Fi або Firebase."
                    saveLocalCommandFailure(
                        cmdId = prepared.cmdId,
                        target = target,
                        action = action,
                        detail = detail,
                    )
                    container.post {
                        Toast.makeText(this, detail, Toast.LENGTH_LONG).show()
                        refreshLiveState(allowBootstrap = false)
                    }
                    return@Thread
                }

                var handledDirectly = false
                val directFailure = runCatching {
                    val directResult = DirectCommandApi.send(this, prepared)
                    handledDirectly = true
                    BridgeStore.saveCommandState(this, directResult.state)
                    container.post {
                        if (!directResult.ok) {
                            Toast.makeText(
                                this,
                                directResult.state.detail ?: "Команду відхилено Raspberry bridge.",
                                Toast.LENGTH_LONG,
                            ).show()
                        }
                        refreshLiveState(allowBootstrap = false)
                        scheduleLiveRefreshes()
                    }
                }.exceptionOrNull()

                if (!handledDirectly) {
                    val result = TelegramQuickReplySender.dispatchPreparedCommand(this, prepared)
                    container.post {
                        if (!result.ok) {
                            val detail = buildString {
                                append(result.detail)
                                directFailure?.message
                                    ?.takeIf { it.isNotBlank() }
                                    ?.let { append(" Direct: ").append(it) }
                            }
                            saveLocalCommandFailure(
                                cmdId = prepared.cmdId,
                                target = target,
                                action = action,
                                detail = detail,
                            )
                            Toast.makeText(this, detail, Toast.LENGTH_LONG).show()
                        }
                        refreshLiveState(allowBootstrap = false)
                        scheduleLiveRefreshes()
                    }
                }
            }.start()
        }.onFailure { error ->
            saveLocalCommandFailure(
                cmdId = null,
                target = target,
                action = action,
                detail = error.message ?: "Не вдалося підготувати команду.",
            )
            Toast.makeText(this, error.message ?: "Не вдалося підготувати команду.", Toast.LENGTH_LONG).show()
        }

        refreshLiveState(allowBootstrap = false)
        scheduleLiveRefreshes()
        return preparedCommandId
    }

    private fun dispatchBatch(label: String, commands: List<BatchCommand>) {
        if (commands.isEmpty()) return
        Toast.makeText(this, label, Toast.LENGTH_SHORT).show()
        commands.forEachIndexed { index, command ->
            container.postDelayed(
                {
                    dispatchCommand(
                        target = command.target,
                        action = command.action,
                        label = label,
                        mode = command.mode,
                        extraParams = command.extraParams,
                    )
                },
                index * 220L,
            )
        }
    }

    private fun scheduleLiveRefreshes() {
        listOf(700L, 1800L, 3500L, 6500L).forEach { delay ->
            container.postDelayed({ refreshLiveState(allowBootstrap = false) }, delay)
        }
    }

    private fun saveLocalCommandFailure(
        cmdId: String?,
        target: String,
        action: String,
        detail: String,
    ) {
        BridgeStore.saveCommandState(
            this,
            BridgeCommandState(
                cmdId = cmdId ?: "local-${System.currentTimeMillis()}",
                status = "failed",
                detail = detail,
                target = target,
                action = action,
                firmwareCmd = null,
                updatedAtMs = System.currentTimeMillis(),
            ),
        )
    }

    private fun buildZoneConfigPanel(
        model: ZoneConfigModel,
        onApply: (Map<String, Any?>) -> Unit,
    ): View {
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(match(), wrap()).apply { topMargin = dp(10) }
        }
        val tempOpen = addG2DarkEditableField(panel, "Температура відкривання", formatMetric(model.tempOpen))
        val tempStep = addG2DarkEditableField(panel, "Крок температури", formatMetric(model.tempStep))
        val hystClose = addG2DarkEditableField(panel, "Гістерезис закривання", formatMetric(model.hystClose))
        val maxTempCap = addG2DarkEditableField(panel, "Верхня межа", formatMetric(model.maxTempCap))

        panel.addView(g1CommandButton("Застосувати", homePrimary, 1f) {
            val params = linkedMapOf<String, Any?>(
                "tempOpen" to parseDoubleField(tempOpen),
                "tempStep" to parseDoubleField(tempStep),
                "hystClose" to parseDoubleField(hystClose),
                "maxTempCap" to parseDoubleField(maxTempCap),
            )
            onApply(params)
        }.apply {
            layoutParams = LinearLayout.LayoutParams(match(), dp(46)).apply { topMargin = dp(10) }
        })
        return panel
    }

    private fun buildG2ConfigPanel(
        model: Greenhouse2ConfigModel,
        onApply: (Map<String, Any?>) -> Unit,
    ): View {
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(match(), wrap()).apply { topMargin = dp(10) }
        }
        val tempOpen = addG2DarkEditableField(panel, "Температура відкривання", formatMetric(model.tempOpen))
        val tempStep = addG2DarkEditableField(panel, "Крок температури", formatMetric(model.tempStep))
        val hystClose = addG2DarkEditableField(panel, "Гістерезис закривання", formatMetric(model.hystClose))
        val maxTempCap = addG2DarkEditableField(panel, "Верхня межа", formatMetric(model.maxTempCap))
        val sensorMs = addG2DarkEditableField(panel, "SensorMs", formatMetric(model.sensorSec))
        val moveMs = addG2DarkEditableField(panel, "MoveMs", formatMetric(model.moveSec))
        val pauseMs = addG2DarkEditableField(panel, "PauseMs", formatMetric(model.pauseSec))
        val initCloseMs = addG2DarkEditableField(panel, "InitCloseMs", formatMetric(model.initCloseSec))
        val switchMs = addG2DarkEditableField(panel, "SwitchMs", formatMetric(model.switchSec))
        val extraCloseMs = addG2DarkEditableField(panel, "ExtraCloseMs", formatMetric(model.extraCloseSec))

        panel.addView(g1CommandButton("Застосувати", homePrimary, 1f) {
            val params = linkedMapOf<String, Any?>(
                "tempOpen" to parseDoubleField(tempOpen),
                "tempStep" to parseDoubleField(tempStep),
                "hystClose" to parseDoubleField(hystClose),
                "maxTempCap" to parseDoubleField(maxTempCap),
                "sensorMs" to parseDoubleField(sensorMs),
                "moveMs" to parseDoubleField(moveMs),
                "pauseMs" to parseDoubleField(pauseMs),
                "initCloseMs" to parseDoubleField(initCloseMs),
                "switchMs" to parseDoubleField(switchMs),
                "extraCloseMs" to parseDoubleField(extraCloseMs),
            )
            onApply(params)
        }.apply {
            layoutParams = LinearLayout.LayoutParams(match(), dp(46)).apply { topMargin = dp(10) }
        })
        return panel
    }

    private fun auxCard(shadeState: String?, updatedAtMs: Long?): View {
        val cardView = cardContainer()
        addSectionTitle(cardView, "Штора G1")
        cardView.addView(
            softNote(
                "Стан штори: ${shadeState?.takeIf { it.isNotBlank() } ?: "—"}\n" +
                    (updatedAtMs?.let(::formatUpdated) ?: "Оновлення ще не було"),
            ).apply {
                layoutParams = LinearLayout.LayoutParams(match(), wrap()).apply { topMargin = dp(10) }
            },
        )

        val row = actionRow()
        row.addView(actionButton("Відкрити", ActionStyle.Primary, 1f) {
            dispatchCommand("g1.aux", "aux_open", "Відкрити штору G1")
        })
        row.addView(actionButton("Закрити", ActionStyle.Outline, 1f) {
            dispatchCommand("g1.aux", "aux_close", "Закрити штору G1")
        })
        row.addView(actionButton("Стоп", ActionStyle.Warning, 1f) {
            dispatchCommand("g1.aux", "aux_stop", "Зупинити штору G1")
        })
        cardView.addView(row)
        return cardView
    }

    private fun stageCard(): View {
        val cardView = cardContainer()
        addSectionTitle(cardView, "Етап виконання запиту")
        inlineCommandText = softNote("").apply {
            layoutParams = LinearLayout.LayoutParams(match(), wrap()).apply { topMargin = dp(10) }
        }
        cardView.addView(inlineCommandText)
        inlineCommandText?.text = formatCommandState(latestCommand)
        return cardView
    }

    private fun controllerCard(
        title: String,
        headerImageRes: Int? = null,
        body: String,
        primary1: Pair<String, () -> Unit>,
        primary2: Pair<String, () -> Unit>,
        warning: Pair<String, () -> Unit>,
        secondary1: Pair<String, () -> Unit>,
        secondary2: Pair<String, () -> Unit>,
    ): View {
        val cardView = cardContainer()
        addSectionTitle(cardView, title, headerImageRes)
        cardView.addView(softNote(body).apply {
            layoutParams = LinearLayout.LayoutParams(match(), wrap()).apply { topMargin = dp(10) }
        })

        val row1 = actionRow()
        row1.addView(actionButton(primary1.first, ActionStyle.Primary, 1f, primary1.second))
        row1.addView(actionButton(primary2.first, ActionStyle.Outline, 1f, primary2.second))
        row1.addView(actionButton(warning.first, ActionStyle.Warning, 1f, warning.second))
        cardView.addView(row1)

        val row2 = actionRow()
        row2.addView(actionButton(secondary1.first, ActionStyle.Outline, 1f, secondary1.second))
        row2.addView(actionButton(secondary2.first, ActionStyle.Outline, 1f, secondary2.second))
        cardView.addView(row2)
        return cardView
    }

    private fun zoneCard(
        title: String,
        headerImageRes: Int? = null,
        temperature: String,
        humidity: String,
        state: String,
        mode: String,
        onOpen: () -> Unit,
        onClose: () -> Unit,
        onFullOpen: () -> Unit,
        onFullClose: () -> Unit,
        onExtra: () -> Unit,
        parameterTitle: String,
        parameterBuilder: () -> View,
    ): View {
        val cardView = cardContainer()
        addSectionTitle(cardView, title, headerImageRes)

        val metrics = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(match(), wrap()).apply { topMargin = dp(10) }
        }
        metrics.addView(g2MetricTile(G1MetricIconKind.Thermometer, temperature, "ТЕМП."))
        metrics.addView(g2MetricTile(G1MetricIconKind.Droplet, humidity, "ВОЛОГ."))
        metrics.addView(g2MetricTile(G1MetricIconKind.Status, state, "СТАН", dynamicState = true))
        metrics.addView(g2MetricTile(G1MetricIconKind.Auto, mode, "РЕЖИМ", dynamicMode = true))
        cardView.addView(metrics)

        val row1 = actionRow()
        row1.addView(actionButton("Відкрити", ActionStyle.Primary, 1f, onOpen))
        row1.addView(actionButton("Закрити", ActionStyle.Outline, 1f, onClose))
        row1.addView(actionButton("Відкрити повністю", ActionStyle.Outline, 1f, onFullOpen))
        cardView.addView(row1)

        val row2 = actionRow()
        row2.addView(actionButton("Закрити повністю", ActionStyle.Outline, 1f, onFullClose))
        row2.addView(actionButton("Дотяжка", ActionStyle.Outline, 1f, onExtra))
        cardView.addView(row2)

        addAccordion(cardView, parameterTitle, parameterBuilder())
        return cardView
    }

    private fun g2MetricTile(
        iconKind: G1MetricIconKind,
        value: String,
        label: String,
        dynamicState: Boolean = false,
        dynamicMode: Boolean = false,
    ): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER
        background = rounded(cardSoft, 18f, line, 1)
        setPadding(dp(4), dp(9), dp(4), dp(8))
        layoutParams = LinearLayout.LayoutParams(0, wrap(), 1f).apply {
            leftMargin = dp(4)
            rightMargin = dp(4)
        }

        addView(LinearLayout(this@MainActivity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            addView(G1MetricIconView(this@MainActivity, iconKind).apply {
                val compact = dynamicState || dynamicMode
                layoutParams = LinearLayout.LayoutParams(
                    dp(if (compact) 16 else 18),
                    dp(if (compact) 16 else 18),
                ).apply {
                    rightMargin = dp(if (compact) 3 else 5)
                }
                when {
                    dynamicState -> showState(value)
                    dynamicMode -> showMode(value)
                }
            })
            addView(TextView(this@MainActivity).apply {
                text = value
                setTextColor(dark)
                textSize = if (dynamicState || dynamicMode) 12f else 14f
                setTypeface(Typeface.DEFAULT_BOLD)
                gravity = Gravity.CENTER
                isSingleLine = true
            })
        })
        addView(TextView(this@MainActivity).apply {
            text = label
            setTextColor(gray)
            textSize = 10f
            letterSpacing = 0.06f
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(match(), wrap()).apply {
                topMargin = dp(3)
            }
        })
    }

    private fun tempProbeCard(title: String, probe: TemperatureProbeSnapshot?): View {
        val cardView = cardContainer()
        addSectionTitle(cardView, title)
        val metrics = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(match(), wrap()).apply { topMargin = dp(10) }
        }
        metrics.addView(metricTile("🌡", formatMetricC(probe?.temp), "Темп.", 1f))
        metrics.addView(metricTile("💧", formatPercent(probe?.humidity), "Вологість", 1f))
        metrics.addView(metricTile("⚙", probe?.state ?: "—", "Стан", 1f))
        metrics.addView(metricTile("!", "${probe?.errors ?: 0}", "Помилки", 1f))
        cardView.addView(metrics)
        cardView.addView(softNote("Останній добрий сигнал: ${probe?.lastGoodAgo ?: "—"}").apply {
            layoutParams = LinearLayout.LayoutParams(match(), wrap()).apply { topMargin = dp(10) }
        })
        return cardView
    }

    private fun darkTempProbeCard(title: String, probe: TemperatureProbeSnapshot?): View {
        val card = g1InfoCard(title)
        card.body.text = "Останній добрий сигнал: ${probe?.lastGoodAgo ?: "—"}"

        val metrics = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(match(), wrap()).apply { topMargin = dp(10) }
        }
        val temperature = g1MetricTile("ТЕМП.", G1MetricIconKind.Thermometer)
        val humidity = g1MetricTile("ВОЛОГ.", G1MetricIconKind.Droplet)
        val state = g1MetricTile("СТАН", G1MetricIconKind.Status)
        val errors = g1MetricTile("ПОМИЛКИ", G1MetricIconKind.Error)

        temperature.value.text = formatMetricC(probe?.temp)
        humidity.value.text = formatPercent(probe?.humidity)
        state.value.text = prettyState(probe?.state)
        state.icon.showState(probe?.state)
        val errorCount = probe?.errors ?: 0
        errors.value.text = errorCount.toString()
        errors.icon.showState(if (errorCount > 0) "error" else "ok")

        metrics.addView(temperature.root)
        metrics.addView(humidity.root)
        metrics.addView(state.root)
        metrics.addView(errors.root)
        card.root.addView(metrics, 1)
        return card.root
    }

    private fun noteCard(text: String): View =
        softNote(text).apply {
            layoutParams = LinearLayout.LayoutParams(match(), wrap()).apply { topMargin = dp(12) }
        }

    private fun moreAccordion(title: String, initialLines: List<String> = emptyList()): AccordionRefs {
        val wrap = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(match(), wrap()).apply { topMargin = dp(10) }
        }
        val header = TextView(this).apply {
            text = "$title • показати"
            setTextColor(homeText)
            textSize = 16f
            setTypeface(Typeface.DEFAULT_BOLD)
            background = rounded(homeSurface, 18f, homeElevated, 1)
            setPadding(dp(14), dp(14), dp(14), dp(14))
            layoutParams = LinearLayout.LayoutParams(match(), wrap())
        }
        val body = TextView(this).apply {
            text = initialLines.joinToString("\n")
            setTextColor(homeSecondary)
            textSize = 11.5f
            setLineSpacing(dpF(2), 1f)
            background = rounded(homeElevated, 14f, homePrimary, 1)
            setPadding(dp(12), dp(10), dp(12), dp(10))
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(match(), wrap()).apply { topMargin = dp(8) }
        }
        header.setOnClickListener {
            val expanded = body.visibility != View.VISIBLE
            body.visibility = if (expanded) View.VISIBLE else View.GONE
            header.text = if (expanded) "$title • сховати" else "$title • показати"
        }
        wrap.addView(header)
        wrap.addView(body)
        return AccordionRefs(wrap, header, body, title)
    }

    private fun updateAccordionBody(refs: AccordionRefs, text: String) {
        refs.body.text = text
    }

    private fun addAccordion(cardView: LinearLayout, title: String, panel: View) {
        val toggle = TextView(this).apply {
            text = "$title • показати"
            setTextColor(greenDark)
            textSize = 15f
            setTypeface(Typeface.DEFAULT_BOLD)
            gravity = Gravity.CENTER
            background = rounded(cardSoft, 18f, line, 1)
            setPadding(dp(12), dp(12), dp(12), dp(12))
            layoutParams = LinearLayout.LayoutParams(match(), wrap()).apply { topMargin = dp(12) }
        }
        toggle.setOnClickListener {
            val expanded = panel.visibility != View.VISIBLE
            panel.visibility = if (expanded) View.VISIBLE else View.GONE
            toggle.text = if (expanded) "$title • сховати" else "$title • показати"
        }
        cardView.addView(toggle)
        cardView.addView(panel)
    }

    private fun openLegacyWeb() {
        runCatching {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(WidgetPrefs.dashboardUrl(this))))
        }.onFailure {
            Toast.makeText(this, "Не вдалося відкрити legacy веб-вид.", Toast.LENGTH_SHORT).show()
        }
    }

    @Suppress("DEPRECATION")
    private fun styleSystemBars() {
        window.statusBarColor = homeBackground
        window.navigationBarColor = homeBackground
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isStatusBarContrastEnforced = false
            window.isNavigationBarContrastEnforced = false
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.insetsController?.setSystemBarsAppearance(
                0,
                WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                    WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS,
            )
        } else {
            window.decorView.systemUiVisibility = window.decorView.systemUiVisibility and
                View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR.inv() and
                View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR.inv()
        }
    }

    private fun applySystemInsets(root: LinearLayout, bottomNav: View) {
        val navLayoutParams = bottomNav.layoutParams as LinearLayout.LayoutParams
        val baseBottomMargin = navLayoutParams.bottomMargin
        val baseTopPadding = root.paddingTop

        root.setOnApplyWindowInsetsListener { _, insets ->
            val bottomInset = insets.systemWindowInsetBottom
            root.setPadding(
                root.paddingLeft,
                baseTopPadding + insets.systemWindowInsetTop,
                root.paddingRight,
                root.paddingBottom,
            )
            navLayoutParams.bottomMargin = baseBottomMargin + bottomInset
            bottomNav.layoutParams = navLayoutParams
            insets
        }

        root.post { root.requestApplyInsets() }
    }

    private fun buildBottomNav(): View {
        val nav = FrameLayout(this).apply {
            clipChildren = false
            clipToPadding = false
            layoutParams = LinearLayout.LayoutParams(match(), dp(92)).apply {
                leftMargin = 0
                rightMargin = 0
                bottomMargin = dp(8)
            }
        }

        bottomNavBackground = RaisedBottomNavBackground(this).apply {
            layoutParams = FrameLayout.LayoutParams(match(), match())
        }
        nav.addView(bottomNavBackground)

        val items = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.BOTTOM
            layoutParams = FrameLayout.LayoutParams(match(), dp(82), Gravity.BOTTOM).apply {
                leftMargin = dp(18)
                rightMargin = dp(18)
            }
        }

        navHome = navItem("Головна", android.R.drawable.ic_menu_view)
        navZones = navItem("Зони", android.R.drawable.ic_menu_manage)
        navCommands = navItem("Команди", android.R.drawable.ic_menu_agenda)
        navMore = navItem("Ще", android.R.drawable.ic_menu_more)

        items.addView(navHome)
        items.addView(navZones)
        items.addView(navCommands)
        items.addView(navMore)
        nav.addView(items)

        navHome.setOnClickListener { showMainScreen("home") }
        navZones.setOnClickListener { showMainScreen("zones") }
        navCommands.setOnClickListener { showMainScreen("commands") }
        navMore.setOnClickListener { showMainScreen("more") }

        return nav
    }

    private fun navItem(text: String, iconRes: Int): RaisedBottomNavItem =
        RaisedBottomNavItem(this, text, iconRes).apply {
            layoutParams = LinearLayout.LayoutParams(0, dp(78), 1f)
        }

    private fun updateNavSelection(view: RaisedBottomNavItem, selected: Boolean) {
        view.setSelectedState(selected, animate = view.isLaidOut)
    }

    private fun tabButton(text: String): TextView =
        TextView(this).apply {
            this.text = text
            gravity = Gravity.CENTER
            textSize = 14f
            setTextColor(dark)
            setTypeface(Typeface.DEFAULT_BOLD)
            background = rounded(card, 18f, card, 0)
            layoutParams = LinearLayout.LayoutParams(0, dp(40), 1f).apply {
                leftMargin = dp(3)
                rightMargin = dp(3)
            }
        }

    private fun applyZonesScreenTheme(darkG1: Boolean) {
        zonesScreen.setBackgroundColor(if (darkG1) homeBackground else bg)
        zonesTitle.setTextColor(if (darkG1) homeText else dark)
        zonesTabsCard.background = if (darkG1) {
            rounded(homeSurface, 24f, homeElevated, 1)
        } else {
            rounded(card, 24f, line, 1)
        }
    }

    private fun updateTabSelection(view: TextView, selected: Boolean, darkG1: Boolean) {
        if (darkG1) {
            view.background = if (selected) {
                rounded(homePrimary, 16f, homePrimary, 0)
            } else {
                rounded(homeSurface, 16f, homeSurface, 0)
            }
            view.setTextColor(if (selected) Color.WHITE else homeInactive)
        } else if (selected) {
            view.background = rounded(green, 16f, green, 0)
            view.setTextColor(Color.WHITE)
        } else {
            view.background = rounded(card, 16f, card, 0)
            view.setTextColor(dark)
        }
    }

    private fun screenColumn(): LinearLayout =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(match(), wrap())
            setPadding(dp(16), dp(16), dp(16), dp(16))
        }

    private fun homeScreenColumn(): LinearLayout =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(match(), wrap())
            setPadding(dp(16), dp(14), dp(16), dp(14))
        }

    private fun scrollWrap(content: View): ScrollView =
        ScrollView(this).apply {
            setBackgroundColor(bg)
            layoutParams = LinearLayout.LayoutParams(match(), match())
            isFillViewport = true
            addView(content)
        }

    private fun homeScrollWrap(content: View): ScrollView =
        ScrollView(this).apply {
            setBackgroundColor(homeBackground)
            layoutParams = LinearLayout.LayoutParams(match(), match())
            isFillViewport = true
            addView(content)
        }

    private fun cardContainer(): LinearLayout =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(card, 26f, line, 1)
            elevation = dp(2).toFloat()
            setPadding(dp(16), dp(16), dp(16), dp(16))
            layoutParams = LinearLayout.LayoutParams(match(), wrap()).apply { topMargin = dp(12) }
        }

    private fun addTitle(parent: LinearLayout, text: String) {
        parent.addView(TextView(this).apply {
            this.text = text
            setTextColor(dark)
            textSize = 22f
            setTypeface(Typeface.DEFAULT_BOLD)
        })
    }

    private fun addHomeTitle(parent: LinearLayout, text: String) {
        parent.addView(TextView(this).apply {
            this.text = text
            setTextColor(homeText)
            textSize = 21f
            setTypeface(Typeface.DEFAULT_BOLD)
            letterSpacing = 0.01f
        })
    }

    private fun addHomeSection(parent: LinearLayout, text: String) {
        parent.addView(TextView(this).apply {
            this.text = text
            setTextColor(homeText)
            textSize = 16f
            setTypeface(Typeface.DEFAULT_BOLD)
            layoutParams = LinearLayout.LayoutParams(match(), wrap()).apply { topMargin = dp(18) }
        })
    }

    private fun headerWithImage(text: String, imageRes: Int, sizeDp: Int): LinearLayout =
        LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(mediaImage(imageRes, sizeDp).apply {
                layoutParams = LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp)).apply {
                    rightMargin = dp(12)
                }
            })
            addView(TextView(this@MainActivity).apply {
                this.text = text
                setTextColor(dark)
                textSize = 17f
                setTypeface(Typeface.DEFAULT_BOLD)
                layoutParams = LinearLayout.LayoutParams(0, wrap(), 1f)
            })
        }

    private fun mediaImage(imageRes: Int, sizeDp: Int): ImageView =
        ImageView(this).apply {
            setImageResource(imageRes)
            scaleType = ImageView.ScaleType.FIT_CENTER
            adjustViewBounds = true
            layoutParams = LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp))
        }

    private fun TextView.setTopDrawable(imageRes: Int, sizeDp: Int) {
        val drawable = resources.getDrawable(imageRes, theme)
        drawable.setBounds(0, 0, dp(sizeDp), dp(sizeDp))
        setCompoundDrawables(null, drawable, null, null)
        compoundDrawablePadding = dp(6)
    }

    private fun addSectionTitle(parent: LinearLayout, text: String, imageRes: Int? = null) {
        if (imageRes == null) {
            parent.addView(TextView(this).apply {
                this.text = text
                setTextColor(dark)
                textSize = 17f
                setTypeface(Typeface.DEFAULT_BOLD)
            })
            return
        }

        parent.addView(headerWithImage(text, imageRes, 72))
    }

    private fun addPlainSection(parent: LinearLayout, text: String, imageRes: Int? = null) {
        val sectionView: View = if (imageRes == null) {
            TextView(this).apply {
                this.text = text
                setTextColor(dark)
                textSize = 20f
                setTypeface(Typeface.DEFAULT_BOLD)
            }
        } else {
            headerWithImage(text, imageRes, 72).apply {
                gravity = Gravity.CENTER_VERTICAL
            }
        }
        sectionView.layoutParams = LinearLayout.LayoutParams(match(), wrap()).apply { topMargin = dp(20) }
        parent.addView(sectionView)
    }

    private fun softNote(text: String): TextView =
        TextView(this).apply {
            this.text = text
            setTextColor(dark)
            textSize = 15f
            background = rounded(cardSoft, 20f, line, 1)
            setPadding(dp(14), dp(14), dp(14), dp(14))
            setLineSpacing(dpF(2), 1f)
        }

    private fun overviewTile(title: String, chipText: String?, accentColor: Int): OverviewCardRefs {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            background = rounded(homeSurface, 16f, homeElevated, 1)
            layoutParams = LinearLayout.LayoutParams(match(), wrap()).apply { topMargin = dp(8) }
        }

        val accent = View(this).apply {
            background = rounded(accentColor, 3f, accentColor, 0)
            layoutParams = LinearLayout.LayoutParams(dp(3), match())
        }
        root.addView(accent)

        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(13), dp(12), dp(13), dp(12))
            layoutParams = LinearLayout.LayoutParams(0, wrap(), 1f)
        }

        val topRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(match(), wrap())
        }

        val titleView = TextView(this).apply {
            text = title
            setTextColor(homeText)
            textSize = 16f
            setTypeface(Typeface.DEFAULT_BOLD)
            layoutParams = LinearLayout.LayoutParams(0, wrap(), 1f)
        }
        topRow.addView(titleView)

        val chipView = chipText?.let {
            statusChip(it, homeElevated, accentColor).apply {
                textSize = 10f
                setPadding(dp(9), dp(5), dp(9), dp(5))
            }.also { topRow.addView(it) }
        }
        body.addView(topRow)

        val contentRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.TOP
            layoutParams = LinearLayout.LayoutParams(match(), wrap()).apply { topMargin = dp(9) }
        }

        val textColumn = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, wrap(), 1f)
        }

        val line1 = TextView(this).apply {
            setTextColor(homeText)
            textSize = 14f
            setTypeface(Typeface.DEFAULT, Typeface.NORMAL)
            layoutParams = LinearLayout.LayoutParams(match(), wrap())
        }
        val line2 = TextView(this).apply {
            setTextColor(homeText)
            textSize = 14f
            setTypeface(Typeface.DEFAULT, Typeface.NORMAL)
            layoutParams = LinearLayout.LayoutParams(match(), wrap()).apply { topMargin = dp(3) }
        }
        val footer = TextView(this).apply {
            setTextColor(homeSecondary)
            textSize = 12f
            layoutParams = LinearLayout.LayoutParams(match(), wrap()).apply { topMargin = dp(7) }
        }

        textColumn.addView(line1)
        textColumn.addView(line2)
        textColumn.addView(footer)
        contentRow.addView(textColumn)
        body.addView(contentRow)
        root.addView(body)

        return OverviewCardRefs(root, accent, titleView, chipView, line1, line2, footer)
    }

    private fun statusChip(text: String, fill: Int, textColor: Int): TextView =
        TextView(this).apply {
            this.text = text
            gravity = Gravity.CENTER
            setTextColor(textColor)
            textSize = 13f
            setTypeface(Typeface.DEFAULT_BOLD)
            background = rounded(fill, 20f, fill, 0)
            setPadding(dp(14), dp(8), dp(14), dp(8))
            layoutParams = LinearLayout.LayoutParams(wrap(), wrap()).apply { rightMargin = dp(8) }
        }

    private fun applyChipStyle(view: TextView, text: String, fill: Int, textColor: Int) {
        view.text = text
        view.setTextColor(textColor)
        view.background = rounded(fill, 20f, fill, 0)
    }

    private fun applyHomeChipStyle(view: TextView, text: String, accentColor: Int) {
        view.text = text
        view.setTextColor(accentColor)
        view.background = rounded(homeElevated, 20f, accentColor, 1)
    }

    private fun setHomeCardAccent(card: OverviewCardRefs, accentColor: Int) {
        card.accent.background = rounded(accentColor, 3f, accentColor, 0)
    }

    private fun actionRow(): LinearLayout =
        LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(match(), wrap()).apply { topMargin = dp(10) }
        }

    private fun actionButton(
        text: String,
        style: ActionStyle,
        weight: Float,
        onClick: () -> Unit,
    ): TextView =
        TextView(this).apply {
            this.text = text
            gravity = Gravity.CENTER
            textSize = 14f
            setTypeface(Typeface.DEFAULT_BOLD)
            minLines = 2
            val homeIconRes =
                when {
                    style == ActionStyle.HomeDanger -> R.drawable.quick_stop_all_icon
                    style == ActionStyle.HomePrimary &&
                        (text.contains("↑") || text.contains("в†‘") || text.contains("ВІДКРИТИ") || text.contains("Р’Р†Р”РљР ")) -> R.drawable.quick_open_all_icon
                    style == ActionStyle.HomePrimary &&
                        (text.contains("↓") || text.contains("в†“") || text.contains("ЗАКРИТИ") || text.contains("Р—РђРљР ")) -> R.drawable.quick_close_all_icon
                    else -> null
                }
            background = when (style) {
                ActionStyle.Primary -> rounded(green, 18f, green, 0)
                ActionStyle.Outline -> rounded(card, 18f, line, 1)
                ActionStyle.Warning -> rounded(orange, 18f, orange, 0)
                ActionStyle.HomePrimary -> rounded(card, 24f, line, 1)
                ActionStyle.HomeDanger -> rounded(card, 24f, line, 1)
            }
            setTextColor(
                when (style) {
                    ActionStyle.Primary -> Color.WHITE
                    ActionStyle.Outline -> greenDark
                    ActionStyle.Warning -> Color.WHITE
                    ActionStyle.HomePrimary -> greenDark
                    ActionStyle.HomeDanger -> red
                },
            )
            homeIconRes?.let {
                setTopDrawable(it, 40)
                minLines = 3
                compoundDrawablePadding = dp(8)
            }
            setPadding(dp(10), if (homeIconRes != null) dp(12) else dp(10), dp(10), dp(10))
            layoutParams = LinearLayout.LayoutParams(0, wrap(), weight).apply {
                leftMargin = dp(4)
                rightMargin = dp(4)
            }
            setOnClickListener { onClick() }
        }

    private fun homeQuickActionCard(
        imageRes: Int,
        text: String,
        style: ActionStyle,
        weight: Float,
        onClick: () -> Unit,
    ): LinearLayout =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = rounded(card, 24f, line, 1)
            layoutParams = LinearLayout.LayoutParams(0, wrap(), weight).apply {
                leftMargin = dp(5)
                rightMargin = dp(5)
            }
            setPadding(dp(12), dp(12), dp(12), dp(12))
            addView(mediaImage(imageRes, 44).apply {
                layoutParams = LinearLayout.LayoutParams(dp(44), dp(44)).apply {
                    bottomMargin = dp(8)
                }
            })
            addView(TextView(this@MainActivity).apply {
                this.text = text
                gravity = Gravity.CENTER
                textSize = 14f
                setTypeface(Typeface.DEFAULT_BOLD)
                setTextColor(if (style == ActionStyle.HomeDanger) red else dark)
            })
            setOnClickListener { onClick() }
        }

    private fun metricTile(icon: String, value: String, label: String, weight: Float): View =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = rounded(cardSoft, 18f, line, 1)
            setPadding(dp(8), dp(10), dp(8), dp(10))
            layoutParams = LinearLayout.LayoutParams(0, wrap(), weight).apply {
                leftMargin = dp(4)
                rightMargin = dp(4)
            }
            addView(TextView(this@MainActivity).apply {
                text = icon
                setTextColor(greenDark)
                textSize = 14f
                gravity = Gravity.CENTER
            })
            addView(TextView(this@MainActivity).apply {
                text = value
                setTextColor(dark)
                textSize = 14f
                setTypeface(Typeface.DEFAULT_BOLD)
                gravity = Gravity.CENTER
            })
            addView(TextView(this@MainActivity).apply {
                text = label
                setTextColor(gray)
                textSize = 11f
                gravity = Gravity.CENTER
            })
        }

    private fun addEditableField(parent: LinearLayout, label: String, value: String): EditText {
        parent.addView(TextView(this).apply {
            text = label
            setTextColor(dark)
            textSize = 13f
            setTypeface(Typeface.DEFAULT_BOLD)
            layoutParams = LinearLayout.LayoutParams(match(), wrap()).apply { topMargin = dp(10) }
        })
        val input = EditText(this).apply {
            setText(value)
            setTextColor(dark)
            textSize = 14f
            background = rounded(cardSoft, 16f, line, 1)
            setPadding(dp(12), dp(12), dp(12), dp(12))
            layoutParams = LinearLayout.LayoutParams(match(), wrap()).apply { topMargin = dp(6) }
        }
        parent.addView(input)
        return input
    }

    private fun addG2DarkEditableField(parent: LinearLayout, label: String, value: String): EditText {
        parent.addView(TextView(this).apply {
            text = label
            setTextColor(homeSecondary)
            textSize = 11f
            setTypeface(Typeface.DEFAULT_BOLD)
            layoutParams = LinearLayout.LayoutParams(match(), wrap()).apply { topMargin = dp(8) }
        })
        val input = EditText(this).apply {
            setText(value)
            setTextColor(homeText)
            setHintTextColor(homeSecondary)
            textSize = 13f
            background = rounded(homeElevated, 12f, homePrimary, 1)
            setPadding(dp(11), dp(9), dp(11), dp(9))
            layoutParams = LinearLayout.LayoutParams(match(), wrap()).apply { topMargin = dp(4) }
        }
        parent.addView(input)
        return input
    }

    private fun parseDoubleField(field: EditText): Double? {
        val raw = field.text?.toString()?.trim().orEmpty().replace(',', '.')
        return raw.toDoubleOrNull()
    }

    private fun homeMetricLine(device: String, temperature: String, humidity: String): CharSequence {
        return SpannableStringBuilder().apply {
            appendHomeMetricPart(device, homeSecondary, 0.9f, Typeface.BOLD)
            append("   ")
            appendHomeMetricPart("Темп. ", homeSecondary, 0.78f)
            appendHomeMetricPart(temperature, homeText, 1f, Typeface.BOLD)
            append("   ")
            appendHomeMetricPart("Волог. ", homeSecondary, 0.78f)
            appendHomeMetricPart(humidity, homeText, 1f, Typeface.BOLD)
        }
    }

    private fun SpannableStringBuilder.appendHomeMetricPart(
        value: String,
        color: Int,
        relativeSize: Float,
        style: Int = Typeface.NORMAL,
    ) {
        val start = length
        append(value)
        setSpan(ForegroundColorSpan(color), start, length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
        setSpan(RelativeSizeSpan(relativeSize), start, length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
        if (style != Typeface.NORMAL) {
            setSpan(StyleSpan(style), start, length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
    }

    private fun formatMetric(value: Double?): String {
        if (value == null) return "--"
        return String.format(Locale.US, "%.1f", value).removeSuffix(".0")
    }

    private fun formatMetricC(value: Double?): String = value?.let { "${formatMetric(it)}°C" } ?: "--"

    private fun formatPercent(value: Double?): String = value?.let { "${formatMetric(it)}%" } ?: "--"

    private fun formatUpdated(updatedAtMs: Long): String {
        val formatter = SimpleDateFormat("HH:mm:ss", Locale("uk", "UA"))
        return "Оновлено ${formatter.format(Date(updatedAtMs))}"
    }

    private fun isSnapshotStale(cached: CachedSnapshot?): Boolean {
        if (cached == null) return true
        val staleAfterMs = WidgetPrefs.firebaseStaleStateSec(this) * 1000L
        return System.currentTimeMillis() - cached.updatedAtMs > staleAfterMs
    }

    private fun formatCommandState(state: BridgeCommandState?): String {
        if (state == null) return "Команд ще не було."
        return buildString {
            append(commandStatusLabel(state.status))
            state.target?.let { append(" • $it") }
            state.firmwareCmd?.let { append(" ($it)") }
            if (!state.detail.isNullOrBlank()) {
                append('\n')
                append(normalizeDetail(state.detail))
            }
            append('\n')
            append(formatUpdated(state.updatedAtMs))
            append("\n\nЕтапи:\n")
            append(formatCommandStages(state))
        }
    }

    private fun formatCompactCommandState(state: BridgeCommandState?): String {
        if (state == null) return "Команд ще не було."
        return buildString {
            append(commandStatusLabel(state.status))
            state.target?.let { append("  •  $it") }
            append('\n')
            append(formatUpdated(state.updatedAtMs))
            val stages = state.history.map { it.status }.ifEmpty { listOf(state.status) }
            append("\nЕтапи: ")
            append(stages.takeLast(5).joinToString(" → "))
        }
    }

    private fun formatCommandStages(state: BridgeCommandState): String {
        val formatter = SimpleDateFormat("HH:mm:ss", Locale("uk", "UA"))
        val history = if (state.history.isNotEmpty()) {
            state.history
        } else {
            listOf(
                BridgeCommandStage(
                    status = state.status,
                    detail = state.detail,
                    updatedAtMs = state.updatedAtMs,
                ),
            )
        }
        return history.joinToString("\n") { stage ->
            "${formatter.format(Date(stage.updatedAtMs))}  ${commandStatusLabel(stage.status)}"
        }
    }

    private fun commandStatusLabel(status: String): String {
        return when (status) {
            "prepared_for_telegram" -> "Запит сформовано"
            "sent_to_telegram" -> "Надіслано в Telegram bridge"
            "sent_direct" -> "Надіслано напряму в Raspberry"
            "received_by_raspberry" -> "Доставлено контролеру"
            "validated" -> "Команду перевірено"
            "dispatched_to_http_control" -> "Передано в ESP32"
            "executing" -> "Виконується"
            "executed" -> "Команду виконано"
            "done" -> "ESP підтвердила команду"
            "unknown" -> "Результат уточнюється"
            "busy" -> "Механізм зайнятий"
            "expired" -> "Строк дії минув"
            "error" -> "Помилка"
            "rejected" -> "Відхилено"
            "failed" -> "Помилка"
            else -> status
        }
    }

    private fun normalizeDetail(detail: String?): String {
        if (detail.isNullOrBlank()) return ""
        return detail
            .replace("HTTP /control returned success; physical motion may continue in background", "HTTP /control підтвердив успіх; фізичний рух може ще тривати у фоні")
            .replace("Local ESP32 /control accepted request", "Локальний ESP32 прийняв /control")
            .replace("Command accepted by ESP32 controller", "ESP32 контролер прийняв команду")
            .replace("Configuration snapshot sent to Telegram bridge", "Параметри відправлено в Telegram bridge")
    }

    private fun prettyMode(value: String?): String {
        return when (value?.trim()?.lowercase(Locale.ROOT)) {
            "auto", "авто" -> "Авто"
            "manual", "ручний" -> "Ручний"
            null, "" -> "—"
            else -> value
        }
    }

    private fun prettyState(value: String?): String {
        return when (value?.trim()?.lowercase(Locale.ROOT)) {
            "pause", "пауза" -> "ПАУЗА"
            "open", "відкрито" -> "ВІДКРИТО"
            "close", "закрито" -> "ЗАКРИТО"
            "opening" -> "ВІДКРИВАЄТЬСЯ"
            "closing" -> "ЗАКРИВАЄТЬСЯ"
            null, "" -> "—"
            else -> value.uppercase(Locale("uk", "UA"))
        }
    }

    private fun prettyAlarm(value: String?): String {
        return when (value?.trim()?.lowercase(Locale.ROOT)) {
            "норма", "ok", "normal" -> "Норма ✅"
            null, "" -> "—"
            else -> value
        }
    }

    private fun isAlarmNormal(value: String?): Boolean =
        value?.trim()?.lowercase(Locale.ROOT) in setOf("норма", "ok", "normal")

    private fun prettyRouter(value: String?): String {
        return when (value?.trim()?.lowercase(Locale.ROOT)) {
            "ok", "connected", "підключено" -> "підключено"
            null, "" -> "—"
            else -> value
        }
    }

    private fun prettySource(source: String): String {
        return when (source) {
            "telegram_bridge" -> "Telegram bridge"
            "firebase_rtdb" -> "Firebase Realtime Database"
            "legacy_http_bootstrap" -> "Legacy HTTP bootstrap"
            else -> source
        }
    }

    private fun booleanLabel(value: Boolean?): String {
        return when (value) {
            true -> "так"
            false -> "ні"
            null -> "—"
        }
    }

    private fun maskKey(value: String): String {
        if (value.isBlank()) return "не задано"
        return if (value.length <= 10) value else "${value.take(6)}••••${value.takeLast(4)}"
    }

    private fun rounded(fill: Int, radiusDp: Float, strokeColor: Int, strokeDp: Int): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dpF(radiusDp.toInt())
            setColor(fill)
            if (strokeDp > 0) {
                setStroke(dp(strokeDp), strokeColor)
            }
        }

    private fun lightButtonText(accent: Int): Int {
        val amount = 0.38f
        return Color.rgb(
            (Color.red(accent) + (Color.red(homeText) - Color.red(accent)) * amount).toInt(),
            (Color.green(accent) + (Color.green(homeText) - Color.green(accent)) * amount).toInt(),
            (Color.blue(accent) + (Color.blue(homeText) - Color.blue(accent)) * amount).toInt(),
        )
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun dpF(value: Int): Float = value * resources.displayMetrics.density

    private fun match(): Int = ViewGroup.LayoutParams.MATCH_PARENT

    private fun wrap(): Int = ViewGroup.LayoutParams.WRAP_CONTENT

    private data class OverviewCardRefs(
        val root: LinearLayout,
        val accent: View,
        val title: TextView,
        val chip: TextView?,
        val line1: TextView,
        val line2: TextView,
        val footer: TextView,
    )

    private data class G1MetricTileRefs(
        val root: View,
        val value: TextView,
        val icon: G1MetricIconView,
    )

    private data class G1ZoneCardRefs(
        val root: LinearLayout,
        val modeChip: TextView,
        val status: TextView,
        val temperature: TextView,
        val humidity: TextView,
        val lastAction: TextView,
        val level: TextView,
    )

    private data class G1PanelRefs(
        val zone1: G1ZoneCardRefs,
        val zone2: G1ZoneCardRefs,
        val shadeBody: TextView,
        val controllerBody: TextView,
    )

    private data class G2PanelRefs(
        val zone: G1ZoneCardRefs,
        val controllerBody: TextView,
        val fridgeBody: TextView,
    )

    private data class G1HistoryPanelRefs(
        val status: TextView,
        val chart: G1HistoryChartView,
        val rangeButtons: Map<G1HistoryRange, TextView>,
        val archiveButton: TextView,
    )

    private data class G1InfoCardRefs(
        val root: LinearLayout,
        val body: TextView,
    )

    private data class AccordionRefs(
        val root: LinearLayout,
        val header: TextView,
        val body: TextView,
        val title: String,
    )

    private data class BatchCommand(
        val target: String,
        val action: String,
        val mode: String? = null,
        val extraParams: Map<String, Any?> = emptyMap(),
    )

    private enum class ActionStyle {
        Primary,
        Outline,
        Warning,
        HomePrimary,
        HomeDanger,
    }
}
