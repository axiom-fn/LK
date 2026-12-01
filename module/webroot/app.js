"use strict";

const CONF_DIR = "/data/adb/mccmnc";
const CONF = CONF_DIR + "/config.json";
const ENV  = CONF_DIR + "/props.env";
const PKG  = "com.lk.mccmnc";

// ---- KernelSU root exec bridge -------------------------------------------
// Works with the Promise-based `ksu.exec` (KernelSU-Next / recent WebUIX) and
// falls back to the legacy callback form `ksu.exec(cmd, opts, cbName)`.
function execRoot(cmd) {
  return new Promise((resolve, reject) => {
    if (typeof ksu === "undefined" || !ksu.exec) {
      reject(new Error("No KernelSU WebUI bridge (window.ksu.exec missing)"));
      return;
    }
    try {
      const maybe = ksu.exec(cmd, "{}", "__lkcb_probe__");
      if (maybe && typeof maybe.then === "function") {
        maybe.then((r) => resolve(typeof r === "string" ? r : (r.stdout ?? "")))
             .catch(reject);
        return;
      }
    } catch (_) { /* fall through to callback form */ }
    const cb = "__lkcb_" + Math.random().toString(36).slice(2);
    window[cb] = (errno, stdout, stderr) => {
      delete window[cb];
      if (errno === 0) resolve(stdout || "");
      else reject(new Error(stderr || ("exit " + errno)));
    };
    ksu.exec(cmd, "{}", cb);
  });
}

function toastMsg(m) { try { if (typeof ksu !== "undefined" && ksu.toast) ksu.toast(m); } catch (_) {} }

function b64utf8(s) { return btoa(unescape(encodeURIComponent(s))); }

async function writeFile(path, text, mode) {
  const b = b64utf8(text);
  await execRoot(`echo '${b}' | base64 -d > '${path}' && chmod ${mode || "0600"} '${path}'`);
}

// ---- state ----------------------------------------------------------------
let cfg = { enabled: false, mode: "per_app", global: { action: "off" }, apps: {} };

const $ = (s) => document.querySelector(s);
const logEl = $("#log");
function log(msg, cls) {
  const s = $("#status");
  s.textContent = msg; s.className = "status" + (cls ? " " + cls : "");
  logEl.classList.add("show");
  logEl.textContent += msg + "\n";
}

// ---- rule <-> dom ----------------------------------------------------------
function fillRule(container, rule) {
  const t = $("#ruleTpl").content.cloneNode(true);
  container.innerHTML = "";
  container.appendChild(t);
  container.querySelector(".f-action").value = rule.action || "off";
  container.querySelector(".f-mcc").value  = rule.mcc  || "";
  container.querySelector(".f-mnc").value  = rule.mnc  || "";
  container.querySelector(".f-name").value = rule.name || "";
  container.querySelector(".f-iso").value  = rule.iso  || "";
  container.querySelector(".f-cid").value  =
    (rule.carrierId != null && rule.carrierId >= 0) ? String(rule.carrierId) : "";
}
function readRule(container) {
  const g = (c) => container.querySelector(c).value.trim();
  const cid = parseInt(g(".f-cid"), 10);
  return {
    action: g(".f-action"),
    mcc: g(".f-mcc"), mnc: g(".f-mnc"),
    name: g(".f-name"), iso: g(".f-iso"),
    carrierId: Number.isFinite(cid) ? cid : -1,
  };
}

function addAppRow(pkg, rule) {
  const node = $("#appTpl").content.cloneNode(true);
  const row = node.querySelector(".appRow");
  row.querySelector(".f-pkg").value = pkg || "";
  fillRule(row.querySelector(".rule"), rule || { action: "hide" });
  row.querySelector(".del").addEventListener("click", () => row.remove());
  $("#apps").appendChild(row);
}

function render() {
  $("#enabled").checked = !!cfg.enabled;
  $("#mode").value = cfg.mode || "per_app";
  fillRule($("#globalRule"), cfg.global || { action: "off" });
  $("#apps").innerHTML = "";
  Object.entries(cfg.apps || {}).forEach(([p, r]) => addAppRow(p, r));
  updateMode();
}
function updateMode() {
  const m = $("#mode").value;
  $("#globalCard").style.display = m === "global" ? "" : "none";
  $("#appsCard").style.display   = m === "per_app" ? "" : "none";
  $("#modeHint").textContent = m === "global"
    ? "Affects every reader incl. system apps. LSPosed scope: Android System + com.android.phone."
    : "Only the apps you list (and tick in LSPosed scope) are affected.";
}

// ---- collect + persist -----------------------------------------------------
function collect() {
  const apps = {};
  document.querySelectorAll("#apps .appRow").forEach((row) => {
    const pkg = row.querySelector(".f-pkg").value.trim();
    if (pkg) apps[pkg] = readRule(row.querySelector(".rule"));
  });
  return {
    enabled: $("#enabled").checked,
    mode: $("#mode").value,
    global: readRule($("#globalRule")),
    apps,
  };
}

function envFile(c) {
  const g = c.global || {};
  const on = (c.enabled && c.mode === "global") ? "1" : "0";
  const numeric = (g.mcc && g.mnc) ? (g.mcc + g.mnc) : "";
  return [
    "GLOBAL_ENABLED=" + on,
    "GLOBAL_ACTION=" + (g.action || "off"),
    "NUMERIC=" + numeric,
    "ALPHA=" + (g.name || ""),
    "ISO=" + (g.iso || ""),
    "",
  ].join("\n");
}

async function save() {
  cfg = collect();
  const json = JSON.stringify(cfg);
  try {
    await execRoot(`mkdir -p '${CONF_DIR}'`);
    await writeFile(CONF, json, "0600");
    await writeFile(ENV, envFile(cfg), "0600");
    // Kick the property watcher so Global changes apply without a reboot.
    await execRoot(`touch '${ENV}'`);
    // Optional: if the companion LSPosed module APK is installed, push a live reload
    // for per-app / Binder hooks. Best-effort — never fails the save when absent.
    try {
      const b = b64utf8(json);
      await execRoot(
        `am broadcast -n ${PKG}/.ConfigReceiver -a ${PKG}.action.RELOAD --es b64 '${b}' 2>/dev/null || true`
      );
    } catch (_) { /* LSPosed add-on not installed — Global (KSU) path still applied */ }
    log("Saved & applied.", "ok");
    toastMsg("LK: saved & applied");
  } catch (e) {
    log("Save failed: " + e.message, "err");
  }
}

async function load() {
  try {
    const out = await execRoot(`cat '${CONF}' 2>/dev/null || echo ''`);
    if (out && out.trim()) cfg = JSON.parse(out);
    render();
    log("Loaded.", "ok");
  } catch (e) {
    render();
    log("Load failed (using defaults): " + e.message, "err");
  }
}

// ---- wire up ---------------------------------------------------------------
$("#mode").addEventListener("change", updateMode);
$("#addApp").addEventListener("click", () => addAppRow("", { action: "hide" }));
$("#save").addEventListener("click", save);
$("#reload").addEventListener("click", load);
load();
