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


def is_portrait():
    """الدوران من الصورة نفسها (1080x2340 = عمودي)، ماشي من نص dumpsys اللي كيتبدل بين النسخ."""
    import struct
    path = D.shot("_rot")
    with open(path, "rb") as f:
        head = f.read(33)
    w, h = struct.unpack(">II", head[16:24])
    try:
        os.remove(path)
    except OSError:
        pass
    return h > w


def rotate(to_landscape):
    """يدور الشاشة و يتأكد بلي الدوران وقع فعلا، بالصورة."""
    D.shell("settings put system accelerometer_rotation 0")
    D.shell("settings put system user_rotation %d" % (1 if to_landscape else 0))
    for _ in range(14):
        time.sleep(1.2)
        D.dismiss_anr()
        if is_portrait() != to_landscape:
            time.sleep(0.8)
            return True
    return False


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


def samples():
    """(وقت, موضع) لكل سطر من التطبيق: القياس كيتحسب على وقت التطبيق، ماشي على عدد السطور."""
    out = []
    for ln in D.shell("logcat -d -s AUTOSCROLL").splitlines():
        if "off=" in ln and "t=" in ln:
            try:
                off = int(ln.split("off=", 1)[1].split()[0])
                t = int(ln.split("t=", 1)[1].split()[0])
                out.append((t, off))
            except Exception:
                pass
    return out


