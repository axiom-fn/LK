package com.lk.mccmnc.xposed

import com.lk.mccmnc.core.Rule
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import de.robv.android.xposed.callbacks.XC_LoadPackage.LoadPackageParam

/**
 * Per-app mode. Loaded inside the TARGET app's own process, so it can override even
 * the no-permission, in-process property reads (getSimOperator & friends) that a
 * server-side hook can never reach.
 *
 * Every hook re-checks the live rule, so toggling an app to "off" takes effect without
 * a reboot. All hooks are wrapped individually: a signature that differs on your ROM
 * just logs and is skipped, it never crashes the target app.
 */
object AppHooks {

    private val NUMERIC_PROPS = setOf(
        "gsm.sim.operator.numeric", "gsm.operator.numeric",
    )
    private val ALPHA_PROPS = setOf(
        "gsm.sim.operator.alpha", "gsm.operator.alpha",
        "gsm.sim.operator.alpha.aoc",
    )
    private val ISO_PROPS = setOf(
        "gsm.sim.operator.iso-country", "gsm.operator.iso-country",
    )

    fun install(lp: LoadPackageParam) {
        val pkg = lp.packageName
        val cl = lp.classLoader

        // Resolve the rule lazily on each call (config can change at runtime).
        fun rule(): Rule = XConfig.current().ruleFor(pkg)

        hookProps(cl, ::rule)
        hookTelephonyManager(cl, ::rule)
        hookSubscriptionInfo(cl, ::rule)
        hookServiceState(cl, ::rule)
        hookConfiguration(cl, ::rule)
        hookCellInfo(cl, ::rule)
    }

    // ---- helpers -------------------------------------------------------------

