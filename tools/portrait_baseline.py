#!/usr/bin/env python3
"""بصمة الوضع العمودي: مرجع ثابت كنقارنو بيه من بعد كل بناء.

الفكرة: الوضع العمودي ما خاصو يتبدل حتى بيكسل. كناخدو مجموعة إطارات معروفة من
الفحص، و كنحسبو لكل واحد منها:
  - مقاس الإطار
  - حدود الحبر و عدد بكسلات الحبر (نفس طريقة بوابة السحب)
  - ميل السطور (نفس طريقة بوابة الميل)
  - md5 ديال منطقة الصفحة (بلا شريط الحالة و بلا الشريط السفلي)
  - عدد البكسلات اللي كتختلف، بتسامح 8 مستويات، إلا ما تطابقش الـmd5

المرجع كيتصنع من بناء معروف و كيتسجل ف `tools/portrait-baseline.json`. من بعد، كل
فحص كيعاود يحسب نفس الحوايج و كيفشل إلا تبدل شي حاجة.

الاستعمال:
    python3 tools/portrait_baseline.py --make  /tmp/shots-<run> --out tools/portrait-baseline.json
    python3 tools/portrait_baseline.py --check /tmp/shots-<run> --baseline tools/portrait-baseline.json
"""
import argparse
import hashlib
import json
import os
import sys

# الإطارات اللي كتمثل الوضع العمودي: سكون، سحب ف الجوج اتجاهات، شرائط، سور، داكن.
FRAMES = [
    "04-reader-page.png",
    "05-reader-next-page.png",
    "06-reader-back.png",
    "20-reader-dark-after-restart.png",
    "r16-page-305-surah.png",
    "r20-pitch-banner-page.png",
    "r21-pitch-plain-page.png",
    "r22-pitch-bars-shown.png",
    "r23-pitch-bars-hidden.png",
    "r23-before-drag.png",
    "r23b-back-before-drag.png",
    "r24-mid-drag-45.png",
    "r24b-back-mid-drag-45.png",
    "r25-page-187-tawbah.png",
    "r26-page-604-last.png",
]

# منطقة الصفحة: بلا شريط الحالة فوق و بلا الشريط السفلي تحت. الساعة ف شريط الحالة
# كتبدل من run ل run، فما كتخلش ف البصمة.
TOP_FRAC = 0.12
BOT_FRAC = 0.84
TOL = 8          # فرق مسموح ف المستوى الرمادي للبيكسل
MAX_DIFF = 0.0002  # 0.02% من بكسلات منطقة الصفحة


def _np():
    import numpy as np
    return np


def page_area(path):
    from PIL import Image
    im = Image.open(path).convert("L")
    w, h = im.size
    return im.crop((0, int(h * TOP_FRAC), w, int(h * BOT_FRAC))), (w, h)


def fingerprint(path):
    np = _np()
    from PIL import Image
    crop, (w, h) = page_area(path)
    arr = np.asarray(crop, dtype=np.uint8)
    md5 = hashlib.md5(arr.tobytes()).hexdigest()

    # حدود الحبر و عدده: نفس طريقة ink_bounds ف regress.py.
    a = np.asarray(Image.open(path).convert("L"), dtype=np.float32)
    y0, y1 = int(h * TOP_FRAC), int(h * BOT_FRAC)
    band = a[y0:y1]
    bg = float(np.median(band))
    mask = np.abs(band - bg) > 35
    cols = np.where(mask.sum(axis=0) > 2)[0]
    lo = int(cols[0]) if cols.size else None
    hi = int(cols[-1]) if cols.size else None
    ink = int(mask.sum())

    # ميل السطور: نفس طريقة row_pitch ف regress.py (بالدور، ماشي بعدّ الأشرطة).
    prof = mask.sum(axis=1).astype(np.float64)
    p = prof - prof.mean()
    pitch, fit = None, 0.0
    if np.any(p):
        ac = np.correlate(p, p, mode="full")[len(p) - 1:]
        ac = ac / (ac[0] + 1e-9)
        k = int(np.argmax(ac[70:260])) + 70
        pitch, fit = float(k), float(ac[k])

    return {
        "size": [w, h],
        "md5": md5,
        "ink_lo": lo,
        "ink_hi": hi,
        "ink": ink,
        "pitch": pitch,
        "pitch_fit": round(fit, 3),
    }


def make(shots, out):
    data = {"frames": {}}
    missing = []
    for name in FRAMES:
        path = os.path.join(shots, name)
        if not os.path.isfile(path):
            missing.append(name)
            continue
        data["frames"][name] = fingerprint(path)
    data["note"] = ("بصمة الوضع العمودي. كتتصنع غير بقرار: ملي كيتبدل الوضع العمودي بقصد. "
                    "أي فرق آخر كيعني تبدل شي حاجة ما كانش خاصها تتبدل.")
    with open(out, "w", encoding="utf-8") as f:
        json.dump(data, f, ensure_ascii=False, indent=1, sort_keys=True)
    print("baseline: %d frames -> %s" % (len(data["frames"]), out))
    if missing:
        print("baseline: not in this run: %s" % ", ".join(missing))
    return 0


def check(shots, baseline_path, quiet=False):
    """كيضيف للقائمة ديال الفشل، و كيرجع ليستة الرسائل."""
    np = _np()
    from PIL import Image
    with open(baseline_path, encoding="utf-8") as f:
        base = json.load(f)["frames"]
    fails, lines = [], []
    for name, ref in sorted(base.items()):
        path = os.path.join(shots, name)
        if not os.path.isfile(path):
            lines.append("portrait baseline %s: FAILED - the frame is missing from this run" % name)
            fails.append(name)
            continue
        got = fingerprint(path)
        problems = []
        if got["size"] != ref["size"]:
            problems.append("frame size %s vs %s" % (got["size"], ref["size"]))
        if got["md5"] != ref["md5"]:
            problems.append("page area pixels differ (md5 %s vs %s)" % (got["md5"][:8], ref["md5"][:8]))
        for key in ("ink_lo", "ink_hi", "ink"):
            if got[key] != ref[key]:
                problems.append("%s %s vs %s" % (key, got[key], ref[key]))
        if ref["pitch"] is not None:
            if got["pitch"] is None or abs(got["pitch"] - ref["pitch"]) > 0.5:
                problems.append("pitch %s vs %s" % (got["pitch"], ref["pitch"]))
        if problems:
            lines.append("portrait baseline %s: FAILED - %s" % (name, "; ".join(problems)))
            fails.append(name)
        elif not quiet:
            lines.append("portrait baseline %s: ok" % name)
    return fails, lines


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--make", metavar="SHOTS")
    ap.add_argument("--check", metavar="SHOTS")
    ap.add_argument("--out", default=os.path.join(os.path.dirname(os.path.abspath(__file__)),
                                                  "portrait-baseline.json"))
    ap.add_argument("--baseline", default=os.path.join(os.path.dirname(os.path.abspath(__file__)),
                                                       "portrait-baseline.json"))
    args = ap.parse_args()
    if args.make:
        return make(args.make, args.out)
    if args.check:
        fails, lines = check(args.check, args.baseline)
        print("\n".join(lines))
        print("PORTRAIT BASELINE: %s" % ("ok" if not fails else "FAILED for " + ", ".join(fails)))
        return 1 if fails else 0
    ap.error("one of --make or --check is required")


if __name__ == "__main__":
    sys.exit(main())
