#!/usr/bin/env python3
"""كيجهّز التطبيق للدوران: كيثبّت الحزمة من داخل التطبيق (منتقي الملفات)، بحال المستخدم.

بلا adb root و بلا كتابة ف /data/data: الـAPK اللي تدفع ماشي debuggable، و الحزمة
كتدخل من الباب اللي كيدخل منه المستخدم.
"""
import os
import sys
import time

sys.argv = [sys.argv[0], os.environ.get("APK", "app-walk.apk")]
import drive as D  # noqa: E402


def main():
    os.makedirs(D.SHOTS, exist_ok=True)
    D.adb("push", "good.zip", "/sdcard/Download/good.zip", timeout=600)
    D.launch()
    if D.find(["الحزب"], 40) is not None:
        time.sleep(1.5)
        D.shot("00-setup")
        print("setup ok: the pack is in place already")
        return 0
    D.shell("settings put global hide_error_dialogs 1")
    D.launch()
    # المنتقي يمكن يكون محلول من قبل على «Recent» و الملف باين: كندوسو عليه دغيا.
    tile = D.find(["good.zip"], 2)
    if tile is not None:
        print("the picker is already open on good.zip", flush=True)
        D.shell("input tap %d %d" % (tile["x"], max(10, tile["y"] - 150)))
        time.sleep(2)
        D.find(["الحزب"], 150)
    if D.find(["الحزب"], 25) is None:
        for attempt in (1, 2, 3):
            print("installing the pack from the picker, attempt %d" % attempt, flush=True)
            try:
                D.pick_pack("good.zip")
            except Exception as e:
                print("picker attempt failed:", e, flush=True)
                D.shell("am force-stop com.android.documentsui")
                D.launch()
                continue
            if D.find(["الحزب"], 150) is not None:
                break
    if D.find(["الحزب"], 20) is None:
        D.shot("00-setup-failed")
        print("SETUP FAILED: the reader never opened")
        return 1
    time.sleep(1.5)
    D.shot("00-setup")
    print("setup ok: the reader is open with the pack")
    return 0


if __name__ == "__main__":
    sys.exit(main())
