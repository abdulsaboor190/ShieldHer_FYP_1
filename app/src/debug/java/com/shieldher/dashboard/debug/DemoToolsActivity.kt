package com.shieldher.dashboard.debug

import android.content.Context
import android.os.Bundle
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.google.android.material.button.MaterialButton
import com.shieldher.R
import com.shieldher.dashboard.common.DemoState
import com.shieldher.dashboard.data.ServiceLocator
import com.shieldher.vault.data.EvidenceRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Debug-only developer tools screen for seeding, resetting, and removing
 * synthetic demo data, plus flipping a byte on demo items. Never compiled into release builds.
 */
class DemoToolsActivity : AppCompatActivity() {

    private lateinit var statusText: TextView
    private lateinit var messageText: TextView
    private lateinit var btnLoadAndEnable: MaterialButton
    private lateinit var btnReset: MaterialButton
    private lateinit var btnRemoveAndDisable: MaterialButton
    private lateinit var tamperContainer: LinearLayout

    private lateinit var seeder: DemoSeeder
    private lateinit var vaultRepo: EvidenceRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        ServiceLocator.init(applicationContext)
        vaultRepo = EvidenceRepository(applicationContext)
        seeder = DemoSeeder(
            intake = { stream, mime, label -> vaultRepo.intake(stream, mime, label).id },
            caseRepository = ServiceLocator.caseRepository,
            evidenceGateway = ServiceLocator.evidenceGateway,
            verificationSession = ServiceLocator.verificationSession
        )

        val pad = resources.getDimensionPixelSize(R.dimen.sh_space_16)
        val gap = resources.getDimensionPixelSize(R.dimen.sh_space_12)

