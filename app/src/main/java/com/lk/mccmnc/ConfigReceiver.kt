package com.lk.mccmnc

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.widget.Toast
import com.lk.mccmnc.core.ConfigStore

/**
 * Entry point for the KSU WebUI. The WebUI (running as root) does:
 *
 *   am broadcast -n com.lk.mccmnc/.ConfigReceiver \
 *       -a com.lk.mccmnc.action.RELOAD --es b64 "$(base64 -w0 config.json)"
 *
 * We decode, persist to world-readable prefs, and the hooks pick it up within ~2s.
 * (Low-risk: it only rewrites this app's own config. On a shared/rooted device that
 * is acceptable; tighten with a signature permission if you want.)
 */
class ConfigReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (intent.action != "com.lk.mccmnc.action.RELOAD") return
        val ok = ConfigStore.importAndSave(ctx, intent.getStringExtra("b64"))
        runCatching {
            Toast.makeText(ctx, if (ok) "LK config reloaded" else "LK reload failed",
                Toast.LENGTH_SHORT).show()
        }
    }
}
