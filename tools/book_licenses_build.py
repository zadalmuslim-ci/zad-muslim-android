#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""يبني `tools/BOOK_LICENSES.tsv` — صف لكل كتاب مشحون: الرخصة، رابطها، وأصل النص.

مصادر الحقيقة (الترتيب مقصود — الأول أقرب للنص اللي بيتشحن):
  1. `lic` جوه `app/src/main/assets/oi_books.json` — نص الرخصة المرافق للصف.
  2. `tools/CATALOGUE_354.tsv` → `first_header_line` — ترويسة المصدر الأصلية.
  3. `src` = `direct` ⇒ ملف جوّه المشروع.

قواعد ثابتة (قرار المالك ٢٠٢٦-١٢-١٣):
  · **صفر رابط مصدر مخترع.** الرابط بيتكتب بس لو موجود حرفيًا في النص.
  · رابط الرخصة المشتق من المعرّف مسموح، بس لازم يبان: `license_url_derived=true`.
  · `origin_class` = external (معرّف مصدر حقيقي) / direct (ملف مشروع موثّق) /
    **unknown** («مش عارف» نتيجة صحيحة — والبوابة بتفشل عليه).
  · «بلا رخصة في المستودع» **مش** نفي رخصة: معناها مفيش ملف LICENSE جوه مستودع OpenITI
    والرخصة على سجل Zenodo. النفي الحقيقي = نص فاضي أو UNVERIFIED أو «المصدر: غير مسجَّل».

  python3 tools/book_licenses_build.py . --out tools/BOOK_LICENSES.tsv
