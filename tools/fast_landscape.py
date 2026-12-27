#!/usr/bin/env python3
"""الفحص السريع: الأفقي بوحدو.

الفحص الكامل كياخد شي ساعة حيت كيدوز على كل الشاشات. هاد الملف كيدير غير اللي كتبدل:
كيثبّت الحزمة مباشرة (بلا منتقي الملفات)، كيحل صفحة 305، كيدور للأفقي، كيقيس الهوامش و
زروا السرعة و الدوزان بجوج درجات و الوقوف باللمسة، و من بعد كيرجع للعمودي و كيصوره.

الاستعمال: python3 tools/fast_landscape.py app/build/outputs/apk/debug/app-debug.apk
"""
import os
import sys
import time

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import drive as D  # noqa: E402

NOTES = os.path.join(D.SHOTS, "fast.txt")
FAIL = []


def note(msg):
    print(msg)
    with open(NOTES, "a") as f:
        f.write(msg + "\n")


def prefs(pairs):
    """كتب إعدادات التطبيق مباشرة (debug: run-as كيسمح) بلا ما ندوزو على الشاشات."""
    body = "".join(pairs)
    xml = ('<?xml version="1.0" encoding="utf-8" standalone="yes" ?>\n<map>\n%s</map>\n' % body)
    with open("/tmp/fast_prefs.xml", "w") as f:
        f.write(xml)
    D.adb("push", "/tmp/fast_prefs.xml", "/data/local/tmp/fast_prefs.xml")
    D.shell("run-as %s sh -c 'mkdir -p shared_prefs; cp /data/local/tmp/fast_prefs.xml shared_prefs/mushaf.xml'" % D.PKG)


def offsets():
    """المواضع اللي كتبهم حلقة الدوزان ف logcat (debug فقط)."""
    out = []
    for ln in D.shell("logcat -d -s AUTOSCROLL").splitlines():
        if "off=" in ln:
            try:
                out.append(int(ln.split("off=", 1)[1].split()[0]))
            except Exception:
                pass
    return out


