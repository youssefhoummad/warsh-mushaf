#!/usr/bin/env python3
"""Checks one thing: do the page window and the hizb window still move the reader?

Nothing here touches the app's source. It drives the installed APK with adb taps and keeps one
screenshot per step plus a line of text per answer, so a failure can be read from the images.
"""
import os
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
    """The window's own value label, e.g. «الصفحة 4» or «الحزب 5»."""
    for n in D.nodes(D.dump()):
        if n["text"].startswith(prefix):
            return n["text"]
    return ""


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

    # 1. page window: step the page, press انتقال, look at the reader.
    D.tap_text(["الصفحة"], 20)
    time.sleep(1.2)
    D.shot("r01-page-window-open")
    note("page window opened: %s" % label("الصفحة"))
    # the two step arrows sit at the bottom corners of the sheet
    for _ in range(3):
        tap_frac(0.872, 0.790)  # the arrow on the right
    D.shot("r02-page-stepped")
    note("after three taps on the step arrow: %s" % label("الصفحة"))
    D.tap_text(["انتقال"], 10)
    time.sleep(2.5)
    D.shot("r03-reader-after-page-jump")
    note("after انتقال, reader shows: %s" % label("الصفحة"))

    # 2. hizb window: spin the wheel, press انتقال, look at the reader.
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
    note("after انتقال, reader shows: %s" % label("الحزب"))

    # 3. the page window's ×: does one press close it?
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
    note("after one press on ×, the window is %s" % ("gone" if not window_open() else "still open"))

    with open(LOG, "w") as f:
        f.write("\n".join(lines) + "\n")
    return 0


if __name__ == "__main__":
    sys.exit(main())
