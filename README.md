# LK — MCC/MNC Hide & Spoof (LSPosed + KernelSU)

Hide or spoof **MCC/MNC, operator name, country ISO and carrier id** from apps on a
rooted device — **per-app** or **global** — with a built-in app UI and a **KernelSU WebUI**.

Target: **ColorOS 17 (Android 17) / MediaTek Dimensity 9400+** (works back to Android 10
for the per-app path). Per-app hooks use public SDK classes and are ROM-independent; the
global server-side hooks use AOSP internals + OPLUS subclass candidates and are flagged
`VERIFY ON YOUR ROM` — see **ColorOS 17 notes** below.

> Personal privacy / anti-fingerprinting tool for your own device. You are responsible
> for complying with the terms of any app you run it against.

---

## How it works

```
          target app (per-app)                 everyone (global)
  ┌──────────────┴───────────────┐      ┌───────────┴────────────┐
  │ in-process hooks (AppHooks)   │      │ system_server + phone   │   property/native
  │ TelephonyManager, Subscription│      │ hooks (Binder paths)    │   layer
  │ Info, ServiceState, Config,   │      │ + KSU resetprop watcher │
  │ SystemProperties, CellIdentity│      └────────────┬───────────┘
  └──────────────┬───────────────┘                   │
         LSPosed scope = target apps         LSPosed scope = "Android System" + com.android.phone
```

- **Per-app mode** injects *only the apps you pick* in the LSPosed scope. Because the
  hook runs inside the target app, it can override even the no-permission, in-process
  reads (`getSimOperator()` et al.) that a server-side hook can never touch. System is
  untouched.
- **Global mode** injects `system_server` + `com.android.phone` (Binder-served facts)
  and uses the **KernelSU `resetprop` watcher** for the property/native layer
  (`gsm.*` props, native `getprop`). Affects everyone, system apps included.

Config is one JSON blob stored in world-readable `SharedPreferences`; LSPosed ships it
into the hooked processes. The app UI and the WebUI both write it; the WebUI also pushes
a reload broadcast so changes apply within ~2 s (no reboot).

---

## The interfaces apps use to read MCC/MNC (what this covers)

| # | Interface | Needs | Per-app | Global |
|---|-----------|-------|:--:|:--:|
| 1 | `TelephonyManager.getSimOperator()` (prop `gsm.sim.operator.numeric`) | — | ✅ | ✅ (resetprop) |
| 2 | `getSimOperatorName()` / `getNetworkOperatorName()` | — | ✅ | ✅ (resetprop) |
| 3 | `getSimCountryIso()` / `getNetworkCountryIso()` | — | ✅ | ✅ |
| 4 | `getNetworkOperator()` | — | ✅ | ✅ (resetprop) |
| 5 | `SystemProperties.get` / `getprop` / native `__system_property_get` | — | ✅ Java¹ | ✅ (resetprop) |
| 6 | `getSimCarrierId()` / `getSimSpecificCarrierId()` / `getSimCarrierIdName()` | — | ✅ | ✅ |
| 7 | `Resources.getConfiguration().mcc/.mnc` | — | ✅ | — ² |
| 8 | `SubscriptionManager.getActiveSubscriptionInfoList()` → `SubscriptionInfo.*` | `READ_PHONE_STATE` | ✅ | — ² |
| 9 | `TelephonyManager.getServiceState()` → `ServiceState.*` | `READ_PHONE_STATE` | ✅ | ✅ (hide) |
| 10 | `TelephonyCallback` / `PhoneStateListener` (ServiceState, CellInfo) | `READ_PHONE_STATE` | ✅ | ✅ (hide) |
| 11 | `CarrierConfigManager.getConfig*()` | `READ_PHONE_STATE` | — ³ | — ³ |
| 12 | `getAllCellInfo()` / `CellIdentity*.getMccString()` | location | ✅ | ✅ (hide) |

¹ Java `SystemProperties.get` is hooked per-app; **native `__system_property_get` and
`getprop` subprocess are not reachable from an in-process Java hook** — use global
(resetprop) if an app reads MCC/MNC natively.
² Global Configuration / SubscriptionInfo rewriting is intentionally **not** done
server-side (it poisons framework caches / changes `values-mccXXX` resource selection).
Use per-app for these, or global resetprop for the numeric.
³ CarrierConfig neutralisation is left commented in `PhoneHooks.kt` because returning the
default config can break VoLTE/MMS — enable only if you accept that.

**Privileged / restricted** (`getSubscriberId`/IMSI, ICCID, forbidden/equivalent PLMNs,
`content://telephony/carriers`): generally unreachable by normal apps since Android 10 and
out of scope. **Indirect inference** (NITZ timezone, IP geolocation, phone number country)
cannot be closed here — see *Limitations*.

---

## Repository layout

```
app/                         LSPosed module + built-in config UI (Kotlin)
  src/main/java/com/lk/mccmnc/
    core/      Config, Rule, ConfigStore, shared keys
    xposed/    HookEntry, AppHooks (per-app), PhoneHooks + SystemServerHooks (global), XConfig
    ui/        MainActivity
    ConfigReceiver.kt         receives WebUI config pushes
  libs/        -> put api-82.jar here (compileOnly, see libs/README.txt)
module/                      KernelSU module (resetprop watcher + WebUI)
  module.prop, customize.sh, post-fs-data.sh, service.sh, sepolicy.rule
  webroot/     index.html, app.js, style.css   (the WebUI)
build.sh                     builds APK + zips the module
```

