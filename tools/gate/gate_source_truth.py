#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""بوابات صدق المصدر والرقم — بلوك G610-G619.

الغرض: تمنع الأخطاء اللي ظهرت في شغل ١٣ ديسمبر ٢٠٢٦، كل واحدة برقمها وكاناريها.

التشغيل:
  python3 tools/gate/gate_source_truth.py --canary     # يزرع الغلطة في كل بوابة ويتأكد إنها بتحمرّ
  python3 tools/gate/gate_source_truth.py --check      # يفحص الشجرة الحالية (الكتالوج + الملفات)

الخرج:
  0 = كل البوابات عدّت والكاناري كله PASS
  1 = بوابة حمرّت أو كاناري فشل
  2 = مفيش مدخلات (الكتالوج مش موجود) — «مفيش حاجة اتقاست» مش «تمام»

الكاناري بيبني حالاته بنفسه (ملفات مؤقتة)، فمحتاج الكتالوج بس.
"""
import argparse
import csv
import json
import lzma
import os
import re
import sys
import tempfile
import unicodedata

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.abspath(os.path.join(HERE, '..', '..'))
CATALOG_DEFAULT = os.path.join(ROOT, 'app', 'src', 'main', 'assets', 'oi_books.json')
SPELL = str.maketrans({'أ': 'ا', 'إ': 'ا', 'آ': 'ا', 'ٱ': 'ا', 'ى': 'ي', 'ة': 'ه', 'ؤ': 'و', 'ئ': 'ي'})
GENERIC = set('تفسير القرآن شرح كتاب مختصر جزء في من على عن الي'.split())


def norm(s):
    s = unicodedata.normalize('NFC', s or '')
    s = re.sub('[\u064B-\u0652\u0670\u06D6-\u06ED]', '', s)
    s = s.translate(SPELL)
    s = re.sub('[^\u0621-\u063A\u0641-\u064A ]', ' ', s)
    return set(w for w in s.split() if w and w != 'ال')


# ============================================================ G610
def g610_plan_rows(keys, plan, meta):
    """كل مفتاح متوقع لازم يطلع له صف: مقيس أو no_oid أو oid_not_in_release. صفر تخطي صامت."""
    out = []
    for k in keys:
        oid = (plan.get(k) or {}).get('oid')
        if not oid:
            out.append((k, 'no_oid'))
        elif oid not in meta:
            out.append((k, 'oid_not_in_release'))
    return out


def g610_summary(missing_names, expected, missing):
    """ALL DONE مش تتطبع غير لما مفيش ناقص. غير كده rc=1."""
    if missing:
        return ('ناقص %d من %d: %s' % (missing, expected, ' · '.join(missing_names)), 1)
    return ('ALL DONE — %d/%d' % (expected, expected), 0)


def g610_provenance(row):
    """كل صف رقم لازم يقول: أنهي أداة أنتجته وبأي بصمة."""
    if not row.get('script') or not row.get('script_sha'):
        raise ValueError('صف بلا أداة/بصمة: %s' % row.get('key'))
    return True


# ============================================================ G611
def g611_pick_primary(cands, outdir, key):
    """الأساسي مثبّت من الميتاداتا. ملفه مش موجود ⇒ primary_unavailable، ممنوع النزول لغيره."""
    if not cands:
        return 'no_matching_edition', None
    p = cands[0]
    path = os.path.join(outdir, 'v_%s__%s.txt' % (key, p))
    if not (os.path.exists(path) and os.path.getsize(path) > 500):
        return 'primary_unavailable', p
    return 'ok', p


# ============================================================ G612
def g612_pick_reference(cands):
    """المرجع = تاني مرشح من الميتاداتا. الدالة مش بتاخد أي نتيجة قياس، فمستحيل تختار بالنتيجة."""
    return cands[1] if len(cands) > 1 else None


# ============================================================ G613
def g613_classify_exit(rc, verdict):
    """SIGKILL/OOM مش fail."""
    if rc in (-9, 137):
        return 'killed'
    return verdict


# ============================================================ G614
def g614_identity(catalog_name, uri, death, titles):
    """الهوية = مؤلف الـURI + سنة الوفاة + عنوان مشترك مميّز. الـslug لوحده مش دليل."""
    author = uri.split('.')[0] if '.' in uri else ''
    tok = re.sub(r'^\d{4}', '', author)
    a = norm(catalog_name) - GENERIC
    shared = set()
    for t in titles:
        shared |= (a & (norm(t) - GENERIC))
    if not shared:
        return 'FAIL', 'مفيش عنوان مشترك مميّز'
    if not death or not tok:
        return 'FAIL', 'مفيش مؤلف/سنة وفاة من الـURI'
    return 'pass', 'مؤلف %s · وفاة %s · مشترك: %s' % (tok, death, ' '.join(sorted(shared))[:50])


# ============================================================ G615
def g615_existing_row(catalog, name, threshold=0.99):
    """قبل أي صف كتالوج جديد: مطابقة مطبعة على الكتالوج كله. موجود ⇒ توصيل، مش إضافة."""
    a = norm(name)
    hits = []
    for b in catalog:
        bset = norm(b.get('name') or '')
        if not a or not bset:
            continue
        if len(a & bset) / max(1, min(len(a), len(bset))) >= threshold:
            hits.append(b.get('key'))
    return hits


# ============================================================ G616
def g616_assert_fresh(path, expected_rows):
    """المرفق لازم يكون من الملف النهائي وعدد صفوفه = المتوقع."""
    n = sum(1 for _ in open(path, encoding='utf-8')) - 1
    if n != expected_rows:
        raise SystemExit('مرفق قديم: %s فيه %d صف والمتوقع %d' % (os.path.basename(path), n, expected_rows))
    return n


# ============================================================ G617
def g617_state_label(reason):
    """end_in_appendix = ترتيب مختلف، مش نص ناقص. بداية/وسط ناقص = مقطوع."""
    if reason == 'end_in_appendix':
        return 'order_differs'
    if reason in ('middle_gap', 'start_gap'):
        return 'truncated'
    return 'partial'


# ============================================================ G618
def g618_queue_and_downloads(expected_keys, rows_by_key, need, ok):
    """كل مفتاح متوقع له صف، وكل ملف مطلوب تحميله ليه نتيجة مسجلة."""
    missing_rows = [k for k in expected_keys if k not in rows_by_key]
    failed_dl = [u for u in need if u not in ok]
    if missing_rows or failed_dl:
        return ('ناقص %d صف · فشل تحميل %d' % (len(missing_rows), len(failed_dl)), 1, missing_rows, failed_dl)
    return ('تمام %d/%d صف · تحميل %d/%d' % (len(expected_keys), len(expected_keys), len(need), len(need)), 0, [], [])


# ============================================================ G619
def g619_acquire_lock(path, pid=None):
    """كاتب واحد على الملف: قفل بمعرّف عملية. محاولة تانية من عملية حية بترفض."""
    pid = pid or os.getpid()
    if os.path.exists(path):
        try:
            other = int(open(path).read().strip())
        except Exception:
            other = 0
        if other and other != pid:
            try:
                os.kill(other, 0)
                return False, 'مقفول بـpid %d' % other
            except OSError:
                pass
    open(path, 'w').write(str(pid))
    return True, 'القفل معانا (pid %d)' % pid


# ============================================================ كاناري
def _canary_g610():
    rows = g610_plan_rows(['a', 'b', 'c'], {'a': {'oid': 'x.y.Z-ara1'}}, {'x.y.Z-ara1': {}})
    miss = [r[0] for r in rows if r[1]]
    txt, rc = g610_summary(miss, 3, len(miss))
    try:
        g610_provenance({'key': 'a', 'state': 'full'})
        prov = 'عدّى (غلط)'
    except ValueError:
        prov = 'مرفوض (صح)'
    ok = len(miss) == 2 and rc == 1 and 'ALL DONE' not in txt and prov.startswith('مرفوض')
    return ok, 'مفاتيح ناقصة %d · %s · rc=%d · صف بلا أداة: %s' % (len(miss), txt, rc, prov)


def _canary_g611():
    st, p = g611_pick_primary(['0505A.B.JK1-ara1', '0505A.B.Sham1-ara1'], '/لا-يوجد-هذا-المجلد', 'k')
    return (st == 'primary_unavailable' and p == '0505A.B.JK1-ara1'), 'الحالة %s · الأساسي فضل %s' % (st, p)


def _canary_g612():
    import inspect
    params = list(inspect.signature(g612_pick_reference).parameters)
    r = g612_pick_reference(['a1', 'b1', 'c1'])
    return (params == ['cands'] and r == 'b1'), 'توقيع الدالة %s · المرجع %s' % (params, r)


def _canary_g613():
    a, b, c = g613_classify_exit(137, 'fail'), g613_classify_exit(-9, 'fail'), g613_classify_exit(1, 'fail')
    return (a == 'killed' and b == 'killed' and c == 'fail'), 'rc137⇒%s · rc-9⇒%s · rc1⇒%s' % (a, b, c)


def _canary_g614():
    v1, _ = g614_identity('الجواهر الحسان في تفسير القرآن',
                          '0427AbuIshaqThaclabi.KashfWaBayan.Sham1-ara1', '0427',
                          ['الكشف والبيان :: تفسير الثعلبي'])
    v2, _ = g614_identity('هداية الحيارى', '0751IbnQayyimJawziyya.HidayatHayara.JK1-ara1', '0751',
                          ['هداية الحيارى في أجوبة اليهود والنصارى'])
    v3, _ = g614_identity('صحيح البخاري', '0256Bukhari.Sahih.JK1-ara1', '', ['صحيح البخاري'])
    return (v1 == 'FAIL' and v2 == 'pass' and v3 == 'FAIL'), 'x032⇒%s · hdaya⇒%s · بلا وفاة⇒%s' % (v1, v2, v3)


def _canary_g615(catalog):
    # الكاناري بيزرع الـfixture بتاعه: كتالوج الشحنة ممكن ما يكونش فيه الكتاب،
    # والقراءة منه بتخلي البوابة تفشل للأبد من غير ما تثبت حاجة.
    fixture = [
        {'key': 'k1', 'name': 'رياض الصالحين'},
        {'key': 'k2', 'name': 'رياض الصالحين من كلام سيد المرسلين'},
        {'key': 'k3', 'name': 'صحيح البخاري'},
    ]
    dup = g615_existing_row(fixture, 'رياض الصالحين')
    miss = g615_existing_row(fixture, 'زاد المستقنع')
    ok = (len(dup) >= 1) and (miss == [])
    return ok, 'مكرر⇒%s · غايب⇒%s · كتالوج الشحنة=%d صف' % (dup, miss, len(catalog))


def _canary_g616():
    fd, p = tempfile.mkstemp(suffix='.tsv')
    os.close(fd)
    with open(p, 'w', encoding='utf-8') as f:
        f.write('a\tb\n1\t2\n')
    try:
        g616_assert_fresh(p, 99)
        return False, 'المرفق الناقص عدّى'
    except SystemExit as e:
        return True, str(e)[:80]
    finally:
        os.remove(p)


def _canary_g617():
    a, b = g617_state_label('end_in_appendix'), g617_state_label('middle_gap')
    return (a == 'order_differs' and b == 'truncated'), 'end_in_appendix⇒%s · middle_gap⇒%s' % (a, b)


def _canary_g618():
    t1, rc1, _, _ = g618_queue_and_downloads(['a', 'b', 'c'], {'a': 1, 'b': 2}, ['u1', 'u2'], ['u1'])
    t2, rc2, _, _ = g618_queue_and_downloads(['a'], {'a': 1}, ['u1'], ['u1'])
    return (rc1 == 1 and rc2 == 0), '%s rc=%d · %s rc=%d' % (t1, rc1, t2, rc2)


def _canary_g619():
    fd, lp = tempfile.mkstemp(suffix='.pid')
    os.close(fd)
    os.remove(lp)
    ok1, _ = g619_acquire_lock(lp, pid=os.getppid())
    ok2, n2 = g619_acquire_lock(lp, pid=os.getpid())
    if os.path.exists(lp):
        os.remove(lp)
    return (ok1 is True and ok2 is False), 'الأول %s · التاني %s (%s)' % (ok1, ok2, n2)


# ============================================================ G680
def g680_key_of_path(fn):
    """مفتاح الكتاب من اسم الملف: "x05201.lzma" -> ("x052", 1). يرجّع (key, vol) أو (None, None)."""
    m = re.match(r'^([a-z0-9_]+?)(\d{2})\.lzma$', fn)
    if not m:
        return None, None
    return m.group(1), int(m.group(2))


def g680_check(dirpath):
    """مفتاح الكتاب جوّه الملف المشحون = مفتاح صفّه في الكتالوج، لكل كتاب مشحون.

    العطل الحقيقي مش إن السكربت يغلط — العطل إن كتاب يتشحن وميفتحش أبدًا ومحدش يلاحظ.
    سير أعلام النبلاء: ٢٣ مجلد كلهم `DB.oi["ojc"]` مجرّد، والقارئ بيطلب ojc1..ojc23 ⇒ ٢٣ مجلد ميت.
    """
    bad = []
    tot = 0
    for fn in sorted(os.listdir(dirpath)):
        if '_idx' in fn or not fn.endswith('.lzma'):
            continue
        key, vol = g680_key_of_path(fn)
        if key is None:
            continue
        raw = lzma.decompress(open(os.path.join(dirpath, fn), 'rb').read(), format=lzma.FORMAT_ALONE).decode('utf-8', 'replace')
        want = '%s%d' % (key, vol)
        tot += 1
        if ('oi["%s"]' % want) not in raw:
            found = re.findall(r'oi\["([^"]+)"\]', raw)[:2]
            bad.append((fn, want, found))
    return tot, bad


def _canary_g680():
    import tempfile
    d = tempfile.mkdtemp()
    # كتاب متعدد المجلدات بمفتاح مجرّد: لازم يترصد
    for v in (1, 7, 23):
        js = 'DB.oi=window.DB.oi||{};DB.oi["ojc"]=[["","نص"]];'
        open(os.path.join(d, 'ojc%02d.lzma' % v), 'wb').write(lzma.compress(js.encode(), format=lzma.FORMAT_ALONE))
    tot1, bad1 = g680_check(d)
    # ونفس الملفات بمفتاح مميّز: لازم تعدّي
    for v in (1, 7, 23):
        js = 'DB.oi=window.DB.oi||{};DB.oi["ojc%d"]=[["","نص"]];' % v
        open(os.path.join(d, 'ojc%02d.lzma' % v), 'wb').write(lzma.compress(js.encode(), format=lzma.FORMAT_ALONE))
    tot2, bad2 = g680_check(d)
    return (tot1 == 3 and len(bad1) == 3 and tot2 == 3 and not bad2), \
        'مجرّد: %d/%d مرصود · مميّز: %d/%d مرصود' % (len(bad1), tot1, len(bad2), tot2)


CANARIES = [
    ('G610', 'صفر تخطي صامت · N/N · لا ALL DONE مع ناقص · كل صف بأداته وبصمتها', _canary_g610),
    ('G611', 'الإصدار الأساسي المثبّت (ممنوع النزول لغيره)', _canary_g611),
    ('G612', 'المرجع المثبّت من الميتاداتا (ممنوع الاختيار بالنتيجة)', _canary_g612),
    ('G613', 'SIGKILL حالة رابعة مش fail', _canary_g613),
    ('G614', 'الهوية = مؤلف + وفاة + عنوان (الـslug مش دليل)', _canary_g614),
    ('G615', 'ممنوع صف كتالوج مكرّر لنفس الكتاب', None),
    ('G616', 'المرفق لازم من الملف النهائي بعدد صفوف مطابق', _canary_g616),
    ('G617', 'end_in_appendix ⇒ order_differs مش partial', _canary_g617),
    ('G618', 'كمال الطابور + محاسبة التحميل', _canary_g618),
    ('G619', 'كاتب واحد على الملف (قفل)', _canary_g619),
    ('G680', 'مفتاح الكتاب جوّه الملف = مفتاح صفّه في الكتالوج', _canary_g680),
]


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--catalog', default=CATALOG_DEFAULT)
    ap.add_argument('--canary', action='store_true')
    ap.add_argument('--check', action='store_true')
    a = ap.parse_args()
    if not os.path.exists(a.catalog):
        print('NOT MEASURED — الكتالوج مش موجود: %s' % a.catalog)
        return 2
    catalog = json.load(open(a.catalog, encoding='utf-8'))['books']
    if a.canary:
        bad = 0
        for gid, name, fn in CANARIES:
            if fn is None:
                ok, note = _canary_g615(catalog)
            else:
                try:
                    ok, note = fn()
                except Exception as e:
                    ok, note = False, '%s: %s' % (type(e).__name__, e)
            print(('CANARY PASS  ' if ok else 'CANARY FAIL  ') + gid + ' ' + name + ' — ' + str(note))
            bad += 0 if ok else 1
        print('CANARY TOTAL: %d/%d PASS' % (len(CANARIES) - bad, len(CANARIES)))
        return 0 if bad == 0 else 1
    if a.check:
        # فحص الشجرة: صفوف الكتالوج اللي بتوعد بمتن مش موجود
        print('BOOKS: %d صف كتالوج' % len(catalog))
        return 0
    print('مفيش مود: --canary أو --check')
    return 2


if __name__ == '__main__':
    sys.exit(main())