        val scroll = ScrollView(this).apply {
            setBackgroundColor(ContextCompat.getColor(this@DemoToolsActivity, R.color.sh_background))
        }
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
        }

        val title = TextView(this).apply {
            text = "Demo tools (debug only)"
            setTextAppearance(R.style.ShieldHer_TextAppearance_Title)
            setTextColor(ContextCompat.getColor(this@DemoToolsActivity, R.color.sh_text))
        }
        container.addView(title)

        statusText = TextView(this).apply {
            setPadding(0, gap, 0, gap)
            setTextAppearance(R.style.ShieldHer_TextAppearance_Body)
            setTextColor(ContextCompat.getColor(this@DemoToolsActivity, R.color.sh_text))
        }
        container.addView(statusText)

        btnLoadAndEnable = MaterialButton(this).apply {
            text = "Load demo data and turn demo mode on"
            setOnClickListener { runAction(enableDemo = true) { seeder.resetAndSeed() } }
        }
        container.addView(btnLoadAndEnable)

        btnReset = MaterialButton(this).apply {
            text = "Reset demo data"
            setOnClickListener { runAction(enableDemo = null) { seeder.resetAndSeed() } }
        }
        container.addView(btnReset)

        btnRemoveAndDisable = MaterialButton(this).apply {
            text = "Remove demo data and turn demo mode off"
            setOnClickListener { runAction(enableDemo = false) { seeder.removeDemoData() } }
        }
        container.addView(btnRemoveAndDisable)

        messageText = TextView(this).apply {
            setPadding(0, gap, 0, gap)
            setTextAppearance(R.style.ShieldHer_TextAppearance_BodySmall)
            setTextColor(ContextCompat.getColor(this@DemoToolsActivity, R.color.sh_text_secondary))
        }
        container.addView(messageText)

        val tamperHeader = TextView(this).apply {
            text = "Tamper demo (demo items only)"
            setPadding(0, pad, 0, gap / 2)
            setTextAppearance(R.style.ShieldHer_TextAppearance_Title)
            setTextColor(ContextCompat.getColor(this@DemoToolsActivity, R.color.sh_text))
        }
        container.addView(tamperHeader)

        val tamperHint = TextView(this).apply {
            text = "Open the item in the app and tap Verify to see \"Changed or unreadable since saved\"."
            setPadding(0, 0, 0, gap)
            setTextAppearance(R.style.ShieldHer_TextAppearance_BodySmall)
            setTextColor(ContextCompat.getColor(this@DemoToolsActivity, R.color.sh_text_secondary))
        }
        container.addView(tamperHint)

        tamperContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        container.addView(tamperContainer)

        scroll.addView(container)
        setContentView(scroll)

        refreshStatus()
    }

    private fun runAction(enableDemo: Boolean?, action: suspend () -> Unit) {
        setBusy(true)
        messageText.text = "Working..."
        lifecycleScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    action()
                }
                if (enableDemo != null) {
                    DemoState.active = enableDemo
                    getSharedPreferences(DebugApplication.PREFS_NAME, Context.MODE_PRIVATE)
                        .edit()
                        .putBoolean(DebugApplication.KEY_DEMO_ACTIVE, enableDemo)
                        .apply()
                }
                messageText.text = "Done."
            } catch (_: Exception) {
                messageText.text = "Operation failed. Please try again."
            } finally {
                setBusy(false)
                refreshStatus()
            }
        }
    }

    private fun refreshStatus() {
        lifecycleScope.launch {
            val (demoItems, demoCases, tamperRows) = withContext(Dispatchers.IO) {
                val allDemo = ServiceLocator.evidenceGateway.observeEvidence().first()
                    .filter { TamperTool.canTamper(it) }
                val cases = ServiceLocator.caseRepository.observeCases().first()
                    .count { it.isDemo }
                val rows = allDemo.map { item ->
                    val integrity = vaultRepo.verifyIntegrityDetailed(item.id)
                    item to integrity
                }
                Triple(allDemo.size, cases, rows)
            }
            val modeLabel = if (DemoState.active) "ON" else "OFF"
            statusText.text = "Demo mode: $modeLabel\nDemo evidence items: $demoItems\nDemo cases: $demoCases"

            tamperContainer.removeAllViews()
            if (tamperRows.isEmpty()) {
                val emptyView = TextView(this@DemoToolsActivity).apply {
                    text = "No demo items loaded."
                    setTextAppearance(R.style.ShieldHer_TextAppearance_BodySmall)
                    setTextColor(ContextCompat.getColor(this@DemoToolsActivity, R.color.sh_text_secondary))
                }
                tamperContainer.addView(emptyView)
            } else {
                val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
                val gap = resources.getDimensionPixelSize(R.dimen.sh_space_8)
                for ((item, integrity) in tamperRows) {
                    val row = LinearLayout(this@DemoToolsActivity).apply {
                        orientation = LinearLayout.VERTICAL
                        setPadding(0, gap, 0, gap)
                    }
                    val info = TextView(this@DemoToolsActivity).apply {
                        val timeText = fmt.format(Date(item.receiptTimeEpochMillis))
                        text = "${item.mimeType} • $timeText • ${integrity.name}"
                        setTextAppearance(R.style.ShieldHer_TextAppearance_Body)
                        setTextColor(ContextCompat.getColor(this@DemoToolsActivity, R.color.sh_text))
                    }
                    val btnFlip = MaterialButton(this@DemoToolsActivity).apply {
                        text = "Flip one byte (press again to undo)"
                        setOnClickListener {
                            runAction(enableDemo = null) {
                                val target = TamperTool.resolveStoredFile(this@DemoToolsActivity, item)
                                    ?: throw IllegalStateException("Demo file unavailable")
                                TamperTool.flipByte(target)
                            }
                        }
                    }
                    row.addView(info)
                    row.addView(btnFlip)
                    tamperContainer.addView(row)
                }
            }
        }
    }

    private fun setBusy(busy: Boolean) {
        btnLoadAndEnable.isEnabled = !busy
        btnReset.isEnabled = !busy
        btnRemoveAndDisable.isEnabled = !busy
    }
}
