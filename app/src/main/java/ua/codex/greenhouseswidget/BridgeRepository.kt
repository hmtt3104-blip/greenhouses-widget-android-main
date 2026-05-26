package ua.codex.greenhouseswidget

import android.content.Context

object BridgeRepository {
    fun loadLatest(context: Context): CachedSnapshot {
        return BridgeStore.loadSnapshot(context)
            ?: bootstrapFromFirebase(context)
            ?: bootstrapFromLegacyHttp(context)
    }

    fun refreshLatest(context: Context): CachedSnapshot {
        return bootstrapFromFirebase(context)
            ?: BridgeStore.loadSnapshot(context)
            ?: bootstrapFromLegacyHttp(context)
    }

    fun bootstrapFromFirebase(context: Context): CachedSnapshot? {
        return FirebaseG2Repository.fetchLatest(context)
    }

    fun bootstrapFromLegacyHttp(context: Context): CachedSnapshot {
        val snapshot = GreenhousesApi.load(context)
        val source = "legacy_http_bootstrap"
        BridgeStore.saveSnapshot(context, snapshot, source)
        return requireNotNull(BridgeStore.loadSnapshot(context))
    }

    fun latestCommandState(context: Context): BridgeCommandState? = BridgeStore.loadCommandState(context)

    fun commandHistory(context: Context): List<BridgeCommandState> = BridgeStore.loadCommandHistory(context)

    fun latestConfigSnapshot(context: Context): CachedConfigSnapshot? = BridgeStore.loadConfigSnapshot(context)

    fun ingestEncryptedPacket(context: Context, packetText: String): String {
        return BridgePacketIngestor.ingestEncryptedPacket(context, packetText)
    }

    fun clear(context: Context) {
        BridgeStore.clear(context)
    }
}
