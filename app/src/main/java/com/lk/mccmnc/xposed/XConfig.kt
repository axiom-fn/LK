package com.lk.mccmnc.xposed

import com.lk.mccmnc.core.Config
import com.lk.mccmnc.core.MODULE_PKG
import com.lk.mccmnc.core.XPrefs
import de.robv.android.xposed.XSharedPreferences

/**
 * Reads the shared config from inside a hooked process.
 *
 * Uses LSPosed remote preferences (XSharedPreferences). We throttle reload() so we
 * are not hitting the prefs file on every telephony call, but still pick up edits
 * from the app / WebUI within [RELOAD_MS].
 */
object XConfig {
    private const val RELOAD_MS = 2000L

    private val prefs: XSharedPreferences by lazy {
        XSharedPreferences(MODULE_PKG, XPrefs.PREFS).apply { makeWorldReadable() }
    }

    @Volatile private var cached: Config = Config.EMPTY
    @Volatile private var lastReload = 0L
    @Volatile private var lastTs = -1L

    fun current(): Config {
        val now = System.currentTimeMillis()
        if (now - lastReload >= RELOAD_MS) {
            lastReload = now
            try {
                prefs.reload()
                val ts = prefs.getLong(XPrefs.KEY_TS, 0L)
                if (ts != lastTs) {
                    lastTs = ts
                    cached = Config.parse(prefs.getString(XPrefs.KEY_JSON, null))
                }
            } catch (_: Throwable) { /* keep last good config */ }
        }
        return cached
    }
}
