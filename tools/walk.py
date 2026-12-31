#!/usr/bin/env python3
"""قراءة فقط: كيدور على 604 صفحة، كيصوّر كل واحدة، و كيقيس حدود الحبر ديال كل سطر.

الحكم: السطر واقف قبل الهوامش بجوج (يمين و يسار) مقارنة مع هوامش الصفحة نفسها،
ماشي مع أوسع سطر ف المصحف كامل. و السطور اللي كيتعمد التطبيق يوسطها (بسم الله،
آخر آية ف السورة، الصفحة اللولة و الثانية و اللخرة) كتحسب و كتطرح من الحساب،
حيت المستخدم حددهم بنفسه.

كيكتب shots/walk-report.txt: عدد الصفحات اللي تصوّرت و تقاست، و الصفحات المعلّمة.
"""
import json
import os
import statistics
import sys
import time

sys.argv = [sys.argv[0], os.environ.get("APK", "app/build/outputs/apk/release/app-release.apk")]
import drive as D  # noqa: E402

try:
    import numpy as np
except Exception:
    np = None

PAGES = int(os.environ.get("WALK_PAGES", "604"))
LIST = [int(x) for x in os.environ.get("WALK_LIST", "").replace(" ", "").split(",") if x]
PACK = os.environ.get("PACK_UNZ", "pack_unz")
TOP, BOT = 0.105, 0.87
INK = 120
EXCLUDED = {1, 2, 604}          # حددهم المستخدم: ما كيتوسطوش بنفس الطريقة


def bands_of(path):
    """(y0, y1, left, right) لكل سطر ف منطقة الصفحة."""
    from PIL import Image
    im = Image.open(path).convert("L")
    w, h = im.size
    y0, y1 = int(h * TOP), int(h * BOT)
    crop = im.crop((0, y0, w, y1))
    out, cur, gap = [], None, 0
    if np is not None:
        a = np.array(crop)
        mask = a < INK
        for i in range(mask.shape[0]):
            xs = np.nonzero(mask[i])[0]
            if xs.size:
                if cur is None:
                    cur = [i + y0, i + y0, int(xs[0]), int(xs[-1])]
                else:
                    cur[1] = i + y0
                    cur[2] = min(cur[2], int(xs[0]))
                    cur[3] = max(cur[3], int(xs[-1]))
                gap = 0
            elif cur is not None:
                gap += 1
                if gap > 6:
                    out.append(tuple(cur))
                    cur = None
    else:
        px = crop.load()
        for i in range(y1 - y0):
            xs = [x for x in range(w) if px[x, i] < INK]
            if xs:
                if cur is None:
                    cur = [i + y0, i + y0, min(xs), max(xs)]
                else:
                    cur[1] = i + y0
                    cur[2] = min(cur[2], min(xs))
                    cur[3] = max(cur[3], max(xs))
                gap = 0
            elif cur is not None:
                gap += 1
                if gap > 6:
                    out.append(tuple(cur))
                    cur = None
    if cur is not None:
        out.append(tuple(cur))
    return [b for b in out if b[1] - b[0] >= 5]


def structural_pages():
    """لكل صفحة: شحال من سطر كيتعمد يتوسط (بسملة بداية سورة، آخر آية ف سورة)."""
    path = os.path.join(PACK, "quran_text.json")
    out = {}
    if not os.path.exists(path):
        return out
    d = json.load(open(path))
    for s in d.get("surahs", []):
        ayahs = [a for a in s.get("ayahs", []) if a.get("ayah", 0) > 0]
        if not ayahs:
            continue
        start = ayahs[0]
        if s.get("number") not in (1, 9):          # 1: البسملة آية، 9: بلا بسملة
            out[start["page"]] = out.get(start["page"], 0) + 1
        end = ayahs[-1]
        out[end["page"]] = out.get(end["page"], 0) + 1
    return out


def main():
    from PIL import Image
    os.makedirs(D.SHOTS, exist_ok=True)
    per_page = {}
    missed = []
    t0 = time.time()
    todo = LIST if LIST else list(range(1, PAGES + 1))
    for n in todo:
        path = None
        for attempt in (1, 2):
            D.shell("am force-stop com.temzit.quran")
            time.sleep(0.4)
            D.launch(["--es", "page", str(n)])
            time.sleep(0.6)
            path = D.shot("p%03d" % n)
            b = bands_of(path)
            if len(b) >= 6:
                break
            time.sleep(1.5)
        if len(b) < 6:
            missed.append(n)
            if path and os.path.exists(path):
                os.remove(path)
            continue
        if n <= 3 or LIST:
            ev = os.path.join(D.SHOTS, "evidence")
            os.makedirs(ev, exist_ok=True)
            if os.path.exists(path):
                import shutil
                shutil.copy(path, os.path.join(ev, "p%03d.png" % n))
        per_page[n] = b
        if not LIST and n == 15 and len(per_page) < 8:
            print("ABORT: only %d of the first 15 pages measured, the walk is not seeing pages" % len(per_page), flush=True)
            break
        if n % 25 == 0 and not LIST:
            print("walked %d/%d, %.1f min" % (n, PAGES, (time.time() - t0) / 60), flush=True)

    w = Image.open(os.path.join(D.SHOTS, "p%03d.png" % next(iter(per_page)))).size[0]
    lefts = [min(x[2] for x in b) for p, b in per_page.items() if p not in EXCLUDED and len(b) >= 6]
    rights = [max(x[3] for x in b) for p, b in per_page.items() if p not in EXCLUDED and len(b) >= 6]
    L = int(statistics.median(lefts)) if lefts else 0
    R = int(statistics.median(rights)) if rights else w
    tol = max(8, int(w * 0.014))
    struct = structural_pages()

    flagged, detail = [], []
    for p in sorted(per_page):
        short = [b for b in per_page[p] if b[2] > L + tol and b[3] < R - tol]
        allowed = struct.get(p, 0) + (1 if p in EXCLUDED else 0)
        if p in EXCLUDED:
            continue
        if len(short) > allowed:
            flagged.append(p)
            detail.append("page %d: %d short line(s), %d allowed for basmala/surah-end: %s" % (
                p, len(short), allowed,
                "; ".join("y=%d..%d x=%d..%d" % s for s in short)))
        if short:
            keep = os.path.join(D.SHOTS, "flagged")
            os.makedirs(keep, exist_ok=True)
            os.replace(os.path.join(D.SHOTS, "p%03d.png" % p), os.path.join(keep, "p%03d.png" % p))
        else:
            os.remove(os.path.join(D.SHOTS, "p%03d.png" % p))

    head = [
        "pages walked: %d of %d" % (len(per_page) + len(missed), len(todo)),
        "pages rendered and measured: %d" % len(per_page),
        "page margins used: left=%d right=%d tolerance=%d px (frame width %d)" % (L, R, tol, w),
        "pages flagged: %d" % len(flagged),
        "flagged pages: %s" % (" ".join(str(p) for p in flagged) if flagged else "none"),
        "not measured: %s" % (" ".join(str(p) for p in missed) if missed else "none"),
        "walk time: %.1f min" % ((time.time() - t0) / 60),
        "",
    ]
    with open(os.path.join(D.SHOTS, "walk-report.txt"), "w") as f:
        f.write("\n".join(head + detail) + "\n")
    json.dump({str(p): b for p, b in per_page.items()}, open(os.path.join(D.SHOTS, "bands.json"), "w"))
    print("\n".join(head))
    return 0


if __name__ == "__main__":
    sys.exit(main())
