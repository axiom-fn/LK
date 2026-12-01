package com.lk.mccmnc.xposed

import de.robv.android.xposed.XC_MethodReplacement
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import de.robv.android.xposed.callbacks.XC_LoadPackage.LoadPackageParam

/**
 * GLOBAL mode, inside system_server.
 *
 * The one high-value, low-risk hook: force TelephonyRegistry's location-access checks
 * to fail for the HIDE action. AOSP then auto-sanitises the ServiceState it broadcasts
 * (operator numeric/alpha + CellIdentity stripped) and withholds CellInfo callbacks —
 * covering APIs 12, 13 and 15 through the framework's own sanitiser rather than us
 * rebuilding parcelables. This is a global switch, so it only engages when global mode
 * is HIDE.
 *
 * ⚠ VERIFY ON YOUR ROM: method names are AOSP (com.android.server.TelephonyRegistry).
 * On Android 17 the registry may live in a mainline/apex module; if these do not bind,
 * fall back to the `appops` approach in README §Global.
 */
object SystemServerHooks {

    // AOSP base + ColorOS/OPLUS candidate names (bind-if-present).
    private val REGISTRY_CLASSES = listOf(
        "com.android.server.TelephonyRegistry",
        "com.android.server.OplusTelephonyRegistry",
        "com.oplus.server.telephony.OplusTelephonyRegistry",
    )

    fun install(lp: LoadPackageParam) {
        val cl = lp.classLoader

        val denyWhenHide = object : XC_MethodReplacement() {
            override fun replaceHookedMethod(param: MethodHookParam): Any {
                val r = XConfig.current().ruleFor(null)
                return if (r.action == "hide") false
                else {
                    // off/spoof: run the original
                    XposedBridge.invokeOriginalMethod(param.method, param.thisObject, param.args)
                }
            }
        }

        for (reg in REGISTRY_CLASSES) {
            for (m in listOf("checkFineLocationAccess", "checkCoarseLocationAccess")) {
                try {
                    XposedBridge.hookAllMethods(
                        XposedHelpers.findClass(reg, cl), m, denyWhenHide)
                    XposedBridge.log("[LK] hooked $reg#$m")
                } catch (t: Throwable) {
                    XposedBridge.log("[LK] skip $reg#$m: $t")
                }
            }
        }

        XposedBridge.log("[LK] SystemServerHooks installed")
    }
}
