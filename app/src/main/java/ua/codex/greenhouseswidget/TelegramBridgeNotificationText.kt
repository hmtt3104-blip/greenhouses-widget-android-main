package ua.codex.greenhouseswidget

import android.app.Notification

object TelegramBridgeNotificationText {
    fun extractTextCandidates(notification: Notification): List<String> {
        val extras = notification.extras ?: return emptyList()
        val values = mutableListOf<String>()
        extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.let(values::add)
        extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.let(values::add)
        extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()?.let(values::add)
        extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
            ?.map { it?.toString().orEmpty() }
            ?.filter { it.isNotBlank() }
            ?.let(values::addAll)
        values.addAll(extractMessagingTexts(notification))
        val combined = values
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .joinToString("\n")
        if (combined.isNotBlank()) {
            values.add(combined)
        }
        return values
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .sortedByDescending { it.length }
    }

    private fun extractMessagingTexts(notification: Notification): List<String> {
        val extras = notification.extras ?: return emptyList()
        val values = mutableListOf<String>()
        Notification.MessagingStyle.Message
            .getMessagesFromBundleArray(extras.getParcelableArray(Notification.EXTRA_MESSAGES))
            ?.mapNotNull { it.text?.toString() }
            ?.filter { it.isNotBlank() }
            ?.let(values::addAll)
        Notification.MessagingStyle.Message
            .getMessagesFromBundleArray(extras.getParcelableArray(Notification.EXTRA_HISTORIC_MESSAGES))
            ?.mapNotNull { it.text?.toString() }
            ?.filter { it.isNotBlank() }
            ?.let(values::addAll)
        return values
    }
}
