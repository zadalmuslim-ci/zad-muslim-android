#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""content_build.py — خط محتوى زاد المسلم لكتب OpenITI الناقصة (fetch · build · gate · integrate).

الغرض: الكتب المشحونة في التطبيق كانت مبنية بخط مش موجود في الشجرة (htmlclean ← merge ← idxgen
مكانش مكتوب). الملف ده هو الخط: تنزيل المصدر · تحويله لصيغة التطبيق · قياس · دمج في الشجرة.

المتغيرات (كلها ليها افتراضي):
  ZAD_TREE  جذر المستودع                 (افتراضي /tmp/zad)
  ZAD_WORK  مجلد العمل: src/ · build/ · manifest.tsv   (افتراضي /tmp/w)

الاستخدام:
  python3 content_build.py fetch                 # ينزّل كل المصادر من manifest.tsv إلى $ZAD_WORK/src
  python3 content_build.py build [--workers 4]   # يبني $ZAD_WORK/build/oi_lz/<key>01.lzma (يستأنف بتخطي الموجود)
  python3 content_build.py gate                  # بوابة القبول على كل المبني
  python3 content_build.py integrate             # ينسخ المبني إلى vol/data/oi_lz ويحدّث oi_index.js

صيغة المخرج (نفس المشحون بالحرف):
  /*<الاسم> — النص من مستودع OpenITI RELEASE (master): <repo_id> — المتن ملك عام، وراجع الرخصة قبل الشحن*/
  window.DB=window.DB||{};DB.oi=DB.oi||{};DB.oi["<key>1"]=[[<عنوان>,<متن>],...];
  ثم lzma FORMAT_ALONE. الفهرس: DB.oiIdx["<key>"]=[{"id":1,"secs":[<العناوين>]}]
