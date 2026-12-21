#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""G_License — صفر كتاب مشحون بلا رخصة ومصدر موثّقين.

ليه (قرار الوكيل 2026-12-13): تلات كتب كانت بلا رخصة موثّقة، ونص الرخصة في الكتالوج مكتوب
كواحد من اثنين: رخصة مسمّاة (CC BY… · Unlicense · ملك عام)، أو جملة نفي صريحة
(«بلا رخصة في المستودع»). نص حر بلا رابط ولا مُعرِّف **مش رخصة** — دي ملاحظة.

الجدول المطلوب: `tools/BOOK_LICENSES.tsv` — صف لكل كتاب مشحون:
```
key  license_id  license_url  source_id  source_url
```
* `license_id` معرّف قياسي: `CC-BY-4.0` · `CC-BY-SA-4.0` · `CC-BY-NC-SA-4.0` · `CC0-1.0` ·
  `Unlicense` · `public-domain` · `proprietary-permission`.
* `license_url` و`source_url` لازم يبدأوا بـhttp.
* `license_id = none` ⇒ FAIL صريح (الكتاب المفروض يخرج من الشحنة أو يتجاب له مصدر).

  python3 tools/gate_license.py . [--table tools/BOOK_LICENSES.tsv] [--out /tmp/license.tsv]