    private inline fun hookAll(
        clazz: String, cl: ClassLoader, method: String,
        crossinline after: (XC_MethodHook.MethodHookParam) -> Unit,
    ) {
        try {
            val c = XposedHelpers.findClass(clazz, cl)
            XposedBridge.hookAllMethods(c, method, object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    try { after(param) } catch (_: Throwable) {}
                }
            })
        } catch (t: Throwable) {
            XposedBridge.log("[LK] skip $clazz#$method: $t")
        }
    }

    private fun intOrDefault(s: String, def: Int): Int = s.toIntOrNull() ?: def

    // ---- 1) in-process property reads (APIs 1-5, 9) --------------------------

    private fun hookProps(cl: ClassLoader, rule: () -> Rule) {
        hookAll("android.os.SystemProperties", cl, "get") { p ->
            val r = rule(); if (r.action == "off") return@hookAll
            val key = p.args.getOrNull(0) as? String ?: return@hookAll
            when (key) {
                in NUMERIC_PROPS -> p.result = if (r.action == "hide") "" else r.numeric
                in ALPHA_PROPS   -> p.result = if (r.action == "hide") "" else r.name
                in ISO_PROPS     -> p.result = if (r.action == "hide") "" else r.iso
            }
        }
    }

    // ---- 2) TelephonyManager (APIs 1-7) --------------------------------------

    private fun hookTelephonyManager(cl: ClassLoader, rule: () -> Rule) {
        val tm = "android.telephony.TelephonyManager"

        // numeric
        for (m in listOf("getSimOperator", "getNetworkOperator")) {
            hookAll(tm, cl, m) { p ->
                val r = rule(); if (r.action == "off") return@hookAll
                if (p.result is String) p.result = if (r.action == "hide") "" else r.numeric
            }
        }
        // alpha / name
        for (m in listOf("getSimOperatorName", "getNetworkOperatorName", "getSimCarrierIdName")) {
            hookAll(tm, cl, m) { p ->
                val r = rule(); if (r.action == "off") return@hookAll
                p.result = if (r.action == "hide") "" else r.name
            }
        }
        // iso
        for (m in listOf("getSimCountryIso", "getNetworkCountryIso")) {
            hookAll(tm, cl, m) { p ->
                val r = rule(); if (r.action == "off") return@hookAll
                if (p.result is String) p.result = if (r.action == "hide") "" else r.iso
            }
        }
        // carrier id ints
        for (m in listOf("getSimCarrierId", "getSimSpecificCarrierId")) {
            hookAll(tm, cl, m) { p ->
                val r = rule(); if (r.action == "off") return@hookAll
                p.result = if (r.action == "hide") -1 else r.carrierId
            }
        }
    }

    // ---- 3) SubscriptionInfo (API 11) ----------------------------------------

    private fun hookSubscriptionInfo(cl: ClassLoader, rule: () -> Rule) {
        val si = "android.telephony.SubscriptionInfo"
        hookAll(si, cl, "getMccString") { p ->
            val r = rule(); if (r.action == "off") return@hookAll
            p.result = if (r.action == "hide") "" else r.mcc
        }
        hookAll(si, cl, "getMncString") { p ->
            val r = rule(); if (r.action == "off") return@hookAll
            p.result = if (r.action == "hide") "" else r.mnc
        }
        hookAll(si, cl, "getMcc") { p ->
            val r = rule(); if (r.action == "off") return@hookAll
            p.result = if (r.action == "hide") 0 else intOrDefault(r.mcc, 0)
        }
        hookAll(si, cl, "getMnc") { p ->
            val r = rule(); if (r.action == "off") return@hookAll
            p.result = if (r.action == "hide") 0 else intOrDefault(r.mnc, 0)
        }
        hookAll(si, cl, "getCountryIso") { p ->
            val r = rule(); if (r.action == "off") return@hookAll
            p.result = if (r.action == "hide") "" else r.iso
        }
        hookAll(si, cl, "getCarrierId") { p ->
            val r = rule(); if (r.action == "off") return@hookAll
            p.result = if (r.action == "hide") -1 else r.carrierId
        }
        hookAll(si, cl, "getCarrierName") { p ->
            val r = rule(); if (r.action == "off") return@hookAll
            p.result = if (r.action == "hide") "" else r.name
        }
    }

    // ---- 4) ServiceState (API 12) --------------------------------------------

    private fun hookServiceState(cl: ClassLoader, rule: () -> Rule) {
        val ss = "android.telephony.ServiceState"
        hookAll(ss, cl, "getOperatorNumeric") { p ->
            val r = rule(); if (r.action == "off") return@hookAll
            p.result = if (r.action == "hide") "" else r.numeric
        }
        for (m in listOf("getOperatorAlphaLong", "getOperatorAlphaShort")) {
            hookAll(ss, cl, m) { p ->
                val r = rule(); if (r.action == "off") return@hookAll
                p.result = if (r.action == "hide") "" else r.name
            }
        }
    }

    // ---- 5) Resources.getConfiguration().mcc/mnc (API 8) ---------------------

    private fun hookConfiguration(cl: ClassLoader, rule: () -> Rule) {
        hookAll("android.content.res.Resources", cl, "getConfiguration") { p ->
            val r = rule(); if (r.action == "off") return@hookAll
            val cfg = p.result ?: return@hookAll
            val mcc = if (r.action == "hide") 0 else intOrDefault(r.mcc, 0)
            val mnc = if (r.action == "hide") 0 else intOrDefault(r.mnc, 0)
            try {
                XposedHelpers.setIntField(cfg, "mcc", mcc)
                XposedHelpers.setIntField(cfg, "mnc", mnc)
            } catch (_: Throwable) {}
        }
    }

    // ---- 6) Cell info (APIs 13, 15) ------------------------------------------

    private fun hookCellInfo(cl: ClassLoader, rule: () -> Rule) {
        // hide only: return an empty list so no CellIdentity leaks MCC/MNC.
        // (Spoofing synthetic cells is intentionally out of scope.)
        hookAll("android.telephony.TelephonyManager", cl, "getAllCellInfo") { p ->
            val r = rule(); if (r.action != "hide") return@hookAll
            p.result = emptyList<Any>()
        }
        // CellIdentity* getMccString/getMncString, defensive for direct callers.
        for (c in listOf(
            "android.telephony.CellIdentityGsm", "android.telephony.CellIdentityWcdma",
            "android.telephony.CellIdentityTdscdma", "android.telephony.CellIdentityLte",
            "android.telephony.CellIdentityNr",
        )) {
            hookAll(c, cl, "getMccString") { p ->
                val r = rule(); if (r.action == "off") return@hookAll
                p.result = if (r.action == "hide") null else r.mcc
            }
            hookAll(c, cl, "getMncString") { p ->
                val r = rule(); if (r.action == "off") return@hookAll
                p.result = if (r.action == "hide") null else r.mnc
            }
        }
    }
}
