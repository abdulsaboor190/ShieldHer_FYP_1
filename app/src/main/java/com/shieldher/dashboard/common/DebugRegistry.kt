package com.shieldher.dashboard.common

import android.content.Context
import java.util.Collections

/**
 * Thread-safe registry for developer tools and demo hooks.
 * Empty by default in production; populated only in debug builds.
 */
object DebugRegistry {

    class Entry(
        val title: String,
        val subtitle: String?,
        val onClick: (Context) -> Unit
    )

    @Volatile
    var sectionTitle: String? = null

    @Volatile
    var demoBannerText: String? = null

    val settingsEntries: MutableList<Entry> = Collections.synchronizedList(mutableListOf())
}
