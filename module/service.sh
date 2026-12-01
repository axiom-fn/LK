#!/system/bin/sh
# LK MCC/MNC — global property/native layer.
#
# com.android.phone rewrites the gsm.* properties whenever SIM / network state changes,
# so a one-shot resetprop at boot is not enough. We run a low-cost watcher that re-applies
# the desired values whenever they drift, and re-reads props.env every pass so WebUI edits
# take effect without a reboot.
#
# This is GLOBAL (every reader, system apps included). Per-app and Binder-level control
# is the LSPosed module's job.

CONF=/data/adb/mccmnc/props.env

NUM_PROPS="gsm.sim.operator.numeric gsm.operator.numeric"
ALPHA_PROPS="gsm.sim.operator.alpha gsm.operator.alpha"
ISO_PROPS="gsm.sim.operator.iso-country gsm.operator.iso-country"

setprop_if_diff() {   # $1=prop  $2=desired
  cur=$(getprop "$1")
  [ "$cur" = "$2" ] && return
  resetprop -n "$1" "$2"
}

apply() {
  # defaults
  GLOBAL_ENABLED=0; GLOBAL_ACTION=off; NUMERIC=; ALPHA=; ISO=
  [ -f "$CONF" ] && . "$CONF"

  [ "$GLOBAL_ENABLED" = "1" ] || return
  case "$GLOBAL_ACTION" in
    hide)
      for p in $NUM_PROPS $ALPHA_PROPS $ISO_PROPS; do setprop_if_diff "$p" ""; done
      ;;
    spoof)
      for p in $NUM_PROPS;   do setprop_if_diff "$p" "$NUMERIC"; done
      for p in $ALPHA_PROPS; do setprop_if_diff "$p" "$ALPHA";   done
      for p in $ISO_PROPS;   do setprop_if_diff "$p" "$ISO";     done
      ;;
    *) : ;;  # off -> leave real values
  esac
}

# wait for boot to settle, then watch
(
  while [ "$(getprop sys.boot_completed)" != "1" ]; do sleep 2; done
  while true; do apply; sleep 3; done
) &