def rate(tag, seconds=3.0):
    """السرعة المقيسة: بكسل ف الثانية بين أول و آخر سطر ف المدة."""
    settle(1)
    D.shell("logcat -c")
    time.sleep(1.5)
    a = samples()
    time.sleep(seconds)
    D.shot(tag)
    b = samples()
    alls = a + b
    if len(alls) < 2:
        return None
    t0, o0 = alls[0]
    t1, o1 = alls[-1]
    if t1 <= t0:
        return None
    return (o1 - o0) * 1000.0 / (t1 - t0)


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
        # الحزمة كتاخد شي دقيقة، و اللانشر كيدير ANR فوق التطبيق ف هاد الوقت: كنحيّدوه
        # و كنعاودو نشوفو، بدل ما نبقاو نستنّاو 4 دقايق على شاشة محجوبة.
        installed = False
        for _ in range(30):
            D.dismiss_anr()
            D.clear_dialogs()
            if D.find(["الحزب"], 6) is not None:
                installed = True
                break
        if not installed:
            txt = [n["text"] for n in D.nodes(D.dump()) if n["text"]][:12]
            note("the pack did not install from the zip; the screen says: %s" % (" | ".join(txt) or "nothing"))
    elif os.path.isdir(D.PACK_UNZ):
        D.adb("push", D.PACK_UNZ, "/data/local/tmp/pack", timeout=900)
        D.shell("run-as %s mkdir -p files/mushaf_pack" % D.PKG)
        D.shell("run-as %s sh -c 'cp -r /data/local/tmp/pack/. files/mushaf_pack/'" % D.PKG, timeout=600)
    else:
        note("no pack: neither %s nor %s" % (zip_path, D.PACK_UNZ))

    def set_theme(mode):
        """المظهر كيتقرا من quran_settings/theme_mode (ماشي من mushaf.xml)."""
        xml = ('<?xml version="1.0" encoding="utf-8" standalone="yes" ?>\n<map>\n'
               '    <string name="theme_mode">%s</string>\n</map>\n' % mode)
        with open("/tmp/quran_settings.xml", "w") as f:
            f.write(xml)
        D.adb("push", "/tmp/quran_settings.xml", "/data/local/tmp/quran_settings.xml")
        D.shell("run-as %s sh -c 'mkdir -p shared_prefs; "
                "cp /data/local/tmp/quran_settings.xml shared_prefs/quran_settings.xml'" % D.PKG)

    def open_page(number, theme="light"):
        D.shell("am force-stop %s" % D.PKG)
        time.sleep(1)
        set_theme(theme)
        prefs(['    <int name="last_page" value="%d" />\n' % number,
               '    <string name="theme_mode">%s</string>\n' % theme])
        D.launch()
        # «السورة» كاينة ف الجوج: ف العمودي ف الشريط السفلي، و ف الأفقي ف الهامش.
        # (كان كيتسنّى «الحزب»، اللي ما كايناش ف الأفقي، فكان كيقول القارئ ما حلش.)
        ok = D.find(["السورة"], 120) is not None
        settle()
        return ok

    def margin_nodes():
        """عقد الهامش (الاسم و الرقم): أي نص قريب من حافة، ف أي جهة كانت.

        الجهة كتبدل مع اتجاه الواجهة (RTL على تليفونه، LTR ف المحاكي قبل ما يتوحّد)، فما
        كنفترضوش لا يمين لا يسار.
        """
        sw, sh = D.screen()
        w, h = max(sw, sh), min(sw, sh)
        out = []
        for n in D.nodes(D.dump()):
            t = (n["text"] or "").strip()
            if not t:
                continue
            if n["x"] < w * 0.15 or n["x"] > w * 0.85:
                out.append(n)
        return out

    def shown_surah():
        for n in margin_nodes():
            t = (n["text"] or "").strip()
            if t and not t.isdigit():
                return t
        return None

    # 0. اسم السورة ف الأفقي كيتبع السورة اللي كتبان فوق الشاشة، ماشي السورة اللي كتبدا فيها
    # الصفحة. صفحة 604 فيها الإخلاص و الفلق و الناس.
    # الدوران كيتدار من بعد ما يحل التطبيق: قبل، كان كيضيع ف التشغيل (fullUser كياخد
    # الدوران ديال الشاشة فاش كيتخلق، و إلا كان الجهاز مازال ما دارش، كيحل عمودي).
    if not open_page(604):
        note("reader did not open on page 604")
        return 1
    if not rotate(True):
        note("could not rotate to landscape")
        FAIL.append("landscape:did-not-rotate")
        return 1
    time.sleep(2)
    D.shot("l10-surah-top")
    names = [shown_surah()]
    sw, sh = D.screen()
    cw, ch = max(sw, sh), min(sw, sh)
    for _ in range(5):
        D.shell("input swipe %d %d %d %d 400" % (cw // 2, int(ch * 0.82), cw // 2, int(ch * 0.18)))
        time.sleep(1.0)
        names.append(shown_surah())
    D.shot("l11-surah-bottom")
    note("landscape: surah name while scrolling page 604: %s" % names)
    seen = []
    for n in names:
        if n and n not in seen:
            seen.append(n)
    note("landscape: distinct names seen: %s" % seen)
    if len(seen) < 2:
        FAIL.append("landscape:surah-name-did-not-follow")
    if not names[-1] or "الناس" not in names[-1]:
        FAIL.append("landscape:surah-name-did-not-end-on-an-nas")

    # 1. القارئ ف الأفقي: صفحة 305
    if not open_page(305):
        note("reader did not open on page 305")
        return 1
    if not rotate(True):
        note("could not rotate to landscape for page 305")
        FAIL.append("landscape:did-not-rotate")
        return 1
    time.sleep(2)
    D.shot("p0-portrait-305")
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
    fam = [ln.split("MARGINNAME", 1)[1].strip() for ln in D.shell("logcat -d -s MARGINNAME").splitlines() if "MARGINNAME" in ln]
    note("landscape: surah-name typeface: %s" % (fam[-1] if fam else "no log line"))
    if not fam or "banner=true" not in fam[-1]:
        FAIL.append("landscape:name-not-in-the-banner-face")
    for need in ("أسرع", "أبطأ"):
        if need not in labels:
            FAIL.append("landscape:missing-%s" % need)

    # حجم الزروا: العرض و الطول بالبكسل (uiautomator)، ماشي بالعين.
    for label in ("أسرع", "أبطأ", "تشغيل"):
        n = D.find([label], 5)
        if n is None:
            continue
        wpx, hpx = n["x2"] - n["x1"], n["y2"] - n["y1"]
        note("landscape: %s button %dx%d px" % (label, wpx, hpx))
        # + و − ولاو 38dp ≈ 105px، و زر الدوزان 46dp ≈ 126px. الجوج دوائر.
        lo = 90 if label in ("أسرع", "أبطأ") else 110
        if not (lo <= wpx <= 150 and lo <= hpx <= 150 and abs(wpx - hpx) <= 24):
            FAIL.append("landscape:button-shape-%s" % label)

    # باش نقيسو الدرجة 5 و المحرك خدام: ضغطة «أسرع» (5←6) و ضغطة «أبطأ» (6←5).
    tap_many("أسرع", 1)
    tap_many("أبطأ", 1)
    note("landscape: level before the first measurement: %s" % level_now())
    r5 = rate("l06-landscape-step5")
    note("landscape: level 5 measured %s px/s" % r5)

    # لدرجة 10 قبل 20: القياس ف وسط المصحف. (القياس من بعد 20 كان كيوصل لآخر المصحف،
    # فالدوزان كيوقف بيدو و ما كيبقاش شي سطر فاللوغ — و هادشي ماشي عيب ف التطبيق.)
    taps = tap_many("أسرع", 5)
    time.sleep(0.5)
    note("landscape: %d taps on أسرع, level now %s" % (taps, level_now()))
    r10 = rate("l08-landscape-step10")
    note("landscape: level 10 measured %s px/s" % r10)

    # لأقصى درجة: 10 ضغطات زيادة (10 ← 20)
    taps = tap_many("أسرع", 10)
    time.sleep(0.5)
    level = level_now()
    note("landscape: %d more taps on أسرع, level now %s" % (taps, level))
    if level is not None and level < 20:
        FAIL.append("landscape:level-did-not-reach-20")
    r20 = rate("l07-landscape-step20")
    note("landscape: level 20 measured %s px/s" % r20)

    # 174 / 374 / 774 px/s هي النظرية؛ التطبيق كيقيس وقت الإطار، فالتسامح 20%.
    for name, got, want in (("5", r5, 174), ("10", r10, 374), ("20", r20, 774)):
        if got is None:
            FAIL.append("landscape:no-measurement-level-" + name)
        elif not (want * 0.8 <= got <= want * 1.2):
            FAIL.append("landscape:level-%s-speed-off" % name)
    if r5 is not None and r10 is not None and r20 is not None and not (r5 < r10 < r20):
        FAIL.append("landscape:levels-not-ordered")

    # لمسة على الصفحة: كتخبي الهوامش، الدوزان كيكمل، و لمسة أخرى كترجعهم.
    sw, sh = D.screen()
    cw, ch = max(sw, sh), min(sw, sh)

    # عمود الأزرار: الجهة كتبدل مع اتجاه الواجهة، فكناخدوها من زر «أسرع» نفسو.
    _plus = D.find(["أسرع"], 8)
    _buttons_right = _plus is None or _plus["x"] > cw // 2

    def col_ink(path):
        """حبر عمود الأزرار: الهوامش مخبية = شبه خاوي، ظاهرة = فيه حبر.

        ما كنعتمدوش على شجرة الـaccessibility هنا: uiautomator كيعجز يوصل لسكون و الصفحة
        كتزحف، فكيرجع الشجرة القديمة، و بالتالي كيقول «الأزرار باينين» حتى من بعد ما تخباو.
        الصورة هي الحقيقة.
        """
        from PIL import Image
        im = Image.open(path).convert("L")
        w, h = im.size
        px = im.load()
        # الهامش الحقيقي برا الصفحة: 5% من العرض. الأزرار دايرة 127px مركزها ف الهامش،
        # فقوسها اللي برا الصفحة هو اللي كيتقاس؛ الجزء اللي فوق النص ما كيتحسبش.
        x0, x1 = (int(w * 0.955), w) if _buttons_right else (0, int(w * 0.045))
        xs = list(range(x0, x1, 3))
        ys = list(range(0, h, 3))
        vals = [px[x, y] for y in ys for x in xs]
        vals.sort()
        bg = vals[len(vals) // 2]
        return sum(1 for v in vals if abs(v - bg) > 12)

    ink_before = col_ink(D.shot("l09-controls-visible"))
    D.shell("input tap %d %d" % (cw // 2, ch // 2))
    time.sleep(1.2)
    ink_hidden = col_ink(D.shot("l09-tap-does-not-stop"))
    r_tap = rate("l09-tap-rate")
    D.shell("input tap %d %d" % (cw // 2, ch // 2))
    time.sleep(1.2)
    ink_shown = col_ink(D.shot("l09b-controls-back"))
    note("landscape: button-column ink visible %d / after a tap %d / after another tap %d"
         % (ink_before, ink_hidden, ink_shown))
    note("landscape: after a tap on the page, %s px/s (it should still be moving)" % r_tap)
    if ink_before < 200:
        FAIL.append("landscape:controls-not-visible-at-start")
    if ink_hidden > ink_before * 0.35:
        FAIL.append("landscape:tap-did-not-hide-the-controls")
    if ink_shown < ink_before * 0.6:
        FAIL.append("landscape:tap-did-not-bring-them-back")
    if r_tap is None or r_tap < 50:
        FAIL.append("landscape:tap-stopped-it")

    # زر الدوزان الواحد: الموضع كيتحسب من زرّي + و − (اللي كيبقاو ف نفس البلاصة)، ماشي من
    # الكلمة اللي كيبدل بيها الزر وصفو، حيت الشجرة كتكون قديمة و الصفحة كتزحف.
    plus = D.find(["أسرع"], 8)
    minus = D.find(["أبطأ"], 8)
    if plus is not None and minus is not None:
        tx = (plus["x"] + minus["x"]) // 2
        ty = (plus["y"] + minus["y"]) // 2
    else:
        tx, ty = int(cw * 0.96), ch // 2
    note("landscape: toggle at %d,%d" % (tx, ty))

    # ضغطة كتوقف
    D.shell("input tap %d %d" % (tx, ty))
    time.sleep(1.0)
    evts = [ln.split("AUTOSCROLL", 1)[1].strip()
            for ln in D.shell("logcat -d -s AUTOSCROLL").splitlines() if "evt=" in ln]
    note("landscape: scroll events after the first toggle tap: %s" % (" | ".join(evts[-4:]) or "none"))
    D.shell("logcat -c")
    time.sleep(4.0)
    after = offsets()
    D.shot("l09-landscape-stopped")
    note("landscape: after the first toggle tap, offsets over 4s: %s" % (after[-3:] or "none"))
    # الزحف حبس: ما بقاش شي سطر off= (و إلا بقى، المواضع خاصها تكون بحال بحال).
    if after and max(after) != min(after):
        FAIL.append("landscape:toggle-did-not-stop")
    if not any("evt=stop" in e for e in evts):
        FAIL.append("landscape:no-stop-event-in-the-log")

    # ضغطة أخرى كترجع تشغل من نفس الموضع
    D.shell("input tap %d %d" % (tx, ty))
    time.sleep(1.0)
    evts = [ln.split("AUTOSCROLL", 1)[1].strip()
            for ln in D.shell("logcat -d -s AUTOSCROLL").splitlines() if "evt=" in ln]
    note("landscape: scroll events after the second toggle tap: %s" % (" | ".join(evts[-4:]) or "none"))
    r_play = rate("l09b-play-again")
    note("landscape: after the second toggle tap, %s px/s" % r_play)
    if r_play is None or r_play < 50:
        FAIL.append("landscape:toggle-did-not-start-again")
    # كنوقفوه باش الصورة اللي من بعد ما تبقاش كتزحف، و كنقراو وصف الزر و الشاشة ساكنة
    D.shell("input tap %d %d" % (tx, ty))
    time.sleep(1.0)
    still = sorted({n["desc"] for n in D.nodes(D.dump()) if n["desc"]})
    note("landscape: toggle description while stopped: %s" % (still or "none"))

    # رجوع للعمودي: خاصو يبقى بحال ما كان
    if not rotate(False):
        note("could not rotate back to portrait")
        FAIL.append("portrait:did-not-rotate")
    time.sleep(2)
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

    # الشريطان: نفس لون المحتوى اللي حداكرهم، ف الجوج الاتجاهات و الجوج الموضات.
    def check_bars(tag, shot):
        from PIL import Image
        im = Image.open(os.path.join(D.SHOTS, shot + ".png")).convert("L")
        w, h = im.size
        px = im.load()

        def median(y):
            v = sorted(px[x, y] for x in range(0, w, 17))
            return v[len(v) // 2]

        # كل حافة خاصها تكون بحال اللي حداها: بلا شريط بلون آخر (لا فوق لا تحت).
        top, near_top = median(3), median(int(h * 0.05))
        bot, near_bot = median(h - 4), median(int(h * 0.95))
        note("%s: bars top %d vs content %d / bottom %d vs content %d"
             % (tag, top, near_top, bot, near_bot))
        if abs(top - near_top) > 16:
            FAIL.append("%s:status-bar-not-the-content-colour" % tag)
        if abs(bot - near_bot) > 16:
            FAIL.append("%s:nav-bar-not-the-content-colour" % tag)

    # الهامش ف الأفقي: الاسم فوق، الرقم تحت، بجوج أفقيين، و بجوج مقروءين.
    def check_margin(tag, shot):
        from PIL import Image
        nodes = margin_nodes()
        names = [n for n in nodes if (n["text"] or "").strip() and not n["text"].strip().isdigit()]
        nums = [n for n in nodes if (n["text"] or "").strip().isdigit()]
        sw, sh = D.screen()
        w, h = max(sw, sh), min(sw, sh)
        if not names or not nums:
            note("%s: margin nodes name=%s number=%s"
                 % (tag, [n["text"] for n in names], [n["text"] for n in nums]))
            FAIL.append("%s:margin-text-missing" % tag)
            return
        name, num = names[0], nums[0]
        note("%s: name %r at %d,%d %dx%d / number %r at %d,%d %dx%d"
             % (tag, name["text"], name["x"], name["y"], name["x2"] - name["x1"], name["y2"] - name["y1"],
                num["text"], num["x"], num["y"], num["x2"] - num["x1"], num["y2"] - num["y1"]))
        if name["y"] >= num["y"]:
            FAIL.append("%s:name-not-above-the-number" % tag)
        if name["y"] > h * 0.45:
            FAIL.append("%s:name-not-at-the-top" % tag)
        if num["y"] < h * 0.55:
            FAIL.append("%s:number-not-at-the-bottom" % tag)
        im = Image.open(os.path.join(D.SHOTS, shot + ".png")).convert("L")
        px = im.load()

        def ink_box(n):
            """حدود الحبر داخل مستطيل العقدة: أفقي = أعرض من طويل.

            الحبر كيتقاس بالنسبة لخلفية المستطيل نفسها (الورقة)، ماشي بعتبة ثابتة: ف الوضع
            الداكن الورقة غامقة و الحبر فاتح، فالعتبة الثابتة كانت كتحسب كلشي حبر.
            """
            vals = [px[x, y] for y in range(n["y1"], n["y2"], 2)
                    for x in range(n["x1"], n["x2"], 2)]
            if not vals:
                return 0, 0
            vals.sort()
            bg = vals[len(vals) // 2]
            xs, ys = [], []
            for y in range(n["y1"], n["y2"]):
                for x in range(n["x1"], n["x2"]):
                    if abs(px[x, y] - bg) > 24:
                        xs.append(x)
                        ys.append(y)
            if not xs:
                return 0, 0
            return max(xs) - min(xs) + 1, max(ys) - min(ys) + 1

        for what, n in (("name", name), ("number", num)):
            bw, bh = ink_box(n)
            note("%s: %s ink box %dx%d" % (tag, what, bw, bh))
            if bw <= bh:
                FAIL.append("%s:%s-still-rotated" % (tag, what))
        for what, n in (("name", name), ("number", num)):
            vals = [px[x, y] for y in range(n["y1"], n["y2"], 2) for x in range(n["x1"], n["x2"], 2)]
            if not vals:
                continue
            vals.sort()
            lo, hi, mid = vals[len(vals) // 50], vals[-max(1, len(vals) // 50)], vals[len(vals) // 2]
            note("%s: %s ink range %d..%d vs paper %d" % (tag, what, lo, hi, mid))
            # الحبر هو اللي بعيد على الورقة، ف أي جهة كانت (فاتح على غامق، ولا العكس).
            if max(abs(hi - mid), abs(mid - lo)) < 40:
                FAIL.append("%s:%s-not-readable" % (tag, what))

    check_bars("light-portrait", "rd-1-portrait-unchanged")

    # الوضع الداكن: نفس الهامش، و الشريطان بلون المحتوى (طلب المستعمل: صورتين، فاتحة و داكنة).
    if not open_page(305, theme="dark"):
        note("dark: the reader did not open")
        FAIL.append("dark:reader-did-not-open")
    else:
        rotate(True)
        time.sleep(2)
        settle()
        D.shot("l12-dark-landscape")
        check_margin("dark-landscape", "l12-dark-landscape")
        check_bars("dark-landscape", "l12-dark-landscape")
        rotate(False)
        time.sleep(2)
        settle()
        D.shot("rd-3-portrait-dark")
        check_bars("dark-portrait", "rd-3-portrait-dark")

    note("fast landscape: %s" % ("ok" if not FAIL else "FAILED " + ", ".join(FAIL)))
    return 0 if not FAIL else 1


if __name__ == "__main__":
    sys.exit(main())
