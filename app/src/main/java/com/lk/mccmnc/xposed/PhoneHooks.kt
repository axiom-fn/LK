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
 * ⚠ VERIFY ON YOUR ROM: class/method names below are AOSP. On a MTK/OEM Android 17
 * build some may be renamed. Each hook is independent and only logs on mismatch.
 * Dump candidates with:  `adb shell dumpsys package com.android.phone` and by
 * decompiling services.jar / the Phone apk.
 */
object PhoneHooks {

    fun install(lp: LoadPackageParam) {
        val cl = lp.classLoader
        fun rule(): Rule = XConfig.current().ruleFor(null)  // global rule

        val pim = "com.android.phone.PhoneInterfaceManager"

        hookAll(pim, cl, "getNetworkCountryIsoForPhone") { p ->
            val r = rule(); if (r.action == "off") return@hookAll
            p.result = if (r.action == "hide") "" else r.iso
        }
        for (m in listOf("getSubscriptionCarrierId", "getSubscriptionSpecificCarrierId")) {
            hookAll(pim, cl, m) { p ->
                val r = rule(); if (r.action == "off") return@hookAll
                p.result = if (r.action == "hide") -1 else r.carrierId
            }
        }
        hookAll(pim, cl, "getSubscriptionCarrierName") { p ->
            val r = rule(); if (r.action == "off") return@hookAll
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