---

## Build

1. Drop the classic Xposed API jar at `app/libs/api-82.jar` (see `app/libs/README.txt`).
2. Ensure JDK 17 + Android SDK (`ANDROID_HOME`). If there is no Gradle wrapper yet, run
   `gradle wrapper` once, or just build in Android Studio.
3. `./build.sh`
   - Produces `app/build/outputs/apk/debug/app-debug.apk`
   - Produces `dist/lk-mccmnc-module.zip` (the KSU module, with the APK bundled)

### Using the modern libxposed API instead
The hooks are written against the classic `de.robv.android.xposed` API (fully supported by
LSPosed on Android 17). To move to `io.github.libxposed:api`, swap `HookEntry` to implement
`XposedModule` and replace `XposedHelpers.*` / `XposedBridge.hookAllMethods` with the
`hook(...)` API — the per-method logic in `AppHooks` stays the same.

---

## Install

1. Have **KernelSU** + a **Zygisk implementation** (ZygiskNext or ReZygisk) + **LSPosed**
   (Zygisk flavour) working.
2. Flash `dist/lk-mccmnc-module.zip` in the KernelSU app, reboot. (It installs the APK and
   creates `/data/adb/mccmnc/`.)
3. In **LSPosed manager**: enable **LK MCC/MNC** and set the scope:
   - **Per-app** → tick each target app.
   - **Global** → tick **Android System** and **com.android.phone**.
   Reboot (or force-stop the targets) so the scope takes.
4. Configure values in the app **LK MCC/MNC** or in the module's **WebUI** (KernelSU → the
   module → Open WebUI). Both write the same config; the WebUI applies without reboot.

---

## ColorOS 17 notes

The **per-app path needs no changes** — ColorOS cannot rename the public
`android.telephony.*` classes it hooks. Only global mode may need tuning:

- **OPLUS subclasses**: `PhoneHooks` and `SystemServerHooks` already try the AOSP base
  *and* `Oplus*`/`Oppo*` candidate class names, binding whichever exist. After enabling
  global mode, confirm what bound:
  ```bash
  adb logcat | grep '\[LK\]'      # look for "hooked …" vs "skip …"
  ```
  If everything says `skip`, dump the real names and send them to me:
  ```bash
  adb shell dumpsys telephony.registry
  # decompile the Phone apk (usually /system_ext or /product priv-app) and services.jar
  ```
- **Extra vendor props**: ColorOS tends to expose `vendor.gsm.*` / `persist.radio.*`
  copies of the operator. Find and register them (survives WebUI saves):
  ```bash
  adb shell "getprop | grep -iE 'operator|iso-country'"
  adb shell "getprop | grep 466"      # your real MCC
  # then add lines to /data/adb/mccmnc/extra_props.list, e.g.  numeric=vendor.gsm.operator.numeric
  ```
- **LSPosed on ColorOS**: use the Zygisk flavour via ZygiskNext/ReZygisk. In ColorOS
  **Settings → Apps**, give the **LK MCC/MNC** app *Auto-launch / background* allowance and
  turn **battery optimization off** for it, so the WebUI's reload broadcast is delivered.
  (Config persists in prefs regardless, but the live reload needs the app reachable.)
- **APK install**: if ColorOS blocks the bundled debug APK at flash time, install
  `/data/adb/modules/lk_mccmnc/lk-mccmnc.apk` manually and allow "unknown sources".

## Test on device (no emulator can do this)

Install any "SIM info" / "cell info" app, or use shell:

```bash
# numeric / name / iso as a normal app sees them
adb shell dumpsys telephony.registry | grep -iE 'operator|mcc|mnc|iso'
# the no-permission property path
adb shell getprop | grep -iE 'operator|iso-country'
# find any vendor prop still leaking your MCC (replace 310):
adb shell "getprop | grep 310"
```

Checklist: toggle an app to `hide`, confirm it reads empty; switch to `spoof` with
`310/260`, confirm it reads that; confirm a *non-targeted* app still reads the real values
(per-app) or that system is affected only in global mode.

---

## Limitations (be honest about these)

- **Anti-Xposed detection**: per-app mode *does* inject the target (you accepted this). An
  app that scans its own maps/stack can see LSPosed. If you need zero-injection, use global
  mode for the server-side paths only — but then it is all-or-nothing, not per-app.
- **Native property reads** need the global resetprop layer; a Java-only per-app hook can't
  catch `getprop`/native.
- **Inference still leaks country**: timezone (NITZ), IP geolocation, phone-number country,
  carrier DNS. Not closed here.
- **Consistency tells**: `SIM state = READY` with an empty operator is itself a signal.
  Spoofing a plausible MCC/MNC is stealthier than hiding.
- **ROM variance**: `PhoneHooks` / `SystemServerHooks` target AOSP class names. On your
  MTK 9400+ Android 17 build some may differ — check `logcat | grep '\[LK\]'` for
  `skip …` lines and adjust the class/method strings. The per-app path should need no
  changes.
```