"""
import argparse
import collections
import io
import json
import os
import re
import sys

BOOKS = os.path.join('app', 'src', 'main', 'assets', 'oi_books.json')
CAT = os.path.join('tools', 'CATALOGUE_354.tsv')

CC = re.compile(r'CC[ -]?BY(?:[ -]?(NC|SA))?(?:[ -]?(NC|SA))?[ -]?(\d\.\d)', re.I)
# معرّف OpenITI = سنة (٤ أرقام) + المؤلف.الكتاب.الطبعة، والطبعة أي رمز فيه ٣ أرقام أو أكتر:
# JK000796-ara1 · Shamela0011496-ara1 · ShamAY0034314 · ALCorpus00034 · GRAR000078 · Sham19Y0147927-ara2
# (النسخ اللي في الشجرة مش كلها بـ-araN، والقاعدة القديمة اللي كانت بتشترط JK سابت ٤٨ كتاب)
OPENITI_ID = re.compile(
    r'^[0-9]{4}[A-Z][A-Za-z0-9]*(?:\.[A-Za-z0-9]+){2,}(?:-[a-z]{2,}\d+)?$')
EDITION = re.compile(r'^(?=[A-Za-z0-9]*\d{3})[A-Za-z][A-Za-z0-9]{4,}$')
ID_TOKEN = re.compile(
    r'\b[0-9]{4}[A-Z][A-Za-z0-9]*(?:\.[A-Za-z0-9]+){2,}(?:-[a-z]{2,}\d+)?')

# كتب رخصتها في الكتالوج بتستند لترويسة ملف OpenITI، لكن شروط الناشر نفسه بتقول حاجة تانية.
# ده مش حكم مني: النص الحرفي لشروط هنداوي (hindawi.org/ar/terms بند ١.٦) بيمنح «ترخيصًا غير
# حصري ولا يمكن التنازل عنه» للعرض على جهاز، وبند ٧.١١ بيلزم بحذف المحتوى عند انتهاء الاتفاقية.
# مفيش CC. فالكتابين دول بيتعلّموا هنا عشان البوابة تفشل عليهم باسمهم، لحد ما وكيل المصادر يحسم.
PUBLISHER_TERMS_CONFLICT = {
    'oir_hilal': 'hindawi.org/books/94025275 — شروط الناشر (بند ١.٦/٧.١١) مش CC',
    'oir_tabacina': 'hindawi.org/books/42740640 — شروط الناشر (بند ١.٦/٧.١١) مش CC',
}

# أصول اتتبّعت واتأكدت من موقعها ٢٠٢٦-١٢-١٣ (الرابط اتفتح والمحتوى طابق الاسم والمؤلف)
SOURCES_FOUND = {
    'oir_hilal': ('hindawi:94025275', 'https://www.hindawi.org/books/94025275/', 'صفحة هنداوي — العنوان والمؤلف مطابقين'),
    'oir_tabacina': ('hindawi:42740640', 'https://www.hindawi.org/books/42740640/', 'صفحة هنداوي — العنوان والمؤلف مطابقين'),
    'oiu': ('wikisource:revid:434204',
            'https://ar.wikisource.org/w/index.php?title=%D8%B3%D9%8A%D8%B1%D8%A9_%D8%B9%D9%85%D8%B1_%D8%A8%D9%86_%D8%B9%D8%A8%D8%AF_%D8%A7%D9%84%D8%B9%D8%B2%D9%8A%D8%B2&oldid=434204',
            'ويكي مصدر — المحقق أحمد عبيد، النص مطابق'),
    'omr': ('wikisource:revid:611241',
            'https://ar.wikisource.org/w/index.php?title=%D9%83%D9%84%D9%8A%D9%84%D8%A9_%D9%88%D8%AF%D9%85%D9%86%D8%A9_(%D8%A7%D9%84%D8%A3%D9%85%D9%8A%D8%B1%D9%8A%D8%A9%D8%8C_1937)&oldid=611241',
            'ويكي مصدر — طبعة الأميرية ١٩٣٧ (مرشّح، محتاج مطابقة نص)'),
}

# تسوية مصادر ١٤ كتاب (2026-12-13): الرخصة الموثّقة + نطاقها + جودة النص.
# الملف هو الحكم على الرخصة، لا نص `lic` القديم (UNVERIFIED أو ويكي مصدر واستُبدل مصدره).
RESOLUTION = os.path.join('tools', 'BOOKS_SOURCE_RESOLUTION_14.tsv')


def load_resolution(root):
    p = os.path.join(root, RESOLUTION)
    if not os.path.isfile(p):
        return {}
    out = {}
    with io.open(p, encoding='utf-8') as f:
        head = f.readline().rstrip('\n').split('\t')
        i = {n: k for k, n in enumerate(head)}
        for line in f:
            q = line.rstrip('\n').split('\t')
            if len(q) < len(head):
                continue
            out[q[i['book_key']]] = {
                'lic': q[i['licence_after']].strip(),
                'scope': q[i['licence_scope']].strip(),
                'quality': q[i['text_quality']].strip(),
                'action': q[i['action']].strip(),
            }
    return out


CANON = {
    'CC-BY-NC-SA-4.0': 'https://creativecommons.org/licenses/by-nc-sa/4.0/',
    'CC-BY-SA-4.0': 'https://creativecommons.org/licenses/by-sa/4.0/',
    'CC-BY-4.0': 'https://creativecommons.org/licenses/by/4.0/',
    'CC0-1.0': 'https://creativecommons.org/publicdomain/zero/1.0/',
    'Unlicense': 'https://unlicense.org/',
}


def license_id_of(t):
    """ترتيب الفحص مقصود: **الأشد قيدًا الأول**.
       نص OpenITI بيقول «المتن في الملك العام … النسخة الرقمية CC BY-NC-SA 4.0» —
       الملك العام بيخص المتن المطبوع، والرخصة الملزِمة لإعادة التوزيع هي CC. لو قدّمنا
       «ملك عام» على CC يبقى الكتاب اتسمّى حرًّا وهو غير تجاري — غلطة رخصة، مش غلطة شكل."""
    if re.search(r'\bUnlicense\b', t, re.I):
        return 'Unlicense'
    if re.search(r'CC0', t):
        return 'CC0-1.0'
    m = CC.search(t)
    if m:
        parts = [g for g in m.groups()[:2] if g]
        return 'CC-BY-' + ('-'.join(p.upper() for p in parts) + '-' if parts else '') + m.group(3)
    if re.search(r'الملك العام|ملك عام|public domain', t, re.I):
        return 'public-domain'
    return ''


def dedupe_id(sid):
    """`A.B.A.B.x` → `A.B.x` — صفوف ترخيص بتكرر المعرّف مرتين، والنمط بيلقط الضعف."""
    p = sid.split('.')
    if len(p) >= 5 and p[0] == p[2] and p[1] == p[3]:
        return '.'.join(p[:2] + p[4:])
    return sid


def source_id_of(L):
    """يرجّع (المعرّف, طريقة الاستخراج). نمسح النص كله عن أي توكن مطابق تمامًا لصيغة
       معرّف OpenITI — الصيغة صارمة فمفيش تخمين. بعدها: ملف مشروع (direct)، بعدها revid
       ويكي مصدر. مفيش ⇒ ('', '')."""
    for m in ID_TOKEN.finditer(L or ''):
        tok = m.group(0)
        if OPENITI_ID.match(tok) and any(EDITION.match(s.split('-')[0]) for s in tok.split('.')[2:]):
            return dedupe_id(tok), 'توكن معرّف OpenITI'
    if re.search(r'ملف التطبيق|نفس ملف التطبيق', L or ''):
        m = re.search(r'\b([A-Za-z0-9_]+\.js)\b', L)
        if m:
            return 'project:' + m.group(1), 'ملف مشروع (direct)'
    m = re.search(r'\b(data/[A-Za-z0-9_./-]+\.(?:js|json))\b', L or '')
    if m:
        return 'project:' + m.group(1), 'ملف مشروع (direct)'
    m = re.search(r'revid\s+(\d+)', L or '')
    if m:
        return 'wikisource:revid:' + m.group(1), 'revid ويكي مصدر'
    return '', ''


def load_catalogue(root):
    p = os.path.join(root, CAT)
    out = {}
    if not os.path.exists(p):
        return out
    with io.open(p, encoding='utf-8') as f:
        head = f.readline().rstrip('\n').split('\t')
        idx = {n: i for i, n in enumerate(head)}
        for line in f:
            q = line.rstrip('\n').split('\t')
            if len(q) < len(head):
                continue
            out[q[idx['id']]] = {
                'lic': q[idx['header_license']] if 'header_license' in idx else '',
                'hdr': q[idx['first_header_line']] if 'first_header_line' in idx else '',
            }
    return out


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('root', nargs='?', default='.')
    ap.add_argument('--out', default='')
    ap.add_argument('--selftest', action='store_true')
    a = ap.parse_args()
    if a.selftest:
        # القاعدة الحرجة (قرار المالك ٢٠٢٦-١٢-١٣): نص فيه CC + «ملك عام» ⇒ CC، لأن
        # «الملك العام» بيخص المتن المطبوع وCC هي الرخصة الملزِمة لإعادة التوزيع.
        cases = [
            ('المتن في الملك العام؛ النسخة الرقمية CC BY-NC-SA 4.0', 'CC-BY-NC-SA-4.0'),
            ('الملك العام؛ CC BY-SA 4.0 — ويكي مصدر', 'CC-BY-SA-4.0'),
            ('المتن، ملك عام', 'public-domain'),
            ('public domain', 'public-domain'),
            ('CC0 1.0', 'CC0-1.0'),
            ('UNVERIFIED', ''),
            ('', ''),
        ]
        bad = 0
        for text, want in cases:
            got = license_id_of(text)
            if got != want:
                bad += 1
                print('FAIL %r → %r (المتوقع %r)' % (text, got, want))
        print(('PASS' if not bad else 'FAIL') + ' — selftest ترتيب الرخصة: %d/%d' % (len(cases) - bad, len(cases)))
        return 0 if not bad else 1
    if not a.out:
        print('لازم --out', file=sys.stderr)
        return 2
    books = json.load(open(os.path.join(a.root, BOOKS), encoding='utf-8'))['books']
    cat = load_catalogue(a.root)
    res = load_resolution(a.root)
    rows = []
    for b in books:
        if b.get('hidden') or b.get('alias') or b.get('unavailable'):
            continue
        key = b['key']
        L = b.get('lic') or ''
        C = cat.get(key, {})
        # النفي الحقيقي فقط — مش «بلا رخصة في المستودع»
        neg = (not L.strip()) or L.strip().upper() == 'UNVERIFIED' or bool(
            re.search(r'المصدر:\s*غير مسجَّل', L))
        lid = 'none' if neg else (license_id_of(L) or license_id_of(C.get('lic', '')))
        scope = ''
        R = res.get(key)
        if not scope and lid.upper().startswith('CC') and re.search(r'النسخة الرقمية|النص الرقمي', L):
            # نطاق مشتق من نص الرخصة نفسه (مش مخترع): النص بيقول إن CC على النسخة الرقمية
            # والمتن ملك عام. معلَّم «مشتق» عشان يبان ويتراجع، ومش بيتحسب نطاقًا موثّقًا.
            scope = 'مشتق: الإصدار الرقمي من OpenITI — النص نفسه ملك عام'
        if R:                      # تسوية موثّقة تغلب نص الرخصة القديم
            lid = license_id_of(R['lic']) or R['lic'] or 'none'
            neg = False
            scope = R['scope']
        urls = re.findall(r'https?://[^\s؛,)]+', L)
        lic_url = next((u for u in urls if 'creativecommons' in u or 'unlicense' in u or 'gnu.org' in u), '')
        derived = False
        if not lic_url and lid in CANON:
            lic_url, derived = CANON[lid], True
        sid, how = source_id_of(L)
        if key in SOURCES_FOUND:
            sid, src_found_url, how = SOURCES_FOUND[key]
        if not sid and C.get('hdr'):
            sid, how = source_id_of(C['hdr'])
            if sid:
                how += ' · كتالوج 354'
        if sid:
            origin = 'external'
        elif b.get('src') == 'direct':
            origin = 'direct'
            how = 'src=direct في الكتالوج'
        else:
            origin = 'unknown'
        src_url = SOURCES_FOUND[key][1] if key in SOURCES_FOUND else next((u for u in urls if u != lic_url), '')
        conflict = bool(neg and C.get('lic') and license_id_of(C['lic']))
        rows.append((key, lid, lic_url, 'true' if derived else 'false', sid,
                     'true' if sid else 'false', src_url,
                     'true' if not src_url else 'false', origin, how,
                     'true' if conflict else 'false',
                     PUBLISHER_TERMS_CONFLICT.get(key, ''), scope,
                     (R or {}).get('quality', ''), (R or {}).get('action', '')))
    with io.open(a.out, 'w', encoding='utf-8') as f:
        f.write('key\tlicense_id\tlicense_url\tlicense_url_derived\tsource_id\tsource_id_present\t'
                'source_url\tsource_url_missing\torigin_class\tsource_id_how\tlicense_conflict\t'
                'publisher_terms_conflict\tlicence_scope\ttext_quality\tresolution_action\n')
        for r in rows:
            f.write('\t'.join(r) + '\n')
    print('صفوف=%d · مشتق=%d · رابط مصدر ناقص=%d · معرّف مصدر=%d · بلا معرّف=%d · تعارض رخصة=%d' % (
        len(rows), sum(1 for r in rows if r[3] == 'true'), sum(1 for r in rows if r[7] == 'true'),
        sum(1 for r in rows if r[5] == 'true'), sum(1 for r in rows if r[5] != 'true'),
        sum(1 for r in rows if r[10] == 'true')))
    print('  شروط ناشر مخالفة=%d · رابط مصدر اتلاقى=%d' % (
        sum(1 for r in rows if r[11]), sum(1 for r in rows if r[6])))
    print('  origin: ' + ' · '.join('%s=%d' % kv for kv in collections.Counter(r[8] for r in rows).most_common()))
    print('  license: ' + ' · '.join('%s=%d' % kv for kv in collections.Counter(r[1] or '(بلا معرّف)' for r in rows).most_common()))
    return 0


if __name__ == '__main__':
    sys.exit(main())
