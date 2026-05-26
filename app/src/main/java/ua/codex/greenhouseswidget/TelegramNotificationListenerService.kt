package ua.codex.greenhouseswidget

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log

class TelegramNotificationListenerService : NotificationListenerService() {
    companion object {
        private const val TAG = "GHBridge"
        @Volatile
        var appContext: android.content.Context? = null
            private set
    }

    override fun onListenerConnected() {
        appContext = applicationContext
        val active = activeNotifications?.toList().orEmpty()
        Log.d(
            TAG,
            "listener_connected active=${active.size} packages=${active.map { it.packageName }.distinct()}",
        )
        TelegramSyncDebugStore.record(
            context = applicationContext,
            stage = "listener_connected",
            detail = "Active notifications: ${active.size}",
        )
        active
            .filter { TelegramNotificationSync.isSupportedPackage(it.packageName) }
            ?.forEach { processNotification(it) }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        appContext = applicationContext
        Log.d(TAG, "notification_posted pkg=${sbn.packageName} key=${sbn.key}")
        processNotification(sbn)
    }

    private fun processNotification(sbn: StatusBarNotification) {
        if (!TelegramNotificationSync.isSupportedPackage(sbn.packageName)) {
            Log.d(TAG, "notification_skipped pkg=${sbn.packageName}")
            return
        }

        val candidates = TelegramBridgeNotificationText.extractTextCandidates(sbn.notification)
        val packetCandidates = candidates
            .flatMap { BridgePacketIngestor.extractPacketTexts(it) }
            .let(BridgePacketIngestor::sortPacketTexts)
        TelegramQuickReplySender.rememberIfPossible(sbn)
        Log.d(
            TAG,
            "notification_candidates pkg=${sbn.packageName} total=${candidates.size} packetLike=${packetCandidates.size} lengths=${candidates.map { it.length }}",
        )
        TelegramSyncDebugStore.record(
            context = applicationContext,
            stage = "notification_seen",
            detail = "Notification candidates scanned.",
            packageName = sbn.packageName,
            notificationKey = sbn.key,
            candidateLengths = candidates.map { it.length },
            packetCandidateLengths = packetCandidates.map { it.length },
        )
        if (packetCandidates.isEmpty()) {
            Log.d(TAG, "notification_no_packet_candidate key=${sbn.key}")
            TelegramSyncDebugStore.record(
                context = applicationContext,
                stage = "no_packet_candidate",
                detail = "No candidate text matched bridge packet markers.",
                packageName = sbn.packageName,
                notificationKey = sbn.key,
                candidateLengths = candidates.map { it.length },
                packetCandidateLengths = emptyList(),
            )
            return
        }

        var importedCount = 0
        for (candidate in packetCandidates) {
            if (TelegramNotificationSync.wasAlreadyProcessed(applicationContext, candidate)) {
                Log.d(TAG, "notification_duplicate key=${sbn.key}")
                TelegramSyncDebugStore.record(
                    context = applicationContext,
                    stage = "duplicate_packet",
                    detail = "Candidate already processed successfully earlier.",
                    packageName = sbn.packageName,
                    notificationKey = sbn.key,
                    candidateLengths = candidates.map { it.length },
                    packetCandidateLengths = packetCandidates.map { it.length },
                )
                continue
            }

            runCatching {
                BridgePacketIngestor.ingestNotificationPacket(applicationContext, candidate)
            }.onSuccess {
                Log.d(TAG, "notification_import_success key=${sbn.key}")
                TelegramNotificationSync.markProcessed(applicationContext, candidate)
                importedCount += 1
            }.onFailure { error ->
                Log.d(TAG, "notification_import_failed key=${sbn.key} error=${error.message}")
                TelegramSyncDebugStore.record(
                    context = applicationContext,
                    stage = "import_failed",
                    detail = error.message?.take(180) ?: "Unknown import failure.",
                    packageName = sbn.packageName,
                    notificationKey = sbn.key,
                    candidateLengths = candidates.map { it.length },
                    packetCandidateLengths = packetCandidates.map { it.length },
                )
            }
        }

        if (importedCount > 0) {
            TelegramSyncDebugStore.record(
                context = applicationContext,
                stage = "import_success",
                detail = "Imported $importedCount Telegram packet(s) into cache.",
                packageName = sbn.packageName,
                notificationKey = sbn.key,
                candidateLengths = candidates.map { it.length },
                packetCandidateLengths = packetCandidates.map { it.length },
            )
            GreenhousesWidgetUpdater.refreshAll(applicationContext)
        }
    }

    private fun looksLikeBridgePacket(text: String): Boolean {
        val trimmed = text.trim()
        return trimmed.startsWith("GHB1|") ||
            ("ciphertext_b64" in trimmed && "nonce_b64" in trimmed) ||
            ("\"type\":\"telemetry\"" in trimmed) ||
            ("\"type\":\"ack\"" in trimmed) ||
            ("\"type\":\"result\"" in trimmed)
    }
}
