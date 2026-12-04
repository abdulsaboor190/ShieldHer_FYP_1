package com.shieldher.dashboard.debug

import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.Intent
import com.shieldher.dashboard.common.DebugRegistry
import com.shieldher.dashboard.common.DemoState

/**
 * Debug-only Application subclass that registers developer tools and restores
 * persisted demo-mode state across restarts. Never compiled into release builds.
 */
class DebugApplication : Application() {

    override fun onCreate() {
        super.onCreate()

        DebugRegistry.sectionTitle = "Developer tools (debug build only)"
        DebugRegistry.demoBannerText = "Demo data: not real evidence"
        synchronized(DebugRegistry.settingsEntries) {
            DebugRegistry.settingsEntries.clear()
            DebugRegistry.settingsEntries.add(
                DebugRegistry.Entry(
                    title = "Demo tools",
                    subtitle = "Load, reset, or remove synthetic demo data",
                    onClick = { ctx ->
                        val intent = Intent(ctx, DemoToolsActivity::class.java)
                        if (ctx !is Activity) {
                            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        ctx.startActivity(intent)
                    }
                )
            )
        }

        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        DemoState.active = prefs.getBoolean(KEY_DEMO_ACTIVE, false)
    }

    companion object {
        const val PREFS_NAME = "shieldher_debug"
        const val KEY_DEMO_ACTIVE = "demo_active"
    }
}
