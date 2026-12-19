#!/bin/bash
# Put the sign on a Fire TV Stick over adb.   install.sh <stick-ip-or-serial> <screen-id> [base-url]
# Undo everything:                             install.sh <stick> --remove
# Needs adb (Android platform-tools) on the machine running this, on the same network as the stick, with the stick's
# Developer options → ADB debugging ON and Apps from Unknown Sources ON (firetv/README.md has the clicks).
# The same adb commands work from PowerShell on the shop PC once platform-tools is unzipped there.
set -euo pipefail
cd "$(dirname "$0")"
PKG=net.sastx.lookatdis; DEV=${1:?stick ip or serial}; SCREEN=${2:?screen id, or --remove}; BASE=${3:-}
case "$DEV" in *.*.*.*) adb connect "$DEV:5555" >/dev/null; DEV="$DEV:5555";; esac
A() { adb -s "$DEV" "$@"; }
if [ "$SCREEN" = --remove ]; then
  A shell settings delete secure enabled_accessibility_services || true
  A shell settings put secure accessibility_enabled 0 || true
  A uninstall $PKG && echo "removed; the stick is Amazon's again"; exit 0
fi
A install -r out/lookatdis.apk
# lets BootReceiver start the sign from the background on Fire OS 8 (Android 11); harmless on Fire OS 7
A shell appops set $PKG SYSTEM_ALERT_WINDOW allow || true
# the home guard: replaces the whole list, so VoiceView etc. go off (fine for a sign)
A shell settings put secure enabled_accessibility_services $PKG/.HomeGuardService
A shell settings put secure accessibility_enabled 1
# belt and braces beside the app's own KEEP_SCREEN_ON: the system's inactivity timers, where Fire OS honours them
A shell settings put system screen_off_timeout 2147483647 || true
A shell settings put secure sleep_timeout -1 || true
A shell am start -n $PKG/.MainActivity --es screen "$SCREEN" ${BASE:+--es base "$BASE"}
sleep 3
echo "--- guard bound? (expect $PKG/.HomeGuardService in the enabled list)"
A shell dumpsys accessibility | grep -i -A2 "lookatdis" | head -6 || true
echo "--- in front? (expect $PKG)"
A shell dumpsys window windows | grep -E "mCurrentFocus|mFocusedApp" | head -2 || true
echo "done: $SCREEN on $DEV. Menu (≡) on the remote opens the sign's setup page."
