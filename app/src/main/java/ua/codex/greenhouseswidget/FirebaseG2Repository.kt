package ua.codex.greenhouseswidget

import android.content.Context
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.ValueEventListener
import org.json.JSONObject
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

object FirebaseG2Repository {
    private const val SOURCE = "firebase_rtdb"
    private const val FETCH_TIMEOUT_MS = 4000L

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

        val g1Json = fetchJson(g1Reference) ?: JSONObject()
        val g2Json = fetchJson(g2Reference) ?: JSONObject()
        if (g1Json.length() == 0 && g2Json.length() == 0) return null

        val combined = SnapshotJson.parseCombinedSnapshot(g1Json, g2Json)
        BridgeStore.saveSnapshot(context, combined, SOURCE)
        return BridgeStore.loadSnapshot(context)
    }

    fun observeLatest(
        context: Context,
        onSnapshot: (CachedSnapshot) -> Unit,
        onError: (Throwable) -> Unit = {},
    ): Subscription? {
        val g1Reference = g1LatestReference(context) ?: return null
        val g2Reference = g2LatestReference(context) ?: return null

        var latestG1 = JSONObject()
        var latestG2 = JSONObject()

        fun emitCombined() {
            if (latestG1.length() == 0 && latestG2.length() == 0) return
            val combined = SnapshotJson.parseCombinedSnapshot(latestG1, latestG2)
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

        g1Reference.addValueEventListener(g1Listener)
        g2Reference.addValueEventListener(g2Listener)
        return Subscription(
            closers = listOf(
                { g1Reference.removeEventListener(g1Listener) },
                { g2Reference.removeEventListener(g2Listener) },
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
