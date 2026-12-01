package com.lk.mccmnc.core

const val MODULE_PKG = "com.lk.mccmnc"

object XPrefs {
    /** world-readable prefs name shared with hooked processes via LSPosed */
    const val PREFS = "config"
    const val KEY_JSON = "json"
    /** bumped on every save so the hook side knows to re-read */
    const val KEY_TS = "ts"

    /** canonical on-disk copy the KSU module restores on flash / the WebUI backs up to */
    const val DISK_CONFIG = "/data/adb/mccmnc/config.json"

    /** app-local copy the WebUI drops in (root writable) and ConfigReceiver imports */
    const val APP_IMPORT = "/data/data/$MODULE_PKG/files/config.json"

    const val ACTION_RELOAD = "com.lk.mccmnc.action.RELOAD"
}
