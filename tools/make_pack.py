#!/usr/bin/env python3
"""يبني حزمة المصحف: يزيد سطر عنوان السورة ف pages.json، و يعاود يحسب خريطة الآية←سطر.

الاستعمال:
    python3 tools/make_pack.py --src <مجلد الحزمة الأصلية> --app-assets app/src/main/assets --out <مجلد الخروج>

--src خاصو يكون فيه: pages.json، surahs.json، warsh-quran.json (الآيات مع الصفحة و الحزب)، و مجلد fonts فيه 50 خط.
الخرج: حزمة جاهزة (pages.json، page_meta.json، hizbs.json، surahs.json، fonts/، manifest.json)
و ملف ayah-lines.json محدّث كيتحط ف assets ديال التطبيق.
"""
import argparse, bisect, hashlib, json, os, shutil

TITLE_MARK = '\u0002'


def bare(text):
    return ''.join(ch for ch in text if not (0x064B <= ord(ch) <= 0x065F or ord(ch) == 0x0670))


# الإملاء اللي كيطلبوه رسمات خط أسماء السور
FIX = {'سبإ': 'سبأ', 'الشوري': 'الشورى', 'النبإ': 'النبأ', 'الانفطار': 'الإنفطار', 'الانشقاق': 'الإنشقاق'}


def display(name):
    b = bare(name)
    return FIX.get(b, b)


def build_pages(pages, surahs):
    starts = {}
    for s in surahs:
        starts.setdefault(s['page'], []).append(display(s['name']))
    out, inserted = [], {}
    for page in pages:
        lines = list(page['l'])
        pg = page['p']
        idxs = [j for j, x in enumerate(lines) if x == 'b']
        names = starts.get(pg, [])
        if len(idxs) != len(names) and names:
            print('تنبيه: صفحة %d فيها %d بسملة و %d سورة كتبدا فيها' % (pg, len(idxs), len(names)))
        count = min(len(idxs), len(names))
        inserted[pg] = idxs[:count]
        for k in range(count - 1, -1, -1):
            lines.insert(idxs[k], TITLE_MARK + names[k])
        # سورة كتبدا ف الصفحة بلا بسملة (التوبة): ما كاينش سطر بسملة نمطابقو بيه،
        # و كتكون أول حاجة ف الصفحة، فالعنوان كيتزاد ف أولها.
        if len(names) > count:
            lines.insert(0, TITLE_MARK + names[count])
            inserted[pg] = [0] + inserted[pg]
        out.append({'p': pg, 'l': lines})
    return out, inserted


def build_meta(warsh):
    first, hizb_first = {}, {}
    for s in warsh['surahs']:
        for a in s['ayahs']:
            p = a['page']
            key = (s['number'], a['ayah'])
            if p not in first or key < (first[p][0], first[p][2]):
                first[p] = (s['number'], s['name_ar'], a['ayah'], a.get('hizb', 1), a['text'])
            hz = a.get('hizb', 1)
            if hz not in hizb_first:
                hizb_first[hz] = (s['number'], s['name_ar'], a['ayah'], p)
    page_meta = []
    for p in range(1, 605):
        sn, name, ay, hz, txt = first.get(p, (1, 'الفاتحة', 1, 1, ''))
        page_meta.append({'p': p, 'h': hz, 's': sn, 'name': name, 'preview': txt.replace('\n', ' ')[:60]})
    hizbs = [{'n': hz, 's': hizb_first[hz][0], 'name': hizb_first[hz][1],
              'a': hizb_first[hz][2], 'p': hizb_first[hz][3]} for hz in sorted(hizb_first)]
    return page_meta, hizbs