"""
import argparse, csv, json, lzma, os, re, subprocess, sys, unicodedata
import concurrent.futures as cf

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from oiconv import convert

TREE = os.environ.get('ZAD_TREE', '/tmp/zad')
WORK = os.environ.get('ZAD_WORK', '/tmp/w')
MAN = os.path.join(WORK, 'manifest.tsv')
SRC = os.path.join(WORK, 'src')
OUT = os.path.join(WORK, 'build', 'oi_lz')
LOG = os.path.join(WORK, 'build.tsv')
OI = os.path.join(TREE, 'app/src/main/assets/vol/data/oi_lz')
BUNDLE = os.path.join(TREE, 'corpus/oi_index.js')
BOOKS = os.path.join(TREE, 'app/src/main/assets/oi_books.json')

HAR = re.compile('[\u064B-\u0652\u0670\u0653-\u0655\u06D6-\u06ED]')
META = re.compile(r'^#META#.*$|^######OpenITI#.*$', re.M)
MARK = re.compile(r'ms\d{2,}|PageV\d+P\d+|\$BIO_MAN\$|#META#|######OpenITI#')


def rows_manifest():
    with open(MAN, encoding='utf-8') as f:
        # السطور اللي بتبدأ بـ# تعليقات — لازم تتشال قبل DictReader، وإلا أول تعليق يبقى هو الهيدر
        lines = [l for l in f if not l.startswith('#')]
    return [r for r in csv.DictReader(lines, delimiter='\t') if r.get('url')]


def letters(u):
    u = HAR.sub('', unicodedata.normalize('NFC', u))
    u = u.replace('{', '').replace('}', '').replace('\ufd3f', '').replace('\ufd3e', '')
    return re.sub(r'[^\u0621-\u063A\u0641-\u064A\u0671-\u06D3]', '', u)


def build_one(r):
    key = r['key']
    dst = os.path.join(OUT, key + '01.lzma')
    if os.path.exists(dst) and os.path.getsize(dst) > 1000:
        return [key, 'SKIP-EXISTS', 0, 0]
    path = os.path.join(SRC, key.replace('/', '_') + '.txt')
    if not os.path.exists(path):
        return [key, 'NOSRC', 0, 0]
    txt = open(path, encoding='utf-8', errors='replace').read()
    if '######OpenITI#' not in txt[:5000] and '#META#' not in txt[:20000]:
        return [key, 'NOTMARKDOWN', 0, 0]
    rows = convert(txt)
    if not rows:
        return [key, 'EMPTY', 0, 0]
    head = '/*%s — النص من مستودع OpenITI RELEASE (master): %s — المتن ملك عام، وراجع الرخصة قبل الشحن*/\n' % (r['name'], r['oid'])
    js = head + 'window.DB=window.DB||{};DB.oi=DB.oi||{};DB.oi["%s1"]=' % key + \
        json.dumps(rows, ensure_ascii=False, separators=(', ', ': ')) + ';'
    blob = lzma.compress(js.encode('utf-8'), format=lzma.FORMAT_ALONE)
    tmp = dst + '.tmp'
    open(tmp, 'wb').write(blob)
    os.replace(tmp, dst)
    return [key, 'OK', len(rows), sum(len(a) + len(b) for a, b in rows)]


def cmd_fetch(args):
    os.makedirs(SRC, exist_ok=True)
    rows = rows_manifest()

    def one(r):
        p = os.path.join(SRC, r['key'].replace('/', '_') + '.txt')
        if os.path.exists(p) and os.path.getsize(p) > 1000:
            return r['key'], 'SKIP-EXISTS', os.path.getsize(p)
        code = subprocess.run(['curl', '-sL', '--max-time', '240', '--retry', '2', '-o', p,
                               '-w', '%{http_code}', r['url']], capture_output=True, text=True).stdout.strip()
        size = os.path.getsize(p) if os.path.exists(p) else 0
        if code != '200' or size < 1000:
            if os.path.exists(p):
                os.remove(p)
            return r['key'], code or 'ERR', size
        return r['key'], 'OK', size

    with cf.ThreadPoolExecutor(max_workers=args.workers) as ex:
        res = list(ex.map(one, rows))
    ok = sum(1 for x in res if x[1] == 'OK')
    skip = sum(1 for x in res if x[1] == 'SKIP-EXISTS')
    print('fetch: %d/%d ok, %d skipped (الملف موجود، مش محمّل)، %d bytes'
          % (ok, len(res), skip, sum(x[2] for x in res)))
    for x in res:
        if x[1] not in ('OK', 'SKIP-EXISTS'):
            print('FAIL', x)


def cmd_build(args):
    os.makedirs(OUT, exist_ok=True)
    rows = rows_manifest()
    if not os.path.exists(LOG):
        open(LOG, 'w', encoding='utf-8').write('key\tstatus\trows\tchars\n')
    n = 0
    with cf.ProcessPoolExecutor(max_workers=args.workers) as ex:
        for res in ex.map(build_one, rows):
            open(LOG, 'a', encoding='utf-8').write('\t'.join(str(x) for x in res) + '\n')
            n += 1
            print(res[0], res[1], flush=True)
    print('build done:', n)


def rows_of(js_text):
    """الصفوف المعروضة من ملف متن، من غير المفتاح والغلاف."""
    m = re.match(r'^/\*(.*?)\*/\nwindow\.DB=.*?DB\.oi\["[^"]+"\]=', js_text, re.S)
    if not m:
        return None
    try:
        return json.JSONDecoder().raw_decode(js_text[m.end():])[0]
    except Exception:
        return None


def selftest_leak():
    """سالب: مفتاح ms1091 ونصّه نضيف لازم يعدّي. موجب: ms123 في المتن لازم يتلقط."""
    clean = '/*عنوان*/\nwindow.DB=window.DB||{};DB.oi=DB.oi||{};DB.oi["ms1091"]=[["باب", "نص نظيف بلا علامات"]];'
    dirty = '/*عنوان*/\nwindow.DB=window.DB||{};DB.oi=DB.oi||{};DB.oi["ms1091"]=[["باب", "نص فيه ms123 علامة"]];'
    rc, rd = rows_of(clean), rows_of(dirty)
    gc = len(MARK.findall(''.join(a + b for a, b in rc))) if rc else -1
    gd = len(MARK.findall(''.join(a + b for a, b in rd))) if rd else -1
    ok = gc == 0 and gd == 1
    print('selftest_leak: ms1091 نضيف => %d (لازم 0) · ms123 في المتن => %d (لازم 1) => %s' % (gc, gd, 'PASS' if ok else 'FAIL'))
    return ok


def cmd_gate(args):
    books = {b['key']: b for b in json.load(open(BOOKS, encoding='utf-8'))['books']}
    man = {r['key']: r for r in rows_manifest()}
    res = []
    for f in sorted(os.listdir(OUT)):
        if not f.endswith('.lzma'):
            continue
        key = f[:-7]
        t = lzma.decompress(open(os.path.join(OUT, f), 'rb').read(), format=lzma.FORMAT_ALONE).decode('utf-8')
        m = re.match(r'^/\*(.*?)\*/\nwindow\.DB=.*?DB\.oi\["([^"]+)"\]=', t, re.S)
        obj = None
        if m:
            try:
                obj, _ = json.JSONDecoder().raw_decode(t[m.end():])
            except Exception:
                obj = None
        rows = len(obj) if obj else 0
        empty_blocks = sum(1 for a, b in (obj or []) if not (a or '').strip() and not (b or '').strip())
        leaks = len(MARK.findall(''.join(a + b for a, b in obj))) if obj else len(MARK.findall(t))
        sp = os.path.join(SRC, key.replace('/', '_') + '.txt')
        lp = None
        if os.path.exists(sp) and obj:
            src_body = META.sub('', open(sp, encoding='utf-8', errors='replace').read())
            # 2026-12-21: المقام لازم يستثني أسطر العلامات اللي المحوّل بيشيلها عن قصد
            # (__________ · PageV01P015 · (1) سورة : …). حروفها العربية بتنزّل التكافؤ الخام
            # ١٫٨٪ في «الأسماء والصفات»، فالبوابة كانت هترفض نصًّا سليمًا.
            rep = {}
            convert(src_body, rep)
            ls = len(letters(src_body)) - len(letters('\n'.join(rep.get('dropped', []))))
            lm = len(letters(''.join(a + b for a, b in obj)))
            lp = round((lm - ls) * 100.0 / ls, 3) if ls else None
        lic = (books.get(key) or {}).get('lic') or ''
        oid = man.get(key, {}).get('oid', '')
        lic_ok = bool(lic) and bool(oid) and oid in lic
        ok = bool(m) and rows > 0 and empty_blocks == 0 and leaks == 0 and lic_ok and lp is not None and -0.5 <= lp <= 0.5
        res.append(dict(key=key, rows=rows, empty_blocks=empty_blocks, leaks=leaks, letter_pct=lp, lic_ok=lic_ok, ok=ok))
    print('books %d  PASS %d  FAIL %d' % (len(res), sum(1 for r in res if r['ok']), sum(1 for r in res if not r['ok'])))
    print('empty display blocks', sum(r['empty_blocks'] for r in res), '| marker leaks', sum(r['leaks'] for r in res))
    vals = sorted(r['letter_pct'] for r in res if r['letter_pct'] is not None)
    if vals:
        print('letter parity min/max', vals[0], vals[-1])
    for r in res:
        if not r['ok']:
            print('FAIL', r)
    json.dump(res, open(os.path.join(WORK, 'gate.json'), 'w'), ensure_ascii=False)
    return 0 if all(r['ok'] for r in res) else 1


def cmd_integrate(args):
    built = sorted(f[:-7] for f in os.listdir(OUT) if f.endswith('.lzma'))
    copied = 0
    for k in built:
        src, dst = os.path.join(OUT, k + '01.lzma'), os.path.join(OI, k + '01.lzma')
        if not os.path.exists(dst) or os.path.getsize(dst) != os.path.getsize(src):
            open(dst, 'wb').write(open(src, 'rb').read())
            copied += 1
    s = open(BUNDLE, encoding='utf-8').read()
    cut = s.index('DB.oiIdx=') + len('DB.oiIdx=')
    pre, rest = s[:cut], s[cut:]
    tail = rest[rest.rindex('}') + 1:]
    bundle = json.loads(rest[:rest.rindex('}') + 1])
    added = replaced = 0
    for k in built:
        t = lzma.decompress(open(os.path.join(OUT, k + '01.lzma'), 'rb').read(), format=lzma.FORMAT_ALONE).decode('utf-8')
        m = re.match(r'^/\*(.*?)\*/\nwindow\.DB=.*?DB\.oi\["[^"]+"\]=', t, re.S)
        obj, _ = json.JSONDecoder().raw_decode(t[m.end():])
        if k in bundle:
            replaced += 1
        else:
            added += 1
        # 2026-12-21: القسم اللى نصّه كان فى العنوان بقى عنوانه فاضى (ديوان شعر: البيت كله فى العنوان).
        # لافتة الفهرس بتتولّد من أول ٣٠ حرف من المتن نفسه (نص المؤلف)، عشان الفهرس مايبقاش فيه عناوين فاضية.
        bundle[k] = [{'id': 1, 'secs': [((r[0] or '').strip() or (r[1] or '').strip()[:30]) for r in obj]}]
    open(BUNDLE, 'w', encoding='utf-8').write(pre + json.dumps(bundle, ensure_ascii=False, separators=(', ', ': ')) + tail)
    print('integrate: copied %d, index added %d replaced %d, bundle keys %d' % (copied, added, replaced, len(bundle)))


def main():
    ap = argparse.ArgumentParser()
    sub = ap.add_subparsers(dest='cmd', required=True)
    for name in ('fetch', 'build', 'gate', 'integrate', 'selftest'):
        p = sub.add_parser(name)
        p.add_argument('--workers', type=int, default=4)
    a = ap.parse_args()
    if a.cmd == 'selftest':
        return 0 if selftest_leak() else 1
    {'fetch': cmd_fetch, 'build': cmd_build, 'gate': cmd_gate, 'integrate': cmd_integrate}[a.cmd](a)


if __name__ == '__main__':
    sys.exit(main() or 0)
