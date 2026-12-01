package com.lk.mccmnc.core

import org.json.JSONObject

/**
 * Single source of truth, serialised to one JSON blob and stored in SharedPreferences
 * (key [XPrefs.KEY_JSON]) so LSPosed remote prefs can ship it into system_server /
 * com.android.phone / target apps with no file-permission dance.
 *
 * action:  "off" | "hide" | "spoof"
 *   off   -> do nothing (pass through real values)
 *   hide  -> return empty / zero / -1 everywhere
 *   spoof -> return the configured fake values
 */
data class Rule(
    val action: String = "off",
    val mcc: String = "",
    val mnc: String = "",
    val name: String = "",
    val iso: String = "",
    val carrierId: Int = -1,
) {
    val numeric: String get() = if (mcc.isNotEmpty() && mnc.isNotEmpty()) mcc + mnc else ""

    fun toJson(): JSONObject = JSONObject().apply {
        put("action", action)
        put("mcc", mcc); put("mnc", mnc)
        put("name", name); put("iso", iso)
        put("carrierId", carrierId)
    }

    companion object {
        val OFF = Rule("off")
        fun fromJson(o: JSONObject?): Rule {
            if (o == null) return OFF
            return Rule(
                action = o.optString("action", "off"),
                mcc = o.optString("mcc", ""),
                mnc = o.optString("mnc", ""),
                name = o.optString("name", ""),
                iso = o.optString("iso", ""),
                carrierId = o.optInt("carrierId", -1),
            )
        }
    }
}

data class Config(
    val enabled: Boolean = false,
    /** "per_app" or "global" */
    val mode: String = "per_app",
    /** rule applied in global mode to everyone */
    val global: Rule = Rule.OFF,
    /** per-package rules in per_app mode */
    val apps: Map<String, Rule> = emptyMap(),
) {
    /** Decide the rule to apply for a given package (per-app) or any package (global). */
    fun ruleFor(pkg: String?): Rule {
        if (!enabled) return Rule.OFF
        return when (mode) {
            "global" -> if (global.action == "off") Rule.OFF else global
            else -> apps[pkg]?.takeIf { it.action != "off" } ?: Rule.OFF
        }
    }

    fun toJson(): String = JSONObject().apply {
        put("enabled", enabled)
        put("mode", mode)
        put("global", global.toJson())
        put("apps", JSONObject().also { a -> apps.forEach { (k, v) -> a.put(k, v.toJson()) } })
    }.toString()

    companion object {
        val EMPTY = Config()

        fun parse(json: String?): Config {
            if (json.isNullOrBlank()) return EMPTY
            return try {
                val o = JSONObject(json)
                val appsObj = o.optJSONObject("apps")
                val apps = buildMap {
                    appsObj?.keys()?.forEach { k -> put(k, Rule.fromJson(appsObj.optJSONObject(k))) }
                }
                Config(
                    enabled = o.optBoolean("enabled", false),
                    mode = o.optString("mode", "per_app"),
                    global = Rule.fromJson(o.optJSONObject("global")),
                    apps = apps,
                )
            } catch (t: Throwable) {
                EMPTY
            }
        }
    }
}
