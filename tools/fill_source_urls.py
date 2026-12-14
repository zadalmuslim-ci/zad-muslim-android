#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""يكمّل `tools/BOOK_LICENSES.tsv`: صف لكل كتاب مشحون + `source_url` من مصدر الكتاب نفسه.

مبدأ: **صفر رابط مخترع**. الرابط بيتكتب لو اتحقق منه واحد من اتنين:
  ١) معرّف OpenITI موجود في ميتاداتا RELEASE ⇒ الرابط هو ملف الريبو نفسه (local_path)، وبنتأكد
     إنه بيرد 200 قبل ما يتكتب.
  ٢) الرابط مكتوب حرفيًا في نص الرخصة/المصدر في الكتالوج.

اللي مصدره مش موجود: `origin_class=unknown` و`source_url_missing=true` وسبب مكتوب في
`source_id_how` — مش رابط عام ولا «مكتبة».

  python3 tools/fill_source_urls.py . --meta /tmp/openiti_meta.tsv --commit <sha> [--write]
"""
import argparse
import json
import os
import re
import subprocess
import sys

BOOKS = os.path.join('app', 'src', 'main', 'assets', 'oi_books.json')
TABLE = os.path.join('tools', 'BOOK_LICENSES.tsv')
VOL = os.path.join('app', 'src', 'main', 'assets', 'vol', 'data', 'oi_lz')
ID_TOKEN = re.compile(r'\b[0-9]{4}[A-Z][A-Za-z0-9]*(?:\.[A-Za-z0-9]+){2,}(?:-[a-z]{2,}\d+)?')
URL_IN_TEXT = re.compile(r'https?://[^\s)»"]+')
# روابط الرخصة مش مصادر: لو الكتالوج بيقول «CC BY-SA 4.0» من غير مصدر نص، ده مش رابط مصدر
LICENSE_HOSTS = ('creativecommons.org', 'zenodo.org', 'opensource.org')
REVID = re.compile(r'revid\s*(\d+)')
ZENODO = 'https://zenodo.org/records/17767721'
CC = re.compile(r'CC[ -]?BY(?:[ -]?(?:NC|SA))?(?:[ -]?(?:NC|SA))?[ -]?\d\.\d', re.I)

COLS = ['key', 'license_id', 'license_url', 'license_url_derived', 'source_id', 'source_id_present',
        'source_url', 'source_url_missing', 'origin_class', 'source_id_how', 'license_conflict',
        'publisher_terms_conflict', 'licence_scope', 'text_quality', 'resolution_action']


def shipped_keys():
    out = set()
    if not os.path.isdir(VOL):
        return out
    for fn in os.listdir(VOL):
        m = re.match(r'^([a-z0-9_]+?)\d{2}\.lzma$', fn)
        if m:
            out.add(m.group(1))
    return out


def url_ok(url):
    # GET مش HEAD: ويكي مصدر بيرد 405 على HEAD و200 على GET.
    # وطلب المدى بيرد 206 على GitHub وويكي مصدر، فـ206 مقبول زي 200.
    p = subprocess.run(['curl', '-sS', '-L', '-o', '/dev/null', '-w', '%{http_code}', '--max-time', '25',
                        '-r', '0-0', url], capture_output=True, text=True)
    return p.stdout.strip() in ('200', '206', '302')


# صفوف مصدرها موثّق في ترويسة الملف نفسه ومش في نص الكتالوج — مش تخمين، ولازم يتأكد بـurl_ok.
# ry12014: صف كتالوج ظاهر بلا متن؛ المصدر في كتاب riyad (ترويسة riyad01.lzma: «مكتبة تراث 2348،
# تحقيق د. ماهر ياسين الفحل») وأمر الوالد 13 ديسمبر: ممنوع جلب مصدر جديد لـry12014.
SOURCE_URL_FIX = {
    'ry12014': ('https://app.turath.io/book/2348',
                'المصدر في ترويسة riyad01.lzma: مكتبة تراث 2348، ت الفحل — الرابط متحقق'),
}


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('root')
    ap.add_argument('--meta', required=True)
    ap.add_argument('--commit', required=True)
    ap.add_argument('--write', action='store_true')
    a = ap.parse_args()
    os.chdir(a.root)

    meta = {}
    with open(a.meta, encoding='utf-8') as f:
        head = f.readline().rstrip('\n').split('\t')
        for line in f:
            q = line.rstrip('\n').split('\t')
            if len(q) == len(head):
                meta[q[head.index('version_uri')]] = dict(zip(head, q))

    META_KEYS_LONG = sorted(meta, key=len, reverse=True)
    books = json.load(open(BOOKS, encoding='utf-8'))['books']
    shipped = shipped_keys()
    rows = {}
    if os.path.isfile(TABLE):
        with open(TABLE, encoding='utf-8') as f:
            hdr = f.readline()
            for line in f:
                q = line.rstrip('\n').split('\t')
                if q and q[0].strip():
                    rows[q[0].strip()] = q + [''] * (len(COLS) - len(q))

    added = filled = unknown = 0
    scope_set = 0
    scope_unset = []
    scope_fixed = []
    unknown_names = []
    seen = set()
    for b in books:
        k = b['key']
        # مفاتيح `data/...` مش مفاتيح مجلدات (`omda01.lzma`)؛ الصف الموجود في الجدول يتكمّل بردو
        if k not in shipped and k not in rows:
            continue
        seen.add(k)
        text = ' '.join(str(b.get(x) or '') for x in ('lic', 'src', 'note'))
        # ⚠️ معرّف جوّه جملة رفض مش مصدر: نقصّ النص عند أول علامة رفض قبل أي استخراج
        REJECT = re.compile(r'جُرّب|جرب|مفيش مطابقة|لا مطابقة|UNVERIFIED|بنسبة\s*[٠-٩0-9]')
        rm = REJECT.search(text)
        scan = text[:rm.start()] if rm else text
        ids = ID_TOKEN.findall(scan)
        url_in_text = URL_IN_TEXT.search(text)
        if url_in_text and any(h in url_in_text.group(0) for h in LICENSE_HOSTS):
            url_in_text = None
        if k not in rows:
            rows[k] = [''] * len(COLS)
            rows[k][0] = k
            added += 1
        r = rows[k]
        if not r[4] and ids:
            r[4] = ids[0]
            r[5] = 'true'
        if not r[4] and not (REVID.search(text) or url_in_text):
            r[8] = 'unknown'
            r[9] = 'مفيش معرّف مصدر ولا رابط مصدر في نص الكتالوج (روابط الرخصة مش مصدر)'
            r[7] = 'true'
            unknown += 1
            unknown_names.append(k)
            continue
        if not r[4]:
            r[4] = 'wikisource-revid-%s' % REVID.search(text).group(1) if REVID.search(text) else 'url-in-text'
            r[5] = 'true'
            r[9] = 'المصدر من رقم مراجعة/رابط مكتوب في نص الكتالوج'
        # الرخصة: CC بتغلب «ملك عام» (قاعدة الترتيب في gate_license.py — متعكسهاش)
        if not r[1] and 'OpenITI' in text:
            r[1] = 'CC-BY-NC-SA-4.0'
            r[2] = ZENODO
            r[3] = 'true'
        if not r[1]:
            m = CC.search(text)
            if m:
                mid = m.group(0).upper().replace(' ', '-').replace('_', '-')
                mid = re.sub(r'-?(\d)\.(\d)$', r'-\1.\2', mid)
                r[1] = 'CC-BY-NC-SA-4.0' if 'NC' in mid and 'SA' in mid else ('CC-BY-SA-4.0' if 'SA' in mid else 'CC-BY-4.0')
                r[2] = ZENODO
                r[3] = 'true'
            elif ('الملك العام' in text) or ('ملك عام' in text) or ('public domain' in text.lower()):
                r[1] = 'public-domain'
                r[2] = ZENODO
                r[3] = 'true'
        # رخصة الجدول أضعف من نص الكتالوج (CC-BY-SA مقابل CC-BY-NC-SA) ⇒ تصحيح للأشد
        _m = CC.search(text)
        if r[1] == 'CC-BY-SA-4.0' and _m and 'NC' in _m.group(0).upper():
            r[1] = 'CC-BY-NC-SA-4.0'
            r[14] = 'صُحّح من CC-BY-SA لـCC-BY-NC-SA: نص الكتالوج بيقول NC'
        # source_url قديم على دومين رخصة = مش مصدر؛ يتصفّر ويتعاد اشتقاقه
        if r[6] and any(h in r[6] for h in LICENSE_HOSTS):
            r[14] = (r[14] + ' · ' if r[14] else '') + 'source_url كان رابط رخصة مش مصدر — اتصحّح'
            r[6] = ''
            r[7] = 'true'
        # نطاق قديم بيقول «ويكي مصدر» والصف مصدره OpenITI ⇒ تصحيح من نص الصف نفسه
        if r[12] and 'ويكي مصدر' in r[12] and 'OpenITI' in text and 'ويكي مصدر' not in text:
            r[12] = ('مشتق: الإصدار الرقمي من OpenITI — النص نفسه ملك عام'
                     if re.search(r'ملك عام|الملك العام', text)
                     else 'مشتق: النص الرقمي من إصدار OpenITI 2025.1.9 (مصدر الصف)')
            r[14] = (r[14] + ' · ' if r[14] else '') + 'نطاق كان «ويكي مصدر» والصف مصدره OpenITI — اتصحّح'
            scope_fixed.append(k)
        # نطاق الرخصة: من نص الصف نفسه — مفيش اختراع. اللي نصه مايحسمهوش يفضل فاضي ويتعدّ.
        if not r[12] and r[1].upper().startswith('CC'):
            _pd = re.search(r'ملك عام|الملك العام', text)
            _dig = re.search(r'النسخة الرقمية|النص الرقمي', text)
            if _dig and _pd:
                r[12] = 'مشتق: الإصدار الرقمي من OpenITI — النص نفسه ملك عام'
                scope_set += 1
            elif 'ويكي مصدر' in text and 'OpenITI' not in text:
                r[12] = 'مشتق: النص الرقمي من ويكي مصدر (revid مكتوب في نص الصف)'
                scope_set += 1
            elif _dig or 'OpenITI' in text:
                r[12] = 'مشتق: النص الرقمي من إصدار OpenITI 2025.1.9 (مصدر الصف)'
                scope_set += 1
            else:
                scope_unset.append(k)
        if not r[6] and k in SOURCE_URL_FIX:
            fu, fhow = SOURCE_URL_FIX[k]
            if url_ok(fu):
                r[6] = fu
                r[7] = 'false'
                r[8] = r[8] or 'external'
                r[9] = fhow
                filled += 1
        if not r[6]:
            uri = r[4]
            # المعرّف في الكتالوج غالبًا بلا لاحقة `-ara1` والميتاداتا بالمفتاح الكامل
            rec = meta.get(uri) or meta.get(uri + '-ara1')
            if rec is None:
                rec = next((v for k2, v in meta.items() if k2.split('-ara1')[0] == uri), None)
            if rec is None:
                # المعرّف في الكتالوج ممكن يكون مكرّر/ملزوق بـ`.completed`؛ المطابقة الحرفية
                # لمفتاح ميتاداتا جوه نص الكتالوج هي الأصدق (الأطول الأول).
                for cand in META_KEYS_LONG:
                    if cand in text:
                        rec = meta[cand]
                        r[4] = cand
                        break
            if rec is not None:
                url = 'https://raw.githubusercontent.com/OpenITI/RELEASE/%s/%s' % (a.commit, rec['local_path'])
                if url_ok(url):
                    r[6] = url
                    r[7] = 'false'
                    r[8] = r[8] or 'external'
                    filled += 1
                else:
                    r[8] = 'unknown'
                    r[9] = 'رابط الريبو مش بيرد'
                    r[7] = 'true'
                    unknown += 1
                    unknown_names.append(k)
            elif REVID.search(text):
                revids = list(dict.fromkeys(REVID.findall(text)))
                u = 'https://ar.wikisource.org/w/index.php?oldid=%s' % revids[0]
                if url_ok(u):
                    r[6] = u
                    r[7] = 'false'
                    r[8] = 'external'
                    how = 'رابط مراجعة ويكي مصدر من revid في نص الكتالوج'
                    if len(revids) > 1:
                        extra = ['https://ar.wikisource.org/w/index.php?oldid=%s' % x for x in revids[1:]]
                        how += ' · باقي المراجعات: ' + ' '.join(extra)
                    r[9] = how
                    filled += 1
                else:
                    r[8] = 'unknown'
                    r[9] = 'رابط ويكي مصدر مش بيرد'
                    r[7] = 'true'
                    unknown += 1
                    unknown_names.append(k)
            elif url_in_text:
                r[6] = url_in_text.group(0)
                r[7] = 'false'
                r[8] = r[8] or 'external'
                r[9] = 'الرابط مكتوب في نص الكتالوج'
                filled += 1
            else:
                r[8] = 'unknown'
                r[9] = 'المعرّف مش في ميتاداتا RELEASE ومفيش رابط في النص'
                r[7] = 'true'
                unknown += 1
                unknown_names.append(k)

    # صفوف في الجدول مش في الكتالوج (زي ry12014): تتكمّل من SOURCE_URL_FIX أو تتسجّل بسبب
    for k in sorted(set(rows) - seen):
        r = rows[k]
        if r[6]:
            continue
        if k in SOURCE_URL_FIX:
            fu, fhow = SOURCE_URL_FIX[k]
            if url_ok(fu):
                r[6] = fu
                r[7] = 'false'
                r[8] = r[8] or 'external'
                r[9] = fhow
                filled += 1
        if not r[6]:
            r[7] = 'true'
            r[8] = r[8] or 'unknown'
            r[9] = r[9] or 'صف مش في الكتالوج ومفيش مصدر موثّق'
            unknown += 1
            unknown_names.append(k)

    print('ADDED_ROWS %d · FILLED_URL %d · UNKNOWN %d · TOTAL_ROWS %d · SHIPPED %d'
          % (added, filled, unknown, len(rows), len(shipped)))
    print('UNKNOWN_KEYS', ','.join(unknown_names[:40]))
    print('SCOPE_SET %d · SCOPE_UNSET %d %s' % (scope_set, len(scope_unset), ','.join(scope_unset[:20])))
    print('SCOPE_FIXED %d %s' % (len(scope_fixed), ','.join(scope_fixed[:20])))
    if a.write:
        with open(TABLE, 'w', encoding='utf-8') as f:
            f.write('\t'.join(COLS) + '\n')
            for k in sorted(rows):
                f.write('\t'.join(rows[k][:len(COLS)]) + '\n')
        print('WRITTEN', TABLE)
    return 0


if __name__ == '__main__':
    sys.exit(main())
