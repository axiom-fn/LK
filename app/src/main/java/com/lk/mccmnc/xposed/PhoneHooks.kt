package com.lk.mccmnc.xposed

import com.lk.mccmnc.core.Rule
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import de.robv.android.xposed.callbacks.XC_LoadPackage.LoadPackageParam

/**
 * GLOBAL mode, inside com.android.phone. Covers the Binder-served carrier facts
 * (country iso / carrier id / carrier name). The numeric/alpha PLMN itself is best
 * handled globally by the KSU `resetprop` layer (service.sh), which also covers the
 * native getprop path — so this file deliberately does not fight the property source.
 *
 * ⚠ VERIFY ON YOUR ROM (ColorOS 17): OPLUS usually subclasses the AOSP service as
 * Oplus-/Oppo-prefixed. hookAllMethods only binds methods DECLARED on the exact class, so we
 * hook BOTH the AOSP base (covers inherited, non-overridden methods) AND the OPLUS
 * subclass (covers overrides). Missing classes are skipped harmlessly — check
 * `logcat | grep '\[LK\]'` for which actually bound. Discover the real names with:
 *   adb shell dumpsys telephony.registry   /   decompile product/priv-app Phone apk.
 */
object PhoneHooks {

    // Base first, then ColorOS/OPLUS candidates (guesses — bind-if-present).
    private val PIM_CLASSES = listOf(
        "com.android.phone.PhoneInterfaceManager",
        "com.android.phone.OplusPhoneInterfaceManager",
        "com.android.phone.OppoPhoneInterfaceManager",
        "com.oplus.phone.OplusPhoneInterfaceManager",
    )

    fun install(lp: LoadPackageParam) {
        val cl = lp.classLoader
        fun rule(): Rule = XConfig.current().ruleFor(null)  // global rule

        forEachClass("getNetworkCountryIsoForPhone", cl) { p ->
            val r = rule(); if (r.action == "off") return@forEachClass
            p.result = if (r.action == "hide") "" else r.iso
        }
        for (m in listOf("getSubscriptionCarrierId", "getSubscriptionSpecificCarrierId")) {
            forEachClass(m, cl) { p ->
                val r = rule(); if (r.action == "off") return@forEachClass
                p.result = if (r.action == "hide") -1 else r.carrierId
            }
        }
        forEachClass("getSubscriptionCarrierName", cl) { p ->
            val r = rule(); if (r.action == "off") return@forEachClass
            p.result = if (r.action == "hide") "" else r.name
        }

        // Optional: neutralise carrier-config identification. Left OFF by default
        // because returning the default config can disable VoLTE/MMS. Enable only if
        // you accept that trade-off:
        //
        // hookAll("com.android.phone.CarrierConfigLoader", cl,
        //         "getConfigForSubIdWithFeature") { p ->
        //     val r = rule(); if (r.action == "off") return@hookAll
        //     val ccm = XposedHelpers.findClass(
        //         "android.telephony.CarrierConfigManager", cl)
        //     p.result = XposedHelpers.callStaticMethod(ccm, "getDefaultConfig")
        // }

        XposedBridge.log("[LK] PhoneHooks installed")
    }

    /** Hook [method] on every candidate PIM class that exists. */
    private inline fun forEachClass(
        method: String, cl: ClassLoader,
        crossinline after: (XC_MethodHook.MethodHookParam) -> Unit,
    ) {
        for (c in PIM_CLASSES) hookAll(c, cl, method) { after(it) }
    }

    private inline fun hookAll(
        clazz: String, cl: ClassLoader, method: String,
        crossinline after: (XC_MethodHook.MethodHookParam) -> Unit,
    ) {
        try {
            XposedBridge.hookAllMethods(
                XposedHelpers.findClass(clazz, cl), method,
                object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        try { after(param) } catch (_: Throwable) {}
                    }
                })
        } catch (t: Throwable) {
            XposedBridge.log("[LK] skip $clazz#$method: $t")
        }
    }
}
