package ua.codex.greenhouseswidget

import android.content.Context
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.ValueEventListener
import org.json.JSONObject
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

object FirebaseG2Repository {
    private const val SOURCE = "firebase_rtdb"
    private const val FETCH_TIMEOUT_MS = 4000L
    private val fetchExecutor = Executors.newFixedThreadPool(3)

    data class Subscription(
        private val closers: List<() -> Unit>,
    ) {
        fun close() {
            closers.forEach { it.invoke() }
        }
    }

    fun fetchLatest(context: Context): CachedSnapshot? {
        val g1Reference = g1LatestReference(context) ?: return null
        val g2Reference = g2LatestReference(context) ?: return null
        val t3Reference = FirebaseRuntime.database(context)?.getReference("greenhouses/t3/state")

        val g1 = fetchExecutor.submit<JSONObject?> { fetchJson(g1Reference) }
        val g2 = fetchExecutor.submit<JSONObject?> { fetchJson(g2Reference) }
        val t3 = t3Reference?.let { reference -> fetchExecutor.submit<JSONObject?> { fetchJson(reference) } }
        val g1Json = g1.get() ?: JSONObject()
        val g2Json = g2.get() ?: JSONObject()
        if (g1Json.length() == 0 && g2Json.length() == 0) return null

        val combined = SnapshotJson.parseCombinedSnapshot(g1Json, g2Json, t3?.get() ?: JSONObject())
        BridgeStore.saveSnapshot(context, combined, SOURCE)
        return BridgeStore.loadSnapshot(context)
    }

    fun observeLatest(
        context: Context,
        onSnapshot: (CachedSnapshot) -> Unit,
        onError: (Throwable) -> Unit = {},
        onHeartbeat: (Long) -> Unit = {},
    ): Subscription? {
        val g1Reference = g1LatestReference(context) ?: return null
        val g2Reference = g2LatestReference(context) ?: return null
        val t3Reference = FirebaseRuntime.database(context)?.getReference("greenhouses/t3/state")

        var latestG1 = JSONObject()
        var latestG2 = JSONObject()
        var latestT3 = JSONObject()

        fun emitCombined() {
            if (latestG1.length() == 0 && latestG2.length() == 0) return
            val bridgeHeartbeat = listOf(latestG1, latestG2).mapNotNull {
                runCatching { java.time.Instant.parse(it.getString("updated_at")).toEpochMilli() }.getOrNull()
            }.maxOrNull() ?: 0L
            onHeartbeat(bridgeHeartbeat)
            val combined = SnapshotJson.parseCombinedSnapshot(latestG1, latestG2, latestT3)
            BridgeStore.saveSnapshot(context, combined, SOURCE)
            BridgeStore.loadSnapshot(context)?.let(onSnapshot)
        }

        val g1Listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                latestG1 = snapshot.toJsonObject()
                emitCombined()
            }

            override fun onCancelled(error: DatabaseError) {
                onError(RuntimeException(error.message))
            }
        }
        val g2Listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                latestG2 = snapshot.toJsonObject()
                emitCombined()
            }

            override fun onCancelled(error: DatabaseError) {
                onError(RuntimeException(error.message))
            }
        }
        val t3Listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                latestT3 = snapshot.toJsonObject()
                emitCombined()
            }
            override fun onCancelled(error: DatabaseError) = Unit
        }

        g1Reference.addValueEventListener(g1Listener)
        g2Reference.addValueEventListener(g2Listener)
        t3Reference?.addValueEventListener(t3Listener)
        return Subscription(
            closers = listOf(
                { g1Reference.removeEventListener(g1Listener) },
                { g2Reference.removeEventListener(g2Listener) },
                { t3Reference?.removeEventListener(t3Listener) },
            ),
        )
    }

    private fun fetchJson(reference: DatabaseReference): JSONObject? {
        val task = reference.get()
        val latch = CountDownLatch(1)
        var snapshotJson: JSONObject? = null
        var failure: Throwable? = null

        task.addOnSuccessListener { snapshot ->
            snapshotJson = snapshot.toJsonObject()
            latch.countDown()
        }.addOnFailureListener { error ->
            failure = error
            latch.countDown()
        }

        if (!latch.await(FETCH_TIMEOUT_MS, TimeUnit.MILLISECONDS)) {
            return null
        }
        if (failure != null) {
            return null
        }
        return snapshotJson
    }

    private fun g1LatestReference(context: Context): DatabaseReference? {
        val database = FirebaseRuntime.database(context) ?: return null
        return database.getReference(WidgetPrefs.firebaseG1LatestPath(context))
    }

    private fun g2LatestReference(context: Context): DatabaseReference? {
        val database = FirebaseRuntime.database(context) ?: return null
        return database.getReference(WidgetPrefs.firebaseG2LatestPath(context))
    }

    private fun DataSnapshot.toJsonObject(): JSONObject {
        val value = value ?: return JSONObject()
        return (JSONObject.wrap(value) as? JSONObject) ?: JSONObject()
    }
}