كود الخروج: ٠ = كل المشحون له رخصة ومصدر · ١ = فيه نقص أو الجدول مش موجود.
"""
import argparse
import json
import os
import re
import sys

BOOKS = os.path.join("app", "src", "main", "assets", "oi_books.json")
TABLE = os.path.join("tools", "BOOK_LICENSES.tsv")
# ⚠ قاعدة ترتيب الرخصة — **متُعكسهاش** (قرار الوكيل ٢٠٢٦-١٢-١٣، غلطة اتصلحت بعد ما كانت حيّة):
# نص OpenITI بيقول «المتن في الملك العام … النسخة الرقمية CC BY-NC-SA 4.0». «الملك العام» هنا
# بيخص المتن المطبوع، وCC هي الرخصة الملزِمة لإعادة التوزيع. لو قدّمنا «ملك عام» على CC،
# ٧١ كتاب غير تجاري بيتحوّلوا لحرّين — غلطة رخصة مش غلطة شكل. الفحص الأول = الأشد قيدًا.
# الحارس الميكانيكي: `order_inverted()` تحت — بترفض أي صف كاتبه public-domain ونصه فيه CC.
CC_IN_TEXT = re.compile(r'CC[ -]?BY(?:[ -]?(?:NC|SA))?(?:[ -]?(?:NC|SA))?[ -]?\d\.\d', re.I)

VALID = {'CC-BY-4.0', 'CC-BY-SA-4.0', 'CC-BY-NC-SA-4.0', 'CC-BY-NC-4.0', 'CC0-1.0', 'Unlicense',
         'public-domain', 'proprietary-permission', 'mit', 'apache-2.0'}


def load_table(path):
    out = {}
    if not os.path.isfile(path):
        return None
    with open(path, encoding="utf-8") as f:
        first = True
        for ln in f:
            if ln.lstrip().startswith("#"):
                continue
            q = ln.rstrip("\n").split("\t")
            # 2026-12-14 (تدقيق الصفوف اليتيمة): سطر العناوين كان بيتقري صف بيانات،
            # فطلع «key» كمفتاح مش في الكتالوج. العناوين مش كتاب ومش صف.
            if first:
                first = False
                if q and q[0].strip() == 'key':
                    continue
            if len(q) < 5 or not q[0].strip():
                continue
            # صيغة ٢٠٢٦-١٢-١٣ (١١ عمود):
            # key · license_id · license_url · license_url_derived · source_id · source_id_present
            #   · source_url · source_url_missing · origin_class · source_id_how · license_conflict
            if len(q) >= 15:
                out[q[0].strip()] = {
                    'lic': q[1].strip(), 'lic_url': q[2].strip(),
                    'derived': q[3].strip().lower() == 'true',
                    'src_id': q[4].strip(), 'src_present': q[5].strip().lower() == 'true',
                    'src_url': q[6].strip(), 'src_missing': q[7].strip().lower() == 'true',
                    'origin': q[8].strip(), 'how': q[9].strip(), 'conflict': q[10].strip().lower() == 'true',
                    'pub_conflict': q[11].strip(), 'scope': q[12].strip(),
                    'quality': q[13].strip(), 'action': q[14].strip()}
            elif len(q) >= 12:
                out[q[0].strip()] = {
                    'lic': q[1].strip(), 'lic_url': q[2].strip(),
                    'derived': q[3].strip().lower() == 'true',
                    'src_id': q[4].strip(), 'src_present': q[5].strip().lower() == 'true',
                    'src_url': q[6].strip(), 'src_missing': q[7].strip().lower() == 'true',
                    'origin': q[8].strip(), 'conflict': q[10].strip().lower() == 'true',
                    'pub_conflict': q[11].strip(), 'scope': '', 'quality': '', 'action': ''}
            elif len(q) >= 11:
                out[q[0].strip()] = {
                    'lic': q[1].strip(), 'lic_url': q[2].strip(),
                    'derived': q[3].strip().lower() == 'true',
                    'src_id': q[4].strip(), 'src_present': q[5].strip().lower() == 'true',
                    'src_url': q[6].strip(), 'src_missing': q[7].strip().lower() == 'true',
                    'origin': q[8].strip(), 'conflict': q[10].strip().lower() == 'true',
                    'pub_conflict': ''}
            else:
                out[q[0].strip()] = {'lic': q[1].strip(), 'lic_url': q[2].strip(), 'derived': False,
                                     'src_id': q[3].strip(), 'src_present': bool(q[3].strip()),
                                     'src_url': q[4].strip(), 'src_missing': not q[4].strip(),
                                     'origin': '', 'conflict': False, 'pub_conflict': '',
                                     'scope': '', 'quality': '', 'action': ''}
    return out


def order_inverted(prose, lic_id):
    """ترتيب معكوس: النص فيه CC والجدول بيقول ملك عام."""
    return lic_id == 'public-domain' and bool(CC_IN_TEXT.search(prose or ''))


def prose_state(text):
    """تصنيف نص الرخصة الحر في الكتالوج — تقرير مش حكم."""
    t = text or ''
    if not t.strip():
        return 'بلا نص'
    if re.search(r'CC[ -]?BY|CC0|Unlicense|الملك العام|public domain', t, re.I):
        return 'رخصة مسمّاة في النص'
    if re.search(r'بلا رخصة|رخصة غير موثّقة|غير موثّقة', t):
        return 'نفي صريح (بلا رخصة)'
    return 'نص بلا رخصة مسمّاة'


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('root', nargs='?', default='.')
    ap.add_argument('--table', default='')
    ap.add_argument('--out', default='')
    a = ap.parse_args()
    tp = a.table or os.path.join(a.root, TABLE)
    tab = load_table(tp)
    books = json.load(open(os.path.join(a.root, BOOKS), encoding='utf-8'))['books']
    rows = []
    n_ok = n_skip = n_bad = n_missing = 0
    n_no_license = n_no_lic_url = n_no_src_url = n_no_src_id = n_conflict = n_derived = 0
    n_src_unknown = 0
    n_unverified = 0
    n_false_claim = 0
    n_inverted = 0
    n_pub = 0
    n_noscope = 0
    n_scope_derived = 0
    prose = {}
    for b in books:
        k = b.get('key')
        # 2026-12-21 (main): صف المجلد مش كتاب — رخصته رخصة كتابه، وجدول التراخيص مفتاحه مفتاح الكتاب.
        # قبل كده 1196 صف مجلد كانوا بيتحسبوا «بلا صف ترخيص» فيطلع الرقم 1241 وهو مش 1241 كتابًا.
        if b.get('volume_of'):
            continue
        if b.get('hidden') or b.get('alias') or b.get('unavailable'):
            n_skip += 1
            continue
        ps = prose_state(b.get('lic'))
        prose[ps] = prose.get(ps, 0) + 1
        if tab is None:
            rows.append((k, 'مفيش جدول تراخيص', ps, '', '', ''))
            n_missing += 1
            continue
        t = tab.get(k)
        if not t:
            rows.append((k, 'بلا صف ترخيص', ps, '', '', ''))
            n_missing += 1
            continue
        bad = []
        # الحالة المعلنة: مفيش مصدر + سبب مكتوب ⇒ UNVERIFIED (بيتعدّ ويظهر، مش بيفشل البناء)
        # الادعاء الكاذب: مصدر/رابط موجود والكتالوج نفسه بيقول المطابقة فشلت ⇒ FAIL
        REJ = re.compile(r'جُرّب|جرب|مفيش مطابقة|لا مطابقة|UNVERIFIED|بنسبة\s*[٠-٩0-9]')
        unverified = (not t['src_url'].lower().startswith('http')) and t.get('origin') == 'unknown' and bool(t.get('how'))
        if unverified:
            n_unverified += 1
        elif t['src_url'].lower().startswith('http') and REJ.search(b.get('lic') or ''):
            n_false_claim += 1
            bad.append('ادعاء مصدر كاذب: الكتالوج بيقول المطابقة فشلت والصف بيعلن مصدرًا')
        if unverified:
            pass
        elif not t['lic'] or t['lic'].lower() == 'none':
            bad.append('بلا رخصة')
            n_no_license += 1
        elif t['lic'] not in VALID:
            bad.append('license_id غير معروف: ' + t['lic'])
        # الملك العام مش رخصة: مفيش رابط رخصة مطلوب ليه (مفيش جهة ترخيص).
        if unverified:
            pass
        elif t['lic'] != 'public-domain' and not t['lic_url'].lower().startswith('http'):
            bad.append('رابط الرخصة ناقص')
            n_no_lic_url += 1
        if unverified:
            pass
        elif not t.get('src_present', bool(t['src_id'])):
            bad.append('معرّف المصدر ناقص')
            n_no_src_id += 1
        # شرط التعديل (أمر الوالد 2026-12-14): الحالة المجهولة تُستثنى من «رابط المصدر ناقص»
        # بشرطين معًا: origin_class=unknown + سبب مكتوب في source_id_how.
        # ممنوع توسيع الشرط: أي صف مجهول بلا سبب يفضل «نقص»، والعدّاد «مصدر مجهول موثّق»
        # لازم يفضل في السطر المطبوع عشان أي زيادة تبان. متحوّلش ده لثغرة تمرير.
        if unverified:
            pass
        elif not t['src_url'].lower().startswith('http'):
            # مصدر مش موجود فعلًا: حالة موثّقة مش فراغ — لازم origin_class=unknown + سبب مكتوب.
            # حالة مجهولة بلا سبب = نقص زي الأول.
            if t.get('origin') == 'unknown' and t.get('how'):
                n_src_unknown += 1
            else:
                bad.append('رابط المصدر ناقص')
                n_no_src_url += 1
        if order_inverted(b.get('lic'), t['lic']):
            bad.append('ترتيب رخصة معكوس (CC اتقري كملك عام)')
            n_inverted += 1
        # النطاق بيمنع اللبس بعد ست شهور: رخصة CC بلا نطاق مكتوب = «نطاق غير محدد»، مش PASS.
        if t['lic'].upper().startswith('CC'):
            if not t.get('scope'):
                bad.append('نطاق الرخصة غير محدد')
                n_noscope += 1
            elif t['scope'].startswith('مشتق'):
                n_scope_derived += 1
        if t.get('pub_conflict'):
            bad.append('شروط الناشر تمنع إعادة التوزيع: ' + t['pub_conflict'])
            n_pub += 1
        if t.get('conflict'):
            bad.append('تعارض رخصة بين الكتالوج وترويسة المصدر')
            n_conflict += 1
        if t.get('derived'):
            n_derived += 1
        if bad:
            n_bad += 1
            rows.append((k, 'ناقص', ps, t['lic'], t['lic_url'], ' · '.join(bad)))
        else:
            n_ok += 1
            rows.append((k, 'ok', ps, t['lic'], t['lic_url'], ''))
    # 2026-12-14: صف بمفتاح **مش موجود في الكتالوج** كان بيتجاهل بالسكوت: حد يضيف صفًا بمفتاح
    # مكتوب غلط، يفتكر إنه وثّق كتابًا، والبوابة ما تقولش حاجة، والكتاب بيتشحن بلا توثيق.
    # ده عطل «فعل بلا أثر» — بيتقاس ويحمرّ، مش تحذير في وثيقة.
    book_keys = set(b.get('key') for b in books if b.get('key'))
    orphans = sorted(k for k in (tab or {}) if k not in book_keys)
    if a.out:
        with open(a.out, 'w', encoding='utf-8') as f:
            f.write('key\tstate\tprose\tlicense_id\tlicense_url\tnote\n')
            for r in rows:
                f.write('\t'.join(str(x) for x in r) + '\n')
    # 2026-12-14: صف بمفتاح **مش موجود في الكتالوج** كان بيتجاهل بالسكوت: حد يضيف صفًا بمفتاح
    # مكتوب غلط، يفتكر إنه وثّق كتابًا، والبوابة ما تقولش حاجة، والكتاب بيتشحن بلا توثيق.
    # ده عطل «فعل بلا أثر» — بيتقاس ويحمرّ، مش تحذير في وثيقة.
    book_keys = set(b.get('key') for b in books if b.get('key'))
    orphans = sorted(k for k in (tab or {}) if k not in book_keys)
    head = ('كتب=%d · متخطّى(مخفي)=%d · موثّق=%d · ناقص=%d · بلا صف=%d · بلا رخصة=%d · '
            'رابط رخصة ناقص=%d · معرّف مصدر ناقص=%d · رابط مصدر ناقص=%d · تعارض=%d · '
            'ترتيب معكوس=%d · شروط ناشر=%d · نطاق غير محدد=%d · نطاق مشتق=%d · رابط مشتق=%d · مصدر مجهول موثّق=%d · UNVERIFIED معلن=%d · ادعاء كاذب=%d' % (
                len(books), n_skip, n_ok, n_bad, n_missing, n_no_license,
                n_no_lic_url, n_no_src_id, n_no_src_url, n_conflict, n_inverted, n_pub, n_noscope, n_scope_derived, n_derived, n_src_unknown, n_unverified, n_false_claim))
    head += ' · نص الرخصة في الكتالوج: ' + ' · '.join('%s=%d' % (k, v) for k, v in sorted(prose.items(), key=lambda x: -x[1]))
    if tab is None:
        return False, head + ' || مفيش tools/BOOK_LICENSES.tsv — صفر كتاب موثّق (N/A مش PASS)'
    head += ' · صفوف بمفتاح مش في الكتالوج=%d' % len(orphans)
    if orphans:
        head += ' [' + ' · '.join(orphans[:10]) + (' …' if len(orphans) > 10 else '') + ']'
    if n_bad or n_missing or orphans:
        return False, head
    return True, head


if __name__ == '__main__':
    ok, msg = main()
    print(('PASS' if ok else 'FAIL') + ' — G_License: ' + msg)
    sys.exit(0 if ok else 1)
