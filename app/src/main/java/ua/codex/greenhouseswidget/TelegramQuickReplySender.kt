package ua.codex.greenhouseswidget

import android.app.Notification
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.service.notification.StatusBarNotification
import android.util.Log

data class TelegramQuickReplyDispatchResult(
    val ok: Boolean,
    val detail: String,
)

object TelegramQuickReplySender {
    private const val TAG = "GHBridgeReply"

    @Volatile
    private var latestHandle: ReplyHandle? = null

    fun rememberIfPossible(sbn: StatusBarNotification) {
        if (!TelegramNotificationSync.isSupportedPackage(sbn.packageName)) {
            return
        }
        if (!looksLikeBridgeChat(sbn.notification)) {
            return
        }
        val actions = sbn.notification.actions.orEmpty()
        val context = TelegramNotificationListenerService.appContext
        val replyAction = findReplyAction(sbn.notification)
        if (replyAction == null) {
            Log.d(
                TAG,
                "reply_not_available key=${sbn.key} actions=${actions.size}",
            )
            context?.let {
                TelegramReplyDebugStore.record(
                    context = it,
                    stage = "reply_not_available",
                    detail = "Bridge notification was seen, but no reply action with RemoteInput was exposed by Telegram.",
                    notificationKey = sbn.key,
                    actionCount = actions.size,
                    remoteInputCount = 0,
                )
            }
            return
        }
        latestHandle = ReplyHandle(
            packageName = sbn.packageName,
            notificationKey = sbn.key,
            actionTitle = replyAction.title?.toString(),
            actionIntent = replyAction.actionIntent,
            remoteInputs = replyAction.remoteInputs?.toList()?.toTypedArray() ?: emptyArray(),
            updatedAtMs = System.currentTimeMillis(),
        )
        Log.d(
            TAG,
            "reply_ready key=${sbn.key} actions=${actions.size} remoteInputs=${latestHandle?.remoteInputs?.size ?: 0} title=${replyAction.title}",
        )
        context?.let {
            TelegramReplyDebugStore.record(
                context = it,
                stage = "reply_ready",
                detail = "Stored Telegram quick-reply handle for the bridge chat.",
                notificationKey = sbn.key,
                actionCount = actions.size,
                remoteInputCount = latestHandle?.remoteInputs?.size ?: 0,
                replyActionTitle = replyAction.title?.toString(),
            )
        }
        TelegramSyncDebugStore.record(
            context = context ?: return,
            stage = "reply_ready",
            detail = "Stored Telegram quick-reply action for bridge chat.",
            packageName = sbn.packageName,
            notificationKey = sbn.key,
        )
    }

    fun dispatchPreparedCommand(
        context: Context,
        prepared: PreparedCommand,
    ): TelegramQuickReplyDispatchResult {
        val handle = latestHandle
        if (handle == null) {
            Log.d(TAG, "reply_dispatch_blocked reason=no_handle cmd=${prepared.cmdId}")
            TelegramReplyDebugStore.record(
                context = context,
                stage = "dispatch_blocked_no_handle",
                detail = "No Telegram quick-reply handle is cached yet. Wait for a fresh bridge notification.",
            )
            return TelegramQuickReplyDispatchResult(
                ok = false,
                detail = "Немає активного bridge-сповіщення Telegram з reply-дією. Дочекайся свіжого повідомлення від мосту або відкрий чат бота один раз.",
            )
        }
        if (handle.remoteInputs.isEmpty()) {
            Log.d(TAG, "reply_dispatch_blocked reason=no_remote_inputs cmd=${prepared.cmdId}")
            TelegramReplyDebugStore.record(
                context = context,
                stage = "dispatch_blocked_no_remote_inputs",
                detail = "Telegram exposed a reply action, but it did not contain RemoteInput fields.",
                notificationKey = handle.notificationKey,
                actionCount = 1,
                remoteInputCount = 0,
                replyActionTitle = handle.actionTitle,
            )
            return TelegramQuickReplyDispatchResult(
                ok = false,
                detail = "Telegram reply-дія не містить полів для швидкої відповіді.",
            )
        }

        val intent = Intent().addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
        val results = Bundle()
        handle.remoteInputs.forEach { remoteInput ->
            results.putCharSequence(remoteInput.resultKey, prepared.packet)
        }
        RemoteInput.addResultsToIntent(handle.remoteInputs, intent, results)

        return runCatching {
            Log.d(
                TAG,
                "reply_dispatch_start cmd=${prepared.cmdId} key=${handle.notificationKey} remoteInputs=${handle.remoteInputs.size} title=${handle.actionTitle}",
            )
            handle.actionIntent.send(context, 0, intent)
            BridgeStore.saveCommandState(
                context,
                BridgeCommandState(
                    cmdId = prepared.cmdId,
                    status = "sent_to_telegram",
                    detail = "Команду відправлено через швидку відповідь Telegram. Raspberry скоро її підхопить.",
                    target = prepared.target,
                    action = prepared.action,
                    firmwareCmd = null,
                    updatedAtMs = System.currentTimeMillis(),
                ),
            )
            TelegramReplyDebugStore.record(
                context = context,
                stage = "dispatch_sent",
                detail = "Encrypted command was submitted to Telegram quick reply.",
                notificationKey = handle.notificationKey,
                actionCount = 1,
                remoteInputCount = handle.remoteInputs.size,
                replyActionTitle = handle.actionTitle,
            )
            TelegramQuickReplyDispatchResult(
                ok = true,
                detail = "Команду відправлено через швидку відповідь Telegram.",
            )
        }.getOrElse { error ->
            Log.w(TAG, "quick_reply_send_failed ${error.message}", error)
            TelegramReplyDebugStore.record(
                context = context,
                stage = "dispatch_failed",
                detail = error.message ?: "Telegram quick reply failed.",
                notificationKey = handle.notificationKey,
                actionCount = 1,
                remoteInputCount = handle.remoteInputs.size,
                replyActionTitle = handle.actionTitle,
            )
            TelegramQuickReplyDispatchResult(
                ok = false,
                detail = error.message ?: "Не вдалося відправити команду через швидку відповідь Telegram.",
            )
        }
    }

    fun hasReadyReplyChannel(): Boolean = latestHandle != null

    private fun looksLikeBridgeChat(notification: Notification): Boolean {
        val candidates = TelegramBridgeNotificationText.extractTextCandidates(notification)
        return candidates.any { BridgePacketIngestor.extractPacketTexts(it).isNotEmpty() }
    }

    private fun findReplyAction(notification: Notification): Notification.Action? {
        return notification.actions
            ?.firstOrNull { !it.remoteInputs.isNullOrEmpty() && it.actionIntent != null }
    }

    private data class ReplyHandle(
        val packageName: String,
        val notificationKey: String,
        val actionTitle: String?,
        val actionIntent: PendingIntent,
        val remoteInputs: Array<RemoteInput>,
        val updatedAtMs: Long,
    )
}