def shift_map(ayah_map, inserted):
    changed = 0
    for e in ayah_map:
        idx = inserted.get(e[2])
        if not idx:
            continue
        n0 = bisect.bisect_right(idx, e[3])
        n1 = bisect.bisect_right(idx, e[6])
        if n0 or n1:
            e[3] += n0
            e[6] += n1
            changed += 1
    return changed


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--src', required=True)
    ap.add_argument('--app-assets', required=True)
    ap.add_argument('--out', required=True)
    a = ap.parse_args()

    pages = json.load(open(os.path.join(a.src, 'pages.json')))['pages']
    surahs = json.load(open(os.path.join(a.src, 'surahs.json')))['surahs']
    warsh = json.load(open(os.path.join(a.src, 'warsh-quran.json')))

    new_pages, inserted = build_pages(pages, surahs)
    page_meta, hizbs = build_meta(warsh)

    os.makedirs(os.path.join(a.out, 'fonts'), exist_ok=True)
    json.dump({'pages': new_pages}, open(os.path.join(a.out, 'pages.json'), 'w'), ensure_ascii=False)
    json.dump({'pages': page_meta}, open(os.path.join(a.out, 'page_meta.json'), 'w'), ensure_ascii=False)
    json.dump({'hizbs': hizbs}, open(os.path.join(a.out, 'hizbs.json'), 'w'), ensure_ascii=False)
    shutil.copy(os.path.join(a.src, 'surahs.json'), os.path.join(a.out, 'surahs.json'))

    fonts = 0
    for f in sorted(os.listdir(os.path.join(a.src, 'fonts'))):
        if f.endswith('.ttf'):
            shutil.copy(os.path.join(a.src, 'fonts', f), os.path.join(a.out, 'fonts', f))
            fonts += 1

    # نص القرآن و خط النص: البحث و نافذة النظرة و شرح الكلمة كيتعولو عليهم. كانو ناقصين من
    # الحزمتين 1.52 و 1.53 حيت هاد السكريبت كان كينسخ غير ربعة ديال الملفات، فالبحث ولّى
    # كيقول «حزمة النص الجديدة غير مثبتة».
    text_src = os.path.join(a.src, 'warsh-quran.json')
    if os.path.isfile(text_src):
        shutil.copy(text_src, os.path.join(a.out, 'quran_text.json'))
    else:
        print('تنبيه: warsh-quran.json ما كاينش، الحزمة غادي تخرج بلا نص القرآن')
    text_font = os.path.join(a.src, 'UthmanicWarsh-v-3.0.ttf')
    if os.path.isfile(text_font):
        shutil.copy(text_font, os.path.join(a.out, 'UthmanicWarsh-v-3.0.ttf'))

    names = ['pages.json', 'page_meta.json', 'hizbs.json', 'surahs.json',
             'quran_text.json', 'UthmanicWarsh-v-3.0.ttf']
    files = {}
    for name in names:
        path = os.path.join(a.out, name)
        if os.path.isfile(path):
            files[name] = hashlib.sha256(open(path, 'rb').read()).hexdigest()
    json.dump({'version': 2, 'pages': 604, 'fonts': fonts,
               'text': 'quran_text.json' in files, 'files': files},
              open(os.path.join(a.out, 'manifest.json'), 'w'), ensure_ascii=False, indent=1)

    # خريطة الآية←سطر: نفس الملف كيتحط ف assets، و الأرقام كتزحّف بقدر سطور العنوان اللي تزادو
    map_path = os.path.join(a.app_assets, 'ayah-lines.json')
    already = any(ln.startswith(TITLE_MARK) for pg in pages for ln in pg['l'])
    if already:
        print('source already carries title rows: map not shifted again')
    elif os.path.isfile(map_path):
        ayah_map = json.load(open(map_path))
        changed = shift_map(ayah_map, inserted)
        json.dump(ayah_map, open(map_path, 'w'), ensure_ascii=False, separators=(',', ':'))
        print('ayah map: %d entries shifted' % changed)

    rows = {}
    for p in new_pages:
        rows[len(p['l'])] = rows.get(len(p['l']), 0) + 1
    print('titles inserted:', sum(len(v) for v in inserted.values()))
    print('rows per page:', sorted(rows.items()))
    print('fonts:', fonts)


if __name__ == '__main__':
    main()
