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

# حزمة التفسير من الإصدار ديالها مباشرة، بلا ما نعتمدو على التنزيل من داخل التطبيق.
if [ -n "${TAFSIR_PREINSTALL:-}" ]; then
  gh release download tafsir-all-v5 --pattern 'tafsir-all-v5.zip' --dir . --clobber 2>/dev/null \
    || curl -fL --retry 3 -o tafsir-all-v5.zip "https://github.com/youssefhoummad/warsh-mushaf/releases/download/tafsir-all-v5/tafsir-all-v5.zip"
  rm -rf /tmp/tafsir_unz && mkdir -p /tmp/tafsir_unz && unzip -q tafsir-all-v5.zip -d /tmp/tafsir_unz
  ls /tmp/tafsir_unz
  adb push /tmp/tafsir_unz/. /data/local/tmp/tafsir_all/ >/dev/null
  adb shell run-as com.temzit.quran mkdir -p files/tafsir_packs/all
  # الجملة كاملة بين قوسين: بلاها adb كيقسمها و cp كيبقى بلا حجة (وقع مرة).
  adb shell "run-as com.temzit.quran sh -c 'cp -r /data/local/tmp/tafsir_all/. files/tafsir_packs/all/'"
  echo "tafsir pack in place:"; adb shell run-as com.temzit.quran ls files/tafsir_packs/all
  if [ -z "$(adb shell run-as com.temzit.quran ls files/tafsir_packs/all | tr -d '\r')" ]; then
    echo "the tafsir bundle did not land in the app's files"; exit 1
  fi
fi

if [ -n "${UI_STEPS:-}" ]; then
  ONLY="$UI_STEPS" python3 tools/drive.py "$APK" 2>&1 | tee shots/walk.log
  exit 0
fi

# الحزمة كتدخل ب adb root (الـrelease ماشي debuggable)، و إلا ما قدرناش، من المنتقي.
adb root >/dev/null 2>&1 || true
adb wait-for-device
sleep 3
adb install -r "$APK" >/dev/null || { echo "the APK did not install"; exit 1; }
adb shell am start -n com.temzit.quran/.ComposeMushafActivity >/dev/null 2>&1 || true
sleep 10
adb shell am force-stop com.temzit.quran
OWNER=$(adb shell stat -c '%u:%g' /data/data/com.temzit.quran | tr -d '\r')
echo "app owner: $OWNER"
if [ -n "$OWNER" ] && [ -d "$PACK_UNZ" ]; then
  adb shell mkdir -p /data/data/com.temzit.quran/files/mushaf_pack
  adb push "$PACK_UNZ/." /data/data/com.temzit.quran/files/mushaf_pack/ >/dev/null
  adb shell chown -R "$OWNER" /data/data/com.temzit.quran/files/mushaf_pack
  adb shell restorecon -R /data/data/com.temzit.quran/files >/dev/null 2>&1 || true
  echo "pack files:"; adb shell ls /data/data/com.temzit.quran/files/mushaf_pack | head -5
fi
python3 tools/walk_setup.py 2>&1 | tee shots/setup.log || { echo "SETUP FAILED"; exit 1; }

python3 tools/walk.py 2>&1 | tee shots/walk.log
