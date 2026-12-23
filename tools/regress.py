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
        D.shell("input motionevent DOWN %d %d" % (int(w * mid[0]), y))
        time.sleep(0.4)
        for k in range(1, 7):
            D.shell("input motionevent MOVE %d %d" % (int(w * (mid[0] + (mid[1] - mid[0]) * k / 6)), y))
            time.sleep(0.12)
        time.sleep(0.5)
        D.shot("r09%s-mid-drag" % tag)
        note("mid-drag %s: screenshot taken with the finger still down at %d%% of the way" % (tag or "forward", 40))
        for k in range(1, 5):
            D.shell("input motionevent MOVE %d %d" % (int(w * (mid[1] + (end - mid[1]) * k / 4)), y))
            time.sleep(0.1)
        D.shell("input motionevent UP %d %d" % (int(w * end), y))
        time.sleep(2.0)
        D.shot("r10%s-after-drag" % tag)
        note("after the %s drag the reader shows: %s" % (tag or "forward", bottom_value("page")))

    held_drag((0.85, 0.45), 0.10, "")           # dragging the page towards the next one
    held_drag((0.15, 0.55), 0.90, "b-back")     # and back the other way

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
    def open_page(number, name, basmala=None):
        D.shell("am force-stop %s" % D.PKG)
        time.sleep(1)
        # basmala: حجم البسملة المحفوظ، باش الصفحة تتصور بقيمة معينة ديال السلايدر
        extra = '    <float name="basmala_scale" value="%s" />\n' % basmala if basmala is not None else ''
        xml = ('<?xml version="1.0" encoding="utf-8" standalone="yes" ?>\n'
               '<map>\n    <int name="last_page" value="%d" />\n' % number + extra + '</map>\n')
        with open("/tmp/mushaf_prefs.xml", "w") as f:
            f.write(xml)
        D.adb("push", "/tmp/mushaf_prefs.xml", "/data/local/tmp/mushaf_prefs.xml")
        D.shell("run-as %s sh -c 'mkdir -p shared_prefs; cp /data/local/tmp/mushaf_prefs.xml shared_prefs/mushaf.xml'" % D.PKG)
        # الوضع الفاتح: هاد الصور كتبان فيها قياسات الخط مزيان (حبر غامق على ورق بيض)
        theme = ('<?xml version="1.0" encoding="utf-8" standalone="yes" ?>\n'
                 '<map>\n    <string name="theme_mode">light</string>\n</map>\n')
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
    open_page(300, "r14-page-300")
    open_page(604, "r15-page-604")

    # 8. سلايدر حجم البسملة (مؤقت) ف الإعدادات: كيبدل الحجم ف الحين على الصفحة.
    def slider_percent():
        for n in D.nodes(D.dump()):
            if n["text"].endswith("%"):
                return n["text"]
        return ""

    open_page(1, "r17-page-1-basmala-default")
    if not D.tap_text(["الإعدادات"], 20):
        note("settings gear not found for the basmala slider")
    else:
        time.sleep(1.5)
        D.shot("r18-settings-basmala-slider")
        note("settings open, slider reads %s" % slider_percent())
        sl = None
        for n in D.nodes(D.dump()):
            if "SeekBar" in n["cls"] or n["desc"] == "حجم البسملة":
                sl = n
                break
        if sl is None:
            note("basmala slider node not found")
        else:
            note("slider bounds x %d..%d, y %d..%d" % (sl["x1"], sl["x2"], sl["y1"], sl["y2"]))
            y = (sl["y1"] + sl["y2"]) // 2
            span = sl["x2"] - sl["x1"]
            # ف RTL القيمة كتكبر من اليمين لليسر: النقرة ف اليمين كتصغر و ف اليسار كتكبر.
            D.shell("input tap %d %d" % (sl["x1"] + int(span * 0.94), y))
            time.sleep(1.2)
            D.shot("r18b-settings-basmala-small")
            note("after a tap near the right end the slider reads %s" % slider_percent())
            D.shell("input tap %d %d" % (sl["x1"] + int(span * 0.04), y))
            time.sleep(1.2)
            D.shot("r18c-settings-basmala-large")
            note("after a tap near the left end the slider reads %s" % slider_percent())
            w, h = D.screen()
            D.swipe(w // 2, int(h * 0.55), w // 2, int(h * 0.95), 350)  # close the sheet
            time.sleep(1.8)
            D.shot("r19-page-1-basmala-large")
            note("page 1 after the slider: %s" % bottom_value("page"))

    # 9. البسملة ف أقصى القيمة (200%) على صفحة فيها بسملة و أسطر ممتلئة.
    open_page(305, "r20-page-305-basmala-200", basmala=2.0)

    with open(LOG, "w") as f:
        f.write("\n".join(lines) + "\n")
    return 0


if __name__ == "__main__":
    sys.exit(main())
