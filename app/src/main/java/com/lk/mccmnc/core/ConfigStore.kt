package com.lk.mccmnc.core

import android.content.Context
import android.util.Base64
import java.io.File

/**
 * Persists [Config] to:
 *   1. SharedPreferences("config", MODE_WORLD_READABLE)  -> read by LSPosed hooks
 *   2. a plain JSON file in the app's files dir           -> WebUI import target & backup
 *
 * MODE_WORLD_READABLE throws on stock Android >= N, but LSPosed whitelists module
 * processes, so inside this (module) app it works. We still guard it.
 */
object ConfigStore {

    @Suppress("DEPRECATION")
    private fun prefs(ctx: Context) =
        try { ctx.getSharedPreferences(XPrefs.PREFS, Context.MODE_WORLD_READABLE) }
        catch (_: Throwable) { ctx.getSharedPreferences(XPrefs.PREFS, Context.MODE_PRIVATE) }

    fun load(ctx: Context): Config {
        val p = prefs(ctx)
        val json = p.getString(XPrefs.KEY_JSON, null)
            ?: runCatching { File(ctx.filesDir, "config.json").readText() }.getOrNull()
        return Config.parse(json)
    }

    fun save(ctx: Context, cfg: Config) {
        val json = cfg.toJson()
        prefs(ctx).edit()
            .putString(XPrefs.KEY_JSON, json)
            .putLong(XPrefs.KEY_TS, System.currentTimeMillis())
            .apply()
        // local file mirror (import source + human-readable backup)
        runCatching { File(ctx.filesDir, "config.json").writeText(json) }
    }

    /** Called by [com.lk.mccmnc.ConfigReceiver] when the WebUI pushes a new blob. */
    fun importAndSave(ctx: Context, b64: String?): Boolean {
        val json = when {
            !b64.isNullOrBlank() ->
                runCatching { String(Base64.decode(b64, Base64.DEFAULT)) }.getOrNull()
            else ->
                runCatching { File(ctx.filesDir, "config.json").readText() }.getOrNull()
                    ?: runCatching { File(XPrefs.APP_IMPORT).readText() }.getOrNull()
        } ?: return false
        save(ctx, Config.parse(json))
        return true
    }
}
