#!/system/bin/sh
# KernelSU install script.

CONF_DIR=/data/adb/mccmnc

ui_print "- LK MCC/MNC: preparing $CONF_DIR"
mkdir -p "$CONF_DIR"

if [ ! -f "$CONF_DIR/config.json" ]; then
  cat > "$CONF_DIR/config.json" <<'EOF'
{"enabled":false,"mode":"per_app","global":{"action":"off"},"apps":{}}
EOF
fi

if [ ! -f "$CONF_DIR/props.env" ]; then
  cat > "$CONF_DIR/props.env" <<'EOF'
# Global property/native layer. The WebUI rewrites this file.
GLOBAL_ENABLED=0
GLOBAL_ACTION=off      # off | hide | spoof
NUMERIC=               # spoof PLMN, e.g. 00101
ALPHA=                 # spoof operator name
ISO=                   # spoof country iso, e.g. us
EOF
fi

if [ ! -f "$CONF_DIR/extra_props.list" ]; then
  cat > "$CONF_DIR/extra_props.list" <<'EOF'
# Device-specific leaking props (ColorOS has extra ones). Not touched by the WebUI.
# Format:  kind=prop     kind = numeric | alpha | iso
# Discover on device:
#   getprop | grep -iE 'operator|iso-country'
#   getprop | grep <your real MCC, e.g. 466>
# Examples (uncomment / edit after you confirm they exist on YOUR ColorOS build):
# numeric=vendor.gsm.sim.operator.numeric
# alpha=vendor.gsm.operator.alpha
# iso=vendor.gsm.operator.iso-country
# numeric=persist.radio.sim.operator.numeric
EOF
fi

chmod 0700 "$CONF_DIR"
chmod 0600 "$CONF_DIR"/*.json "$CONF_DIR"/*.env 2>/dev/null

ui_print "- Installed. Open the WebUI from the KernelSU app:"
ui_print "    KernelSU > Modules > LK MCC/MNC > Open"
ui_print "  then set Mode=Global, Action=hide or spoof, and Save."
ui_print "- A reboot is recommended for the property watcher to take over cleanly."

# Optional LSPosed add-on: if an APK is bundled, offer to install it (per-app/Binder).
if [ -f "$MODPATH/lk-mccmnc.apk" ]; then
  ui_print "- Optional LSPosed add-on APK found, installing…"
  pm install -r "$MODPATH/lk-mccmnc.apk" >/dev/null 2>&1 \
    && ui_print "  done — enable it in LSPosed and pick scope" \
    || ui_print "  (pm install failed — install $MODPATH/lk-mccmnc.apk by hand)"
fi
