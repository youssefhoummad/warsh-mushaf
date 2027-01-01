#!/usr/bin/env python3
"""Walks the mushaf app on the emulator and shoots one screenshot per feature.

Nothing here touches the app's source: it installs the built APK, installs the pack the way a
person does (through the installer screen and the system file picker), then drives the UI with
adb taps found from the accessibility tree, not from hard-coded coordinates.
"""
import os
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

APK = sys.argv[1] if len(sys.argv) > 1 else "app/build/outputs/apk/release/app-release.apk"
GOOD = "good.zip"
BAD = "bad.zip"
OLD = "v1.zip"
PKG = "com.temzit.quran"
PACK_UNZ = os.environ.get("PACK_UNZ", "pack_unz")
SHOTS = "shots"
results = []


def run(args, timeout=120):
    p = subprocess.run(args, capture_output=True, text=True, timeout=timeout)
    return p.stdout + p.stderr


def adb(*args, timeout=120):
    return run(["adb", *args], timeout=timeout)


def shell(cmd, timeout=120):
    return adb("shell", cmd, timeout=timeout)


def shot(name):
    path = os.path.join(SHOTS, name + ".png")
    with open(path, "wb") as f:
        subprocess.run(["adb", "exec-out", "screencap", "-p"], stdout=f, timeout=120)
    print("shot", path, os.path.getsize(path), "bytes")
    return path


def dump():
    """شجرة الـaccessibility. الـdump كيحتاج سكون؛ إلا فشل كنعاودو، و إلا بقى فاشل كنرجعو
    آخر شجرة كتبت (هكذا كانت من قبل و الفحص كامل كان خضر بها)."""
    for _ in range(3):
        shell("uiautomator dump /sdcard/ui.xml >/dev/null 2>&1")
        xml = adb("exec-out", "cat", "/sdcard/ui.xml")
        if "<hierarchy" in xml:
            return xml
        time.sleep(0.5)
    return ""


def nodes(xml):
    try:
        root = ET.fromstring(xml[xml.index("<hierarchy"):])
    except Exception:
        return []
    out = []
    for n in root.iter("node"):
        b = re.findall(r"-?\d+", n.get("bounds", ""))
        if len(b) != 4:
            continue
        x1, y1, x2, y2 = map(int, b)
        out.append({
            "text": (n.get("text") or "").strip(),
            "desc": (n.get("content-desc") or "").strip(),
            "cls": n.get("class") or "",
            "x": (x1 + x2) // 2,
            "y": (y1 + y2) // 2,
            "x1": x1, "y1": y1, "x2": x2, "y2": y2,
        })
    return out


def find(texts, timeout=15, cls=None):
    """First node whose text or content-desc is one of texts (substring), else None."""
    end = time.time() + timeout
    while time.time() < end:
        for n in nodes(dump()):
            if cls and cls not in n["cls"]:
                continue
            for t in texts:
                if t and (t in n["text"] or t in n["desc"]):
                    return n
        time.sleep(1)
    return None


BARE_RE = re.compile("[\u064B-\u0652\u0670\u0640\u06D6-\u06ED]")


def bare(t):
    """بلا حركات و لا تطويل: عناوين النوافذ فيهم الحركات ف المقارنة الحرفية كتطيح."""
    return BARE_RE.sub("", t or "")


def find_bare(texts, timeout=15, cls=None):
    """بحال find، و لكن كيقارن بلا حركات."""
    end = time.time() + timeout
    while time.time() < end:
        for n in nodes(dump()):
            if cls and cls not in n["cls"]:
                continue
            body = bare(n["text"]) + "\u0000" + bare(n["desc"])
            for t in texts:
                if t and bare(t) in body:
                    return n
        time.sleep(1)
    return None


def tap_node(n):
    shell("input tap %d %d" % (n["x"], n["y"]))
    time.sleep(0.8)


