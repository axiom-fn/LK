package com.lk.mccmnc.ui

import android.content.pm.PackageManager
import android.os.Bundle
import android.text.InputType
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.lk.mccmnc.core.Config
import com.lk.mccmnc.core.ConfigStore
import com.lk.mccmnc.core.Rule

/**
 * Minimal built-in editor. The KSU WebUI is the richer front-end; both write the same
 * config. Everything is built programmatically to keep the module to a single APK with
 * no layout churn.
 */
class MainActivity : AppCompatActivity() {

    private val actions = arrayOf("off", "hide", "spoof")

    private lateinit var enabledSw: Switch
    private lateinit var modeGlobal: RadioButton
    private lateinit var modePerApp: RadioButton
    private lateinit var globalRow: RuleRow
    private lateinit var appsContainer: LinearLayout
    private val appRows = mutableListOf<AppRuleRow>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = ScrollView(this)
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
        }
        root.addView(col)
        setContentView(root)

        val cfg = ConfigStore.load(this)

        col.addView(title("LK MCC/MNC"))
        col.addView(hint("Per-app: tick targets in LSPosed scope.\n" +
                "Global: tick \"Android System\" + com.android.phone in LSPosed scope, " +
                "and flash the KSU module for the property/native layer."))

        enabledSw = Switch(this).apply { text = "Enabled"; isChecked = cfg.enabled }
        col.addView(enabledSw)

        // mode
        col.addView(label("Mode"))
        val rg = RadioGroup(this)
        modePerApp = RadioButton(this).apply { text = "Per-app" }
        modeGlobal = RadioButton(this).apply { text = "Global" }
        rg.addView(modePerApp); rg.addView(modeGlobal)
        if (cfg.mode == "global") modeGlobal.isChecked = true else modePerApp.isChecked = true
        col.addView(rg)

        // global rule
        col.addView(label("Global rule"))
        globalRow = RuleRow(this, cfg.global)
        col.addView(globalRow.view)

        // per-app
        col.addView(label("Per-app rules"))
        appsContainer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        col.addView(appsContainer)
        cfg.apps.forEach { (pkg, r) -> addAppRow(pkg, r) }

        val addBtn = Button(this).apply {
            text = "+ Add app"
            setOnClickListener { pickApp() }
        }
        col.addView(addBtn)

        val saveBtn = Button(this).apply {
            text = "Save"
            setOnClickListener { save() }
        }
        col.addView(saveBtn)
    }

    private fun addAppRow(pkg: String, rule: Rule) {
        val row = AppRuleRow(this, pkg, rule) { r -> appRows.remove(r); appsContainer.removeView(r.view) }
        appRows.add(row)
        appsContainer.addView(row.view)
    }

    private fun pickApp() {
        val pm = packageManager
        val apps = pm.getInstalledApplications(0)
            .filter { pm.getLaunchIntentForPackage(it.packageName) != null }
            .sortedBy { it.loadLabel(pm).toString().lowercase() }
        val labels = apps.map { "${it.loadLabel(pm)}  (${it.packageName})" }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Pick app")
            .setItems(labels) { _, i -> addAppRow(apps[i].packageName, Rule("hide")) }
            .setNeutralButton("Type package…") { _, _ -> typePackage() }
            .show()
    }

    private fun typePackage() {
        val et = EditText(this).apply { hint = "com.example.app" }
        AlertDialog.Builder(this)
            .setTitle("Package name")
            .setView(et)
            .setPositiveButton("Add") { _, _ ->
                val p = et.text.toString().trim()
                if (p.isNotEmpty()) addAppRow(p, Rule("hide"))
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun save() {
        val cfg = Config(
            enabled = enabledSw.isChecked,
            mode = if (modeGlobal.isChecked) "global" else "per_app",
            global = globalRow.read(),
            apps = appRows.associate { it.pkg to it.read() }
                .filterKeys { it.isNotBlank() },
        )
        ConfigStore.save(this, cfg)
        Toast.makeText(this, "Saved", Toast.LENGTH_SHORT).show()
    }

    // ---- tiny view helpers ----
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun title(t: String) = TextView(this).apply { text = t; textSize = 22f; setPadding(0,0,0,dp(8)) }
    private fun label(t: String) = TextView(this).apply { text = t; textSize = 16f; setPadding(0,dp(12),0,dp(4)) }
    private fun hint(t: String) = TextView(this).apply { text = t; textSize = 12f; alpha = 0.7f; setPadding(0,0,0,dp(8)) }

    /** Editable action+values block, reused for global and each app. */
    class RuleRow(a: MainActivity, rule: Rule) {
        val spinner = Spinner(a).apply {
            adapter = ArrayAdapter(a, android.R.layout.simple_spinner_dropdown_item, a.actions)
            setSelection(a.actions.indexOf(rule.action).coerceAtLeast(0))
        }
        private val mcc = field(a, "MCC (e.g. 310)", rule.mcc, true)
        private val mnc = field(a, "MNC (e.g. 260)", rule.mnc, true)
        private val name = field(a, "Operator name", rule.name, false)
        private val iso = field(a, "Country ISO (e.g. us)", rule.iso, false)
        private val cid = field(a, "Carrier id (-1)", if (rule.carrierId >= 0) rule.carrierId.toString() else "", true)
        val view: LinearLayout = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            addView(spinner); addView(mcc); addView(mnc); addView(name); addView(iso); addView(cid)
        }
        fun read() = Rule(
            action = spinner.selectedItem as String,
            mcc = mcc.text.toString().trim(),
            mnc = mnc.text.toString().trim(),
            name = name.text.toString().trim(),
            iso = iso.text.toString().trim(),
            carrierId = cid.text.toString().trim().toIntOrNull() ?: -1,
        )
        companion object {
            fun field(a: MainActivity, hintText: String, value: String, numeric: Boolean) =
                EditText(a).apply {
                    hint = hintText
                    setText(value)
                    if (numeric) inputType = InputType.TYPE_CLASS_NUMBER
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                }
        }
    }

    /** A per-app entry: package header + remove button + a RuleRow. */
    class AppRuleRow(a: MainActivity, val pkg: String, rule: Rule, onRemove: (AppRuleRow) -> Unit) {
        private val rr = RuleRow(a, rule)
        val view: LinearLayout = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, a.dp(8), 0, a.dp(8))
            val header = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL }
            header.addView(TextView(a).apply {
                text = pkg; textSize = 14f
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
            header.addView(Button(a).apply { text = "✕"; setOnClickListener { onRemove(this@AppRuleRow) } })
            addView(header)
            addView(rr.view)
            setBackgroundColor(0x11000000)
        }
        fun read(): Rule = rr.read()
    }
}