def band_ink(path, lo=0.15, hi=0.85, xlo=0.10, xhi=0.90):
    """قداش من بيكسل حبر ف وسط الإطار: بوابه على صفحة خاوية."""
    from PIL import Image
    im = Image.open(path).convert("L")
    w, h = im.size
    px = im.load()
    y0, y1, x0, x1 = int(h * lo), int(h * hi), int(w * xlo), int(w * xhi)
    samples = sorted(px[x, y] for y in range(y0, y1, 9) for x in range(x0, x1, 9))
    bg = samples[len(samples) // 2]
    return sum(1 for y in range(y0, y1, 3) for x in range(x0, x1, 3) if abs(px[x, y] - bg) > 35)


def settle(rounds=3):
    """حيّد أي حوار ديال النظام (ANR ديال اللانشر، إذن الإشعارات) قبل ما نقراو الشاشة.

    بلا هادشي الـdump كيرجع خاوي و النقرات كتمشي ف الحوار — صرات ف أول تشغيل سريع.
    """
    for _ in range(rounds):
        D.dismiss_anr()
        D.clear_dialogs()
        time.sleep(0.6)


def tap_many(label, times, pause=0.35):
    hit = 0
    for _ in range(times):
        D.dismiss_anr()
        n = D.find([label], 5)
        if n is None:
            break
        D.tap_node(n)
        hit += 1
        time.sleep(pause)
    return hit


def level_now():
    """الدرجة من اللوغ اللي كيكتبو المحرك (step=): هي الحقيقة، ماشي رقم ف الشاشة."""
    st = None
    for ln in D.shell("logcat -d -s AUTOSCROLL").splitlines():
        if "step=" in ln:
            try:
                st = int(ln.split("step=", 1)[1].split()[0])
            except Exception:
                pass
    return st


def travel(tag, seconds=3.0):
    """مسافة الزحف ف مدة معروفة، من المواضع اللي كيكتبها التطبيق."""
    settle(1)
    D.shell("logcat -c")
    time.sleep(1.2)
    a = offsets()
    time.sleep(seconds)
    D.shot(tag)
    b = offsets()
    moved = (max(b) - max(a)) if (a and b) else 0
    return moved, (b[-1] if b else None)


def main():
    apk = sys.argv[1] if len(sys.argv) > 1 else "app/build/outputs/apk/debug/app-debug.apk"
    if os.path.exists(NOTES):
        os.remove(NOTES)

    D.adb("install", "-r", apk, timeout=300)
    # الحزمة: الزيب كيتدفع كملف واحد و التطبيق كيحلها بيدو (--es pack، مسار الـdebug).
    # دفع الشجرة المحلولة (آلاف الملفات) كان كياخد نص ساعة ف الـemulator.
    zip_path = os.environ.get("PACK_ZIP", "good.zip")
    if os.path.isfile(zip_path):
        # الزيب كيتدفع مرة وحدة، و من بعد كيتنسخ لمجلد التطبيق بيدو: /sdcard ما كيتقراش
        # بمسار ملف على API 34، و هادا علاش أول محاولة ما ركّبتش الحزمة.
        D.adb("push", zip_path, "/data/local/tmp/good.zip", timeout=600)
        D.shell("run-as %s sh -c 'mkdir -p files; cat /data/local/tmp/good.zip > files/pack.zip'" % D.PKG, timeout=600)
        D.shell("am start -n %s/.ComposeMushafActivity --es pack /data/user/0/%s/files/pack.zip" % (D.PKG, D.PKG))
        if D.find(["الحزب"], 240) is None:
            txt = [n["text"] for n in D.nodes(D.dump()) if n["text"]][:12]
            note("the pack did not install from the zip; the screen says: %s" % (" | ".join(txt) or "nothing"))
    elif os.path.isdir(D.PACK_UNZ):
        D.adb("push", D.PACK_UNZ, "/data/local/tmp/pack", timeout=900)
        D.shell("run-as %s mkdir -p files/mushaf_pack" % D.PKG)
        D.shell("run-as %s sh -c 'cp -r /data/local/tmp/pack/. files/mushaf_pack/'" % D.PKG, timeout=600)
    else:
        note("no pack: neither %s nor %s" % (zip_path, D.PACK_UNZ))

    prefs(['    <int name="last_page" value="305" />\n',
           '    <string name="theme_mode">light</string>\n'])
    D.launch()
    if D.find(["الحزب"], 120) is None:
        note("reader did not open")
        return 1
    time.sleep(2)
    D.shot("p0-portrait-305")

    # الدوران للأفقي
    D.shell("settings put system accelerometer_rotation 0")
    D.shell("settings put system user_rotation 1")
    time.sleep(4)
    settle()
    D.shot("l01-landscape-305")
    ink = band_ink(os.path.join(D.SHOTS, "l01-landscape-305.png"))
    note("landscape: ink in the strip band: %d" % ink)
    if ink < 2000:
        FAIL.append("landscape:blank-strip")

    settle(1)
    tabs = [n["text"] for n in D.nodes(D.dump()) if n["text"] in ("الحزب", "الصفحة", "السورة")]
    note("landscape: bottom bar tabs on screen: %s" % (tabs or "none"))
    if tabs:
        FAIL.append("landscape:bottom-bar-still-there")
    labels = sorted({n["desc"] for n in D.nodes(D.dump()) if n["desc"]})
    note("landscape: margin labels: %s" % (" | ".join(labels) or "none"))
    for need in ("أسرع", "أبطأ"):
        if need not in labels:
            FAIL.append("landscape:missing-%s" % need)

    # حجم الزروا: العرض و الطول بالبكسل (uiautomator)، ماشي بالعين.
    for label in ("أسرع", "أبطأ"):
        n = D.find([label], 5)
        if n is None:
            continue
        wpx, hpx = n["x2"] - n["x1"], n["y2"] - n["y1"]
        note("landscape: %s button %dx%d px" % (label, wpx, hpx))
        if wpx < 70 or hpx < 100:
            FAIL.append("landscape:small-%s" % label)

    # باش نقيسو الدرجة 5 و المحرك خدام: ضغطة «أسرع» (5←6) و ضغطة «أبطأ» (6←5).
    tap_many("أسرع", 1)
    tap_many("أبطأ", 1)
    note("landscape: level before the first measurement: %s" % level_now())
    m5, last5 = travel("l06-landscape-step5", 3.0)
    note("landscape: 3s at the starting level moved %d px (last offset %s)" % (m5, last5))

    # لأقصى درجة: 15 ضغطة على «أسرع» (5 ← 20)
    taps = tap_many("أسرع", 15)
    time.sleep(0.5)
    level = level_now()
    note("landscape: %d taps on أسرع, level now %s" % (taps, level))
    if level is not None and level < 20:
        FAIL.append("landscape:level-did-not-reach-20")
    m20, last20 = travel("l07-landscape-step20", 3.0)
    note("landscape: 3s at level 20 moved %d px (last offset %s)" % (m20, last20))
    if m20 <= m5 * 2:
        FAIL.append("landscape:top-speed-not-much-faster")

    # لدرجة متوسطة: 10 ضغطات على «أبطأ» (20 ← 10)
    taps = tap_many("أبطأ", 10)
    time.sleep(0.5)
    note("landscape: level after the slower taps: %s" % level_now())
    m10, last10 = travel("l08-landscape-step10", 3.0)
    note("landscape: after %d taps on أبطأ, 3s moved %d px (last offset %s)" % (taps, m10, last10))
    if not (m5 < m10 < m20):
        FAIL.append("landscape:levels-not-ordered")

    # لمسة على الصفحة كتوقف
    sw, sh = D.screen()
    cw, ch = max(sw, sh), min(sw, sh)
    D.shell("input tap %d %d" % (cw // 2, ch // 2))
    time.sleep(1.0)
    D.shell("logcat -c")
    time.sleep(4.0)
    after = offsets()
    D.shot("l09-landscape-stopped")
    note("landscape: after the tap, offsets over 4s: %s" % (after[-3:] or "none"))
    if after and max(after) != min(after):
        FAIL.append("landscape:did-not-stop")

    # رجوع للعمودي: خاصو يبقى بحال ما كان
    D.shell("settings put system user_rotation 0")
    time.sleep(3)
    settle()
    D.shot("rd-1-portrait-unchanged")
    tabs = [n["text"] for n in D.nodes(D.dump()) if n["text"] in ("الحزب", "الصفحة", "السورة")]
    note("portrait: bottom bar tabs on screen: %s" % (tabs or "none"))
    if not tabs:
        FAIL.append("portrait:bottom-bar-missing")
    labels = sorted({n["desc"] for n in D.nodes(D.dump()) if n["desc"]})
    note("portrait: margin labels: %s" % (" | ".join(labels) or "none"))
    if "أسرع" in labels or "أبطأ" in labels:
        FAIL.append("portrait:auto-scroll-controls-should-not-exist")

    note("fast landscape: %s" % ("ok" if not FAIL else "FAILED " + ", ".join(FAIL)))
    return 0 if not FAIL else 1


if __name__ == "__main__":
    sys.exit(main())
