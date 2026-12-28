#!/usr/bin/env bash
# Runs the UI walk on the emulator the workflow started and keeps the screenshots in ./shots.
set -uo pipefail
APK="${1:-app/build/outputs/apk/release/app-release.apk}"
mkdir -p shots

adb wait-for-device
# The boot is done when the package manager answers and the launcher is up.
for i in $(seq 1 120); do
  if [ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = "1" ]; then break; fi
  sleep 2
done
adb shell settings put global window_animation_scale 0.5
adb shell settings put global transition_animation_scale 0.5
adb shell settings put global animator_duration_scale 1.0
adb shell input keyevent 82 >/dev/null 2>&1 || true
adb shell wm dismiss-keyguard >/dev/null 2>&1 || true
adb shell settings put system screen_off_timeout 1800000
adb shell svc power stayon true >/dev/null 2>&1 || true
# The launcher can still throw an ANR dialog over the installer screen right after boot.
sleep 15

# Optional: an IME that can type Arabic from adb (search needs it). Without it the search step is skipped and said so.
if [ -n "${ADB_KB_APK:-}" ] && [ -f "${ADB_KB_APK}" ]; then
  adb install -r "$ADB_KB_APK" >/dev/null && adb shell ime enable com.android.adbkeyboard/.AdbIME >/dev/null
  adb shell ime set com.android.adbkeyboard/.AdbIME >/dev/null
fi

# the pack, unpacked on the host so the walk can install it without the system file picker
if [ -f good.zip ]; then
  rm -rf pack_unz && mkdir -p pack_unz && unzip -q good.zip -d pack_unz
  export PACK_UNZ=$PWD/pack_unz
  ls pack_unz | head
fi

# FAST=landscape: غير الأفقي، ف دقايق. بلا walk و بلا regress كامل.
if [ "${FAST:-}" = "landscape" ]; then
  python3 tools/fast_landscape.py "$APK" 2>&1 | tee shots/fast.log
  STATUS=${PIPESTATUS[0]}
  adb logcat -d -s AUTOSCROLL:D > shots/autoscroll.txt 2>/dev/null || true
  adb logcat -d -t 300 > shots/logcat.txt 2>/dev/null || true
  exit "$STATUS"
fi

python3 tools/drive.py "$APK" 2>&1 | tee shots/drive.log
STATUS=${PIPESTATUS[0]}
# Extra check: do the page and hizb windows really move the reader, dark status bar, mid-drag page, close button.
if [ "${REGRESS:-1}" != "0" ]; then
  # regress.py وحدو كيتعطى سقف 20 دقيقة: مرة بقى 28 دقيقة كيقلب و سدّ الفحص كامل حتى تسنا سقف
  # الـworkflow. إلا طلع على السقف كيتحسب أحمر، و كيبان ف اللوغ بلي هو اللي توقف.
  timeout 1200 python3 tools/regress.py 2>&1 | tee shots/regress.log
  RSTATUS=${PIPESTATUS[0]}
  # بوابة السحب: إلا خابت (صفحة كتدخل خاوية ف شي اتجاه)، الفحص كامل كيفشل.
  if [ "$RSTATUS" -ne 0 ]; then STATUS=$RSTATUS; fi
fi
adb logcat -d -s MushafMotion:D > shots/motion.txt 2>/dev/null || true
adb logcat -d -t 300 > shots/logcat.txt 2>/dev/null || true
exit "$STATUS"
