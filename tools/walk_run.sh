#!/usr/bin/env bash
# كيدير الجهاز: كيثبّت الـAPK اللي تدفع، كيدخّل الحزمة من داخل التطبيق (منتقي الملفات)،
# و من بعد كيدير الدوران على 604 صفحة (tools/walk.py). قراءة فقط.
set -uo pipefail
mkdir -p shots

adb wait-for-device
for i in $(seq 1 120); do
  if [ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = "1" ]; then break; fi
  sleep 2
done
adb shell settings put global window_animation_scale 0.5
adb shell settings put global transition_animation_scale 0.5
adb shell settings put global animator_duration_scale 1.0
adb shell settings put system screen_off_timeout 1800000
adb shell svc power stayon true >/dev/null 2>&1 || true
adb shell wm dismiss-keyguard >/dev/null 2>&1 || true
# حوارات «التطبيق ما كيجاوبش» ديال المشغّل كتوقف الشاشة و كتخلي كل تصويرة حوار.
# هاد الإعداد كيخبيها، و التطبيق راسو ما كيتأثرش.
adb shell settings put global hide_error_dialogs 1
adb shell settings put secure anr_show_background 0 || true
adb shell svc wifi disable >/dev/null 2>&1 || true
adb shell svc data disable >/dev/null 2>&1 || true
sleep 10

adb install -r "$APK" || { echo "the APK did not install"; exit 1; }

python3 tools/walk_setup.py 2>&1 | tee shots/setup.log || { echo "SETUP FAILED"; exit 1; }

python3 tools/walk.py 2>&1 | tee shots/walk.log
