package ua.codex.greenhouseswidget

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : Activity() {

    private lateinit var container: FrameLayout

    private lateinit var homeScreen: View
    private lateinit var zonesScreen: View
    private lateinit var commandsScreen: View
    private lateinit var moreScreen: View

    private lateinit var navHome: TextView
    private lateinit var navZones: TextView
    private lateinit var navCommands: TextView
    private lateinit var navMore: TextView

    private lateinit var zonesContent: LinearLayout
    private lateinit var tabG1: TextView
    private lateinit var tabG2: TextView
    private lateinit var tabTemp: TextView

    private lateinit var homeStatusChip: TextView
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

    private lateinit var bridgeCardText: TextView
    private lateinit var moreSystemAccordion: AccordionRefs
    private lateinit var moreUrlsAccordion: AccordionRefs
    private lateinit var moreKeysAccordion: AccordionRefs
    private lateinit var moreCacheAccordion: AccordionRefs
    private lateinit var moreDebugAccordion: AccordionRefs

    private var currentMainScreen = "home"
    private var currentZoneTab = "g1"

    private var latestSnapshot: CachedSnapshot? = null
    private var latestConfig: CachedConfigSnapshot? = null
    private var latestCommand: BridgeCommandState? = null
    private var commandHistory: List<BridgeCommandState> = emptyList()
    private var firebaseSubscription: FirebaseG2Repository.Subscription? = null
    private var firebaseCommandSubscription: FirebaseG2CommandRepository.Subscription? = null
    private var firebaseSystemStatusSubscription: FirebaseSystemStatusRepository.Subscription? = null
    private var latestSystemStatus: SystemStatusSnapshot? = null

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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WidgetPrefs.ensureDefaults(this)
        window.navigationBarColor = bg
        window.statusBarColor = bg

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(bg)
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
        applySystemInsets(root, bottomNav)

        showMainScreen("home")
        showZoneTab("g1")
        startFirebaseObservation()
        refreshLiveState(allowBootstrap = false)
    }

    override fun onResume() {
        super.onResume()
        startFirebaseObservation()
        refreshLiveState(allowBootstrap = false)
    }

    override fun onStop() {
        super.onStop()
        stopFirebaseObservation()
    }

    private fun buildHomeScreen(): View {
        val box = screenColumn()

        addTitle(box, "SOV.greenhouse V2")

        val statusCard = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = rounded(card, 4f, line, 1)
            elevation = dp(2).toFloat()
            setPadding(dp(16), dp(14), dp(16), dp(14))
            layoutParams = LinearLayout.LayoutParams(match(), wrap()).apply { topMargin = dp(14) }
        }

        val left = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, wrap(), 1f)
        }
        homeStatusChip = TextView(this).apply {
            setTextColor(greenDark)
            textSize = 15f
            setTypeface(Typeface.DEFAULT_BOLD)
        }
        homeUpdatedChip = TextView(this).apply {
            setTextColor(gray)
            textSize = 14f
            layoutParams = LinearLayout.LayoutParams(match(), wrap()).apply { topMargin = dp(8) }
        }
        left.addView(homeStatusChip)
        left.addView(homeUpdatedChip)

        homeBridgeChip = statusChip("Bridge OK", greenSoft, greenDark).apply {
            textSize = 14f
            setPadding(dp(12), dp(10), dp(12), dp(10))
        }

        statusCard.addView(left)
        statusCard.addView(homeBridgeChip)
        box.addView(statusCard)

        addPlainSection(box, "Огляд")

        homeG1Card = overviewTile("G1", "Ручний", R.drawable.greenhouse_icon)
        homeG2Card = overviewTile("G2", "Ручний", R.drawable.greenhouse_icon)
        homeTempCard = overviewTile("Темп. вузол", null, R.drawable.cucumber_icon)
        homeWatchdogCard = overviewTile("Спостерігач", "—", android.R.drawable.ic_menu_view)
        homeAdvisorCard = overviewTile("Кліматичний радник", "—", android.R.drawable.ic_menu_info_details)

        box.addView(homeG1Card.root)
        box.addView(homeG2Card.root)
        box.addView(homeTempCard.root)
        box.addView(homeWatchdogCard.root)
        box.addView(homeAdvisorCard.root)
        renderSystemStatusCards()

        addPlainSection(box, "Швидкі дії")

        val quickRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(match(), wrap()).apply {
                topMargin = dp(8)
                bottomMargin = dp(12)
            }
        }
        quickRow.addView(actionButton("↑\nG1\nВІДКРИТИ ВСІ", ActionStyle.HomePrimary, 1f) {
            dispatchCommand("g1", "full_open", "Відкрити всі зони G1")
        })
        quickRow.addView(actionButton("↓\nG1\nЗАКРИТИ ВСІ", ActionStyle.HomePrimary, 1f) {
            dispatchCommand("g1", "full_close", "Закрити всі зони G1")
        })
        quickRow.addView(actionButton("■\nG1\nСТОП ВСІ", ActionStyle.HomeDanger, 1f) {
            dispatchCommand("g1", "stop", "Зупинити всі зони G1")
        })
        box.addView(quickRow)

        return scrollWrap(box)
    }

    private fun buildZonesScreen(): View {
        val box = screenColumn()
        addTitle(box, "Зони / Контроль")

        val tabsCard = LinearLayout(this).apply {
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
        tabTemp = tabButton("Темп. вузол")

        tabsCard.addView(tabG1)
        tabsCard.addView(tabG2)
        tabsCard.addView(tabTemp)
        box.addView(tabsCard)

        zonesContent = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(match(), wrap())
        }
        box.addView(zonesContent)

        tabG1.setOnClickListener { showZoneTab("g1") }
        tabG2.setOnClickListener { showZoneTab("g2") }
        tabTemp.setOnClickListener { showZoneTab("temp") }

        return scrollWrap(box)
    }

    private fun buildCommandsScreen(): View {
        val box = screenColumn()
        addTitle(box, "Команди")

        val latestCard = cardContainer()
        addSectionTitle(latestCard, "Остання команда")
        latestCommandText = softNote("Команд ще не було.").apply {
            layoutParams = LinearLayout.LayoutParams(match(), wrap()).apply { topMargin = dp(10) }
        }
        latestCard.addView(latestCommandText)
        box.addView(latestCard)

        val historyCard = cardContainer()
        addSectionTitle(historyCard, "Останні 5")
        lastFiveText = softNote("Історія команд ще порожня.").apply {
            layoutParams = LinearLayout.LayoutParams(match(), wrap()).apply { topMargin = dp(10) }
        }
        historyCard.addView(lastFiveText)
        box.addView(historyCard)

        return scrollWrap(box)
    }

    private fun buildMoreScreen(): View {
        val box = screenColumn()
        addTitle(box, "Ще / Розширено")

        val bridgeCard = cardContainer()
        addSectionTitle(bridgeCard, "Telegram bridge")
        bridgeCardText = softNote("").apply {
            layoutParams = LinearLayout.LayoutParams(match(), wrap()).apply { topMargin = dp(10) }
        }
        bridgeCard.addView(bridgeCardText)

        bridgeCard.addView(
            actionButton("Оновити snapshot зараз", ActionStyle.Primary, 1f) {
                refreshLiveState(allowBootstrap = true)
                Toast.makeText(this, "Спробував підтягнути останній snapshot.", Toast.LENGTH_SHORT).show()
            }.apply {
                layoutParams = LinearLayout.LayoutParams(match(), dp(52)).apply { topMargin = dp(14) }
            },
        )

        bridgeCard.addView(
            actionButton("Відкрити legacy веб-вид", ActionStyle.Outline, 1f) {
                openLegacyWeb()
            }.apply {
                layoutParams = LinearLayout.LayoutParams(match(), dp(52)).apply { topMargin = dp(10) }
            },
        )

        box.addView(bridgeCard)

        moreSystemAccordion = moreAccordion("Параметри G1 / система")
        moreUrlsAccordion = moreAccordion("Резервний URL")
        moreKeysAccordion = moreAccordion("Ключі")
        moreCacheAccordion = moreAccordion("Кеш і імпорт")
        moreDebugAccordion = moreAccordion("Debug")

        box.addView(
            moreAccordion(
                "Розширене керування",
                listOf("Команди йдуть через Telegram quick reply.", "Потрібен активний bridge-чат і notification access."),
            ).root,
        )
        box.addView(moreSystemAccordion.root)
        box.addView(moreUrlsAccordion.root)
        box.addView(moreKeysAccordion.root)
        box.addView(moreCacheAccordion.root)
        box.addView(moreDebugAccordion.root)

        return scrollWrap(box)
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

        if (screen == "zones") {
            showZoneTab(currentZoneTab)
        }
    }

    private fun showZoneTab(tab: String) {
        currentZoneTab = tab
        latestSnapshot = BridgeStore.loadSnapshot(this) ?: latestSnapshot
        latestConfig = BridgeStore.loadConfigSnapshot(this) ?: latestConfig
        latestCommand = BridgeStore.loadCommandState(this) ?: latestCommand
        commandHistory = BridgeStore.loadCommandHistory(this).ifEmpty { commandHistory }
        zonesContent.removeAllViews()

        updateTabSelection(tabG1, tab == "g1")
        updateTabSelection(tabG2, tab == "g2")
        updateTabSelection(tabTemp, tab == "temp")

        when (tab) {
            "g1" -> buildG1Zones()
            "g2" -> buildG2Zones()
            "temp" -> buildTempNodeZones()
        }
    }

    private fun buildG1Zones() {
        val snapshot = latestSnapshot?.snapshot?.greenhouse1
        val config = latestConfig?.config?.greenhouse1 ?: Greenhouse1ConfigModel.DEFAULT

        zonesContent.addView(
            zoneCard(
                title = "Зона 1",
                headerImageRes = R.drawable.greenhouse_icon,
                temperature = formatMetricC(snapshot?.zone1?.temp),
                humidity = formatPercent(snapshot?.zone1?.humidity),
                state = prettyState(snapshot?.zone1?.state),
                mode = prettyMode(snapshot?.mode),
                onOpen = { dispatchCommand("g1.zone1", "step_open", "Відкрити Z1") },
                onClose = { dispatchCommand("g1.zone1", "step_close", "Закрити Z1") },
                onFullOpen = { dispatchCommand("g1.zone1", "full_open", "Відкрити Z1 повністю") },
                onFullClose = { dispatchCommand("g1.zone1", "full_close", "Закрити Z1 повністю") },
                onExtra = { dispatchCommand("g1.zone1", "extra_close", "Зробити дотяжку Z1") },
                parameterTitle = "Параметри зони 1",
                parameterBuilder = { buildZoneConfigPanel(config.zone1) { params ->
                    dispatchCommand("g1.zone1", "update_config", "Застосувати параметри зони 1", extraParams = params)
                } },
            ),
        )

        zonesContent.addView(
            zoneCard(
                title = "Зона 2",
                headerImageRes = R.drawable.greenhouse_icon,
                temperature = formatMetricC(snapshot?.zone2?.temp),
                humidity = formatPercent(snapshot?.zone2?.humidity),
                state = prettyState(snapshot?.zone2?.state),
                mode = prettyMode(snapshot?.mode),
                onOpen = { dispatchCommand("g1.zone2", "step_open", "Відкрити Z2") },
                onClose = { dispatchCommand("g1.zone2", "step_close", "Закрити Z2") },
                onFullOpen = { dispatchCommand("g1.zone2", "full_open", "Відкрити Z2 повністю") },
                onFullClose = { dispatchCommand("g1.zone2", "full_close", "Закрити Z2 повністю") },
                onExtra = { dispatchCommand("g1.zone2", "extra_close", "Зробити дотяжку Z2") },
                parameterTitle = "Параметри зони 2",
                parameterBuilder = { buildZoneConfigPanel(config.zone2) { params ->
                    dispatchCommand("g1.zone2", "update_config", "Застосувати параметри зони 2", extraParams = params)
                } },
            ),
        )

        zonesContent.addView(stageCard())
        zonesContent.addView(auxCard(snapshot?.shadeState, latestSnapshot?.updatedAtMs))
        zonesContent.addView(
            controllerCard(
                title = "G1 / Контролер",
                headerImageRes = R.drawable.greenhouse_icon,
                body = buildString {
                    appendLine("Режим: ${prettyMode(snapshot?.mode)}")
                    appendLine("Тривога: ${prettyAlarm(snapshot?.alarm)}")
                    appendLine("Вода: ${snapshot?.water?.takeIf { it.isNotBlank() } ?: "--"}")
                    appendLine("Маршрутизатор: ${prettyRouter(snapshot?.routerStatus)}")
                    append("URL: ${snapshot?.routerUrl ?: "--"}")
                },
                primary1 = "Авто" to { dispatchCommand("g1", "set_mode", "Перемкнути G1 в авто", mode = "auto") },
                primary2 = "Ручний" to { dispatchCommand("g1", "set_mode", "Перемкнути G1 у ручний режим", mode = "manual") },
                warning = "Стоп" to { dispatchCommand("g1", "stop", "Зупинити G1") },
                secondary1 = "Скинути тривогу" to { dispatchCommand("g1", "reset_alarm", "Скинути тривогу G1") },
                secondary2 = "Очистити Wi-Fi" to { dispatchCommand("g1", "clear_wifi", "Очистити Wi-Fi G1") },
            ),
        )
    }

    private fun buildG2Zones() {
        val snapshot = latestSnapshot?.snapshot?.greenhouse2
        val config = latestConfig?.config?.greenhouse2 ?: Greenhouse2ConfigModel.DEFAULT

        zonesContent.addView(
            controllerCard(
                title = "G2",
                headerImageRes = R.drawable.greenhouse_icon,
                body = buildString {
                    appendLine("Режим: ${prettyMode(snapshot?.mode)}")
                    appendLine("Стан: ${prettyState(snapshot?.state)}")
                    appendLine("Остання дія: ${snapshot?.lastAction?.takeIf { it.isNotBlank() } ?: "--"}")
                    appendLine("Маршрутизатор: ${prettyRouter(snapshot?.routerStatus)}")
                    append("URL: ${snapshot?.routerUrl ?: "--"}")
                },
                primary1 = "Авто" to { dispatchCommand("g2", "set_mode", "Перемкнути G2 в авто", mode = "auto") },
                primary2 = "Ручний" to { dispatchCommand("g2", "set_mode", "Перемкнути G2 у ручний режим", mode = "manual") },
                warning = "Стоп" to { dispatchCommand("g2", "stop", "Зупинити G2") },
                secondary1 = "Очистити Wi-Fi" to { dispatchCommand("g2", "clear_wifi", "Очистити Wi-Fi G2") },
                secondary2 = "Оновити статус" to { refreshLiveState(allowBootstrap = true) },
            ),
        )

        zonesContent.addView(
            zoneCard(
                title = "G2 / Люки",
                headerImageRes = R.drawable.greenhouse_icon,
                temperature = formatMetricC(snapshot?.temp),
                humidity = formatPercent(snapshot?.humidity),
                state = prettyState(snapshot?.state),
                mode = prettyMode(snapshot?.mode),
                onOpen = { dispatchCommand("g2", "step_open", "Відкрити G2") },
                onClose = { dispatchCommand("g2", "step_close", "Закрити G2") },
                onFullOpen = { dispatchCommand("g2", "full_open", "Відкрити G2 повністю") },
                onFullClose = { dispatchCommand("g2", "full_close", "Закрити G2 повністю") },
                onExtra = { dispatchCommand("g2", "extra_close", "Зробити дотяжку G2") },
                parameterTitle = "Параметри G2",
                parameterBuilder = { buildG2ConfigPanel(config) { params ->
                    dispatchCommand("g2", "update_config", "Застосувати параметри G2", extraParams = params)
                } },
            ),
        )

        zonesContent.addView(stageCard())
    }

    private fun buildTempNodeZones() {
        val snapshot = latestSnapshot?.snapshot?.temperatureNode

        zonesContent.addView(tempProbeCard("T3 / Термостат", snapshot?.sensor1))
        zonesContent.addView(tempProbeCard("T3-2 / Теплоносій", snapshot?.sensor2))
        zonesContent.addView(
            noteCard(
                buildString {
                    appendLine("Температурний вузол")
                    appendLine("Маршрутизатор: ${prettyRouter(snapshot?.routerStatus)}")
                    appendLine("URL: ${snapshot?.routerUrl ?: "--"}")
                    appendLine("RSSI: ${snapshot?.wifiRssi?.toString() ?: "--"}")
                    append("Примітка: ${snapshot?.note ?: "--"}")
                },
            ),
        )
    }

    private fun refreshLiveState(allowBootstrap: Boolean) {
        latestSnapshot = BridgeStore.loadSnapshot(this)
        latestConfig = BridgeStore.loadConfigSnapshot(this)
        latestCommand = BridgeStore.loadCommandState(this)
        commandHistory = BridgeStore.loadCommandHistory(this)

        renderHome()
        renderBridgeCard()
        renderCommands()
        if (currentMainScreen == "zones") {
            showZoneTab(currentZoneTab)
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
                                showZoneTab(currentZoneTab)
                            }
                        }
                    }
            }.start()
        }
    }

    private fun startFirebaseObservation() {
        if (!FirebaseRuntime.isConfigured(this)) return

        if (firebaseSubscription == null) {
            firebaseSubscription = FirebaseG2Repository.observeLatest(
                context = this,
                onSnapshot = { snapshot ->
                    container.post {
                        latestSnapshot = snapshot
                        renderHome()
                        renderBridgeCard()
                        renderCommands()
                        GreenhousesWidgetUpdater.refreshAll(
                            applicationContext,
                            preferFresh = false,
                        )
                        if (currentMainScreen == "zones") {
                            showZoneTab(currentZoneTab)
                        }
                    }
                },
                onError = { error ->
                    container.post {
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
                        renderCommands()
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
                        latestSystemStatus = snapshot
                        renderSystemStatusCards()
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
    }

    private fun stopFirebaseObservation() {
        firebaseSubscription?.close()
        firebaseSubscription = null
        firebaseCommandSubscription?.close()
        firebaseCommandSubscription = null
        firebaseSystemStatusSubscription?.close()
        firebaseSystemStatusSubscription = null
    }

    private fun renderHome() {
        val cached = latestSnapshot
        val snapshot = cached?.snapshot

        when (cached?.source) {
            "telegram_bridge" -> {
                homeStatusChip.text = "● Підключено"
                homeUpdatedChip.text = formatUpdated(cached.updatedAtMs)
                applyChipStyle(homeBridgeChip, "Bridge OK", greenSoft, greenDark)
            }
            "firebase_rtdb" -> {
                if (isSnapshotStale(cached)) {
                    homeStatusChip.text = "● Firebase stale"
                    homeUpdatedChip.text = "${formatUpdated(cached.updatedAtMs)} • Дані застарілі"
                    applyChipStyle(homeBridgeChip, "RTDB stale", orangeSoft, orange)
                } else {
                    homeStatusChip.text = "● Firebase"
                    homeUpdatedChip.text = formatUpdated(cached.updatedAtMs)
                    applyChipStyle(homeBridgeChip, "RTDB live", greenSoft, greenDark)
                }
            }
            "legacy_http_bootstrap" -> {
                homeStatusChip.text = "● Локально"
                homeUpdatedChip.text = formatUpdated(cached.updatedAtMs)
                applyChipStyle(homeBridgeChip, "HTTP fallback", purpleSoft, purple)
            }
            else -> {
                val hasAccess = TelegramNotificationSync.hasAccess(this)
                homeStatusChip.text = if (hasAccess) "● Очікуємо міст" else "● Немає доступу"
                homeUpdatedChip.text = "Оновлення ще не було"
                applyChipStyle(
                    homeBridgeChip,
                    if (hasAccess) "Чекаю snapshot" else "Telegram off",
                    if (hasAccess) greenSoft else orangeSoft,
                    if (hasAccess) greenDark else orange,
                )
            }
        }

        renderSystemStatusCards()

        if (snapshot == null) {
            homeG1Card.chip?.text = "—"
            homeG1Card.line1.text = "Ще немає даних."
            homeG1Card.line2.visibility = View.GONE
            homeG1Card.footer.text = "Стан: —    Аларм: —"

            homeG2Card.chip?.text = "—"
            homeG2Card.line1.text = "Ще немає даних."
            homeG2Card.line2.visibility = View.GONE
            homeG2Card.footer.text = "Стан: —    Аларм: —"

            homeTempCard.line1.text = "Ще немає даних."
            homeTempCard.line2.visibility = View.GONE
            homeTempCard.footer.text = "Стан: —    Помилок: —"
            return
        }

        homeG1Card.chip?.text = prettyMode(snapshot.greenhouse1.mode)
        homeG1Card.line1.text = "Z1   🌡  ${formatMetricC(snapshot.greenhouse1.zone1.temp)}      💧  ${formatPercent(snapshot.greenhouse1.zone1.humidity)}"
        homeG1Card.line2.text = "Z2   🌡  ${formatMetricC(snapshot.greenhouse1.zone2.temp)}      💧  ${formatPercent(snapshot.greenhouse1.zone2.humidity)}"
        homeG1Card.line2.visibility = View.VISIBLE
        homeG1Card.footer.text = "Стан: ${prettyState(snapshot.greenhouse1.zone1.state)} / ${prettyState(snapshot.greenhouse1.zone2.state)}    Аларм: ${prettyAlarm(snapshot.greenhouse1.alarm)}"

        homeG2Card.chip?.text = prettyMode(snapshot.greenhouse2.mode)
        homeG2Card.line1.text = "G2   🌡  ${formatMetricC(snapshot.greenhouse2.temp)}      💧  ${formatPercent(snapshot.greenhouse2.humidity)}"
        homeG2Card.line2.visibility = View.GONE
        homeG2Card.footer.text = "Стан: ${prettyState(snapshot.greenhouse2.state)}    Аларм: ${if ((snapshot.greenhouse2.sensorErrors ?: 0) > 0) "Помилка" else "Норма ✅"}"

        homeTempCard.line1.text = "T3     🌡  ${formatMetricC(snapshot.temperatureNode.sensor1.temp)}      💧  ${formatPercent(snapshot.temperatureNode.sensor1.humidity)}"
        homeTempCard.line2.text = "T3-2  🌡  ${formatMetricC(snapshot.temperatureNode.sensor2.temp)}      💧  ${formatPercent(snapshot.temperatureNode.sensor2.humidity)}"
        homeTempCard.line2.visibility = View.VISIBLE
        val errors = listOfNotNull(snapshot.temperatureNode.sensor1.errors, snapshot.temperatureNode.sensor2.errors).sum()
        homeTempCard.footer.text = "Стан: ${snapshot.temperatureNode.sensor1.state ?: snapshot.temperatureNode.note ?: "Норма ✅"}    Помилок: $errors"
    }

    private fun renderSystemStatusCards() {
        renderWatchdogCard(latestSystemStatus?.watchdogStatus, latestSystemStatus?.watchdogAlerts)
        renderAdvisorCard(latestSystemStatus?.advisorStatus, latestSystemStatus?.advisorReport)
    }

    private fun renderWatchdogCard(status: WatchdogStatus?, alerts: List<WatchdogAlert>?) {
        if (status == null && alerts == null) {
            homeWatchdogCard.chip?.text = "—"
            homeWatchdogCard.line1.text = "Дані ще не отримані"
            homeWatchdogCard.line2.visibility = View.GONE
            homeWatchdogCard.footer.text = "Очікуємо Firebase snapshot."
            return
        }

        homeWatchdogCard.chip?.text = when (status?.online) {
            true -> "online"
            false -> "offline"
            null -> "—"
        }
        homeWatchdogCard.line1.text = "online: ${booleanLabel(status?.online)}    MQTT: ${booleanLabel(status?.mqttConnected)}"
        val activeCount = status?.activeAlertsCount ?: alerts.orEmpty().size
        homeWatchdogCard.line2.text = "active_alerts_count: $activeCount"
        homeWatchdogCard.line2.visibility = View.VISIBLE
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
    }

    private fun renderAdvisorCard(status: AdvisorStatus?, report: AdvisorReport?) {
        if (status == null && report == null) {
            homeAdvisorCard.chip?.text = "—"
            homeAdvisorCard.line1.text = "Дані ще не отримані"
            homeAdvisorCard.line2.visibility = View.GONE
            homeAdvisorCard.footer.text = "Очікуємо Firebase snapshot."
            return
        }

        val source = report?.source ?: status?.source ?: "—"
        homeAdvisorCard.chip?.text = source
        homeAdvisorCard.line1.text = "Оновлено: ${report?.updatedAt ?: status?.updatedAt ?: "—"}"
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
        inlineCommandText?.text = formatCommandState(latestCommand)
    }

    private fun dispatchCommand(
        target: String,
        action: String,
        label: String,
        mode: String? = null,
        extraParams: Map<String, Any?> = emptyMap(),
    ) {
        runCatching {
            val prepared = BridgeCommandComposer.prepare(
                context = this,
                target = target,
                action = action,
                mode = mode,
                extraParams = extraParams,
            )
            Thread {
                if ((target.startsWith("g1") || target.startsWith("g2")) && FirebaseRuntime.isConfigured(this)) {
                    val firebaseResult = FirebaseG2CommandRepository.enqueue(
                        context = this,
                        prepared = prepared,
                        mode = mode,
                        extraParams = extraParams,
                    )
                    BridgeStore.saveCommandState(this, firebaseResult.state)
                    container.post {
                        if (!firebaseResult.ok) {
                            Toast.makeText(
                                this,
                                firebaseResult.state.detail ?: "Firebase queue rejected command.",
                                Toast.LENGTH_LONG,
                            ).show()
                        } else {
                            Toast.makeText(this, label, Toast.LENGTH_SHORT).show()
                            refreshLiveState(allowBootstrap = false)
                            scheduleLiveRefreshes()
                        }
                    }
                    if (firebaseResult.ok) {
                        return@Thread
                    }

                    saveLocalCommandFailure(
                        cmdId = prepared.cmdId,
                        target = target,
                        action = action,
                        detail = firebaseResult.state.detail
                            ?: "Firebase command queue rejected command.",
                    )
                    container.post {
                        refreshLiveState(allowBootstrap = false)
                        scheduleLiveRefreshes()
                    }
                    return@Thread
                }

                if (target.startsWith("g1") || target.startsWith("g2")) {
                    val detail = "Firebase недоступний або не налаштований для production-команд."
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
        val tempOpen = addEditableField(panel, "Температура відкривання", formatMetric(model.tempOpen))
        val tempStep = addEditableField(panel, "Крок температури", formatMetric(model.tempStep))
        val hystClose = addEditableField(panel, "Гістерезис закривання", formatMetric(model.hystClose))
        val maxTempCap = addEditableField(panel, "Верхня межа", formatMetric(model.maxTempCap))

        panel.addView(actionButton("Застосувати", ActionStyle.Primary, 1f) {
            val params = linkedMapOf<String, Any?>(
                "tempOpen" to parseDoubleField(tempOpen),
                "tempStep" to parseDoubleField(tempStep),
                "hystClose" to parseDoubleField(hystClose),
                "maxTempCap" to parseDoubleField(maxTempCap),
            )
            onApply(params)
        }.apply {
            layoutParams = LinearLayout.LayoutParams(match(), dp(48)).apply { topMargin = dp(10) }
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
        val tempOpen = addEditableField(panel, "Температура відкривання", formatMetric(model.tempOpen))
        val tempStep = addEditableField(panel, "Крок температури", formatMetric(model.tempStep))
        val hystClose = addEditableField(panel, "Гістерезис закривання", formatMetric(model.hystClose))
        val maxTempCap = addEditableField(panel, "Верхня межа", formatMetric(model.maxTempCap))
        val sensorMs = addEditableField(panel, "SensorMs", formatMetric(model.sensorSec))
        val moveMs = addEditableField(panel, "MoveMs", formatMetric(model.moveSec))
        val pauseMs = addEditableField(panel, "PauseMs", formatMetric(model.pauseSec))
        val initCloseMs = addEditableField(panel, "InitCloseMs", formatMetric(model.initCloseSec))
        val switchMs = addEditableField(panel, "SwitchMs", formatMetric(model.switchSec))
        val extraCloseMs = addEditableField(panel, "ExtraCloseMs", formatMetric(model.extraCloseSec))

        panel.addView(actionButton("Застосувати", ActionStyle.Primary, 1f) {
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
            layoutParams = LinearLayout.LayoutParams(match(), dp(48)).apply { topMargin = dp(10) }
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
        metrics.addView(metricTile("🌡", temperature, "Темп.", 1f))
        metrics.addView(metricTile("💧", humidity, "Вологість", 1f))
        metrics.addView(metricTile("⏸", state, "Стан", 1f))
        metrics.addView(metricTile("⚙", mode, "Режим", 1f))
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
            setTextColor(greenDark)
            textSize = 17f
            setTypeface(Typeface.DEFAULT_BOLD)
            background = rounded(cardSoft, 22f, line, 1)
            setPadding(dp(18), dp(18), dp(18), dp(18))
            layoutParams = LinearLayout.LayoutParams(match(), wrap())
        }
        val body = softNote(initialLines.joinToString("\n")).apply {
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

    private fun applySystemInsets(root: LinearLayout, bottomNav: View) {
        val navLayoutParams = bottomNav.layoutParams as LinearLayout.LayoutParams
        val baseBottomMargin = navLayoutParams.bottomMargin

        root.setOnApplyWindowInsetsListener { _, insets ->
            val bottomInset = insets.systemWindowInsetBottom
            navLayoutParams.bottomMargin = baseBottomMargin + bottomInset + dp(52)
            bottomNav.layoutParams = navLayoutParams
            insets
        }

        root.post { root.requestApplyInsets() }
    }

    private fun buildBottomNav(): View {
        val nav = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            background = rounded(card, 28f, line, 1)
            elevation = dp(8).toFloat()
            setPadding(dp(8), dp(8), dp(8), dp(8))
            layoutParams = LinearLayout.LayoutParams(match(), wrap()).apply {
                leftMargin = dp(12)
                rightMargin = dp(12)
                bottomMargin = dp(10)
            }
        }

        navHome = navItem("Головна", R.drawable.home_cucumber_icon)
        navZones = navItem("Зони", R.drawable.zones_greenhouse_icon)
        navCommands = navItem("Команди", android.R.drawable.ic_menu_agenda)
        navMore = navItem("Ще", android.R.drawable.ic_menu_more)

        nav.addView(navHome)
        nav.addView(navZones)
        nav.addView(navCommands)
        nav.addView(navMore)

        navHome.setOnClickListener { showMainScreen("home") }
        navZones.setOnClickListener { showMainScreen("zones") }
        navCommands.setOnClickListener { showMainScreen("commands") }
        navMore.setOnClickListener { showMainScreen("more") }

        return nav
    }

    private fun navItem(text: String, iconRes: Int? = null): TextView =
        TextView(this).apply {
            this.text = text
            gravity = Gravity.CENTER
            textSize = 12f
            setTextColor(gray)
            setLineSpacing(0f, 1f)
            layoutParams = LinearLayout.LayoutParams(0, wrap(), 1f).apply {
                leftMargin = dp(4)
                rightMargin = dp(4)
            }
            setPadding(dp(8), dp(8), dp(8), dp(8))
            iconRes?.let { setTopDrawable(it, 26) }
        }

    private fun updateNavSelection(view: TextView, selected: Boolean) {
        if (selected) {
            view.background = rounded(purple, 18f, purple, 0)
            view.setTextColor(Color.WHITE)
        } else {
            view.background = rounded(card, 18f, card, 0)
            view.setTextColor(gray)
        }
    }

    private fun tabButton(text: String): TextView =
        TextView(this).apply {
            this.text = text
            gravity = Gravity.CENTER
            textSize = 13f
            setTextColor(dark)
            setTypeface(Typeface.DEFAULT_BOLD)
            background = rounded(card, 18f, card, 0)
            layoutParams = LinearLayout.LayoutParams(0, dp(40), 1f).apply {
                leftMargin = dp(3)
                rightMargin = dp(3)
            }
        }

    private fun updateTabSelection(view: TextView, selected: Boolean) {
        if (selected) {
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

    private fun scrollWrap(content: View): ScrollView =
        ScrollView(this).apply {
            setBackgroundColor(bg)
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

    private fun overviewTile(title: String, chipText: String?, headerImageRes: Int? = null): OverviewCardRefs {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(card, 4f, line, 1)
            elevation = dp(2).toFloat()
            setPadding(dp(14), dp(14), dp(14), dp(14))
            layoutParams = LinearLayout.LayoutParams(match(), wrap()).apply { topMargin = dp(10) }
        }

        val topRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(match(), wrap())
        }

        val titleView = TextView(this).apply {
            text = title
            setTextColor(dark)
            textSize = 16f
            setTypeface(Typeface.DEFAULT_BOLD)
            layoutParams = LinearLayout.LayoutParams(0, wrap(), 1f)
        }
        topRow.addView(titleView)

        val chipView = chipText?.let {
            statusChip(it, greenSoft, greenDark).apply {
                textSize = 12f
                setPadding(dp(10), dp(6), dp(10), dp(6))
            }.also { topRow.addView(it) }
        }
        root.addView(topRow)

        val contentRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.TOP
            layoutParams = LinearLayout.LayoutParams(match(), wrap()).apply { topMargin = dp(12) }
        }

        if (headerImageRes != null) {
            contentRow.addView(mediaImage(headerImageRes, 80).apply {
                layoutParams = LinearLayout.LayoutParams(dp(80), dp(80)).apply {
                    rightMargin = dp(14)
                }
            })
        }

        val textColumn = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, wrap(), 1f)
        }

        val line1 = TextView(this).apply {
            setTextColor(blue)
            textSize = 16f
            setTypeface(Typeface.DEFAULT_BOLD)
            layoutParams = LinearLayout.LayoutParams(match(), wrap())
        }
        val line2 = TextView(this).apply {
            setTextColor(blue)
            textSize = 16f
            setTypeface(Typeface.DEFAULT_BOLD)
            layoutParams = LinearLayout.LayoutParams(match(), wrap()).apply { topMargin = dp(4) }
        }
        val footer = TextView(this).apply {
            setTextColor(dark)
            textSize = 14f
            layoutParams = LinearLayout.LayoutParams(match(), wrap()).apply { topMargin = dp(8) }
        }

        textColumn.addView(line1)
        textColumn.addView(line2)
        textColumn.addView(footer)
        contentRow.addView(textColumn)
        root.addView(contentRow)

        return OverviewCardRefs(root, titleView, chipView, line1, line2, footer)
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
            textSize = 13f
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
                textSize = 12f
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

    private fun parseDoubleField(field: EditText): Double? {
        val raw = field.text?.toString()?.trim().orEmpty().replace(',', '.')
        return raw.toDoubleOrNull()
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

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun dpF(value: Int): Float = value * resources.displayMetrics.density

    private fun match(): Int = ViewGroup.LayoutParams.MATCH_PARENT

    private fun wrap(): Int = ViewGroup.LayoutParams.WRAP_CONTENT

    private data class OverviewCardRefs(
        val root: LinearLayout,
        val title: TextView,
        val chip: TextView?,
        val line1: TextView,
        val line2: TextView,
        val footer: TextView,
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
