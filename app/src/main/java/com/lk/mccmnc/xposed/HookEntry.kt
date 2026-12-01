package com.lk.mccmnc.xposed

import com.lk.mccmnc.core.MODULE_PKG
import de.robv.android.xposed.IXposedHookLoadPackage
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.callbacks.XC_LoadPackage.LoadPackageParam

/**
 * One entry, three personalities depending on which process LSPosed loaded us into:
 *
 *   - "android"           -> system_server  : [SystemServerHooks] (global sanitize)
 *   - "com.android.phone" -> telephony svc  : [PhoneHooks]        (global sanitize)
 *   - anything else       -> a target app   : [AppHooks]          (per-app hide/spoof)
 *
 * The user chooses the scope in the LSPosed manager. We never touch our own process
 * or the LSPosed manager itself.
 */
class HookEntry : IXposedHookLoadPackage {

    override fun handleLoadPackage(lpparam: LoadPackageParam) {
        val pkg = lpparam.packageName
        when {
            pkg == MODULE_PKG -> return
            pkg == "org.lsposed.manager" -> return
            pkg == "android" && lpparam.processName == "android" ->
                safe("SystemServerHooks") { SystemServerHooks.install(lpparam) }
            pkg == "com.android.phone" ->
                safe("PhoneHooks") { PhoneHooks.install(lpparam) }
            else ->
                safe("AppHooks[$pkg]") { AppHooks.install(lpparam) }
        }
    }

    private inline fun safe(tag: String, block: () -> Unit) {
        try { block() } catch (t: Throwable) { XposedBridge.log("[LK] $tag failed: $t") }
    }
}
