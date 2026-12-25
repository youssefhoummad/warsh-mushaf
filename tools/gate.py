#!/usr/bin/env python3
"""بوابة السحب فقط: كتسحب ف الجوج اتجاهات و كتقيس واش البلاصة اللي كتدخل فيها حبر."""
import os, sys, time
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import drive as D

FAIL = []


def ink(path):
    from PIL import Image
    im = Image.open(path).convert("L"); w, h = im.size; px = im.load()
    y0, y1 = int(h * 0.12), int(h * 0.84)
    s = sorted(px[x, y] for y in range(y0, y1, 9) for x in range(0, w, 9))
    bg = s[len(s) // 2]
    cols = [x for x in range(w) if sum(1 for y in range(y0, y1, 4) if abs(px[x, y] - bg) > 35) > 2]
    return w, (cols[0] if cols else None), (cols[-1] if cols else None)


def gate(tag, x1, x2):
    w, h = D.screen(); y = int(h * 0.5)
    D.shot("g-%s-before" % tag)
    D.shell("input swipe %d %d %d %d 3000 >/dev/null 2>&1 &" % (int(w * x1), y, int(w * x2), y))
    time.sleep(1.5)
    name = "g-%s-mid" % tag
    D.shot(name)
    time.sleep(2.5)
    D.shot("g-%s-after" % tag)
    p = os.path.join(D.SHOTS, name + ".png")
    w, lo, hi = ink(p)
    bl = w if lo is None else lo
    br = w if hi is None else (w - 1 - hi)
    lim = int(w * 0.10)
    ok = bl <= lim and br <= lim
    print("gate %s: frame %d ink %s..%s blank left %d right %d limit %d -> %s"
          % (tag, w, lo, hi, bl, br, lim, "ok" if ok else "FAILED"))
    if not ok:
        FAIL.append(tag)


def main():
    D.launch()
    if D.find(["الصفحة"], 60) is None:
        print("gate: reader did not come up"); return 1
    time.sleep(3)
    w, lo, hi = ink(os.path.join(D.SHOTS, "04-reader-page.png")) if os.path.exists(os.path.join(D.SHOTS, "04-reader-page.png")) else (0, None, None)
    print("at-rest ink: %s..%s" % (lo, hi))
    gate("forward", 0.85, 0.10)
    time.sleep(2)
    gate("back", 0.15, 0.90)
    print("GATE RESULT: %s" % ("ok" if not FAIL else "FAILED for " + ", ".join(FAIL)))
    return 1 if FAIL else 0


if __name__ == "__main__":
    sys.exit(main())
