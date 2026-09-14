package ua.codex.greenhouseswidget

import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import ua.codex.greenhouseswidget.databinding.ActivityTelegramPacketImportBinding

class TelegramPacketImportActivity : AppCompatActivity() {
    private lateinit var binding: ActivityTelegramPacketImportBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityTelegramPacketImportBinding.inflate(layoutInflater)
        setContentView(binding.root)
        window.statusBarColor = Color.parseColor("#0A0F18")
        window.navigationBarColor = Color.parseColor("#0A0F18")
        window.decorView.systemUiVisibility = 0
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isStatusBarContrastEnforced = false
            window.isNavigationBarContrastEnforced = false
        }

        binding.openAppButton.setOnClickListener {
            startActivity(Intent(this, MainActivity::class.java))
            finish()
        }

        binding.closeButton.setOnClickListener {
            finish()
        }

        handleIncomingIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent) {
        val sharedText = when (intent.action) {
            Intent.ACTION_SEND -> intent.getStringExtra(Intent.EXTRA_TEXT)
            Intent.ACTION_PROCESS_TEXT -> intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString()
            else -> null
        }?.trim()

        if (sharedText.isNullOrBlank()) {
            renderResult(
                title = getString(R.string.packet_import_empty_title),
                detail = getString(R.string.packet_import_empty_detail),
                isError = true,
            )
            return
        }

        runCatching {
            BridgePacketIngestor.ingestAnyText(this, sharedText)
        }.onSuccess { message ->
            GreenhousesWidgetUpdater.refreshAll(this)
            renderResult(
                title = getString(R.string.packet_import_success_title),
                detail = message,
                isError = false,
            )
        }.onFailure { error ->
            renderResult(
                title = getString(R.string.packet_import_error_title),
                detail = error.message ?: getString(R.string.packet_import_error_detail),
                isError = true,
            )
        }
    }

    private fun renderResult(title: String, detail: String, isError: Boolean) {
        binding.resultTitle.text = title
        binding.resultDetail.text = detail
        binding.resultState.text = if (isError) {
            getString(R.string.packet_import_state_error)
        } else {
            getString(R.string.packet_import_state_ok)
        }
        binding.resultState.setTextColor(
            Color.parseColor(if (isError) "#FF6464" else "#41C46A"),
        )
        binding.resultState.setBackgroundResource(
            if (isError) R.drawable.import_status_error else R.drawable.import_status_success,
        )
    }
}
