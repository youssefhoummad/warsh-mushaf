#!/usr/bin/env python3
"""Checks that the page window and the hizb window really move the reader, plus the dark status
bar, the mid-drag page and the page window's close button.

Nothing here touches the app's source. It drives the installed APK with adb and keeps one
screenshot per step plus one line of text per answer, so each claim can be read off an image.
"""
import os
import re
import subprocess
import sys
import time

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import drive as D  # noqa: E402  (the walk's own adb helpers)

LOG = os.path.join(D.SHOTS, "regress.txt")
lines = []
# بوابة: كل اتجاه ف السحب خاصو يبين الصفحة اللي كتدخل مرسومة. إلا خابت، الفحص كيفشل.
GATE_FAIL = []


def ink_bounds(path):
    """حدود الحبر ف صورة: (العرض, أول عمود فيه حبر, آخر عمود)."""
    from PIL import Image
    im = Image.open(path).convert("L")
    w, h = im.size
    px = im.load()
    y0, y1 = int(h * 0.12), int(h * 0.84)
    samples = sorted(px[x, y] for y in range(y0, y1, 9) for x in range(0, w, 9))
    bg = samples[len(samples) // 2]
    cols = [x for x in range(w) if sum(1 for y in range(y0, y1, 4) if abs(px[x, y] - bg) > 35) > 2]
    if not cols:
        return w, None, None
    return w, cols[0], cols[-1]


def band_ink(path, lo=0.15, hi=0.85, xlo=0.10, xhi=0.90):
    """قداش من بيكسل حبر ف وسط الإطار: بوابه على صفحة خاوية (حاضن بطول 0 كيعطي شاشة بيضا)."""
    from PIL import Image
    im = Image.open(path).convert("L")
    w, h = im.size
    px = im.load()
    y0, y1, x0, x1 = int(h * lo), int(h * hi), int(w * xlo), int(w * xhi)
    samples = sorted(px[x, y] for y in range(y0, y1, 9) for x in range(x0, x1, 9))
    bg = samples[len(samples) // 2]
    return sum(1 for y in range(y0, y1, 3) for x in range(x0, x1, 3) if abs(px[x, y] - bg) > 35)


def mid_drag_gate(tag, mid_path, before_path):
    """البلاصة اللي كتدخل خاصها تكون فيها حبر، و الصفحة خاصها تكون تحركات فعلا."""
    name = tag or "forward"
    same = open(mid_path, "rb").read() == open(before_path, "rb").read()
    w, lo, hi = ink_bounds(mid_path)
    blank_left = w if lo is None else lo
    blank_right = w if hi is None else (w - 1 - hi)
    limit = int(w * 0.10)
    ok_ink = blank_left <= limit and blank_right <= limit
    note("mid-drag gate %s: frame %d px, ink %s..%s, blank left %d, right %d, limit %d"
         % (name, w, lo, hi, blank_left, blank_right, limit))
    if same:
        note("mid-drag gate %s: FAILED - the swipe did not move the page in this frame, so nothing was measured" % name)
        GATE_FAIL.append(name)
    elif not ok_ink:
        note("mid-drag gate %s: FAILED - the entering slot is empty (blank strip wider than %d px)" % (name, limit))
        GATE_FAIL.append(name)
    else:
        note("mid-drag gate %s: ok - the entering page carries ink mid-swipe" % name)


def row_pitch(path, x0, x1):
    """ميل السطور داخل عمود من الصورة، بالدور (autocorrelation) ماشي بعدّ الأشرطة.

    السطر العربي كيتقطع لأجزاء (الحركات، جسم الحرف، النازل)، فالعدّ كيعطي 20+ «سطر» ف
    صفحة فيها 15. الدور ديال منحنى الحبر كيعطي الميل الحقيقي، و معامل الارتباط كيقول
    واش القياس ثابت ولا لا. بلا numpy: هاد الملف كيدور ف CI بلا هاد المكتبة.
    """
    from PIL import Image
    im = Image.open(path).convert("L")
    w, h = im.size
    px = im.load()
    y0, y1 = int(h * 0.10), int(h * 0.86)
    xs = list(range(max(0, int(w * x0)), min(w, int(w * x1)), 3))
    if not xs or y1 - y0 < 60:
        return None, 0.0
    vals = sorted(px[x, y] for y in range(y0, y1, 9) for x in xs)
    bg = vals[len(vals) // 2]
    prof = []
    for y in range(y0, y1):
        c = 0
        for x in xs:
            v = px[x, y] - bg
            if v > 35 or v < -35:
                c += 1
        prof.append(c)
    n = len(prof)
    mean = sum(prof) / n
    p = [v - mean for v in prof]
    denom = sum(v * v for v in p)
    if denom <= 0:
        return None, 0.0
    best_k, best_r = None, -2.0
    for k in range(70, min(260, n - 1)):
        acc = 0.0
        for i in range(n - k):
            acc += p[i] * p[i + k]
        r = acc / denom
        if r > best_r:
            best_r, best_k = r, k
    return (float(best_k) if best_k is not None else None), float(best_r)


def pitch_gate(tag, mid_path, at_rest_path):
    """ميل السطور ف الصفحة المحضّرة خاصو يكون نفس ميل الصفحة الحية، و نفس ميل السكون."""
    name = "pitch-" + tag
    try:
        live, rlive = row_pitch(mid_path, 0.58, 0.97)
        prep, rprep = row_pitch(mid_path, 0.03, 0.42)
        rest, rrest = row_pitch(at_rest_path, 0.05, 0.95)
    except Exception as e:  # noqa: BLE001
        note("pitch gate %s: FAILED - could not measure (%s)" % (tag, e))
        GATE_FAIL.append(name)
        return

    def fmt(v):
        return "none" if v is None else "%.1f" % v
    note("pitch gate %s: live page %s px (fit %.2f), prepared page %s px (fit %.2f), at rest %s px (fit %.2f)"
         % (tag, fmt(live), rlive, fmt(prep), rprep, fmt(rest), rrest))
    if live is None or prep is None or rest is None or min(rlive, rprep, rrest) < 0.5:
        note("pitch gate %s: FAILED - the frame has too few text rows to measure the pitch with confidence" % tag)
        GATE_FAIL.append(name)
    elif abs(live - prep) > 1.5 or abs(live - rest) > 1.5:
        note("pitch gate %s: FAILED - the row pitch changes during the drag (live %s, prepared %s, at rest %s)"
             % (tag, fmt(live), fmt(prep), fmt(rest)))
        GATE_FAIL.append(name)
    else:
        note("pitch gate %s: ok - the prepared page keeps the same row pitch as the live page and as the page at rest" % tag)


def note(text):
    print(text)
    lines.append(text)


def label(prefix):
    """The window's own value label, e.g. «الصفحة 4» or «الحزب 5» (not the bare tab under the reader).

    The label is sometimes two nodes (the word, then the number beside it), so fall back to
    reading the number that sits on the same line as the word.
    """
    ns = D.nodes(D.dump())
    for n in ns:
        t = n["text"]
        if t.startswith(prefix) and len(t) > len(prefix) + 1:
            return t
    for n in ns:
        if n["text"] == prefix:
            near = [m for m in ns if m["text"].isdigit() and abs(m["y"] - n["y"]) < 90]
            if near:
                return "%s %s" % (prefix, near[0]["text"])
    return ""


def bottom_value(kind):
    """The number under the bottom bar's الصفحة tab (or the word under الحزب)."""
    w, h = D.screen()
    out = []
    for n in D.nodes(D.dump()):
        if n["y"] > h * 0.86 and n["text"]:
            out.append(n["text"])
    return " | ".join(out)


def tap_frac(fx, fy):
    w, h = D.screen()
    D.shell("input tap %d %d" % (int(w * fx), int(h * fy)))
    time.sleep(0.9)


def window_open():
    return D.find(["انتقال"], 3) is not None


def main():
    D.launch()
    if D.find(["الصفحة"], 25) is None:
        note("reader did not come up")
        return 1
    note("reader at start: %s" % bottom_value("page"))

    # 1. page window: step the page with the arrows, read the label, press انتقال, look at the reader.
    D.tap_text(["الصفحة"], 20)
    time.sleep(1.2)
    D.shot("r01-page-window-open")
    note("page window opened: %s" % label("الصفحة"))
    for _ in range(3):
        tap_frac(0.872, 0.790)  # the step arrow on the right
    D.shot("r02-page-stepped")
    note("after three taps on the step arrow: %s" % label("الصفحة"))
    D.tap_text(["انتقال"], 10)
    time.sleep(2.5)
    D.shot("r03-reader-after-page-jump")
    note("after انتقال the reader shows: %s" % bottom_value("page"))

    # 2. hizb window: spin the wheel, read the label, press انتقال, look at the reader.
    D.tap_text(["الحزب"], 20)
    time.sleep(1.2)
    D.shot("r04-hizb-window-open")
    note("hizb window opened: %s" % label("الحزب"))
    w, h = D.screen()
    D.swipe(w // 2, int(h * 0.55), w // 2, int(h * 0.30), 500)
    time.sleep(1.5)
    D.shot("r05-hizb-spun")
    note("after the spin: %s" % label("الحزب"))
    D.tap_text(["انتقال"], 10)
    time.sleep(2.5)
    D.shot("r06-reader-after-hizb-jump")
    note("after انتقال the reader shows: %s" % bottom_value("hizb"))
    time.sleep(4)
    D.shot("r06b-reader-a-moment-later")
    note("four seconds later the reader shows: %s" % bottom_value("hizb"))

    # 3. the × on the page window: does one press close it?
    D.tap_text(["الصفحة"], 20)
    time.sleep(1.2)
    D.shot("r07-page-window-again")
    close = D.find(["إغلاق", "close", "Close"], 4)
    if close is not None:
        D.tap_node(close)
    else:
        tap_frac(0.113, 0.213)  # the × at the top-left of the sheet
    time.sleep(1.5)
    D.shot("r08-after-close-x")
    note("after one press on × the window is %s" % ("gone" if not window_open() else "still open"))

    # 4. mid-drag: screencap while the swipe is still moving, to see the neighbouring page.
    # Hold the gesture open: finger down, moved part way, screencap, and only then lift it.
    # A plain `input swipe` finishes before the emulator has finished writing the PNG.
    w, h = D.screen()

    def held_drag(mid, end, tag):
        y = int(h * 0.5)
        # سحبة حقيقية بطيئة (2.5 ثانية) ف الخلفية: الإصبع كيمشي بالتدريج، و حنا كنصورو
        # ف وسطها. هكذا الإطار كيبين الصفحة اللي كتدخل و هي كبيرة فالشاشة.
        # كتسحب حتال اللخر (باش الصفحة تقلب)، و التصوير كيوقع ف 1.2 ثانية = تقريبا 40% من الطريق.
        D.shot("r23%s-before-drag" % tag)
        D.shell("input swipe %d %d %d %d 3000 >/dev/null 2>&1 &" % (int(w * mid[0]), y, int(w * end), y))
        time.sleep(1.5)
        mid_name = "r24%s-mid-drag-45" % tag
        D.shot(mid_name)
        note("mid-drag %s: screenshot taken in the middle of a real 3 s swipe" % (tag or "forward"))
        try:
            mid_drag_gate(tag, os.path.join(D.SHOTS, mid_name + ".png"),
                          os.path.join(D.SHOTS, "r23%s-before-drag.png" % tag))
        except Exception as e:  # noqa: BLE001
            note("mid-drag gate %s: FAILED - could not measure (%s)" % (tag or "forward", e))
            GATE_FAIL.append(tag or "forward")
        time.sleep(0.4)
        D.shot("r09%s-mid-drag" % tag)
        time.sleep(2.2)
        time.sleep(2.0)
        D.shot("r10%s-after-drag" % tag)
        note("after the %s drag the reader shows: %s" % (tag or "forward", bottom_value("page")))

    held_drag((0.85, 0.45), 0.10, "")           # dragging the page towards the next one
    held_drag((0.15, 0.55), 0.90, "b-back")     # and back the other way

    # 4b. ميل السطور وسط السحب: الصفحة المحضّرة و الصفحة الحية خاصهم نفس الميل،
    # و هو نفسه اللي ف السكون. هاد البوابة كتبقى، حيت الميل رجع مرتين من باب مختلف.
    for _tag, _mid, _rest in (("fwd", "r24-mid-drag-45", "r23-before-drag"),
                              ("back", "r24b-back-mid-drag-45", "r23b-back-before-drag")):
        pitch_gate(_tag,
                   os.path.join(D.SHOTS, _mid + ".png"),
                   os.path.join(D.SHOTS, _rest + ".png"))

    # 5. dark mode: the status bar must be dark with readable icons.
    if not D.tap_text(["الإعدادات"], 15):
        note("settings gear not found")
    else:
        time.sleep(1.2)
        # the chip itself, not the row's description line («فاتح أو داكن أو تابع للهاتف»)
        chip = None
        for n in D.nodes(D.dump()):
            if n["text"] == "داكن":
                chip = n
                break
        if chip is not None:
            D.tap_node(chip)
        else:
            tap_frac(0.343, 0.658)
        time.sleep(1.5)
        D.shot("r11a-settings-dark")
        w, h = D.screen()
        D.swipe(w // 2, int(h * 0.65), w // 2, int(h * 0.95), 350)  # close the sheet by dragging it down
        time.sleep(1.5)
        D.shot("r11-dark-status-bar")
        note("dark mode screenshot taken with the status bar visible")

    # 6. حجم الخط: صفحة 1، صفحة 2، صفحة من الوسط، وآخر صفحة، كلها من نفس التشغيل.
    def open_page(number, name, theme="light"):
        D.shell("am force-stop %s" % D.PKG)
        time.sleep(1)
        xml = ('<?xml version="1.0" encoding="utf-8" standalone="yes" ?>\n'
               '<map>\n    <int name="last_page" value="%d" />\n</map>\n' % number)
        with open("/tmp/mushaf_prefs.xml", "w") as f:
            f.write(xml)
        D.adb("push", "/tmp/mushaf_prefs.xml", "/data/local/tmp/mushaf_prefs.xml")
        D.shell("run-as %s sh -c 'mkdir -p shared_prefs; cp /data/local/tmp/mushaf_prefs.xml shared_prefs/mushaf.xml'" % D.PKG)
        # الوضع الفاتح: هاد الصور كتبان فيها قياسات الخط مزيان (حبر غامق على ورق بيض)
        theme = ('<?xml version="1.0" encoding="utf-8" standalone="yes" ?>\n'
                 '<map>\n    <string name="theme_mode">%s</string>\n</map>\n' % theme)
        with open("/tmp/mushaf_theme.xml", "w") as f:
            f.write(theme)
        D.adb("push", "/tmp/mushaf_theme.xml", "/data/local/tmp/mushaf_theme.xml")
        D.shell("run-as %s sh -c 'mkdir -p shared_prefs; cp /data/local/tmp/mushaf_theme.xml shared_prefs/quran_settings.xml'" % D.PKG)
        D.launch()
        if D.find(["الصفحة"], 60) is None:
            note("page %d did not open" % number)
            return
        time.sleep(3)
        D.shot(name)
        note("page %d: %s" % (number, bottom_value("page")))

    open_page(1, "r12-page-1")
    open_page(2, "r13-page-2")
    # 7. صفحة صغيرة (2) وسط السحب: الصفحة الجارة مرسومة فوق الـ pager حتى وهي بحجم خط أصغر.
    held_drag((0.85, 0.45), 0.10, "-p2-fwd")
    held_drag((0.15, 0.55), 0.90, "-p2-back")
    open_page(305, "r16-page-305-surah")
    # عنوان «آل عمران»: السورة الوحيدة اللي سميتها فيها فراغ، و كانت كتطلع بخط عادي ماشي بخط الأسماء.
    open_page(50, "r27-page-50-alimran")
    open_page(300, "r14-page-300")
    open_page(604, "r15-page-604")

    # 7b. ميل السطور: صفحة فيها شريط السورة (2 = البقرة) و صفحة بلا شريط (3)، من نفس التشغيل،
    # بنفس الوضع الفاتح، باش يتقاس الميل ف الصورتين و يبان واش هو نفسه.
    open_page(2, "r20-pitch-banner-page")
    open_page(3, "r21-pitch-plain-page")
    # نفس الصفحة مرتين: الشريطان ظاهرين (r22) و مخفيين (r23). الميل لازم يكون هو هو.
    open_page(3, "r22-pitch-bars-shown")
    tap_frac(0.5, 0.45)   # لمسة على الصفحة: الشريطان كيتخباو
    time.sleep(1.5)
    D.shot("r23-pitch-bars-hidden")
    note("pitch frames: page 3 with the bars shown (r22) and hidden (r23)")
    # صفحة فيها شريط سورة ف الوضع الفاتح، و آخر صفحة: الزخرفة بلا بسملة (التوبة) و التقسيم القديم.
    open_page(187, "r25-page-187-tawbah")
    open_page(604, "r26-page-604-last")
    note("screen for the pitch frames: %dx%d" % D.screen())

    # 8. الإعدادات ف 1.40: سلايدر البسملة تحيد، ما بقى غير المظهر.
    open_page(1, "r17-page-1-basmala-116")
    if not D.tap_text(["الإعدادات"], 20):
        note("settings gear not found")
    else:
        time.sleep(1.5)
        D.shot("r18-settings-no-basmala")
        ns = D.nodes(D.dump())
        rows = [n["text"] for n in ns if n["text"]]
        note("settings rows: %s" % " | ".join(rows))
        note("any basmala row left: %s" % any("البسملة" in t for t in rows))
        note("any slider left: %s" % any("SeekBar" in n["cls"] for n in ns))
        w, h = D.screen()
        D.swipe(w // 2, int(h * 0.55), w // 2, int(h * 0.95), 350)  # close the sheet
        time.sleep(1.5)
        D.shot("r19-page-1-after-settings")

    # 8b. إطار داكن حتمي: نفس الصفحة ف كل run، باش بصمة الوضع العمودي تقدر تعوّل عليه.
    open_page(305, "r29-dark-305", theme="dark")

    # 8c. شرح كلمات الآية بالنقر (الوضع العمودي فقط، AyahGloss.kt): النقر على نص آية كيفتح
    # نافذة فيها كلماتها و شرحها من word-glosses.json. النافذة كتتعرّف من عنوانها «سورة …، الآية …».
    def gloss_probe(page, tag, ys=(0.30, 0.42, 0.55, 0.68)):
        open_page(page, "g1-%s-page" % tag)
        w, h = D.screen()
        for fy in ys:
            D.shell("logcat -c")
            D.shell("input tap %d %d" % (w // 2, int(h * fy)))
            time.sleep(1.6)
            for ln in [x for x in D.shell("logcat -d -s GLOSS").splitlines() if "GLOSS" in x]:
                note("gloss %s y=%.2f log: %s" % (tag, fy, ln.split("GLOSS", 1)[1].strip()))
            titles = [n["text"] for n in D.nodes(D.dump()) if n["text"].startswith("سورة ")]
            if titles:
                note("gloss %s: window opened at y=%.2f -> %s" % (tag, fy, titles[0]))
                D.shot("g2-%s-window" % tag)
                # الآية كاملة فوق بخط المصحف. كنلمسو كلمة منها و كنصورو الشرح تحت.
                nodes = [n for n in D.nodes(D.dump()) if n["text"]]
                long_nodes = sorted(nodes, key=lambda n: len(n["text"]), reverse=True)
                if long_nodes:
                    target = long_nodes[0]
                    D.shell("input tap %d %d" % (target["x"], target["y"]))
                    time.sleep(1.4)
                    after = [n["text"] for n in D.nodes(D.dump()) if n["text"]]
                    note("gloss %s: after tapping the ayah, the window shows: %s" % (tag, " | ".join(after[:6])))
                    D.shot("g5-%s-word-tapped" % tag)
                return True
            D.shot("g2-%s-after-tap-y%.2f" % (tag, fy))
            D.shell("input keyevent 4")
            time.sleep(0.7)
        note("gloss %s: no window opened at any of the tried heights" % tag)
        return False

    gloss_probe(2, "2-1")
    if gloss_probe(294, "18-10"):
        # نافذة طويلة: السحب داخلها خاصو يحرّك الكلمات
        w, h = D.screen()
        D.shot("g3-18-10-before-scroll")
        D.shell("input swipe %d %d %d %d 500 >/dev/null 2>&1" % (w // 2, int(h * 0.62), w // 2, int(h * 0.40)))
        time.sleep(1.2)
        D.shot("g3-18-10-after-scroll")
        note("gloss 18-10: scrolled inside the window")
        D.shell("input keyevent 4")
        time.sleep(0.8)
    gloss_probe(601, "105-1")
    # 8d. نافذة الشرح مفتوحة من نقطة التشخيص (debug only): زر التشغيل و التعليق ف أعلى النافذة،
    # و السحب بين الآيتين بإطار ف وسط السحب كتبان فيه الآيتين.
    def forced_gloss(spec, tag):
        D.shell("am start -n %s/.ComposeMushafActivity --es gloss '%s'" % (D.PKG, spec))
        time.sleep(3.5)
        D.shot("gf-%s-open" % tag)
        titles = [n["text"] for n in D.nodes(D.dump()) if n["text"].startswith("سورة ")]
        note("gloss forced %s: window title: %s" % (tag, titles[:1] or "none"))
        return bool(titles)

    if forced_gloss("2:44", "2-44"):
        w, h = D.screen()
        # الترس على اليسار: المدى (الآية فقط افتراضيا، الصفحة، السورة، مخصص)
        if D.tap_text(["مدى التلاوة"], 8):
            time.sleep(1.2)
            D.shot("gf-2-44-range-open")
            note("gloss forced: range panel opened")
            if D.tap_text(["هذه الصفحة"], 8):
                time.sleep(1.0)
                D.shot("gf-2-44-range-surah")
                note("gloss forced: range set to this page")
            else:
                note("gloss forced: surah option not found")
            D.tap_text(["مدى التلاوة"], 6)
            time.sleep(0.8)
        else:
            note("gloss forced: gear not found")
        # الزر الواحد على اليمين: تشغيل من بعد إيقاف
        D.shell("logcat -c")
        if D.tap_text(["تشغيل التلاوة"], 8):
            time.sleep(0.5)
            D.shot("gf-2-44-loading")
            time.sleep(3.0)
            D.shot("gf-2-44-playing")
            time.sleep(60.0)
            note("gloss forced: play tapped, loading and playing frames taken")
        else:
            note("gloss forced: play toggle not found")
        if D.tap_text(["إيقاف التلاوة"], 8):
            time.sleep(1.0)
            D.shot("gf-2-44-stopped")
            note("gloss forced: stop tapped on the same toggle")
        else:
            note("gloss forced: stop state of the toggle not found")
        for ln in [x for x in D.shell("logcat -d -s AYAH").splitlines() if "AYAH" in x][:40]:
            note("gloss forced audio: %s" % ln.split("AYAH", 1)[1].strip())
        # ميديا ديال النظام: الإشعار خاصو يكون موجود و هو كيقرا
        notif = D.shell("dumpsys notification --noredact | grep -c 'com.temzit.quran'")
        note("gloss forced: notification entries mentioning the app: %s" % notif.strip().splitlines()[-1:] or notif)
        media = D.shell("dumpsys media_session | grep -i 'com.temzit.quran' | head -3")
        note("gloss forced: media session lines: %s" % (media.strip() or "none"))
        # السحب بين الآيتين: داخل مساحة نص الآية
        title_y = None
        for n in D.nodes(D.dump()):
            if n["text"].startswith("سورة "):
                title_y = n["y"]
                break
        swipe_y = (title_y + 190) if title_y else int(h * 0.72)
        D.shot("gf-2-44-before-swipe")
        D.shell("input swipe %d %d %d %d 3000 >/dev/null 2>&1 &" % (int(w * 0.85), swipe_y, int(w * 0.12), swipe_y))
        time.sleep(1.4)
        D.shot("gf-2-44-mid-swipe")
        note("gloss forced: mid-swipe at y=%d (title y=%s)" % (swipe_y, title_y))
        time.sleep(2.6)
        D.shot("gf-2-44-after-swipe")
        after = [n["text"] for n in D.nodes(D.dump()) if n["text"].startswith("سورة ")]
        note("gloss forced: after the swipe the window shows: %s" % (after[:1] or "none"))
    gloss_probe(601, "105-1")
    # 8d. نافذة الشرح مفتوحة من نقطة التشخيص (debug only): زر التشغيل و التعليق ف أعلى النافذة،
    # و السحب بين الآيتين بإطار ف وسط السحب كتبان فيه الآيتين.
    def forced_gloss(spec, tag):
        D.shell("am start -n %s/.ComposeMushafActivity --es gloss '%s'" % (D.PKG, spec))
        time.sleep(3.5)
        D.shot("gf-%s-open" % tag)
        titles = [n["text"] for n in D.nodes(D.dump()) if n["text"].startswith("سورة ")]
        note("gloss forced %s: window title: %s" % (tag, titles[:1] or "none"))
        return bool(titles)

    if forced_gloss("2:44", "2-44"):
        w, h = D.screen()
        nodes = D.nodes(D.dump())
        play_node = next((n for n in nodes if "تشغيل" in n["desc"]), None)
        pause_node = next((n for n in nodes if "تعليق" in n["desc"]), None)
        note("gloss forced: play node %s / pause node %s" % (
            (play_node["x"], play_node["y"], play_node["x1"], play_node["y1"]) if play_node else None,
            (pause_node["x"], pause_node["y"]) if pause_node else None))
        D.shell("logcat -c")
        if play_node:
            D.shell("input tap %d %d" % (play_node["x"], play_node["y"]))
            time.sleep(0.6)
            D.shot("gf-2-44-tap0.6")
            time.sleep(2.4)
            D.shot("gf-2-44-tap3")
            time.sleep(5.0)
            D.shot("gf-2-44-tap8")
            for ln in [x for x in D.shell("logcat -d -s AYAH").splitlines() if "AYAH" in x]:
                note("gloss forced audio: %s" % ln.split("AYAH", 1)[1].strip())
        else:
            note("gloss forced: play button not found")
        if pause_node:
            D.shell("input tap %d %d" % (pause_node["x"], pause_node["y"]))
            time.sleep(1.2)
            D.shot("gf-2-44-paused")
            for ln in [x for x in D.shell("logcat -d -s AYAH").splitlines() if "AYAH" in x][-4:]:
                note("gloss forced audio after pause: %s" % ln.split("AYAH", 1)[1].strip())
        # السحب بين الآيتين: خاصو يوقع داخل النافذة (ف مساحة نص الآية)، ماشي على التعتيم
        title_y = None
        for n in D.nodes(D.dump()):
            if n["text"].startswith("سورة "):
                title_y = n["y"]
                break
        swipe_y = (title_y + 190) if title_y else int(h * 0.72)
        D.shot("gf-2-44-before-swipe")
        D.shell("input swipe %d %d %d %d 3000 >/dev/null 2>&1 &" % (int(w * 0.85), swipe_y, int(w * 0.12), swipe_y))
        time.sleep(1.4)
        D.shot("gf-2-44-mid-swipe")
        note("gloss forced: mid-swipe at y=%d (title y=%s)" % (swipe_y, title_y))
        time.sleep(2.6)
        D.shot("gf-2-44-after-swipe")
        after = [n["text"] for n in D.nodes(D.dump()) if n["text"].startswith("سورة ")]
        note("gloss forced: after the swipe the window shows: %s" % (after[:1] or "none"))

    gloss_probe(601, "105-1")
    # 8d. نافذة الشرح مفتوحة من نقطة التشخيص (debug only): زر التشغيل و التعليق ف أعلى النافذة،
    # و السحب بين الآيتين بإطار ف وسط السحب كتبان فيه الآيتين.
    def forced_gloss(spec, tag):
        D.shell("am start -n %s/.ComposeMushafActivity --es gloss '%s'" % (D.PKG, spec))
        time.sleep(3.5)
        D.shot("gf-%s-open" % tag)
        titles = [n["text"] for n in D.nodes(D.dump()) if n["text"].startswith("سورة ")]
        note("gloss forced %s: window title: %s" % (tag, titles[:1] or "none"))
        return bool(titles)

    if forced_gloss("2:44", "2-44"):
        w, h = D.screen()
        if D.tap_text(["تشغيل التلاوة"], 8):
            time.sleep(1.0)
            D.shot("gf-2-44-loading")
            time.sleep(7.0)
            D.shot("gf-2-44-playing")
            note("gloss forced: play tapped, frames loading/playing taken")
        else:
            note("gloss forced: play button not found")
        if D.tap_text(["تعليق التلاوة"], 8):
            time.sleep(1.2)
            D.shot("gf-2-44-paused")
            note("gloss forced: pause tapped")
        else:
            note("gloss forced: pause button not found")
        D.shot("gf-2-44-before-swipe")
        D.shell("input swipe %d %d %d %d 3000 >/dev/null 2>&1 &" % (int(w * 0.85), int(h * 0.45), int(w * 0.12), int(h * 0.45)))
        time.sleep(1.4)
        D.shot("gf-2-44-mid-swipe")
        note("gloss forced: mid-swipe frame taken (both ayat on screen)")
        time.sleep(2.4)
        D.shot("gf-2-44-after-swipe")
        after = [n["text"] for n in D.nodes(D.dump()) if n["text"].startswith("سورة ")]
        note("gloss forced: after the swipe the window shows: %s" % (after[:1] or "none"))

    # الهامش: نقرة على الفراغ ما كتفتحش شي نافذة، و الشريطين كيتبدلو
    open_page(2, "g4-margin-page")
    w, h = D.screen()
    D.shot("g4-margin-bars-shown")
    D.shell("input tap %d %d" % (int(w * 0.02), int(h * 0.45)))
    time.sleep(1.2)
    D.shot("g4-margin-bars-hidden")
    titles = [n["text"] for n in D.nodes(D.dump()) if n["text"].startswith("سورة ")]
    note("gloss margin: window after margin tap: %s" % (titles[:1] or "none"))
    D.shell("input tap %d %d" % (int(w * 0.02), int(h * 0.45)))
    time.sleep(1.2)
    D.shot("g4-margin-bars-back")

    # 9. الوضع الأفقي: شاشة مستقلة (LandscapeReader.kt)، قراءة مستمرة. كتجي ف الآخر و
    # كترجع الدوران كيما كان، فالوضع العمودي ما كيتأثرش. صفحة 305 كتفتح ف العمودي قبل
    # الدوران، فالصورة ديال الأفقي كتبين نفس الموضع — للمقارنة ديال شكل الخط.
    open_page(305, "r28-portrait-305-compare")
    D.shell("settings put system accelerometer_rotation 0")
    D.shell("settings put system user_rotation 1")
    time.sleep(4)
    D.shot("l01-landscape-305")
    # بوابه: الصفحة خاصها تكون مرسومة ف الوسط. إلا كان الحاضن بطول 0، الإطار كيولي بيض و الفحص كيفشل.
    land_ink = band_ink(os.path.join(D.SHOTS, "l01-landscape-305.png"))
    note("landscape: ink in the strip band: %d" % land_ink)
    if land_ink < 2000:
        GATE_FAIL.append("landscape:blank-strip")
    w, h = D.screen()
    if w < h:
        w, h = h, w          # الدوران كيقلب المقاس، و wm size كيبقى كيعطي المقاس الأصلي
    note("landscape frame: %dx%d" % (w, h))
    # 3 سحبات باش نعبرو حدود صفحة (لائحة مستمرة: 4 سطور ف الشاشة، فالسحبة كتنقل شي 2-3 سطور)
    for _ in range(3):
        D.shell("input swipe %d %d %d %d 500 >/dev/null 2>&1" % (int(w * 0.5), int(h * 0.78), int(w * 0.5), int(h * 0.22)))
        time.sleep(1.2)
    time.sleep(1.0)
    D.shot("l02-landscape-scrolled")
    # سحبات زيادة: الصفحة ف الأفقي علوها 3477 px (15 سطر × 232)، فخاص شي 6-7 سحبات
    # باش نعبرو لحد الصفحة (305 ← 306) و نشوفو كيفاش كيتقرا الحد ف التدفق المستمر.
    for _ in range(7):
        D.shell("input swipe %d %d %d %d 400 >/dev/null 2>&1" % (int(w * 0.5), int(h * 0.8), int(w * 0.5), int(h * 0.2)))
        time.sleep(0.9)
    time.sleep(1.0)
    D.shot("l03-landscape-page-join")
    # و ف الاتجاه الآخر: سحبات لتحت (الإصبع كينزل) باش يبان حد الصفحة من الفوق.
    for _ in range(3):
        D.shell("input swipe %d %d %d %d 400 >/dev/null 2>&1" % (int(w * 0.5), int(h * 0.2), int(w * 0.5), int(h * 0.8)))
        time.sleep(0.9)
    time.sleep(1.0)
    D.shot("l03b-landscape-join-back")
    D.shell("input tap %d %d" % (int(w * 0.5), int(h * 0.5)))
    time.sleep(1.2)
    D.shot("l04-landscape-bars-hidden")

    # 9b. الدوزان الأوتوماتيكي ف الأفقي وحده: زر «أسرع»/«أبطأ» ف الهامش الأيسر، النص كيزحف
    # سطر بسطر. الدليل ماشي تصوير بوحدو (الفرق بين جوج إطارات كيقدر يكون ضويس): كل ثانية
    # كيتكتب الموضع ف logcat بالوسم AUTOSCROLL (debug)، و الفحص كيقارن المواضع.
    def auto_offsets():
        out = []
        for ln in D.shell("logcat -d -s AUTOSCROLL").splitlines():
            if "off=" in ln:
                try:
                    out.append(int(ln.split("off=", 1)[1].split()[0]))
                except Exception:
                    pass
        return out

    tabs = [n["text"] for n in D.nodes(D.dump()) if n["text"] in ("الحزب", "الصفحة", "السورة")]
    note("landscape: bottom bar tabs on screen: %s" % (tabs or "none"))
    if tabs:
        GATE_FAIL.append("landscape:bottom-bar-still-there")
    labels = sorted({n["desc"] for n in D.nodes(D.dump()) if n["desc"]})
    note("landscape: margin labels: %s" % (" | ".join(labels) or "none"))
    if "أسرع" not in labels:
        GATE_FAIL.append("landscape:no-speed-control")
    sw, sh = D.screen()
    cw, ch = max(sw, sh), min(sw, sh)
    # حجم الزروا: من uiautomator بالبكسل، ماشي بالعين.
    for label in ("أسرع", "أبطأ"):
        n = D.find([label], 5)
        if n is None:
            continue
        wpx, hpx = n["x2"] - n["x1"], n["y2"] - n["y1"]
        note("landscape: %s button %dx%d px" % (label, wpx, hpx))
        if wpx < 70 or hpx < 100:
            GATE_FAIL.append("landscape:small-" + label)
    def auto_rate(tag, seconds=3.0):
        D.shell("logcat -c")
        time.sleep(1.5)
        def smp():
            out = []
            for ln in D.shell("logcat -d -s AUTOSCROLL").splitlines():
                if "off=" in ln and "t=" in ln:
                    try:
                        out.append((int(ln.split("t=", 1)[1].split()[0]), int(ln.split("off=", 1)[1].split()[0])))
                    except Exception:
                        pass
            return out
        a = smp()
        time.sleep(seconds)
        D.shot(tag)
        b = smp()
        alls = a + b
        if len(alls) < 2 or alls[-1][0] <= alls[0][0]:
            return None
        return (alls[-1][1] - alls[0][1]) * 1000.0 / (alls[-1][0] - alls[0][0])

    # أقصى سرعة: 15 ضغطة على «أسرع» (5 ← 20)
    for _ in range(15):
        b = D.find(["أسرع"], 5)
        if b is not None:
            D.tap_node(b)
            time.sleep(0.35)
    r20 = auto_rate("l06-landscape-speed20")
    note("landscape: level 20 measured %s px/s" % r20)
    if r20 is None or r20 < 600:
        GATE_FAIL.append("landscape:auto-scroll-did-not-move")
    # درجة متوسطة: 10 ضغطات على «أبطأ» (20 ← 10)
    for _ in range(10):
        b = D.find(["أبطأ"], 5)
        if b is not None:
            D.tap_node(b)
            time.sleep(0.35)
    r10 = auto_rate("l08-landscape-speed10")
    note("landscape: level 10 measured %s px/s" % r10)
    if r10 is None or r20 is None or r20 <= r10:
        GATE_FAIL.append("landscape:top-speed-not-much-faster")
    # لمسة على الصفحة كتوقف الدوزان: الموضع ما كيتحركش من بعد
    D.shell("input tap %d %d" % (cw // 2, ch // 2))
    time.sleep(1.0)
    D.shell("logcat -c")
    time.sleep(6.0)
    o5 = auto_offsets()
    D.shot("l09-landscape-stopped")
    note("landscape: after the tap, offsets over 6s: %s" % (o5[-3:] or "none"))
    if o5 and max(o5) != min(o5):
        GATE_FAIL.append("landscape:did-not-stop")

    D.shell("settings put system user_rotation 0")
    time.sleep(3)
    D.shot("l05-back-to-portrait")
    # الموضع خاصو يرجع: الصفحة ف العمودي مور الدوران هي نفسها اللي كانت ف الأفقي.
    note("landscape: rotated back to portrait, page: %s" % bottom_value("page"))
    note("portrait page before rotation was 305")

    # 10. بوابة الوضع العمودي: كل إطار من المرجع خاصو يبقى هو هو، حتى بيكسل.
    try:
        import portrait_baseline as PB
        fails, blines = PB.check(D.SHOTS, os.path.join(os.path.dirname(os.path.abspath(__file__)),
                                                       "portrait-baseline.json"), quiet=True)
        for line in blines:
            note(line)
        note("portrait baseline: %d frames compared, %s"
             % (len(PB.FRAMES), "ok" if not fails else "FAILED"))
        for f in fails:
            GATE_FAIL.append("portrait:" + f)
    except Exception as e:  # noqa: BLE001
        note("portrait baseline: FAILED - could not compare (%s)" % e)
        GATE_FAIL.append("portrait")

    # 13. التكرار ف الاستماع: مرة واحدة / دائما / مخصص، و الحلقة كتخدم بلا نافذة.
    D.shell("am force-stop %s" % D.PKG)
    D.shell("logcat -c")
    D.shell("am start -n %s/.ComposeMushafActivity --es gloss '2:44'" % D.PKG)
    time.sleep(6.0)
    D.shot("repeat-1-window")
    note("repeat: descriptions in the window: %s"
         % " | ".join(sorted({n["desc"] for n in D.nodes(D.dump()) if n["desc"]})))
    n = D.find(["التكرار"], 10)
    if n is None:
        GATE_FAIL.append("repeat:button-not-found")
        note("repeat: the repeat button was not found in the window")
    else:
        D.tap_node(n)
        time.sleep(1.2)
        D.shot("repeat-2-panel")
        labels = [x["text"] for x in D.nodes(D.dump()) if x["text"] in ("مرة واحدة", "دائما", "مخصص")]
        note("repeat: the panel shows: %s" % (" | ".join(labels) or "none"))
        if len(labels) < 3:
            GATE_FAIL.append("repeat:three-choices-missing")
        c = D.find(["مخصص"], 6)
        if c is not None:
            D.tap_node(c)
            time.sleep(1.2)
            D.shot("repeat-3-custom")
            cnt = [x["text"] for x in D.nodes(D.dump()) if x["text"] == "عدد المرات" or x["text"] in ("2", "3")]
            note("repeat: custom shows: %s" % (" | ".join(cnt) or "none"))
    # الحلقة: دائما، و كنستنى اللفة الثانية ف اللوغ (آية 2:45 كتاخد ~15 ثانية).
    D.shell("am force-stop %s" % D.PKG)
    D.shell("logcat -c")
    D.shell("am start -n %s/.ComposeMushafActivity --es gloss '2:45' --es repeat always" % D.PKG)
    time.sleep(6.0)
    play = D.find(["تشغيل التلاوة"], 10)
    if play is None:
        note("repeat: the play button was not found; the loop is unproven")
        GATE_FAIL.append("repeat:play-not-found")
    else:
        D.tap_node(play)
        looped = False
        for _ in range(45):
            log = D.shell("logcat -d -s AYAH")
            if "repeat pass=2" in log:
                looped = True
                break
            time.sleep(1.0)
        lines = [x.split("AYAH", 1)[1].strip() for x in D.shell("logcat -d -s AYAH").splitlines() if "AYAH" in x]
        for ln in lines[-6:]:
            note("repeat: %s" % ln)
        note("repeat: second pass reached: %s" % ("yes" if looped else "no"))
        if not looped:
            GATE_FAIL.append("repeat:no-second-pass")
        # و النافذة كتسد و التلاوة كتكمل: الحلقة كتعيش مع اللاعب.
        D.shell("input keyevent KEYCODE_BACK")
        time.sleep(2.0)
        D.shot("repeat-4-after-close")
        after = D.shell("logcat -d -s AYAH")
        note("repeat: after closing the window the player is %s"
             % ("still going" if "repeat pass=3" in after or "playing" in after.split("repeat pass=2")[-1] else "silent"))
    D.shell("am force-stop %s" % D.PKG)

    # 13b. الوظيفة كاملة: مرة واحدة (افتراضي) كتسالي و كتوقف، و مخصص 2 كتدير جوج لفات و من بعد كتوقف.
    def run_repeat(spec, label, want, secs):
        D.shell("am force-stop %s" % D.PKG)
        D.shell("logcat -c")
        D.shell("am start -n %s/.ComposeMushafActivity --es gloss '%s' %s" % (D.PKG, spec[0], spec[1]))
        time.sleep(6.0)
        play = D.find(["تشغيل التلاوة"], 10)
        if play is None:
            note("repeat %s: the play button was not found" % label)
            GATE_FAIL.append("repeat:%s-no-play" % label)
            return
        D.tap_node(play)
        got = None
        for _ in range(secs):
            log = D.shell("logcat -d -s AYAH")
            for ln in log.splitlines():
                if want in ln:
                    got = ln.split("AYAH", 1)[1].strip()
                    break
            if got:
                break
            time.sleep(1.0)
        lines = [x.split("AYAH", 1)[1].strip() for x in D.shell("logcat -d -s AYAH").splitlines() if "AYAH" in x]
        for ln in lines[-4:]:
            note("repeat %s: %s" % (label, ln))
        note("repeat %s: %s" % (label, got or ("did NOT reach %r" % want)))
        if not got:
            GATE_FAIL.append("repeat:%s-unproven" % label)

    run_repeat(("2:45", ""), "once", "range finished mode=ONCE passes=1", 40)
    run_repeat(("2:45", "--es repeat custom"), "custom2", "range finished mode=CUSTOM passes=2", 60)

    # 14. حركة كارت التكرار: كيبان و كيتخبى بحركة (فيديو + صور وسط الحركة ببطء 4x، debug فقط).
    D.shell("am force-stop %s" % D.PKG)
    D.shell("logcat -c")
    D.shell("am start -n %s/.ComposeMushafActivity --es gloss '2:44'" % D.PKG)
    time.sleep(6.0)
    cb = D.find(["التكرار"], 10)
    if cb is None:
        GATE_FAIL.append("cardanim:button-not-found")
        note("cardanim: the repeat button was not found")
    else:
        D.shell("screenrecord --time-limit 10 --bit-rate 4000000 /sdcard/card.mp4 &")
        time.sleep(1.2)
        D.tap_node(cb)
        time.sleep(1.4)
        D.tap_node(cb)
        time.sleep(1.2)
        D.tap_node(cb)
        time.sleep(2.0)
        D.shell("pkill -INT screenrecord")
        time.sleep(1.5)
        D.adb("pull", "/sdcard/card.mp4", "shots/card.mp4", timeout=120)
        note("cardanim: video pulled to shots/card.mp4")
        # ببطء 4x باش الكاميرا تلقط الوسط
        D.shell("am force-stop %s" % D.PKG)
        D.shell("am start -n %s/.ComposeMushafActivity --es gloss '2:44' --es animslow 8" % D.PKG)
        time.sleep(6.0)
        b2 = D.find(["التكرار"], 10)
        if b2 is None:
            GATE_FAIL.append("cardanim:button-not-found-slow")
        else:
            D.tap_node(b2)
            for i in range(3):
                D.shot("card-in-%d" % i)
            time.sleep(3.0)
            D.shot("card-open")
            D.tap_node(b2)
            for i in range(3):
                D.shot("card-out-%d" % i)
            time.sleep(3.0)
            D.shot("card-closed")
            # فرق الصورة: الإطار اللي وسط الحركة خاصو يكون بين المسدود و المحلول
            try:
                from PIL import Image, ImageChops
                import statistics as _st
                def diff(a, b):
                    ia = Image.open(os.path.join(D.SHOTS, a + ".png")).convert("L").resize((270, 585))
                    ib = Image.open(os.path.join(D.SHOTS, b + ".png")).convert("L").resize((270, 585))
                    px = ImageChops.difference(ia, ib).getdata()
                    return sum(px) / len(px)
                for f in ("card-in-0", "card-in-1", "card-in-2", "card-out-0", "card-out-1", "card-out-2"):
                    note("cardanim: %s vs closed = %.2f, vs open = %.2f"
                         % (f, diff(f, "card-closed"), diff(f, "card-open")))
            except Exception as e:  # noqa: BLE001
                note("cardanim: could not diff the frames (%s)" % e)
            closed = D.find(["مرة واحدة"], 3)
            note("cardanim: after the second tap the card is %s" % ("closed" if closed is None else "still open"))
            # اختيار «دائما» كيسد الكارت
            D.tap_node(b2)
            time.sleep(3.0)
            d = D.find(["دائما"], 6)
            if d is None:
                GATE_FAIL.append("cardanim:choice-not-found")
            else:
                D.tap_node(d)
                for i in range(2):
                    D.shot("card-choice-out-%d" % i)
                time.sleep(3.0)
                gone = D.find(["مرة واحدة"], 3)
                note("cardanim: after choosing دائما the card is %s" % ("closed" if gone is None else "still open"))
                if gone is not None:
                    GATE_FAIL.append("cardanim:choice-did-not-close")
            # تلات ضربات سريعة: ما خاصهاش تبقى نصف محلولة
            D.tap_node(b2)
            D.tap_node(b2)
            D.tap_node(b2)
            time.sleep(3.0)
            half = D.find(["مرة واحدة"], 3)
            note("cardanim: after three rapid taps the card is %s" % ("open" if half is not None else "closed"))
            D.shot("card-rapid")

    # 15. بطاقة الإرشاد: × كتسدها، و كتبقى مسدودة من بعد ما تسد التطبيق و تحلو.
    D.shell("am force-stop %s" % D.PKG)
    D.shell("am start -n %s/.ComposeMushafActivity" % D.PKG)
    time.sleep(6.0)
    if not D.tap_text(["السورة"], 12):
        GATE_FAIL.append("hint:surah-tab-not-found")
        note("hint: the surah tab was not found")
    else:
        time.sleep(2.0)
        D.shot("hint-1-card")
        card = D.find(["وصول أسرع للسور"], 6)
        note("hint: the card is %s" % ("shown" if card else "not shown"))
        if card is None:
            GATE_FAIL.append("hint:card-not-shown")
        x = D.find(["إخفاء بطاقة الإرشاد"], 6)
        if x is None:
            note("hint: the × was not found by its label")
            GATE_FAIL.append("hint:x-not-found")
        else:
            note("hint: the × touch target is %dx%d px" % (x["x2"] - x["x1"], x["y2"] - x["y1"]))
            D.tap_node(x)
            time.sleep(1.2)
            D.shot("hint-2-dismissed")
            gone = D.find(["وصول أسرع للسور"], 3)
            note("hint: after tapping × the card is %s" % ("gone" if gone is None else "still there"))
            if gone is not None:
                GATE_FAIL.append("hint:x-did-nothing")
        D.shell("am force-stop %s" % D.PKG)
        time.sleep(1.0)
        D.shell("am start -n %s/.ComposeMushafActivity" % D.PKG)
        time.sleep(6.0)
        if not D.tap_text(["السورة"], 12):
            GATE_FAIL.append("hint:surah-tab-not-found-after-relaunch")
        else:
            time.sleep(2.0)
            D.shot("hint-3-after-relaunch")
            still = D.find(["وصول أسرع للسور"], 4)
            note("hint: after relaunch the card is %s" % ("still there" if still else "gone"))
            if still is not None:
                GATE_FAIL.append("hint:came-back-after-relaunch")
        D.shell("am force-stop %s" % D.PKG)

    # 16. رؤوس النوافذ: × ف نفس الجهة ف نافذة الانتقال و نافذة السور.
    D.shell("am force-stop %s" % D.PKG)
    D.shell("am start -n %s/.ComposeMushafActivity" % D.PKG)
    time.sleep(6.0)
    if D.tap_text(["الصفحة"], 12):
        time.sleep(2.0)
        D.shot("hdr-1-page-window")
        nodes = D.nodes(D.dump())
        close_page = [n for n in nodes if n["desc"] in ("إغلاق", "إغلاق النافذة") or n["text"] == "×"]
        mark_page = [n for n in nodes if "علامة الصفحة" in n["desc"]]
        note("hdr: page window close=%s bookmark=%s"
             % ([ (n["x"], n["x1"], n["x2"]) for n in close_page], [(n["x"], n["x1"], n["x2"]) for n in mark_page]))
        D.shell("input keyevent KEYCODE_BACK")
        time.sleep(1.2)
    else:
        GATE_FAIL.append("hdr:page-tab-not-found")
    if D.tap_text(["السورة"], 12):
        time.sleep(2.0)
        D.shot("hdr-2-surah-window")
        D.shell("input keyevent KEYCODE_BACK")
        time.sleep(1.2)
    else:
        GATE_FAIL.append("hdr:surah-tab-not-found")

    # 17. اسم التطبيق «مصحف»: معلومات التطبيق (نفس اللي كيوريه اللانشر)، و المهام الأخيرة.
    D.shell("am force-stop %s" % D.PKG)
    D.shell("am start -a android.settings.APPLICATION_DETAILS_SETTINGS -d package:%s" % D.PKG)
    time.sleep(4.0)
    D.shot("name-1-app-info")
    labels = [n["text"] for n in D.nodes(D.dump()) if n["text"]]
    note("name: app info shows: %s" % (" | ".join(labels[:3]) or "none"))
    note("name: installed package(s): %s"
         % (D.shell("pm list packages | grep temzit").strip().replace("\n", " | ") or "none"))
    if not any(t.strip() == "مصحف" for t in labels):
        GATE_FAIL.append("name:app-info-label")
    if any("ورش" in t or "تجربة" in t for t in labels):
        GATE_FAIL.append("name:old-name-still-there")
    D.shell("am start -n %s/.ComposeMushafActivity" % D.PKG)
    time.sleep(5.0)
    D.shell("input keyevent KEYCODE_APP_SWITCH")
    time.sleep(3.0)
    D.shot("name-2-recents")
    rec = [n["text"] for n in D.nodes(D.dump()) if n["text"]]
    note("name: recents shows: %s" % (" | ".join(rec[:4]) or "none"))
    D.shell("input keyevent KEYCODE_BACK")
    time.sleep(1.0)

    # 18. زمن فتح نافذة السور، و تبديل المحتوى داخل نفس النافذة (السورة ← الصفحة ← الحزب).
    D.shell("am force-stop %s" % D.PKG)
    D.shell("logcat -c")
    D.shell("am start -n %s/.ComposeMushafActivity" % D.PKG)
    time.sleep(7.0)
    if D.tap_text(["السورة"], 12):
        time.sleep(2.5)
        log = D.shell("logcat -d -s WINOPEN")
        for ln in [x.split("WINOPEN", 1)[1].strip() for x in log.splitlines() if "WINOPEN" in x][-6:]:
            note("winopen first: %s" % ln)
        D.shot("win-1-surah")
        # تبديل المحتوى: الصفحة داخل نفس النافذة
        if D.tap_text(["الصفحة"], 10):
            time.sleep(0.12)
            D.shot("win-2-swap-mid")
            time.sleep(2.0)
            D.shot("win-3-page")
            log2 = D.shell("logcat -d -s WINOPEN")
            for ln in [x.split("WINOPEN", 1)[1].strip() for x in log2.splitlines() if "WINOPEN" in x][-4:]:
                note("winopen swap: %s" % ln)
            if D.tap_text(["الحزب"], 10):
                time.sleep(2.0)
                D.shot("win-4-hizb")
        # الزمن الدافي: نفس النافذة مرة أخرى بعد ما تحلات
        D.shell("input keyevent KEYCODE_BACK")
        time.sleep(1.5)
        if D.tap_text(["السورة"], 12):
            time.sleep(2.0)
            log3 = D.shell("logcat -d -s WINOPEN")
            for ln in [x.split("WINOPEN", 1)[1].strip() for x in log3.splitlines() if "WINOPEN" in x][-3:]:
                note("winopen warm: %s" % ln)
            D.shot("win-5-surah-warm")
            D.shell("input keyevent KEYCODE_BACK")
            time.sleep(1.0)
    else:
        GATE_FAIL.append("winopen:surah-tab-not-found")

    # 19. العمودي ما تبدلش: الشريط السفلي ف بلاصتو، ما كاينش لا هوامش لا دوزان.
    D.shell("am force-stop %s" % D.PKG)
    D.shell("logcat -c")
    D.shell("am start -n %s/.ComposeMushafActivity" % D.PKG)
    time.sleep(7.0)
    D.shot("rd-1-portrait-unchanged")
    tabs = [n["text"] for n in D.nodes(D.dump()) if n["text"] in ("الحزب", "الصفحة", "السورة")]
    note("portrait: bottom bar tabs on screen: %s" % (tabs or "none"))
    if not tabs:
        GATE_FAIL.append("portrait:bottom-bar-missing")
    labels = sorted({n["desc"] for n in D.nodes(D.dump()) if n["desc"]})
    note("portrait: margin labels: %s" % (" | ".join(labels) or "none"))
    if "أسرع" in labels or "أبطأ" in labels:
        GATE_FAIL.append("portrait:auto-scroll-controls-should-not-exist")
    time.sleep(1.0)
    D.shot("rd-2-portrait-unchanged")

    # 12. شكل الأيقونة على الجهاز: معلومات التطبيق كتوريه كيفما كتوريه اللانشر، و من بعد الشاشة الرئيسية.
    D.shell("am start -a android.settings.APPLICATION_DETAILS_SETTINGS -d package:%s" % D.PKG)
    time.sleep(5.0)
    D.shot("icon-app-info")
    D.shell("input keyevent KEYCODE_HOME")
    time.sleep(3.0)
    D.shot("icon-home")

    # 11. مسار الدخول: بلا حزمة ← شاشة التثبيت ← تثبيت ← القارئ الجديد، و من بعد من الأيقونة.
    def entry_log():
        return [x.split("ENTRY", 1)[1].strip() for x in D.shell("logcat -d -s ENTRY").splitlines() if "ENTRY" in x]

    def wait_entry(needle, secs=25):
        t0 = time.time()
        while time.time() - t0 < secs:
            if any(needle in x for x in entry_log()):
                return True
            time.sleep(1.0)
        return False

    D.shell("logcat -c")
    D.shell("pm clear %s" % D.PKG)
    time.sleep(1.0)
    D.shell("monkey -p %s -c android.intent.category.LAUNCHER 1" % D.PKG)
    time.sleep(4.0)
    D.shot("in-1-no-pack")
    t1 = [n["text"] for n in D.nodes(D.dump()) if n["text"]]
    note("entry: with no pack, the icon lands on: %s" % (" | ".join(t1[:6]) or "none"))
    if not any("تثبيت" in x for x in t1):
        GATE_FAIL.append("entry:no-installer")
    # التثبيت من نفس المسار اللي كيدير المستعمل بالضبط: زر «تثبيت حزمة المصحف» و منتقي الملفات.
    if os.path.isfile("good.zip"):
        D.adb("push", "good.zip", "/sdcard/Download/MushafPack.zip", timeout=300)
    try:
        D.pick_pack("MushafPack.zip")
    except Exception as e:  # noqa: BLE001
        note("entry: the installer button or the picker failed: %s" % e)
    installed = wait_entry("pack installed", 120)
    time.sleep(4.0)
    D.shot("in-2-after-install")
    for ln in entry_log()[-5:]:
        note("entry: %s" % ln)
    if not installed:
        GATE_FAIL.append("entry:install-not-confirmed")
    if not any("new reader shown" in x for x in entry_log()):
        GATE_FAIL.append("entry:install-did-not-open-reader")
    if any("old reader shown" in x for x in entry_log()):
        GATE_FAIL.append("entry:install-opened-old-reader")
    # من الأيقونة، و التطبيق مسدود
    D.shell("am force-stop %s" % D.PKG)
    D.shell("logcat -c")
    time.sleep(1.0)
    D.shell("monkey -p %s -c android.intent.category.LAUNCHER 1" % D.PKG)
    time.sleep(6.0)
    D.shot("in-3-from-icon")
    for ln in entry_log()[-3:]:
        note("entry (from icon): %s" % ln)
    if not any("new reader shown" in x for x in entry_log()):
        GATE_FAIL.append("entry:icon-did-not-open-reader")
    if any("old reader shown" in x for x in entry_log()):
        GATE_FAIL.append("entry:icon-opened-old-reader")
    # الأنشطة اللي كتقدر تحل: واحد غير، القارئ الجديد
    note("entry: launcher activities in the manifest: %s"
         % (D.shell("cmd package resolve-activity --brief -c android.intent.category.LAUNCHER %s" % D.PKG)
            .strip().splitlines()[-1] or "none"))

    if GATE_FAIL:
        note("MID-DRAG GATE FAILED for: %s" % ", ".join(GATE_FAIL))
    with open(LOG, "w") as f:
        f.write("\n".join(lines) + "\n")
    return 1 if GATE_FAIL else 0


if __name__ == "__main__":
    sys.exit(main())
