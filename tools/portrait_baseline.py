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
    # الإطارات الحتمية فقط: كل واحد منها كيجي من بعد فتح صفحة صريحة، فما كيتأثرش
    # بسرعة السحب ولا بالصفحة اللي وصل ليها الفحص. إطارات وسط السحب كتقاس ببوابة
    # الميل (رقم مستقر) ماشي بالبيكسل، حيت لحظة التصوير كتبدل من run ل run.
    "04-reader-page.png",
    "r12-page-1.png",
    "r13-page-2.png",
    "r14-page-300.png",
    "r15-page-604.png",
    "r16-page-305-surah.png",
    "r20-pitch-banner-page.png",
    "r21-pitch-plain-page.png",
    "r22-pitch-bars-shown.png",
    "r23-pitch-bars-hidden.png",
    "r25-page-187-tawbah.png",
    "r26-page-604-last.png",
    "r28-portrait-305-compare.png",
    "r29-dark-305.png",
]

# منطقة الصفحة: بلا شريط الحالة فوق و بلا الشريط السفلي تحت. الساعة ف شريط الحالة
# كتبدل من run ل run، فما كتخلش ف البصمة.
TOP_FRAC = 0.12
BOT_FRAC = 0.84
TOL = 8          # فرق مسموح ف المستوى الرمادي للبيكسل
MAX_DIFF = 0.0002  # 0.02% من بكسلات منطقة الصفحة


def page_area(path):
    from PIL import Image
    im = Image.open(path).convert("L")
    w, h = im.size
    return im.crop((0, int(h * TOP_FRAC), w, int(h * BOT_FRAC))), (w, h)


def fingerprint(path):
    from PIL import Image
    crop, (w, h) = page_area(path)
    md5 = hashlib.md5(crop.tobytes()).hexdigest()

    im = Image.open(path).convert("L")
    px = im.load()
    y0, y1 = int(h * TOP_FRAC), int(h * BOT_FRAC)
    vals = sorted(px[x, y] for y in range(y0, y1, 9) for x in range(0, w, 9))
    bg = vals[len(vals) // 2]
    cols = []
    ink = 0
    prof = []
    for y in range(y0, y1):
        c = 0
        for x in range(0, w, 2):
            v = px[x, y] - bg
            if v > 35 or v < -35:
                c += 1
        prof.append(c)
        ink += c
    for x in range(0, w, 2):
        c = 0
        for y in range(y0, y1, 4):
            v = px[x, y] - bg
            if v > 35 or v < -35:
                c += 1
        if c > 2:
            cols.append(x)
    lo = cols[0] if cols else None
    hi = cols[-1] if cols else None

    # ميل السطور: نفس طريقة row_pitch ف regress.py، بلا numpy.
    n = len(prof)
    mean = sum(prof) / n if n else 0.0
    p = [v - mean for v in prof]
    denom = sum(v * v for v in p)
    pitch, fit = None, 0.0
    if denom > 0:
        best_k, best_r = None, -2.0
        for k in range(70, min(260, n - 1)):
            acc = 0.0
            for i in range(n - k):
                acc += p[i] * p[i + k]
            r = acc / denom
            if r > best_r:
                best_r, best_k = r, k
        pitch, fit = (float(best_k) if best_k is not None else None), float(best_r)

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
        # الميل كيتقارن غير ملي القياس ديال المرجع كان ثابت (fit عالي): صفحة 1 فيها شريط
        # سورة و شوية سطور، فالميل فيها كيكون ضوضاء ماشي قياس.
        if ref["pitch"] is not None and ref.get("pitch_fit", 0) >= 0.5:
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
