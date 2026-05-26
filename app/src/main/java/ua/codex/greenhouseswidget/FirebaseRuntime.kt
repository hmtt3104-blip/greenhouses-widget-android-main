package ua.codex.greenhouseswidget

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.database.FirebaseDatabase

object FirebaseRuntime {
    private const val APP_NAME = "greenhouses-g2-manual"

    fun isConfigured(context: Context): Boolean = firebaseApp(context) != null

    fun database(context: Context): FirebaseDatabase? {
        val app = firebaseApp(context) ?: return null
        return FirebaseDatabase.getInstance(app)
    }

    private fun firebaseApp(context: Context): FirebaseApp? {
        FirebaseApp.getApps(context).firstOrNull { it.name == FirebaseApp.DEFAULT_APP_NAME }?.let {
            return it
        }

        FirebaseApp.initializeApp(context)?.let { return it }

        if (!WidgetPrefs.firebaseConfigured(context)) {
            return null
        }

        FirebaseApp.getApps(context).firstOrNull { it.name == APP_NAME }?.let { return it }

        val options = FirebaseOptions.Builder()
            .setProjectId(WidgetPrefs.firebaseProjectId(context))
            .setApplicationId(WidgetPrefs.firebaseAppId(context))
            .setApiKey(WidgetPrefs.firebaseApiKey(context))
            .setDatabaseUrl(WidgetPrefs.firebaseDatabaseUrl(context))
            .build()

        return FirebaseApp.initializeApp(context, options, APP_NAME)
    }
}