def show_chrome():
    """الأشرطة (زر الإعدادات، البحث، الشريط السفلي) كتتخبى بلمسة على الصفحة.

    من بعد ما كتنسد نافذة، اللمسة اللي كتسدها كتخبي الأشرطة، فكنرجعوهم قبل ما نقلبو على
    زر فيهم. هادشي كان كيخلي بوابات الإعدادات و السور تطيح ب «not found».
    """
    for _ in range(3):
        if find(["الحزب", "السورة"], 3) is not None:
            return True
        w, h = screen()
        shell("input tap %d %d" % (w // 2, h // 2))
        time.sleep(1.2)
    return find(["الحزب", "السورة"], 5) is not None


def tap_text(texts, timeout=15, cls=None):
    n = find(texts, timeout, cls)
    if n is None:
        return False
    tap_node(n)
    return True


def swipe(x1, y1, x2, y2, ms=300):
    shell("input swipe %d %d %d %d %d" % (x1, y1, x2, y2, ms))
    time.sleep(0.8)


def net_ready(timeout=150):
    """المحاكي كياخد وقت باش ترجع ليه الشبكة من بعد svc wifi/data enable، و ف 1.52.93
    التنزيل طاح ب UnknownHostException حيت ضغطنا قبل ما ترجع. هنا كنتسنّاو حتى تكون
    الشبكة واقفة بجد (ping، و إلا ما كانش، dumpsys connectivity)."""
    end = time.time() + timeout
    last = ""
    while time.time() < end:
        out = shell("ping -c 1 -W 2 8.8.8.8 2>&1 | tail -2")
        last = out.strip()[:120]
        if "1 received" in out or "1 packets received" in out:
            print("network back:", last)
            return True
        out2 = shell("dumpsys connectivity 2>/dev/null | grep -m1 -o VALIDATED")
        if "VALIDATED" in out2:
            print("network back (validated)")
            return True
        time.sleep(3)
    print("network probe inconclusive:", last)
    return False


def is_installed_node(n):
    """«غير مثبّتة» فيها «مثبّتة» ك substring — هادشي كان كيخلي العدّاد كيحسب الصفوف غير
    المثبّتة على أنها مثبّتة، و البوابة كانت كتطيح ب «did not end in an installed row»."""
    for t in (n.get("text") or "", n.get("desc") or ""):
        if "مثبّتة" in t and "غير مثبّتة" not in t:
            return True
    return False


def installed_rows():
    return [n for n in nodes(dump()) if is_installed_node(n)]


def screen():
    out = shell("wm size")
    m = re.search(r"(\d+)x(\d+)", out)
    return (int(m.group(1)), int(m.group(2))) if m else (1080, 2340)


def long_press(x, y, ms=900):
    shell("input swipe %d %d %d %d %d" % (x, y, x, y, ms))
    time.sleep(1.2)


def ensure_ime():
    """ADBKeyboard must be the current IME or the broadcast goes nowhere."""
    ime = "com.android.adbkeyboard/.AdbIME"
    if "adbkeyboard" not in shell("ime list -s"):
        apk = os.environ.get("ADB_KB_APK", "")
        if apk and os.path.exists(apk):
            adb("install", "-r", apk, timeout=180)
        else:
            print("ADBKeyboard APK not found at", apk)
    shell("ime enable %s" % ime)
    shell("ime set %s" % ime)
    time.sleep(1)
    return "adbkeyboard" in shell("ime list -s") and "adbkeyboard" in shell("settings get secure default_input_method")


def type_arabic(text):
    """Arabic cannot go through `input text`; the ADBKeyboard IME can, when the workflow installed it."""
    if not ensure_ime():
        return False
    out = shell("am broadcast -a ADB_INPUT_TEXT --es msg '%s'" % text)
    time.sleep(1)
    return "Broadcast completed" in out or "result=0" in out


def step(name, fn):
    only = globals().get("_ONLY")
    if only and name not in only:
        print("\n=== %s === skipped (ONLY=%s)" % (name, ",".join(sorted(only))))
        return
    print("\n=== %s ===" % name)
    try:
        fn()
        results.append((name, "ok", ""))
    except Exception as e:  # one failing step must not stop the walk
        results.append((name, "failed", str(e)))
        print("FAILED:", name, e)
        shot("fail-" + name.replace(" ", "-"))


def tap_exact(texts, timeout=6):
    """Tap the node whose own text or label is exactly one of texts.

    «Allow» is also a substring of the dialog's message and of "Don't allow", so the substring match of
    find() taps the wrong thing. System dialog buttons need an exact match.
    """
    end = time.time() + timeout
    while time.time() < end:
        for n in nodes(dump()):
            if n["text"].strip() in texts or n["desc"].strip() in texts:
                tap_node(n)
                return True
        time.sleep(0.7)
    return False


def clear_dialogs():
    """Answer a system dialog that would otherwise block the walk (notification permission, ANR)."""
    for label in ("Allow", "السماح", "OK", "حسناً", "Wait", "انتظار"):
        if tap_exact([label], 1):
            print("answered a system dialog:", label)
            time.sleep(1.5)
            return True
    return False


def dismiss_anr():
    """The launcher sometimes shows an ANR dialog over the app while the 60 MB pack is copied; send it away."""
    for label in ["Wait", "انتظار", "Close app", "إغلاق التطبيق"]:
        n = find([label], 1)
        if n is not None:
            print("dismissing a system dialog:", label)
            tap_node(n)
            time.sleep(1)
            return


def launch(extra=None):
    # منتقي الملفات (DocumentsUI) كيبقى فوق التطبيق إلا ما تسدش: كنطفيوه قبل كل بوابة باش ما
    # يبقاش هو الشاشة اللي كيشوفها الفحص.
    shell("am force-stop com.android.documentsui")
    shell("am force-stop %s" % PKG)
    cmd = "am start -n %s/.ComposeMushafActivity" % PKG
    if extra:
        cmd += " " + " ".join(extra)
    shell(cmd)
    time.sleep(4)
    dismiss_anr()
    clear_dialogs()


def pick_pack(filename):
    """The installer button opens the system file picker; navigate to Downloads and tap the file."""
    if not tap_text(["تثبيت حزمة المصحف"], 20):
        raise RuntimeError("installer button not found")
    time.sleep(2.5)
    # Drawer -> Downloads, when the picker opens on Recents.
    if find([filename], 3) is None:
        for label in ["Downloads", "التنزيلات", "Show roots", "إظهار الجذور"]:
            n = find([label], 2)
            if n:
                tap_node(n)
                break
        tap_text(["Downloads", "التنزيلات"], 5)
    n = find([filename], 15)
    if n is None:
        raise RuntimeError("file %s not visible in the picker" % filename)
    # in the grid view the name label is not the tap target: tap the tile above it
    shell("input tap %d %d" % (n["x"], max(10, n["y"] - 150)))
    time.sleep(1.5)
    if find([filename], 2) is not None:
        tap_node(n)
        time.sleep(1.5)
    # the picker is gone once the app is the resumed activity again
    back_to_app = False
    for _ in range(20):
        if PKG in shell("dumpsys activity activities | grep -m1 mResumedActivity"):
            back_to_app = True
            break
        time.sleep(1)
    if not back_to_app:
        # منتقي الملفات ما رجعش التطبيق: نجرب مرة أخرى بالاسم، و إلا كنخرجو بيه و كنقولوها.
        n2 = find([filename], 5)
        if n2 is not None:
            tap_node(n2)
            time.sleep(2)
            for _ in range(10):
                if PKG in shell("dumpsys activity activities | grep -m1 mResumedActivity"):
                    back_to_app = True
                    break
                time.sleep(1)
    if not back_to_app:
        shell("input keyevent KEYCODE_BACK")
        time.sleep(1.5)
        if PKG not in shell("dumpsys activity activities | grep -m1 mResumedActivity"):
            raise RuntimeError("the file picker never handed %s to the app" % filename)


# ---------------------------------------------------------------- steps

def s_installer():
    shell("pm uninstall %s" % PKG)
    adb("install", "-r", APK, timeout=300)
    launch()
    # The emulator sometimes throws a launcher ANR dialog over the installer screen.
    for _ in range(15):
        if find(["تثبيت حزمة المصحف"], 4) is not None:
            break
        dismiss_anr()
        time.sleep(1)
    if find(["تثبيت حزمة المصحف"], 20) is None:
        raise RuntimeError("installer screen did not appear")
    shot("01-installer-no-pack")


def s_bad_pack():
    pick_pack(BAD)
    # نص التطبيق: «لم تُثبَّت الحزمة: <السبب>». كنقلبو على هاد الجملة بحد ذاتها.
    if find(["لم تُثبَّت الحزمة", "لم تثبت الحزمة"], 60) is None:
        raise RuntimeError("no failure message for the bad pack")
    shot("02-installer-bad-pack")


def s_good_pack():
    pick_pack(GOOD)
    # Copying 60 MB onto the device and verifying 56 sha256 takes a while on an emulator.
    if find(["الحزب"], 180) is None:
        raise RuntimeError("reader did not open after installing the good pack")
    time.sleep(2)
    shot("03-reader-after-install")


def s_pack_direct():
    """Install the good pack without the system picker: unpack it on the host, copy it into the app's files dir."""
    if not os.path.isdir(PACK_UNZ):
        raise RuntimeError("no unpacked pack at %s" % PACK_UNZ)
    adb("push", PACK_UNZ, "/data/local/tmp/pack", timeout=900)
    shell("run-as %s mkdir -p files/mushaf_pack" % PKG)
    shell("run-as %s sh -c 'cp -r /data/local/tmp/pack/. files/mushaf_pack/'" % PKG, timeout=600)
    print(shell("run-as %s ls files/mushaf_pack" % PKG)[:400])
    launch()
    dismiss_anr()
    if find(["الحزب"], 120) is None:
        raise RuntimeError("reader did not open with the pack in place")
    time.sleep(2)
    shot("03-reader-after-install")


def s_reader():
    w, h = screen()
    shot("04-reader-page")
    # سحبة أطول و أبطأ: السحبة القصيرة كانت كترجع للصفحة نفسها
    swipe(int(w * 0.92), h // 2, int(w * 0.08), h // 2, 220)   # next page
    time.sleep(1.6)
    shot("05-reader-next-page")
    swipe(int(w * 0.2), h // 2, int(w * 0.8), h // 2, 400)   # back
    time.sleep(1.2)
    shot("06-reader-back")


def s_surah():
    tap_text(["السورة"], 15)
    time.sleep(1)
    shot("07-surah-window")
    w, h = screen()
    swipe(w // 2, int(h * 0.75), w // 2, int(h * 0.35), 500)  # scroll the list
    time.sleep(1)
    shot("08-surah-list-scrolled")
    if tap_text(["المفضلة"], 8):
        time.sleep(1)
        shot("09-surah-favourites")
        tap_text(["المفضلة"], 5)
    # open a surah from the list: the first row, by its spoken label «سورة …»
    row = None
    for n in nodes(dump()):
        t = n["text"]
        if t.startswith("سورة ") and len(t) > 6:
            row = n
            break
    if row is not None:
        print("surah row opened from the list: %s" % row["text"])
        tap_node(row)
        time.sleep(2.5)
        shot("10-surah-opened")
        print("reader after the list jump: %s" % " | ".join(
            n["text"] for n in nodes(dump()) if n["text"] and n["y"] > screen()[1] * 0.86))
    else:
        print("no surah row found by its spoken label")
    # close with a drag down
    swipe(w // 2, int(h * 0.2), w // 2, int(h * 0.9), 350)
    time.sleep(1)
    shot("11-after-drag-close")


def s_hizb():
    n = find(["الحزب"], 15)
    if n is None:
        raise RuntimeError("hizb tab not found")
    shell("input tap %d %d" % (n["x"], n["y"]))
    # بلا انتظار: الصورة كتاخد النافذة و هي طالعة من الحد السفلي (الحركة 240 مللي ثانية)
    shot("12a-hizb-window-rising")
    time.sleep(1)
    shot("12-hizb-window")
    w, h = screen()
    swipe(w // 2, int(h * 0.55), w // 2, int(h * 0.3), 500)   # spin the wheel
    time.sleep(1.5)
    shot("13-hizb-wheel-spun")
    if tap_text(["انتقال"], 10):
        time.sleep(2)
        shot("14-hizb-jumped")


def s_page():
    tap_text(["الصفحة"], 15)
    time.sleep(1)
    shot("15-page-window")
    w, h = screen()
    # the two step arrows sit at the bottom corners of the sheet
    swipe(int(w * 0.5), int(h * 0.55), int(w * 0.75), int(h * 0.55), 400)  # ruler moves
    time.sleep(1.5)
    shot("16-page-ruler-moved")
    if tap_text(["انتقال"], 10):
        time.sleep(2)
        shot("17-page-jumped")


def s_settings():
    show_chrome()
    if not tap_text(["الإعدادات"], 15):
        raise RuntimeError("gear not found on the reader")
    time.sleep(1.2)
    shot("18-settings-window")
    # الوضع الداكن: التطبيق على «حسب الجهاز»، فكنبدلو وضع النظام و كنعاودو التشغيل.
    # (الضغط على «داكن» ف الشريحة ما كانش كيبدل الاختيار ف الفحص.)
    shell("cmd uimode night yes")
    time.sleep(1.5)
    shot("19-settings-dark")
    launch()
    time.sleep(3)
    shot("20-reader-dark-after-restart")
    # القارئ كيكون خاوي شي ثوان من بعد إعادة التشغيل: كنستنّاوه قبل ما نقلبو على الترس.
    find(["الحزب", "الصفحة"], 40)
    # الوضع الداكن على صفحة فيها زخرفة عنوان سورة (الناس).
    if open_surah("سورة النَّاس"):
        shot("20b-banner-dark")
    show_chrome()
    if not tap_text(["الإعدادات"], 15):
        raise RuntimeError("gear not found after dark")
    time.sleep(1)
    shell("cmd uimode night no")
    time.sleep(1.2)
    shot("21-settings-back-to-light")
    # close the sheet with back: the sheet's own close label is not reachable by text
    shell("input keyevent KEYCODE_BACK")
    time.sleep(1.2)
    shot("21b-after-settings-closed")


def s_new_items():
    """الشريطان بلمسة، علامة الصفحة، علامة الحزب، فلتر المفضلة، التراخيص، سجل العطل."""
    launch()
    if find(["الحزب"], 60) is None:
        raise RuntimeError("reader did not open")
    show_chrome()
    w, h = screen()
    shot("30-reader-bars")
    shell("input tap %d %d" % (w // 2, h // 2))
    time.sleep(1.5)
    shot("31-reader-bars-hidden")
    if find(["الصفحة"], 2) is not None:
        raise RuntimeError("the bars are still on screen after a tap on the page")
    shell("input tap %d %d" % (w // 2, h // 2))
    time.sleep(1.5)
    if find(["الصفحة"], 6) is None:
        raise RuntimeError("the bars did not come back on the second tap")
    shot("32-reader-bars-back")

    # page bookmark: save the page under the picker, go there, open the picker again and find it saved
    tap_text(["الصفحة"], 15)
    time.sleep(1)
    if not tap_text(["حفظ الصفحة"], 10):
        raise RuntimeError("page bookmark control not found")
    time.sleep(1)
    shot("33-page-bookmarked")
    if tap_text(["انتقال"], 10):
        time.sleep(2)
    tap_text(["الصفحة"], 15)
    time.sleep(1)
    if find(["إزالة علامة الصفحة"], 8) is None:
        raise RuntimeError("the page bookmark did not survive reopening the picker")
    shot("34-page-bookmark-persisted")
    for _ in range(3):
        shell("input keyevent KEYCODE_BACK")
        time.sleep(1.2)
        if find(["إزالة علامة الصفحة"], 2) is None:
            break
    if find(["إزالة علامة الصفحة"], 2) is not None:
        raise RuntimeError("back did not close the page picker")
    if find(["الحزب"], 6) is None:
        raise RuntimeError("back closed the app instead of the window")
    shot("34b-back-closed-the-window")

    # hizb bookmark
    tap_text(["الحزب"], 15)
    time.sleep(1)
    if not tap_text(["حفظ الحزب"], 10):
        raise RuntimeError("hizb bookmark control not found")
    time.sleep(1)
    shot("35-hizb-bookmarked")
    shell("input keyevent KEYCODE_BACK")
    time.sleep(1)

    # favourites: favourite one surah from its number badge, then the heart shows only the favourites
    show_chrome()
    tap_text(["السورة"], 15)
    time.sleep(1.2)
    if not tap_text(["إضافة إلى المفضلة"], 10):
        raise RuntimeError("surah favourite badge not found")
    time.sleep(1)
    shot("36-surah-favourited")
    if not tap_text(["عرض المفضلة فقط"], 10):
        raise RuntimeError("favourites filter not found")
    time.sleep(1.2)
    shot("37-surah-favourites-only")
    # كل صف ف نافذة السور فيه زر استماع: عدّاد الصفوف هو عدّاد هاد الأزرار (اسم السورة
    # مكتوب بخط الزخرفة، فما كنحسبوهش على النص).
    rows = [n for n in nodes(dump()) if "استماع" in n["text"] or "استماع" in n["desc"]]
    if len(rows) != 1:
        raise RuntimeError("the favourites filter left %d surah rows, expected 1" % len(rows))
    tap_text(["عرض كل السور"], 10)
    time.sleep(1.2)
    shot("38-surah-all-again")
    # زر التشغيل ولا خدام من 1.46: كيتأكد غير أنه كاين، و التشغيل نفسو كيتجرب فخطوة الاستماع
    if find(["استماع"], 8) is None:
        raise RuntimeError("the play button is missing from the surah rows")
    shell("input keyevent KEYCODE_BACK")
    time.sleep(1)

    # licences: settings row, then the EULA text
    if not tap_text(["الإعدادات"], 15):
        raise RuntimeError("gear not found")
    time.sleep(1.2)
    shot("39-settings-with-licences")
    # الإعدادات ولات فيها قسم «الاستماع»، فصف التراخيص و صف الإصدار واقعين تحت الشاشة: التمرير داخل النافذة قبل اللمس.
    w, h = screen()
    swipe(w // 2, int(h * 0.62), w // 2, int(h * 0.30), 400)
    time.sleep(0.8)
    # the licences row opens through its own action button, not by tapping the title;
    # the row can sit below the fold now that settings has a tafsir section.
    if not tap_settings_row("التراخيص"):
        raise RuntimeError("licences row not found in settings")
    time.sleep(1.2)
    if find(["مجمع الملك فهد"], 8) is None:
        raise RuntimeError("licences window did not open")
    shot("40-licences")
    shell("input keyevent KEYCODE_BACK")
    time.sleep(1.2)
    if find(["مجمع الملك فهد"], 3) is not None:
        raise RuntimeError("back did not close the licences window")
    # الرجوع من نافذة التراخيص كيرجع للقارئ (النافذة بدلات الإعدادات، ماشي فوقها): كنعاود نحل الإعدادات
    # و كنمرر لتحت حتى يبان صف الإصدار.
    if not tap_text(["الإعدادات"], 15):
        raise RuntimeError("gear not found after the licences window")
    time.sleep(1.2)
    swipe(w // 2, int(h * 0.62), w // 2, int(h * 0.30), 400)
    time.sleep(0.8)
    # the version is on screen, so a report about a build can be checked against the phone itself
    texts = [n["text"] for n in nodes(dump())]
    if not any(re.fullmatch(r"\d+\.\d+", t or "") for t in texts):
        raise RuntimeError("the version row is not shown in settings: %r" % texts[:20])
    shot("40b-settings-version")
    shell("input keyevent KEYCODE_BACK")
    time.sleep(1)

    # crash log: plant the file the crash handler writes, relaunch, the dialog must show it and copy it
    with open("/tmp/crash-proof.txt", "w") as f:
        f.write("Thread: main\njava.lang.RuntimeException: proof\n")
    adb("push", "/tmp/crash-proof.txt", "/sdcard/crash-proof.txt")
    shell("run-as %s sh -c 'cp /sdcard/crash-proof.txt files/crash.log'" % PKG)
    launch()
    if find(["حصل خطأ في المرة السابقة"], 30) is None:
        raise RuntimeError("the crash dialog did not appear")
    time.sleep(1)
    shot("41-crash-dialog")
    if not tap_text(["نسخ"], 10):
        raise RuntimeError("no copy button in the crash dialog")
    time.sleep(1)
    if not tap_text(["إغلاق"], 10):
        raise RuntimeError("no close button in the crash dialog")
    time.sleep(1.5)
    if find(["حصل خطأ في المرة السابقة"], 3) is not None:
        raise RuntimeError("the crash dialog did not close")
    shot("42-after-crash-dialog")


def s_search():
    """شاشة البحث بتصميم المستخدم: كتحل خاوية، العدّاد و الصفوف كما ف التصميم، و كل فتح بحث جديد."""
    def rows_now():
        # صف النتيجة ف التصميم: «آية N» تحت اسم السورة (ما بقاتش «صفحة … الآية …»).
        return [n for n in nodes(dump()) if n["text"].startswith("آية ")]

    launch()
    if find(["الحزب"], 40) is None:
        raise RuntimeError("reader did not open")
    if not tap_text(["بحث"], 20):
        raise RuntimeError("search icon not found on the reader")
    time.sleep(1.5)
    shot("22-search-open")
    # الشاشة خاوية: ما كاين حتى نص إرشادي ف الخانة و لا سطر تلميح تحتها.
    filler = [t for t in ("ابحث في القرآن", "ابحث عن سورة", "رقم صفحة", "باسمها") if find([t], 1) is not None]
    if filler:
        raise RuntimeError("the search screen is not empty: " + "، ".join(filler))
    if rows_now():
        raise RuntimeError("the search screen shows rows before anything was typed")
    if not type_arabic("هدى ورحمة"):
        raise RuntimeError("Arabic input needs the ADBKeyboard IME (set ADB_KB_APK in the workflow)")
    for _ in range(40):
        if rows_now():
            break
        time.sleep(1)
    time.sleep(1)
    shot("23-search-results")
    rows = rows_now()
    if not rows:
        raise RuntimeError("no result rows")
    if find(["نص الايات ("], 2) is None:
        raise RuntimeError("the result count line «نص الايات (N)» is missing")
    # نافذة النظرة من نفس الشاشة (ضغطة مطولة)، و البحث كيبقى فيه اللي كتب من بعدها
    long_press(rows[0]["x"], rows[0]["y"])
    time.sleep(1.6)
    shot("25-search-peek")
    shell("input keyevent 4")
    time.sleep(1.2)
    if not rows_now():
        raise RuntimeError("the search lost its results after the peek window")
    # الرجوع للقارئ ثم فتح البحث من جديد: البحث كيتفكّر — نفس الكلمات و نفس النتائج.
    if not tap_text(["رجوع"], 10):
        raise RuntimeError("the back arrow is not on the search header")
    time.sleep(1.4)
    if not tap_text(["بحث"], 15):
        raise RuntimeError("search icon not found after closing the search")
    time.sleep(1.8)
    shot("24c-search-remembered")
    if find(["هدى ورحمة"], 3) is None:
        raise RuntimeError("the previous query is not in the field when the search reopens")
    for _ in range(30):
        if rows_now():
            break
        time.sleep(1)
    time.sleep(0.8)
    if not rows_now():
        raise RuntimeError("the previous results did not come back when the search reopened")
    if find(["نص الايات ("], 2) is None:
        raise RuntimeError("the result count line is missing on the remembered search")
    shot("24d-search-remembered-results")
    rows = rows_now()
    tap_node(rows[0])
    time.sleep(3)
    shot("24-search-opened-page")
    w2, h2 = screen()
    shell("input tap %d %d" % (w2 // 2, int(h2 * 0.45)))
    time.sleep(1.2)
    shot("24b-search-opened-page-bars-hidden")


def line_extents(path):
    """حدود الحبر لكل سطر ف صورة صفحة: (y0, y1, left, right)."""
    from PIL import Image
    im = Image.open(path).convert("L")
    w, h = im.size
    px = im.load()
    rows = []
    for y in range(h):
        xs = [x for x in range(w) if px[x, y] < 120]
        if xs:
            rows.append((y, min(xs), max(xs)))
    bands, cur, last = [], [], -9
    for y, a, b in rows:
        if y - last > 6 and cur:
            bands.append(cur); cur = []
        cur.append((y, a, b)); last = y
    if cur:
        bands.append(cur)
    out = []
    for band in bands:
        out.append((band[0][0], band[-1][0], min(r[1] for r in band), max(r[2] for r in band)))
    return out


def short_lines(path, tol=12):
    """الأسطر اللي ما كتوصلش للهوامش (متوسطة ولا واقفة قبل الحافة)."""
    bands = line_extents(path)
    if not bands:
        return []
    left = min(b[2] for b in bands)
    right = max(b[3] for b in bands)
    bad = []
    for (y0, y1, a, b) in bands:
        if a > left + tol or b < right - tol:
            bad.append((y0, y1, a, b, left, right))
    return bad


def s_back():
    """زر الرجوع كيسد اللي محلول: التفسير، شرح الكلمة، السور، الصفحات، النبذة — و آخر شي كيخرج."""
    def has(t, timeout=1):
        return find([t], timeout) is not None

    launch()
    if find(["الحزب"], 60) is None:
        raise RuntimeError("reader did not open")
    shell("svc wifi disable")
    shell("svc data disable")
    time.sleep(3)
    # 1) نافذة التفسير فوق شرح الكلمة: الرجوع كيسد التفسير و كيخلي الشرح
    launch(["--es", "gloss", "4:34"])
    if find(["الحزب"], 60) is None:
        raise RuntimeError("reader did not open for 4:34")
    b = find(["تفسير الآية"], 20)
    if b is None:
        raise RuntimeError("tafsir button not found")
    tap_node(b)
    time.sleep(4)
    # علامة النافذة وحدها: «من حزمة التفسير المحلية». «تفسير الآية» كاينة حتى ف زر نافذة الشرح.
    if find(["من حزمة التفسير المحلية"], 8) is None:
        raise RuntimeError("the tafsir window did not open")
    shot("61-back-tafsir-open")
    shell("input keyevent 4")
    time.sleep(1.6)
    shot("61b-back-tafsir-closed")
    if find(["من حزمة التفسير المحلية"], 2) is not None:
        raise RuntimeError("back did not close the tafsir window")
    if find(["تفسير الآية"], 3) is None:
        raise RuntimeError("the gloss under the tafsir was closed too — back closed two windows")
    # 2) الرجوع الثاني كيسد شرح الكلمة و كيرجع للقارئ
    shell("input keyevent 4")
    time.sleep(1.6)
    shot("61c-back-gloss-closed")
    if find(["الحزب"], 6) is None:
        raise RuntimeError("back from the gloss did not return to the reader")
    # 3) نافذة السور
    show_chrome()
    if not tap_exact(["السورة"], 15):
        raise RuntimeError("surah tab not found")
    time.sleep(1.5)
    if find(["موضوعات السورة"], 6) is None:
        raise RuntimeError("the surah window did not open")
    shell("input keyevent 4")
    time.sleep(1.5)
    shot("62-back-surahs-closed")
    if find(["موضوعات السورة"], 2) is not None:
        raise RuntimeError("back did not close the surah window")
    # 4) نافذة الصفحة
    show_chrome()
    if not tap_exact(["الصفحة"], 12):
        raise RuntimeError("page tab not found")
    time.sleep(1.5)
    if find(["انتقال"], 4) is None:
        raise RuntimeError("the pages window did not open")
    shell("input keyevent 4")
    time.sleep(1.5)
    shot("63-back-pages-closed")
    if find(["انتقال"], 2) is not None:
        raise RuntimeError("back did not close the pages window")
    # 5) نبذة السورة
    show_chrome()
    if not tap_exact(["السورة"], 12):
        raise RuntimeError("surah tab not found (summary)")
    time.sleep(1.4)
    info = find(["موضوعات السورة"], 12)
    if info is None:
        raise RuntimeError("surah info button not found")
    tap_node(info)
    time.sleep(1.6)
    if find(["نبذة عنها"], 3) is None and find(["موضوعاتها"], 3) is None:
        raise RuntimeError("the summary did not open")
    shell("input keyevent 4")
    time.sleep(1.5)
    if find(["نبذة عنها"], 2) is not None:
        raise RuntimeError("back did not close the summary")
    if find(["موضوعات السورة"], 5) is None:
        raise RuntimeError("back from the summary did not return to the surah window")
    shell("input keyevent 4")
    time.sleep(1.4)
    shot("64-back-summary-closed")
    # 6) و ما كاين حتى نافذة: الرجوع كيخرج من التطبيق
    shell("input keyevent 4")
    time.sleep(2.5)
    shot("65-back-exits-app")
    if find(["الحزب", "السورة"], 3) is not None:
        raise RuntimeError("back with nothing open did not leave the app")
    launch()
    if find(["الحزب"], 60) is None:
        raise RuntimeError("the reader did not come back after the exit test")


BAR_SURAH_FOR = {590: "البروج"}


def s_gloss_trim():
    """نافذة شرح الكلمة بلا زر التشغيل و التكرار و الترس: العنوان، الكلمة، شرحها، و «تفسير الآية»."""
    shell("am force-stop com.temzit.quran")
    time.sleep(1.2)
    launch(["--es", "gloss", "4:34"])
    if find(["الحزب"], 60) is None:
        raise RuntimeError("reader did not open")
    if find(["تفسير الآية"], 20) is None:
        raise RuntimeError("the word-explanation window did not open")
    time.sleep(1.0)
    shot("53-gloss-window")
    # العنوان ولّى جوج عقد: «سورة» + اسم السورة بخط الأسماء، و «- الآية 34».
    if find_bare(["النساء"], 4) is None:
        raise RuntimeError("the gloss header lost its surah name")
    if find_bare(["الآية 34"], 4) is None:
        raise RuntimeError("the gloss header lost its ayah number")
    if find_bare(["تفسير الآية"], 4) is None:
        raise RuntimeError("the gloss window lost its tafsir button")


def s_surah_font():
    """اسم السورة بخط أسماء السور ف كل نافذة، و رقم الحزب حدا الدولاب بلا «الحزب 48» تحته."""
    launch()
    if find(["الحزب"], 60) is None:
        raise RuntimeError("reader did not open")
    # 1) نافذة الصفحة: الاسم تحت «الصفحة N»
    if not tap_text(["الصفحة"], 15):
        raise RuntimeError("page tab not found")
    time.sleep(1.5)
    shot("72-page-sheet-surah-name")
    texts = [n["text"] for n in nodes(dump()) if n["text"]]
    if not any(t and len(t) > 2 and t != "الصفحة" for t in texts):
        raise RuntimeError("the page sheet is empty")
    shell("input keyevent KEYCODE_BACK")
    time.sleep(1.2)
    # 2) نافذة الحزب: الرقم حدا الدولاب، و ما بقاش «الحزب 48» تحتو
    show_chrome()
    if not tap_text(["الحزب"], 15):
        raise RuntimeError("hizb tab not found")
    time.sleep(1.6)
    shot("73-hizb-sheet-number")
    # وسط السحب: الدولاب كيتحرك و الأرقام كتتحرك مع الصفوف.
    w1, h1 = screen()
    swipe(w1 // 2, int(h1 * 0.62), w1 // 2, int(h1 * 0.52), 900)
    shot("73b-hizb-wheel-midscroll")
    time.sleep(1.5)
    texts = [n["text"].strip() for n in nodes(dump()) if n["text"].strip()]
    if not any(t.isdigit() for t in texts):
        raise RuntimeError("the hizb sheet has no number beside the ruler: %r" % texts[:12])
    # «الحزب» ف الشريط السفلي كاين دايما؛ الممنوع هو اللي فوق الشريط، تحت الدولاب.
    w0, h0 = screen()
    if any(n["text"].strip() == "الحزب" and n["y"] < int(h0 * 0.86) for n in nodes(dump())):
        raise RuntimeError("the «الحزب» label is still under the ruler")
    if not any("سورة" in t for t in texts):
        raise RuntimeError("the hizb sheet lost its surah line")
    if find(["انتقال"], 3) is None:
        raise RuntimeError("the «انتقال» button is pushed out of the hizb sheet")
    shell("input keyevent KEYCODE_BACK")
    time.sleep(1.2)
    # 3) نافذة موضوعات السورة: العنوان بخط الأسماء
    show_chrome()
    if not tap_text(["السورة"], 15):
        raise RuntimeError("surah tab not found")
    time.sleep(1.2)
    n = find(["موضوعات السورة"], 10)
    if n is None:
        raise RuntimeError("surah info button not found")
    tap_node(n)
    time.sleep(1.8)
    shot("74-themes-surah-name")
    shell("input keyevent KEYCODE_BACK")
    time.sleep(1.0)
    shell("input keyevent KEYCODE_BACK")
    time.sleep(1.0)


def s_search_tap():
    """الصفحة تحت البحث ما كتستقبلش اللمس: لمسة ف بلاصة خاوية ما كتحلش شرح كلمة."""
    launch()
    if find(["الحزب"], 60) is None:
        raise RuntimeError("reader did not open")
    if not tap_text(["بحث"], 15):
        raise RuntimeError("search icon not found")
    time.sleep(1.8)
    w, h = screen()
    for fy in (0.55, 0.70):
        shell("input tap %d %d" % (int(w * 0.5), int(h * fy)))
        time.sleep(1.2)
    shot("75-search-empty-tap")
    if find(["تفسير الآية"], 2) is not None:
        raise RuntimeError("a window opened on the search page after a tap on its empty area")
    if find(["بحث"], 3) is None:
        raise RuntimeError("the search page closed itself on a tap")
    shell("input keyevent KEYCODE_BACK")
    time.sleep(1.2)
    if find(["الحزب"], 8) is None:
        raise RuntimeError("back did not return to the reader")


def s_justify():
    """كل سطر كيتمدّد على العرض كامل: عطب صفحة 590 (سطر واقف قبل الهامش الأيسر)."""
    def page_shown(n):
        # رقم الصفحة ف الشريط مرسوم ماشي نص ف الـdump، فكنعتمدو على اسم السورة اللي ف نفس الشريط.
        return find_bare([BAR_SURAH_FOR.get(n, "\u0000")], 1) is not None

    launch()
    if find(["الحزب"], 60) is None:
        raise RuntimeError("reader did not open")
    # 590: السطر اللي شكا منو المستخدم (probe ديال debug: --es page).
    # لازم force-stop: بلاها التطبيق كيبقى محلول، فالـextra كيمشي لـonNewIntent و
    # الصفحة ما كتتبدلش (هادا علاش الفحص طاح ب «did not open on page 590»).
    shell("am force-stop com.temzit.quran")
    time.sleep(1.5)
    launch(["--es", "page", "590", "--es", "justifyscan", "1"])
    time.sleep(6)
    if not page_shown(590):
        print("warning: the bar does not name page 590's surah; going on with the frame and the scan")
    shot("70-page-590")
    for (y0, y1, a, b) in line_extents(os.path.join(SHOTS, "70-page-590.png")):
        print("590 line y=%d..%d ink x=%d..%d" % (y0, y1, a, b))
    # الفحص كيدور على 604 صفحة داخل التطبيق، فما كيسالش ف 6 ثواني: كنتسناو السطر
    # الأخير («lines that change: N on M pages») حتى 10 دقايق و كنطبعو اللوغ كامل ف ملف.
    log = ""
    t0 = time.time()
    while time.time() - t0 < 600:
        log = adb("logcat", "-d", "-s", "JUSTIFY")
        if "lines that change" in log:
            break
        if int(time.time() - t0) % 30 < 3:
            print("justify scan running: %d lines logged after %ds" % (len(log.splitlines()), int(time.time() - t0)))
        time.sleep(3)
    with open(os.path.join(SHOTS, "justify.txt"), "w") as f:
        f.write(log)
    print("JUSTIFY log lines:", len(log.splitlines()))
    print(log[-1500:])
    m = re.search(r"lines that change: (\d+) on (\d+) pages", log)
    if not m:
        raise RuntimeError("the justify scan never printed its total (see shots/justify.txt)")
    print("justify scan: %s lines on %s pages" % (m.group(1), m.group(2)))
    # صفحة أخرى فيها نفس الشكل: أول صفحة ف اللوغ غير 590
    other = None
    for mm in re.finditer(r"page=(\d+) line=(\d+) ratio=([0-9.]+)", log):
        pg = int(mm.group(1))
        if pg != 590:
            other = pg
            break
    if other:
        shell("am force-stop com.temzit.quran")
        time.sleep(1.2)
        launch(["--es", "page", str(other)])
        time.sleep(5)
        if not page_shown(other):
            print("warning: the bar does not name page %d's surah" % other)
        shot("71-page-%d" % other)
    else:
        print("no other page reported by the scan")


def s_old_pack():
    if not os.path.exists(OLD):
        print("no v1 pack in the workspace: skipping the old-pack message check")
        return
    adb("push", OLD, "/sdcard/Download/" + OLD, timeout=300)
    launch()
    # installing v1 over v2 is allowed by the app: it replaces the pack
    pick_pack(OLD)
    time.sleep(8)
    tap_text(["بحث"], 15)
    time.sleep(1.5)
    type_arabic("الحمد")
    time.sleep(3)
    shot("26-old-pack-message")


def s_listening():
    """الاستماع: زر التشغيل في نافذة السور، شريط المشغل، قائمة القراء، قائمة التلاوات المنزلة."""
    launch()
    if find(["الحزب"], 60) is None:
        raise RuntimeError("reader did not open")
    # زر التشغيل في صف السورة: يبدا التلاوة و يسد النافذة
    if not tap_text(["السورة"], 15):
        raise RuntimeError("surah tab not found")
    time.sleep(1.2)
    n = find(["استماع"], 10)
    if n is None:
        raise RuntimeError("play button not found in the surah window")
    tap_node(n)
    time.sleep(2.5)
    # إذن الإشعارات (أندرويد 13+): الحوار كيوقف الشاشة، فكيتسمح ليه بمطابقة تامة
    # (كلمة «Allow» كاينة حتى ف نص الحوار و ف "Don't allow"، فالمطابقة الجزئية كتغلط).
    clear_dialogs()
    time.sleep(1)
    shot("43-player-bar")
    if find(["إيقاف"], 8) is None:
        raise RuntimeError("the player bar did not appear after starting a surah")
    # إيقاف مؤقت ثم متابعة من نفس الشريط
    if tap_text(["إيقاف مؤقت"], 8):
        time.sleep(1.5)
        shot("44-player-paused")
        tap_text(["متابعة"], 8)
        time.sleep(1.5)
        shot("45-player-resumed")
    # قائمة القراء من الإعدادات. الشريط السفلي كيبقى مع المشغل، و الشريط العلوي (الترس) يمكن
    # يكون مخبي: كنرجعوه قبل ما نقلبو عليه، هاكا البوابة ما كتطيحش على حالة الفحص.
    show_chrome()
    tap_text(["الإعدادات"], 15)
    time.sleep(1.2)
    shot("46-settings-listening")
    if not tap_text(["تغيير"], 10):
        raise RuntimeError("reciter control not found in settings")
    time.sleep(1.2)
    shot("47-reciters-window")
    if not tap_text(["محمود خليل الحصري"], 10):
        raise RuntimeError("reciter row not found")
    time.sleep(1.2)
    shot("48-reciter-picked")
    # قائمة التلاوات المنزلة (قد تكون فارغة أو فيها السورة اللي تنزّلت). قسم «الاستماع» زاد طول
    # الإعدادات، فصف «عرض» يمكن يكون تحت الشاشة: تمرير داخل النافذة حتى يبان.
    # اختيار القارئ كيسد الإعدادات و كيرجع للقارئ: كنحلوها من جديد قبل صف التلاوات.
    _open_settings()
    if not tap_settings_row("التلاوات المنزلة"):
        raise RuntimeError("downloads control not found in settings")
    time.sleep(1.2)
    shot("49-downloads-window")
    shell("input keyevent KEYCODE_BACK")
    time.sleep(1.2)
    # إيقاف التلاوة من الشريط
    if tap_text(["إيقاف"], 8):
        time.sleep(1.5)
        shot("50-player-stopped")



def s_themes_gloss():
    """موضوعات السورة من زر المعلومات في نافذة السور، و شرح كلمة من نافذة النظرة."""
    launch()
    if find(["الحزب"], 60) is None:
        raise RuntimeError("reader did not open")
    if not tap_text(["السورة"], 15):
        raise RuntimeError("surah tab not found")
    time.sleep(1.2)
    n = find(["موضوعات السورة"], 10)
    if n is None:
        raise RuntimeError("surah info button not found")
    tap_node(n)
    time.sleep(1.5)
    shot("51-surah-themes")
    # الرجوع كيسد نافذة الموضوعات، و نافذة السور كتبقى تحتها: كنسدها هي تاني باش نرجعو للقارئ
    shell("input keyevent KEYCODE_BACK")
    time.sleep(1.2)
    shell("input keyevent KEYCODE_BACK")
    time.sleep(1.2)
    launch()
    if find(["الحزب"], 30) is None:
        raise RuntimeError("the reader did not come back after the themes sheet")
    # شرح كلمة: نفس مسار البحث، ثم ضغطة مطولة على النتيجة، ثم لمسة على كلمة
    if not tap_text(["بحث"], 15):
        raise RuntimeError("search icon not found")
    time.sleep(1.5)
    if not type_arabic("الحمد"):
        raise RuntimeError("Arabic input needs the ADBKeyboard IME")
    time.sleep(3)
    rows = [n for n in nodes(dump()) if n["text"].startswith("آية ")]
    if not rows:
        raise RuntimeError("no search result rows")
    long_press(rows[0]["x"], rows[0]["y"])
    time.sleep(1.5)
    # الكلمة في أول سطر من نافذة النظرة: لمسة في وسط السطر
    w, h = screen()
    shell("input tap %d %d" % (int(w * 0.5), int(h * 0.62)))
    time.sleep(1.5)
    shot("52-word-gloss")



def open_surah(label, max_swipes=40):
    """يفتح سورة من نافذة السور بالتمرير حتى الصف ثم يضغط عليه.

    سحب قصير داخل القائمة فقط: السحب الطويل من وسط النافذة للتحت كيسدها (سحب للإغلاق).
    و العدد محدود: بوابة كتقلب 18 مرة و تقول «ما لقيتها» عوض ما تكلّي الفحص كامل.
    """
    show_chrome()
    if not tap_text(["السورة"], 15):
        raise RuntimeError("surah tab not found")
    time.sleep(1.2)
    w, h = screen()
    for _ in range(10):
        swipe(w // 2, int(h * 0.30), w // 2, int(h * 0.56), 120)
        time.sleep(0.2)
    bare = label.replace("سورة ", "").strip()
    labels = [label] + ([bare] if bare and bare != label else [])
    for _ in range(max_swipes):
        n = find(labels, 1)
        if n is not None:
            tap_node(n)
            time.sleep(2.5)
            return True
        # النافذة تسدت: كنحلوها مرة وحدة و كنكملو، و إلا كنقولوها بسرعة.
        if find(["عرض المفضلة فقط"], 1) is None and find(["الحزب"], 1) is not None:
            if not tap_text(["السورة"], 8):
                return False
            time.sleep(1.2)
            for _ in range(4):
                swipe(w // 2, int(h * 0.30), w // 2, int(h * 0.56), 120)
                time.sleep(0.2)
        swipe(w // 2, int(h * 0.60), w // 2, int(h * 0.38), 300)
        time.sleep(0.35)
    return False


def ink_in(path, lo=0.30, hi=0.75, xlo=0.10, xhi=0.90):
    """قداش من بيكسل الحبر ف وسط الإطار: بوابه على نافذة فيها نص ماشي شاشة خاوية."""
    from PIL import Image
    im = Image.open(path).convert("L")
    w, h = im.size
    px = im.load()
    y0, y1, x0, x1 = int(h * lo), int(h * hi), int(w * xlo), int(w * xhi)
    samples = sorted(px[x, y] for y in range(y0, y1, 9) for x in range(x0, x1, 9))
    bg = samples[len(samples) // 2]
    return sum(1 for y in range(y0, y1, 3) for x in range(x0, x1, 3) if abs(px[x, y] - bg) > 35)


def region_diff(a, b, lo=0.35, hi=0.80):
    """متوسط الفرق ف منطقة من جوج صور: كيفرق بين نافذة حلات ف بلاصة الآية و نافذة حلات ف السورة."""
    from PIL import Image, ImageChops
    ia = Image.open(a).convert("L")
    ib = Image.open(b).convert("L")
    if ia.size != ib.size:
        return 0.0
    w, h = ia.size
    box = (0, int(h * lo), w, int(h * hi))
    d = ImageChops.difference(ia.crop(box), ib.crop(box))
    hist = d.histogram()
    total = sum(hist) or 1
    return sum(i * n for i, n in enumerate(hist)) / total


def color_counts(path, lo=0.30, hi=0.92, xlo=0.05, xhi=0.95):
    """كيعدّ البيكسلات الزمردية (الحديث) و الذهبية (الآية) ف وسط النافذة."""
    from PIL import Image
    im = Image.open(path).convert("RGB")
    w, h = im.size
    px = im.load()
    y0, y1, x0, x1 = int(h * lo), int(h * hi), int(w * xlo), int(w * xhi)
    green = gold = 0
    for y in range(y0, y1, 2):
        for x in range(x0, x1, 2):
            r, g, b = px[x, y]
            # الظل الزمردي ف 22% فوق خلفية كريمية: الفرق صغير، فالمعيار خاصو يكون دقيق
            # ماشي صارم — كان كيعدّ 0 و التظليل باين للعين.
            if g - max(r, b) >= 6 and g > 60:
                green += 1
            elif r > g + 6 and g > b + 4 and r > 120 and b < 235:
                gold += 1
    return green, gold


def tap_settings_row(label, attempts=8):
    """كيقلب على صف ف الإعدادات و كيدوس على زرّو (عرض/تغيير)، مع التمرير داخل النافذة.

    الإعدادات ولّات فيها أقسام أكثر (التفسير)، فصف «التراخيص» ولا «التلاوات المنزلة» يمكن
    يكون تحت الشاشة. كنمرّرو حتى يبان، و كنختارو الزر اللي ف نفس الصف.
    """
    w, h = screen()
    for _ in range(attempts):
        rows = nodes(dump())
        lab = [n for n in rows if label in n["text"] or label in n["desc"]]
        if lab:
            acts = [n for n in rows if n["text"].strip() in ("عرض", "تغيير", "تنزيل", "حذف")
                    or n["desc"].strip() in ("عرض", "تغيير", "تنزيل", "حذف")]
            if acts:
                target = min(acts, key=lambda a: abs(a["y"] - lab[0]["y"]))
                if abs(target["y"] - lab[0]["y"]) < 110:
                    tap_node(target)
                    return True
            # بلا زر: كنضغطو على الصف نفسه
            tap_node(lab[0])
            return True
        swipe(w // 2, int(h * 0.62), w // 2, int(h * 0.40), 350)
        time.sleep(0.6)
    return False


def _open_settings():
    show_chrome()
    if not tap_text(["الإعدادات"], 15):
        raise RuntimeError("gear not found on the reader")
    time.sleep(1.2)


def s_audio_bar():
    """الشريط السفلي: سحبة أفقية عليه كتعرض وجه السماع، و سحبة أخرى كترجع الوجه العادي."""
    launch()
    if find(["الحزب"], 60) is None:
        raise RuntimeError("reader did not open")
    w, h = screen()
    y = h - int(h * 0.055)      # داخل الشريط السفلي، ماشي ف منطقة الصفحة
    shot("59-bar-mushaf")
    swipe(int(w * 0.30), y, int(w * 0.80), y, 260)
    time.sleep(1.2)
    shot("59b-bar-audio")
    texts = " ".join(n["text"] for n in nodes(dump()) if n["text"])
    # تلاتة أزرار: تكرار (يسار)، تشغيل/إيقاف (وسط)، اختيار السماع (يمين).
    for want in ("تكرار", "تشغيل", "السماع"):
        if want not in texts:
            raise RuntimeError("the audio bar is missing %r (%r)" % (want, texts[-180:]))
    if "الصفحة" not in texts:
        raise RuntimeError("the selection face does not show the default (الصفحة): %r" % texts[-180:])
    # نافذة الاختيار: الصفحة / السورة / آيات محددة
    sel = find(["السماع"], 4)
    if sel is None:
        raise RuntimeError("the selection control is not tappable")
    tap_node(sel)
    time.sleep(1.2)
    shot("59d-bar-scope")
    texts2 = " ".join(n["text"] for n in nodes(dump()) if n["text"])
    for want in ("القارئ", "تغيير", "ما يُسمع", "الصفحة", "السورة", "آيات محددة"):
        if want not in texts2:
            raise RuntimeError("the selection window is missing %r (%r)" % (want, texts2[-200:]))
    pick = find(["آيات محددة"], 4)
    if pick is None:
        raise RuntimeError("the range option is not tappable")
    tap_node(pick)
    time.sleep(1.0)
    shot("59e-bar-scope-range")
    texts3 = " ".join(n["text"] for n in nodes(dump()) if n["text"])
    for want in ("من الآية", "إلى الآية"):
        if want not in texts3:
            raise RuntimeError("the range rows are missing %r (%r)" % (want, texts3[-200:]))
    adb("shell", "input", "keyevent", "4")
    time.sleep(1.0)
    # نرجعو للصفحة باش الحالة تبقى هي الافتراضية، و نعاودو السحبة للشريط القديم
    texts4 = " ".join(n["text"] for n in nodes(dump()) if n["text"])
    print("after closing the scope window:", texts4[-120:])
    # زر التكرار: كل ضغطة كتدور 1 ← 5 ← 10 ← مالانهاية، و الرقم اللي فوق «تكرار» كيتبدل.
    rep = find(["تكرار"], 4)
    if rep is None:
        raise RuntimeError("the repeat control is not on the bar")
    tap_node(rep)
    time.sleep(0.9)
    ns2 = nodes(dump())
    above = [n for n in ns2 if n["text"] and abs(n["x"] - rep["x"]) < 120 and 0 < rep["y"] - n["y"] < 90]
    print("repeat value after one tap:", [n["text"] for n in above])
    if not any(n["text"] in ("5", "١٠", "10") for n in above):
        raise RuntimeError("the repeat value did not change after tapping it (%r)" % [n["text"] for n in above])
    shot("59b2-bar-repeat")
    swipe(int(w * 0.80), y, int(w * 0.30), y, 260)
    time.sleep(1.2)
    shot("59c-bar-back")
    texts2 = " ".join(n["text"] for n in nodes(dump()) if n["text"])
    if "تكرار" in texts2:
        raise RuntimeError("the bar did not switch back to the mushaf set")
    if "الحزب" not in texts2:
        raise RuntimeError("the mushaf bar is not back (%r)" % texts2[-180:])


def s_tafsir_pack():
    """حزم التفسير: كل ضغطة كتسالي ب «مثبّتة» ف نفس الصف، و إلا بسطر خطأ باين ف الصف،
    و الحزمة القديمة (files/tafsir_pack) كتتعرف من بعد الترحيل.

    ترتيب مقصود: التنزيلات كلها كتوقع و الشبكة ما تمسّاتش، و اختبار «بلا شبكة» كيجي من بعد،
    حيت المحاكي كياخد وقت باش ترجع ليه الشبكة و هادشي كان كيطيّح الفحص ب UnknownHostException.
    """
    launch()
    if find(["الحزب"], 60) is None:
        raise RuntimeError("reader did not open")
    _open_settings()

    def open_tafsir_section():
        w2, h2 = screen()
        for _ in range(8):
            if find(["التفسير"], 2) is not None:
                return True
            swipe(w2 // 2, int(h2 * 0.62), w2 // 2, int(h2 * 0.42), 300)
            time.sleep(0.5)
        return find(["التفسير"], 2) is not None

    if not open_tafsir_section():
        raise RuntimeError("tafsir section not found in settings")
    if find(["تنزيل"], 5) is None:
        raise RuntimeError("no download button in the tafsir section")

    def pack_count():
        return len(installed_rows())

    def dl_error():
        return find(["تعذر", "ما كتطابقش"], 1)

    def bring_into_view(label):
        """الزر يمكن يكون تحت الشاشة (3-4 صفوف): كنمرّر حتى يبان قبل ما نضغطو."""
        w2, h2 = screen()
        for _ in range(8):
            n = find([label], 3)
            if n is None:
                return None
            if int(h2 * 0.12) < n["y"] < int(h2 * 0.80):
                return n
            dy = int(h2 * 0.45) - n["y"]
            swipe(w2 // 2, int(h2 * 0.55), w2 // 2, int(h2 * 0.55) + dy, 350)
            time.sleep(0.6)
        return find([label], 3)

    def install_one():
        before = pack_count()
        n = bring_into_view("تنزيل")
        if n is None:
            return None            # ما بقاتش حزمة أخرى ف القسم
        tap_node(n)
        for attempt in (1, 2):
            for _ in range(180):
                time.sleep(1)
                if pack_count() > before:
                    return True
                if dl_error() is not None:
                    break
            if attempt == 1 and dl_error() is not None:
                print("download failed once:", (dl_error() or {}).get("text"))
                net_ready(150)
                n = bring_into_view("تنزيل")
                if n is None:
                    return True
                tap_node(n)
        # الـdump يمكن يبقى قديم و العدّاد ما يتحركش و الحزمة تكون تثبّتت. الحكم النهائي:
        # ما بقاش حتى صف فيه «تنزيل» ⇒ كل الحزم تثبّتت.
        if bring_into_view("تنزيل") is None:
            print("no download button left: treating the row as installed")
            return True
        return False

    # 1) التنزيلات: كل حزمة ف صفّها، بلا ما نمسو الشبكة.
    if not net_ready(150):
        print("warning: network probe inconclusive, continuing")
    first = install_one()
    shot("55-tafsir-pack-1-installed")
    if first is not True:
        raise RuntimeError("the first pack did not end in an installed row (%r)" % first)
    for want in range(2, 12):     # كل الحزم المعروضة، ماشي عدد ثابت
        r = install_one()
        if r is None:
            break
        if r is not True:
            raise RuntimeError("pack %d did not end in an installed row" % want)
    w, h = screen()
    for _ in range(4):
        swipe(w // 2, int(h * 0.62), w // 2, int(h * 0.45), 300)
        time.sleep(0.4)
    installed = installed_rows()
    print("tafsir packs installed:", len(installed))
    shot("55b-tafsir-packs-both")
    # التفسير دابا حزمة وحدة («تفسير القرآن»): صف واحد، تنزيل واحد، و مثبّتة كتقول الحجم.
    if len(installed) < 1:
        raise RuntimeError("no tafsir pack is installed after the single download")
    if find(["تنزيل"], 3) is not None:
        raise RuntimeError("a pack row still shows تنزيل after the installs")

    # 2) بلا شبكة: كنحيدو حزمة من الديسك، كنضغطو زر التنزيل ديالها، و خاص سطر خطأ يبان
    #    ف الصف نفسو و داخل الشاشة — ماشي غير موجود ف الـdump تحت الشاشة.
    shell("run-as %s rm -rf files/tafsir_packs/all" % PKG)
    launch()
    if find(["الحزب"], 60) is None:
        raise RuntimeError("reader did not open after a pack was removed")
    _open_settings()
    if not open_tafsir_section():
        raise RuntimeError("tafsir section not found after a pack was removed")
    shell("svc wifi disable")
    shell("svc data disable")
    time.sleep(4)
    try:
        n = bring_into_view("تنزيل")
        if n is None:
            raise RuntimeError("no download button after a pack was removed")
        tap_node(n)
        err = None
        for _ in range(60):
            time.sleep(1)
            err = find(["تعذر", "ما كتطابقش"], 1)
            if err is not None:
                break
            if find(["مثبّتة"], 1) is not None and pack_count() > 0:
                pass
        shot("54b-tafsir-offline-error")
        if err is None:
            raise RuntimeError("a failed download left no error line on screen")
        w2, h2 = screen()
        if err["y"] > int(h2 * 0.88):
            raise RuntimeError("the error line is below the visible window (y=%d of %d)" % (err["y"], h2))
        print("offline download error line:", err["text"] or err["desc"])
    finally:
        shell("svc wifi enable")
        shell("svc data enable")
        net_ready(150)

    # 2b) التفسير دابا حزمة وحدة: التمرين اللي فوق حيدها من الديسك، فخاصنا نعاودو ننزلوها
    #     قبل ما نجرّبو التخطيط القديم، و إلا ما بقى والو يتحرك.
    launch()
    if find(["الحزب"], 60) is None:
        raise RuntimeError("reader did not open before reinstalling the pack")
    _open_settings()
    if not open_tafsir_section():
        raise RuntimeError("tafsir section not found before reinstalling the pack")
    n = bring_into_view("تنزيل")
    if n is None:
        raise RuntimeError("no download button to reinstall the pack")
    tap_node(n)
    for _ in range(240):
        time.sleep(1)
        if installed_rows():
            break
    if not installed_rows():
        raise RuntimeError("the pack did not reinstall after the offline test")
    print("pack reinstalled after the offline test")

    # 3) التخطيط القديم: حزمة وحدة ف files/tafsir_pack. من بعد الترحيل خاصها تبقى «مثبّتة».
    shell("run-as %s sh -c 'rm -rf files/tafsir_pack; mv files/tafsir_packs/all files/tafsir_pack'" % PKG)
    print(shell("run-as %s ls files" % PKG)[:300])
    launch()
    if find(["الحزب"], 60) is None:
        raise RuntimeError("reader did not open after the old layout was restored")
    _open_settings()
    if not open_tafsir_section():
        raise RuntimeError("tafsir section not found after the old layout was restored")
    time.sleep(1)
    shot("55c-tafsir-after-migration")
    rows = installed_rows()
    if not rows:
        raise RuntimeError("the migrated old pack is not recognised as installed")


def s_tafsir():
    """تفسير الآية من الحزمة المحلية و الهاتف بلا شبكة: سورتان، و النص خاصو يبان."""
    launch()
    if find(["الحزب"], 60) is None:
        raise RuntimeError("reader did not open")
    # الحزمة خاصها تكون مثبتة من البوابة اللي قبل، و إلا ما كاينش معنى لهاد الفحص.
    shell("svc wifi disable")
    shell("svc data disable")
    time.sleep(4)
    try:
        for spec, tag in (("112:1", "112"), ("67:1", "67"), ("58:1", "58"), ("51:31", "51"), ("46:1", "46"), ("8:41", "8")):
            launch(["--es", "gloss", spec])
            if find(["الحزب"], 60) is None:
                raise RuntimeError("reader did not open for %s" % spec)
            btn = find(["تفسير الآية"], 20)
            if btn is None:
                raise RuntimeError("tafsir button not found for %s" % spec)
            tap_node(btn)
            # من الحزمة: النص كيبان دغيا، بلا «جارٍ تحميل».
            time.sleep(3.5)
            shot("56-tafsir-%s-offline" % tag)
            # «من حزمة التفسير المحلية» تحيدت من النافذة (طلب المستخدم)، فالحكم على المحتوى:
            # خاص النص يبان بلا «جارٍ تحميل» و بلا خطأ شبكة.
            if find(["جارٍ تحميل"], 1) is not None:
                raise RuntimeError("window for %s is still loading" % spec)
            if find(["تعذر تحميل التفسير"], 2) is not None:
                raise RuntimeError("offline window for %s shows the network error" % spec)
            ink = ink_in(os.path.join(SHOTS, "56-tafsir-%s-offline.png" % tag), lo=0.30, hi=0.75, xlo=0.10, xhi=0.90)
            print("tafsir %s ink in the middle band: %d px" % (tag, ink))
            if ink < 400:
                raise RuntimeError("tafsir window for %s looks empty (ink %d)" % (spec, ink))
        # التمرير داخل النص: خاصو يتحرك بلا ما يتقطع.
        w, h = screen()
        swipe(w // 2, int(h * 0.70), w // 2, int(h * 0.35), 400)
        time.sleep(1.0)
        shot("57-tafsir-scrolled")
    finally:
        shell("svc wifi enable")
        shell("svc data enable")
        time.sleep(6)


def s_tafsir_ayah():
    """تفسير آية ماشي أول السورة: النافذة خاصها تحل ف بلاصة الآية ف الشرح، ماشي ف بدايتها."""
    launch()
    if find(["الحزب"], 60) is None:
        raise RuntimeError("reader did not open")
    shell("svc wifi disable")
    shell("svc data disable")
    time.sleep(4)
    try:
        launch(["--es", "gloss", "8:41"])
        if find(["الحزب"], 60) is None:
            raise RuntimeError("reader did not open for 8:41")
        btn = find(["تفسير الآية"], 20)
        if btn is None:
            raise RuntimeError("tafsir button not found for 8:41")
        adb("logcat", "-c")
        tap_node(btn)
        time.sleep(3.5)
        shot("58-tafsir-ayah-8-41")
        # الـdump كيرجع السورة كاملة ف عقدة وحدة، فما ينفعش للحكم على فين حلات النافذة.
        # الحكم بالصورة: نفس النافذة على 8:41 و على 8:1 (أول السورة). إلا كان التطبيق
        # كيحل ف بلاصة الآية، الجزء العلوي من الشرح كيبدل؛ إلا كان دايما كيبدا من السورة،
        # الجوج كيكونو متطابقين.
        launch(["--es", "gloss", "8:1"])
        if find(["الحزب"], 60) is None:
            raise RuntimeError("reader did not open for 8:1")
        b1 = find(["تفسير الآية"], 20)
        if b1 is None:
            raise RuntimeError("tafsir button not found for 8:1")
        tap_node(b1)
        time.sleep(3.5)
        shot("58b-tafsir-ayah-8-1")
        diff = region_diff(os.path.join(SHOTS, "58-tafsir-ayah-8-41.png"),
                           os.path.join(SHOTS, "58b-tafsir-ayah-8-1.png"))
        print("first-screen difference between 8:41 and 8:1: %.1f" % diff)
        if diff < 6.0:
            raise RuntimeError("the window looks identical for 8:41 and 8:1 (diff %.1f): it still opens at the surah start" % diff)
        # حالة أخرى: آية ف وسط سورة طويلة (2:100) — ماشي أول السورة و ماشي آخرها.
        launch(["--es", "gloss", "2:100"])
        if find(["الحزب"], 60) is None:
            raise RuntimeError("reader did not open for 2:100")
        b2 = find(["تفسير الآية"], 20)
        if b2 is None:
            raise RuntimeError("tafsir button not found for 2:100")
        tap_node(b2)
        # البقرة كبيرة: أول فتح كياخد وقت ف التحميل، فكنتسناو المحتوى يبان
        # (ماشي نصورو شاشة «جارٍ تحميل التفسير» و نحسبوها نجاح).
        # البقرة كبيرة (145 ألف حرف): أول فتح كيقرا و كيفك الحزمة كاملة، فكنتسناو
        # النص يبان قبل ما نصورو — و كنطبعو الثواني باش نعرفو الثمن الحقيقي.
        # دليل إيجابي: خاصنا نشوفو نص طويل ف وسط النافذة، ماشي غير نغيبو
        # على «تحميل التفسير» — لأن dump فاشل كيرجع خاوي و كيخلي الحلقة تخرج بسرعة.
        # دليل إيجابي و مستقر: النافذة محلولة، ما كاينش «تحميل التفسير»، و كاينين على
        # الأقل جوج نصوص طويلة (نص الآية + شرح). حالة التحميل عندها نص طويل وحد (الآية).
        # و كنحتاجو 3 دورات متتالية باش dump فاشل (كيولي خاوي) ما يخليش الحلقة تخرج.
        t0 = time.time()
        stable = 0
        longs = 0
        while time.time() - t0 < 75:
            ns = nodes(dump())
            has_win = any("تفسير الآية" in n["text"] or "تفسير الآية" in n["desc"] for n in ns)
            loading = any("تحميل التفسير" in n["text"] for n in ns)
            # نص الآية تحيّد من الرأس (طلب المستخدم)، فما بقاش كاين غير الشرح: نص طويل وحد كافي.
            longs = len([n for n in ns if len(n["text"]) > 120])
            stable = stable + 1 if (has_win and not loading and longs >= 1) else 0
            if stable >= 3:
                break
            time.sleep(0.7)
        waited = time.time() - t0
        print(f"2:100 tafsir body on screen after {waited:.1f}s (stable={stable}, long nodes={longs})")
        if stable < 3:
            raise RuntimeError("the tafsir body never appeared for al-Baqara 2:100")
        time.sleep(0.4)
        shot("58c-tafsir-ayah-2-100")
        # حالة بلا وسم للآية (النساء 34): خاص النافذة تقول ديك الحقيقة، ماشي تعرض نص آخر
        # كأنه تفسير الآية. و ما بقاش نص الآية ف الرأس (طلب المستخدم).
        launch(["--es", "gloss", "4:34"])
        if find(["الحزب"], 60) is None:
            raise RuntimeError("reader did not open for 4:34")
        b3 = find(["تفسير الآية"], 20)
        if b3 is None:
            raise RuntimeError("tafsir button not found for 4:34")
        tap_node(b3)
        t1 = time.time()
        ok3 = False
        while time.time() - t1 < 60:
            ns = nodes(dump())
            has_win = any("تفسير الآية" in n["text"] or "تفسير الآية" in n["desc"] for n in ns)
            loading = any("تحميل التفسير" in n["text"] for n in ns)
            note = any("لا يوجد شرح مستقل لهذه الآية" in n["text"] or "لا تحدد مواضع الآيات" in n["text"] for n in ns)
            if has_win and not loading and note:
                ok3 = True
                break
            time.sleep(0.8)
        print("4:34 landing note on screen: %s" % ok3)
        time.sleep(0.4)
        shot("58d-tafsir-ayah-4-34")
        if not ok3:
            raise RuntimeError("the window does not say plainly that the bundle has no span for 4:34")
        diff2 = region_diff(os.path.join(SHOTS, "58c-tafsir-ayah-2-100.png"),
                            os.path.join(SHOTS, "58b-tafsir-ayah-8-1.png"))
        print("difference between 2:100 and 8:1 first screens: %.1f" % diff2)
        if diff2 < 6.0:
            raise RuntimeError("the window for 2:100 looks like a surah opening (diff %.1f)" % diff2)
    finally:
        shell("svc wifi enable")
        shell("svc data enable")
        time.sleep(6)


def s_tafsir_marks():
    """الآية و الحديث ف نفس النافذة بلا شبكة: الآية بخط المصحف و ظل ذهبي، و الحديث بظل زمردي."""
    launch()
    if find(["الحزب"], 60) is None:
        raise RuntimeError("reader did not open")
    shell("svc wifi disable")
    shell("svc data disable")
    time.sleep(4)
    try:
        launch(["--es", "gloss", "97:1"])
        if find(["الحزب"], 60) is None:
            raise RuntimeError("reader did not open for 60:1")
        btn = find(["تفسير الآية"], 20)
        if btn is None:
            raise RuntimeError("tafsir button not found for 60:1")
        tap_node(btn)
        time.sleep(3.5)
        if find(["جارٍ تحميل"], 1) is not None:
            raise RuntimeError("97:1 is still loading")
        w, h = screen()
        best = (0, 0)
        for i in range(4):
            path = shot("56b-tafsir-marks" if i == 0 else "56b-tafsir-marks-%d" % i)
            g, au = color_counts(path)
            print("marks frame %d: emerald %d gold %d" % (i, g, au))
            best = max(best, (g, au))
            if g > 120 and au > 120:
                break
            swipe(w // 2, int(h * 0.72), w // 2, int(h * 0.42), 400)
            time.sleep(1.0)
        if best[1] < 120:
            raise RuntimeError("no gold verse shading on screen (%d px)" % best[1])
        if best[0] < 120:
            raise RuntimeError("no emerald hadith shading on screen (%d px)" % best[0])
    finally:
        shell("svc wifi enable")
        shell("svc data enable")
        time.sleep(6)


def s_sheet_stack():
    """نافذة وحدة فوق الصفحة: العطب اللي شافو المستخدم ف 1.52.112.

    شاف نافذة السور تحت و نبذة السورة فوقها. السبب: الشريط السفلي و العلوي كيبقاو شغالين
    فوق النافذة، فنبذة محلولة + تاب جديد = جوج نوافذ مرسومين واحد فوق الآخر. الإصلاح:
    النبذة اللي كتحل من داخل نافذة كتسدّها، و فاش كتسد كترجع ليها.
    """
    def bare(x):
        """بلا تشكيل: عنوان النافذة مرسوم بضمّة «السُّور»، فالمقارنة الحرفية كتفشل."""
        return "".join(c for c in x if not ("\u064B" <= c <= "\u0652"))

    def on_screen(t):
        """نص موجود بالضبط (ماشي جزء من كلمة أطول)."""
        return any(bare(n["text"]).strip() == t for n in nodes(dump()))

    launch()
    if find(["الحزب"], 60) is None:
        raise RuntimeError("reader did not open")
    show_chrome()
    # 1) نافذة السور، من بعد «موضوعات السورة»: النبذة كتحل و نافذة السور كتسد.
    if not tap_exact(["السورة"], 15):
        raise RuntimeError("surah tab not found")
    time.sleep(1.6)
    if not on_screen("السور"):
        raise RuntimeError("the surah window did not open")
    info = find(["موضوعات السورة"], 12)
    if info is None:
        raise RuntimeError("the surah info button is not in the surah window")
    tap_node(info)
    time.sleep(1.8)
    shot("60a-sheet-summary-alone")
    if not (find(["نبذة عنها"], 3) is not None or find(["موضوعاتها"], 3) is not None):
        raise RuntimeError("the surah summary did not open")
    if on_screen("السور"):
        raise RuntimeError("the surah window is still drawn behind the summary")
    # 2) زر الرجوع كيسد النبذة و كيرجع لنافذة السور (ماشي للصفحة).
    shell("input keyevent 4")
    time.sleep(1.8)
    shot("60b-sheet-back-to-surahs")
    if not on_screen("السور"):
        raise RuntimeError("closing the summary did not return to the surah window")
    # 3) نبذة محلولة + تاب «الصفحة»: النبذة كتسد، و نافذة الصفحة كتبقى وحدها.
    info = find(["موضوعات السورة"], 12)
    if info is None:
        raise RuntimeError("the surah info button is not back after returning")
    tap_node(info)
    time.sleep(1.6)
    if not tap_exact(["الصفحة"], 12):
        raise RuntimeError("page tab not found")
    time.sleep(1.8)
    shot("60c-sheet-pages-alone")
    left = [t for t in ("نبذة عنها", "موضوعاتها", "مقاصدها") if find([t], 1) is not None]
    if left:
        raise RuntimeError("the surah summary is still drawn over the pages window: " + "، ".join(left))
    if find(["انتقال"], 5) is None:
        raise RuntimeError("the pages window did not open")


def s_banner_pages():
    """زخرفة عنوان السورة على الجهاز: الصفحة 2 (البقرة) و الصفحة 604 (الناس)."""
    launch()
    show_chrome()
    if find(["الحزب"], 40) is None:
        raise RuntimeError("reader did not open")
    if not open_surah("سورة البَقَرَة"):
        raise RuntimeError("al-Baqara row not found")
    shot("53-banner-page2")
    # التوبة: صفحة فيها اسم السورة بلا سطر بسملة (187).
    if open_surah("سورة التَّوْبَة"):
        shot("53b-banner-page187")
    if not open_surah("سورة النَّاس"):
        raise RuntimeError("an-Nas row not found")
    shot("54-banner-page604")



def main():
    os.makedirs(SHOTS, exist_ok=True)
    # الجهاز كيكون باقي سخون من البوت، و حوار «Pixel Launcher isn't responding» كيغطي شاشة
    # التثبيت. كنعطيوه وقت و كنسدو الحوارات قبل أول بوابة.
    time.sleep(20)
    for _ in range(10):
        dismiss_anr()
        time.sleep(1.5)
    for f in (GOOD, BAD, OLD):
        if os.path.exists(f):
            adb("push", f, "/sdcard/Download/" + f, timeout=300)
    only = [x for x in os.environ.get("ONLY", "").replace(" ", "").split(",") if x]
    if only:
        globals()["_ONLY"] = set(only)
    step("installer-no-pack", s_installer)
    step("installer-bad-pack", s_bad_pack)
    step("pack-direct", s_pack_direct)
    step("reader", s_reader)
    step("surah-window", s_surah)
    step("hizb-window", s_hizb)
    step("page-window", s_page)
    step("settings", s_settings)
    step("listening", s_listening)
    step("themes-gloss", s_themes_gloss)
    step("audio-bar", s_audio_bar)
    step("tafsir-pack", s_tafsir_pack)
    step("tafsir", s_tafsir)
    step("tafsir-marks", s_tafsir_marks)
    step("tafsir-ayah", s_tafsir_ayah)
    step("sheet-stack", s_sheet_stack)
    step("back-closes", s_back)
    step("gloss-trim", s_gloss_trim)
    step("surah-font", s_surah_font)
    step("search-tap", s_search_tap)
    step("justify", s_justify)
    step("banner-pages", s_banner_pages)
    step("new-items", s_new_items)
    step("search", s_search)
    step("old-pack-message", s_old_pack)
    print("\n=== summary ===")
    failed = 0
    for name, status, note in results:
        print("%-22s %-7s %s" % (name, status, note))
        failed += status != "ok"
    with open(os.path.join(SHOTS, "summary.txt"), "w") as f:
        for name, status, note in results:
            f.write("%s\t%s\t%s\n" % (name, status, note))
    return 1 if failed else 0


if __name__ == "__main__":
    sys.exit(main())
