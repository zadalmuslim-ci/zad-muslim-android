#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""build_pack.py — أمر واحد: قائمة مفاتيح + مسار المصدر ⇒ باك ZPK1 + بصمة. بلا خطوات يدوية.

ليه الملف ده
------------
كان في الشجرة كاتب واحد (`zpk_write.py`) لكن مفيش أمر واحد يبني **مجموعة كتب** منه: البناء الكامل كان
بيمر على `oi/build_all.py` (مش موصول) و`zpk_build.py` (shim)، ومحدش فيهم بياخد قائمة مفاتيح ويطلّع
باك + بصمة. النتيجة: كل تحديث محتوى = خطوات يدوية، والبصمة بتتكتب بالإيد.

الأداة دي بتعمل حاجة واحدة: تقرا قائمة المفاتيح، تحوّل كل مفتاح لملفاته، تتحقق إن **كل** مفتاح لقى ملفاته،
وتسلّم القائمة للكاتب الوحيد (`zpk_write.py`) كمانيفست — فمافيش نسخة تانية من منطق الكتابة.

الحتمية
-------
نفس (قائمة المفاتيح + محتوى المصدر + chunkSize + preset + إصدار liblzma) ⇒ نفس sha256 بالحرف.
مفيش طابع زمني ولا مسار مؤقت ولا عشوائية في المسار ده (v2). الأداة بتطبع إصدار liblzma مع كل بناء،
و`--repro` بيبني مرتين ويقارن بنفسه. التست: `tools/test_build_pack.py`.

الاستخدام
---------
  build_pack.py --keys KEYS.txt --src DIR --out PACK [--manifest-out M] [--pin-out F]
                [--under data/] [--group NAME] [--exclude-group NAME] [--forbid-prefix had_]
                [--expect-entries N] [--expect-bytes N] [--expect-sha256 H]
                [--chunk-size 2097152] [--preset 6] [--verify] [--repro] [--json] [--dry-run]

ملف المفاتيح (UTF-8، سطر لكل مفتاح، `#` تعليق، سطور فاضية بتتخطى):
  - مفتاح كتاب: `had_bukhari` أو `z144` ⇒ بيتحوّل لكل ملفاته:
      * `<key>.js` و `<key>__p*.js`   (كتب مشحونة أجزاءً)
      * `<key><NN>.lzma`              (مجلدات OpenITI: مفتاح + رقم مجلد من خانتين)
      * `<key>_idx.lzma`              (فهرس الكتاب، لو موجود)
      * `<key>/…`                     (كتاب مشحون كمجلد)
  - مسار نسبي صريح: `data/had_bukhari.js` أو `HADITH_LICENSE.txt` ⇒ المدخل ده بالظبط.
  - مجموعة: سطر `[hadith]` أو `[oi]` بيفتح مجموعة، وكل المفاتيح بعده لحد السطر اللي بعده فيها.
    `--exclude-group hadith` بيشيل المجموعة كلها، و`--group oi` بيقصر عليها. اسم مجموعة مش موجود = فشل.

صفر فقدان
---------
أي مفتاح مالوش ولا ملف واحد ⇒ **فشل بصوت عالي** (كود خروج 2) وقائمة المفاتيح الناقصة، والباك مش بيتكتب
خالص (البناء بيحصل في ملف مؤقت وبعدين بيتنقل). مفيش «تخطي بصمت» ومفيش باك ناقص.

صفر «غير مقيس»
--------------
كل مدخل بيتقاس من بايتاته (أقسام). أي ملف شكلُه مش معروف ⇒ **فشل** (كود خروج 4) ومطبوع بالمفتاح بتاعه،
لأن رقم أقسام مجهول في تقرير التسليم أسوأ من بناء واقف. `--allow-unmeasured` للاستثناء الواعي فقط.

المخرج (على الشاشة، و`--json` للـCI):
  أعمال · مداخل · مجلدات · ملفات فهرس · أقسام · بايت · sha256 · مانيفست sha256 · غير مقيس · chunk/preset/lzma
أكواد الخروج: 0 تمام · 2 مفتاح ناقص · 3 اسم في أكتر من مسار · 4 ملف غير مقيس · 5 مجموعة مش موجودة · 6 الكاتب فشل · 7 مفتاح ممنوع · 8 مش مطابق للمتوقع · 9 ملف في الشجرة بلا مدخل.
"""
import argparse, ctypes, ctypes.util, hashlib, json, lzma, os, re, subprocess, sys, tempfile

HERE = os.path.dirname(os.path.abspath(__file__))
WRITER = os.path.join(HERE, 'zpk_write.py')

def liblzma_version():
    """إصدار liblzma — بصمة الحزمة بتعتمد عليه، فالحراسة لازم تعرف البيئة."""
    try:
        lib = ctypes.CDLL(ctypes.util.find_library('lzma') or 'liblzma.so.5')
        lib.lzma_version_string.restype = ctypes.c_char_p
        return lib.lzma_version_string().decode()
    except Exception:
        return 'unknown'


def env_line(chunk, preset):
    return 'liblzma=%s chunk=%d preset=%d' % (liblzma_version(), chunk, preset)


def read_env(path):
    try:
        return open(path, encoding='utf-8').read().strip()
    except Exception:
        return ''


VOL_LZMA = re.compile(r'^(?P<key>.+?)(?P<id>\d{2})\.lzma$')
AUX_EXT = ('.txt', '.tsv', '.json', '.md', '.csv')


# ---------------------------------------------------------------- قائمة المفاتيح
def read_keys(path):
    """[(مفتاح, رقم السطر, المجموعة)] — تكرار المفتاح بيتحسب مرة، والترتيب محفوظ."""
    out, seen = [], set()
    group = ''
    with open(path, encoding='utf-8') as f:
        for i, line in enumerate(f, 1):
            s = line.strip()
            if not s or s.startswith('#'):
                continue
            if s.startswith('[') and s.endswith(']'):
                group = s[1:-1].strip()
                continue
            if s in seen:
                continue
            seen.add(s)
            out.append((s, i, group))
    return out


# ---------------------------------------------------------------- تحويل المفتاح لملفات
def index_source(src):
    """كل الملفات تحت المصدر: basename → [مسارات نسبية] (مرة واحدة، عشان الألف مفتاح ما يمشوش الشجرة)."""
    by_base = {}
    for root, dirs, files in os.walk(src):
        dirs.sort()
        for name in sorted(files):
            rel = os.path.relpath(os.path.join(root, name), src).replace(os.sep, '/')
            by_base.setdefault(name, []).append(rel)
    return by_base


def catalog_files(src):
    """key -> مسارات حقل `files` من الكتالوج (١٧ مفتاحًا معلنًا).

    2026-12-14: `resolve` كانت بتشتق الملفات من اسم المفتاح بس، والكتالوج بيعلن `files`
    لمفاتيح نصها في ملف مش باسمها: mkht → data/tafsir_mokhtasar.js، mysr → data/tafsir_muyassar.js،
    hisn → data/hisn106.js. النتيجة كانت ١٤ مفتاحًا «مالهاش ملف» و`data/hisn106.js` مش بيتشحن.
    """
    cat = os.path.join(src, 'oi_books.json')
    if not os.path.isfile(cat):
        return {}
    try:
        books = json.load(open(cat, encoding='utf-8')).get('books') or []
    except Exception:
        return {}
    return {b['key']: [f for f in (b.get('files') or []) if isinstance(f, str) and f]
            for b in books if b.get('key') and b.get('files')}


def _strip_vol(p):
    """`vol/data/x.js` و`data/x.js` نفس الملف — البادئة تتطبّع في مكان واحد."""
    return p[4:] if p.startswith('vol/') else p


def tree_files(key, by_base):
    """ملفات `<key><NN>.lzma` و`<key>_idx.lzma` من الشجرة — بغض النظر عن الكتالوج.

    2026-12-21 (عطل مقيس): `taht` و`tqrb` في الكتالوج بيشاوروا على ملفات كتاب تاني
    (`vol/data/dp/rijal_tahdhib_1.js`)، وفرع الكتالوج كان بيرجّعهم **وخلاص**، فمجلدات
    `taht01.lzma`/`tqrb01.lzma` بقت «يتيمة» والحزمة رفضت تتبني. الشجرة هي الحكم على
    اللي موجود، والكتالوج بيضيف — مش بيستبدل.
    """
    out = []
    for name in sorted(by_base):
        if name == key + '_idx.lzma':
            out.extend(by_base[name])
            continue
        m = VOL_LZMA.match(name)
        if m and m.group('key') == key:
            out.extend(by_base[name])
    return out


def resolve(key, src, by_base, files_map=None):
    """(مسارات نسبية, نوع) — نوع: exact | book | missing.

    2026-12-14: الكتالوج **أولًا**، وبعدين منطق الاسم زي ما هو. فرع الكتالوج مايرجّعش
    `missing` — بينزل على الاسم، لأن مفتاح مش معلن في `files` مش معناه إنه غايب.
    """
    if files_map and key in files_map:
        got = []
        for p in files_map[key]:
            q = _strip_vol(p)
            for cand in (q, 'vol/' + q):
                if os.path.isfile(os.path.join(src, cand)):
                    got.append(cand)
                    break
            else:
                base = q.rsplit('/', 1)[-1]
                for name in sorted(by_base):
                    if name == base or name.startswith(base[:-3] + '__p' if base.endswith('.js') else base):
                        got.extend(by_base[name])
        got = sorted(set(got) | set(tree_files(key, by_base)))
        if got:
            return got, 'exact'
        # fall through — مفيش رجوع بـmissing من هنا

    # مسار صريح
    if '/' in key or key in by_base or os.path.isfile(os.path.join(src, key)):
        if os.path.isfile(os.path.join(src, key)):
            return [key], 'exact'
        if key in by_base and '/' not in key:
            return list(by_base[key]), 'exact'
        return [], 'missing'

    hits = []
    for name in sorted(by_base):
        rels = by_base[name]
        if name == key + '.js' or (name.startswith(key + '__p') and name.endswith('.js')):
            hits.extend(rels)
        else:
            m = VOL_LZMA.match(name)
            if m and m.group('key') == key:
                hits.append((m.group('id'), rels[0]))
            elif name == key + '_idx.lzma':
                hits.extend(rels)
    if not hits:
        pref = key + '/'
        for name in sorted(by_base):
            for r in by_base[name]:
                if r.startswith(pref):
                    hits.append(r)
    vols = sorted([h for h in hits if isinstance(h, tuple)])
    rest = sorted([h for h in hits if not isinstance(h, tuple)])
    out = [r for _id, r in vols] + rest
    return out, ('book' if out else 'missing')


# ---------------------------------------------------------------- عدّ الأقسام من البايتات
def balanced_array(txt, start):
    """ياخد `[` عند start ويرجّع النص لحد القوس المقفول — مع تخطي النصوص والهروب.

    ليه مش `rfind(';')`: بعض الكتب فيها `;` **جوه نص** (مقيس: bagh01 · icro01 · olm01 · x10401)، فالقطع
    عند آخر `;` بيقصّ المصفوفة في نصها ويرمي «Unterminated string». المطابقة بالمستوى بتقرا الكتاب كامل.
    """
    depth = 0
    ins = False
    esc = False
    for i in range(start, len(txt)):
        c = txt[i]
        if ins:
            if esc:
                esc = False
            elif c == '\\':
                esc = True
            elif c == '"':
                ins = False
        else:
            if c == '"':
                ins = True
            elif c == '[':
                depth += 1
            elif c == ']':
                depth -= 1
                if depth == 0:
                    return txt[start:i + 1]
    return None


def sections_oi_volume(path):
    """مجلد OpenITI: `DB.oi["<key>"]=[[عنوان,نص],…]` بعد فك LZMA ⇒ عدد الأقسام."""
    raw = lzma.decompress(open(path, 'rb').read(), format=lzma.FORMAT_ALONE)
    txt = raw.decode('utf-8', 'replace')
    m = re.search(r'DB\.oi\s*\[[^\]]*\]\s*=\s*(\[)', txt)
    if not m:
        return None
    body = balanced_array(txt, m.start(1))
    if body is None:
        return None
    try:
        arr = json.loads(body)
    except Exception:
        return None
    return len(arr) if isinstance(arr, list) else None


def sections_hadith(path):
    """كتاب حديث: `window.HAD_X={…}` ⇒ (أقسام = أبواب, كُتب = kits)."""
    txt = open(path, encoding='utf-8').read()
    m = re.search(r'window\.HAD_\w+\s*=\s*(\{.*)', txt, re.S)
    if not m:
        return None, None
    s = m.group(1)
    k = s.rfind(';')
    if k >= 0:
        s = s[:k]
    try:
        obj = json.loads(s)
    except Exception:
        return None, None
    babs = obj.get('babs')
    kits = obj.get('kits')
    return (len(babs) if isinstance(babs, list) else None,
            len(kits) if isinstance(kits, list) else None)


def _js_payload(txt):
    """يرجّع (الاسم, الكائن) من `DB.<name>=…;` أو `window.<NAME>=…;` — بأول قوس متوازن."""
    m = re.search(r'(?:DB|window)\.([A-Za-z_][A-Za-z0-9_]*)\s*=\s*([\[{])', txt)
    if not m:
        return None, None
    start = m.start(2)
    depth = 0
    ins = False
    esc = False
    for i in range(start, len(txt)):
        c = txt[i]
        if ins:
            if esc:
                esc = False
            elif c == '\\':
                esc = True
            elif c == '"':
                ins = False
        else:
            if c == '"':
                ins = True
            elif c in '[{':
                depth += 1
            elif c in ']}':
                depth -= 1
                if depth == 0:
                    try:
                        return m.group(1), json.loads(txt[start:i + 1])
                    except Exception:
                        return m.group(1), None
    return m.group(1), None


def sections_js(path):
    """ملف `.js` عادي: `DB.asbab=[{"t","x"},…]` أو `DB.tafsir={\"1:1\":\"…\"}` ⇒ عدد الأقسام."""
    txt = open(path, encoding='utf-8', errors='replace').read()
    name, obj = _js_payload(txt)
    if obj is None:
        return None
    if isinstance(obj, list):
        return len(obj)
    if isinstance(obj, dict):
        return len(obj)
    return None


def measure(src, rel):
    """(أقسام, كُتب, نوع) — أقسام None يعني غير مقيس. النوع: volume | index | book | aux | unknown."""
    name = rel.rsplit('/', 1)[-1]
    p = os.path.join(src, rel)
    if name.endswith('_idx.lzma'):
        return None, None, 'index'
    if name.endswith('.lzma'):
        return sections_oi_volume(p), None, 'volume'
    if name.endswith('.js') and name.startswith('had_'):
        s, k = sections_hadith(p)
        return s, k, 'book'
    if name.endswith('.js'):
        return sections_js(p), None, 'asset'
    if name.endswith(AUX_EXT):
        return None, None, 'aux'
    return None, None, 'unknown'


# ---------------------------------------------------------------- البناء
def main():
    ap = argparse.ArgumentParser(description='بناء باك ZPK1 من قائمة مفاتيح — أمر واحد، حتمي.')
    ap.add_argument('--keys', default='', help='ملف المفاتيح (سطر لكل مفتاح، # تعليق، [مجموعة])')
    ap.add_argument('--src', required=True, help='جذر المصدر (مسارات المداخل نسبية له)')
    ap.add_argument('--out', default='', help='ملف الباك الناتج')
    ap.add_argument('--manifest-out', default='', help='مانيفست ZPKMANIFEST2 الناتج')
    ap.add_argument('--pin-out', default='', help='جدول البصمات (اسم<TAB>بايت<TAB>sha256) — السطر بيتحدّث مش يتكرر')
    ap.add_argument('--catalog', default='',
                    help='oi_books.json used to group keys (default: next to --src)')
    ap.add_argument('--keys-from-tree', metavar='OUT',
                    help='يولّد ملف مفاتيح من الشجرة (كل <key><NN>.lzma) ويكتبه في OUT')
    ap.add_argument('--cover-all', action='store_true', default=True,
                    help='(الافتراضي) افشل لو فيه ملف .lzma في المصدر مالوش مدخل في الحزمة')
    ap.add_argument('--no-cover-all', dest='cover_all', action='store_false',
                    help='اقبل بناء ناقص التغطية — بيتسجل في اللوج كتحذير صريح')
    ap.add_argument('--under', action='append', default=[],
                    help='اقصر الحل على المسارات اللي تبدأ بالبادئة دي (مثال: data/). يتكرر.')
    ap.add_argument('--group', action='append', default=[], help='اقصر على المجموعات دي (يتكرر)')
    ap.add_argument('--exclude-group', action='append', default=[], help='استبعد المجموعات دي (يتكرر)')
    ap.add_argument('--chunk-size', type=int, default=2 << 20)
    ap.add_argument('--preset', type=int, default=6)
    ap.add_argument('--verify', action='store_true', help='round-trip على الباك الناتج')
    ap.add_argument('--repro', action='store_true', help='ابني مرتين وقارن البايتات')
    ap.add_argument('--forbid-prefix', action='append', default=[],
                    help='افشل لو أي مفتاح بيبدأ بالبادئة دي (مثال: had_ عشان الحديث مش في حزمة المحتوى)')
    ap.add_argument('--allow-orphans', action='store_true',
                    help='الملفات اللي في الشجرة ومش في الحزمة تتسجل بالاسم والبناء يكمّل')
    ap.add_argument('--allow-unmeasured', action='store_true',
                    help='اقبل ملفات غير مقيسة (الافتراضي: فشل)')
    ap.add_argument('--json', action='store_true', help='ملخص للـCI بصيغة JSON')
    ap.add_argument('--dry-run', action='store_true', help='حلّل المفاتيح واطبع الأرقام بلا كتابة باك')
    ap.add_argument('--explain', action='store_true', help='اطبع كل مفتاح وكام ملف اتفتح منه (شكل المفتاح)')
    ap.add_argument('--expect-entries', type=int, default=0, help='افشل لو عدد المداخل مش الرقم ده')
    ap.add_argument('--expect-manifest', default='',
                    help='افشل لو بصمة المانيفست مش دي — حراسة المحتوى، مستقلة عن إصدار liblzma')
    ap.add_argument('--expect-bytes', type=int, default=0,
                    help='افشل لو حجم الباك مش الرقم ده (بيتقارن لما البيئة تطابق)')
    ap.add_argument('--expect-sha256', default='', help='افشل لو بصمة الباك مش دي (محتوى مختلف)')
    ap.add_argument('--expect-env', default='',
                    help='ملف بيئة البصمة المتوقعة (liblzma/chunk/preset). بيئة مختلفة ⇒ SKIP بسبب مكتوب')
    ap.add_argument('--write-env', default='', help='اكتب بيئة البناء الحالية في الملف ده')
    a = ap.parse_args()

    if a.keys_from_tree:
        tree_keys = {}
        for root, dirs, files in os.walk(a.src):
            dirs.sort()
            for name in sorted(files):
                if not name.endswith('.lzma') or name.endswith('_idx.lzma'):
                    continue
                rel = os.path.relpath(os.path.join(root, name), a.src).replace(os.sep, '/')
                if a.under and not rel.startswith(tuple(a.under)):
                    continue
                m = VOL_LZMA.match(name)
                if not m:
                    continue
                tree_keys.setdefault(m.group('key'), 0)
                tree_keys[m.group('key')] += 1
        # 2026-12-13: the file must carry `[group]` lines too. Without them --group/--exclude-group
        # cannot select anything and MANIFEST_ALL stops on the missing-keys report. The group is the
        # catalog category (`cat`); keys that are not in the catalog go to a visible `uncatalogued`
        # group instead of being dropped.
        cat_path = a.catalog or os.path.normpath(os.path.join(a.src, '..', 'oi_books.json'))
        key_cat, cat_order = {}, []
        if os.path.isfile(cat_path):
            cat = json.load(open(cat_path, encoding='utf-8'))
            cat_order = list((cat.get('cats') or {}).keys())
            for row in cat.get('books') or []:
                if row.get('key') and row.get('cat'):
                    key_cat[row['key']] = row['cat']
        grouped = {}
        for k in sorted(tree_keys):
            grouped.setdefault(key_cat.get(k, 'uncatalogued'), []).append(k)
        order = [c for c in cat_order if c in grouped] + sorted(c for c in grouped if c not in cat_order)
        with open(a.keys_from_tree, 'w', encoding='utf-8') as f:
            f.write('# keys generated from the tree %s - %d keys in %d groups. Never hand-written.\n'
                    % (a.src, len(tree_keys), len(order)))
            for g in order:
                f.write('[%s]\n' % g)
                for k in grouped[g]:
                    f.write('%s\n' % k)
        print('== keys from tree: %d keys in %d groups => %s'
              % (len(tree_keys), len(order), a.keys_from_tree))
        for g in order:
            head = ' '.join(grouped[g][:6]) + (' ...' if len(grouped[g]) > 6 else '')
            print('  [%s] %d keys: %s' % (g, len(grouped[g]), head))
        return 0

    if not os.path.isdir(a.src):
        sys.exit('build_pack.py: المصدر مش مجلد: %s' % a.src)
    if not a.keys:
        sys.exit('build_pack.py: لازم --keys (أو --keys-from-tree لتوليده من الشجرة)')
    if not a.out:
        sys.exit('build_pack.py: لازم --out')
    keys = read_keys(a.keys)
    if not keys:
        sys.exit('build_pack.py: ملف المفاتيح فاضي: %s' % a.keys)

    # مفتاح ممنوع في القائمة = فشل (الحديث في assets/data، مش في حزمة المحتوى)
    for pre in a.forbid_prefix:
        bad = [(k, l) for k, l, _g in keys if k.startswith(pre)]
        if bad:
            sys.stderr.write('build_pack.py: %d مفتاح ممنوع في القائمة (بادئة «%s»):\n'
                             % (len(bad), pre))
            for k, l in bad[:20]:
                sys.stderr.write('  سطر %d: %s\n' % (l, k))
            sys.exit(7)

    # المجموعات: استبعاد مجموعة كاملة (مثال: الحديث في assets/data مش في حزمة المحتوى)
    groups = sorted({g for _k, _l, g in keys})
    for g in a.exclude_group + a.group:
        if g not in groups:
            sys.stderr.write('build_pack.py: المجموعة «%s» مش موجودة في %s — المجموعات: %s\n'
                             % (g, a.keys, ' · '.join(groups) or '(بلا)'))
            sys.exit(5)
    if a.group:
        keys = [t for t in keys if t[2] in a.group]
    if a.exclude_group:
        keys = [t for t in keys if t[2] not in a.exclude_group]
    if not keys:
        sys.exit('build_pack.py: بعد الاستبعاد مفيش ولا مفتاح — مفيش حزمة فاضية')

    files_map = catalog_files(a.src)
    by_base = index_source(a.src)
    if a.under:
        pref = tuple(a.under)
        by_base = {n: [r for r in rels if r.startswith(pref)] for n, rels in by_base.items()}
        by_base = {n: rels for n, rels in by_base.items() if rels}

    entries, missing, claimed, key_kind = [], [], {}, {}
    for key, line, _g in keys:
        rels, kind = resolve(key, a.src, by_base, files_map)
        if kind == 'missing' or not rels:
            missing.append((key, line))
            continue
        key_kind[key] = kind
        for r in rels:
            if r in claimed:
                continue
            claimed[r] = key
            entries.append(r)

    # 2026-12-21: `*_idx.lzma` فهرس كتابه، مش كتاب مستقل — بيدخل الحزمة دايماً حتى لو مفتاحه
    # مش منفصل في الشجرة (زي `bk_idx.lzma` والكتاب مفتاحه `bk110`). من غير كده كل فهرس كان
    # بيتحسب «ملف غير معروف» ويوقف البناء.
    for _name in sorted(by_base):
        if not _name.endswith('_idx.lzma'):
            continue
        for _r in by_base[_name]:
            if _r in claimed:
                continue
            claimed[_r] = 'idx'
            entries.append(_r)

    # نفس الاسم في مكانين = خطر تكرار صامت (المستودع فيه data/oi_lz و vol/data/oi_lz بمحتوى مختلف):
    # مش بنختار بالنيابة — بنفشل ونطلب --under.
    by_name = {}
    for r in entries:
        by_name.setdefault(r.rsplit('/', 1)[-1], []).append(r)
    dup = {n: rs for n, rs in by_name.items() if len(rs) > 1}
    if dup:
        sys.stderr.write('build_pack.py: %d اسم موجود في أكتر من مسار — مش هختار بالنيابة:\n' % len(dup))
        for n, rs in sorted(dup.items())[:10]:
            sys.stderr.write('  %s: %s\n' % (n, ' · '.join(rs)))
        sys.stderr.write('  حدّد الشجرة بـ --under data/ (أو المسار الصح) وأعد التشغيل.\n')
        sys.exit(3)

    # صفر فقدان: أي مفتاح بلا ملفات = فشل، والباك ما يتكتبش
    if missing:
        sys.stderr.write('build_pack.py: %d مفتاح من %d مالهاش أي ملف — الحزمة مش هتتبني:\n'
                         % (len(missing), len(keys)))
        for key, line in missing:
            sys.stderr.write('  سطر %d: %s  (مفيش %s.js ولا %s__p*.js ولا %s<NN>.lzma ولا %s/)\n'
                             % (line, key, key, key, key, key))
        sys.exit(2)

    if a.explain:
        print('== explain (شكل المفتاح ⇒ ملفاته)')
        for key, line, g in keys:
            mine = [r for r in entries if claimed.get(r) == key]
            print('  %-24s %3d ملف  %s' % (key, len(mine), mine[0] if mine else '—'))
        print()

    # بوابة التغطية: كل ملف .lzma في المصدر لازم يكون له مدخل
    if not a.cover_all:
        print('  تحذير مسجّل: --no-cover-all — التغطية مش متحققة، الحزمة ممكن تكون ناقصة كتب.')
    if a.cover_all:
        allf = set()
        for root, dirs, files in os.walk(a.src):
            dirs.sort()
            for name in sorted(files):
                if not name.endswith('.lzma'):
                    continue
                rel = os.path.relpath(os.path.join(root, name), a.src).replace(os.sep, '/')
                if a.under and not rel.startswith(tuple(a.under)):
                    continue
                allf.add(rel)
        orphan = sorted(allf - set(entries))
        if orphan:
            # 2026-12-12 (قرار main): القايمة المكتوبة بالإيد بتتأخر عن الشجرة. حصل فعلًا: ١٩ كتاب
            # دخلوا الشجرة (a632767) والقايمة فضلت ٦٢ مفتاحًا، فالبناء الموثّق بقى مستحيل. الرسالة
            # دلوقتي بتقول **المفاتيح الناقصة** والطريق اللي بيولّدها من الشجرة، مش سطور ملفات بس.
            def _key_of(rel):
                # 2026-12-14 (عطل مقيس): القاعدة القديمة كانت بتشيل الأرقام من آخر الاسم،
                # فـ`arb4001.lzma` بقت مفتاحًا اسمه `arb` (والمفتاح الحقيقي `arb40` ومجلده `01`)،
                # و`maqam_words.tsv` بقت «مفتاحًا» وهي ملف مش مجلد. الدالة كانت بتخترع مفتاحًا
                # مش موجود وتقول عليه «ناقص». القاعدة دلوقتي: **أطول تطابق مع مفاتيح الكتالوج**،
                # والباقي رقم مجلد. وملف مش بيبدأ بأي مفتاح = ملف غير معروف، مش مفتاح مزيف.
                name = rel.rsplit('/', 1)[-1]
                if not name.endswith('.lzma'):
                    return None
                if name.endswith('_idx.lzma'):
                    base = name[:-len('_idx.lzma')]
                    return base if base in known_keys else None
                base = name[:-len('.lzma')]
                for k in known_keys_sorted:
                    if base.startswith(k) and base[len(k):].isdigit():
                        return k
                return None
            known_keys = {k for k, _l, _g in keys}
            known_keys_sorted = sorted(known_keys, key=lambda k: (-len(k), k))
            missing = sorted({k for k in (_key_of(r) for r in orphan) if k})
            unknown = sorted(r for r in orphan if _key_of(r) is None)
            sys.stderr.write('build_pack.py: %d ملف .lzma في الشجرة مالوش مدخل في الحزمة:\n'
                             % len(orphan))
            for r in orphan[:30]:
                sys.stderr.write('  %s\n' % r)
            sys.stderr.write('  المفاتيح الناقصة: %s\n' % ' '.join(missing))
            if unknown:
                sys.stderr.write('  ملفات غير معروفة (مش مجلدات كتب): %s\n' % ' '.join(unknown[:10]))
            sys.stderr.write('  ولّد القايمة من الشجرة: build_pack.py --keys-from-tree OUT --src %s\n'
                             % a.src)
            sys.stderr.write('  سبب الفشل المعتاد: القايمة مكتوبة بالإيد واتأخرت عن الشجرة.\n')
            if not a.allow_orphans:
                sys.exit(9)
            else:
                sys.stderr.write('  --allow-orphans: البناء هيكمّل، والملفات دي هتبقى غايبة بالاسم.\n')
        print('  تغطية الشجرة: %d/%d ملف .lzma' % (len(allf), len(allf)))

    # القياس من البايتات
    stats = {'works': sum(1 for k in key_kind if key_kind[k] == 'book'),
             'explicit': sum(1 for k in key_kind if key_kind[k] == 'exact'),
             'volumes': 0, 'indexes': 0, 'books': 0, 'sections': 0, 'kits': 0,
             'aux': 0, 'assets': 0, 'unmeasured': 0, 'entries': len(entries)}
    unmeasured = []
    for r in entries:
        sec, kits, kind = measure(a.src, r)
        if kind == 'volume':
            stats['volumes'] += 1
        elif kind == 'index':
            stats['indexes'] += 1
        elif kind == 'book':
            stats['books'] += 1
            stats['kits'] += kits or 0
        elif kind == 'aux':
            stats['aux'] += 1
        elif kind == 'asset':
            stats['assets'] += 1
            if sec is None:
                stats['unmeasured'] += 1
                unmeasured.append(r)
        else:
            stats['unmeasured'] += 1
            unmeasured.append(r)
        if sec:
            stats['sections'] += sec
        elif kind in ('volume', 'book'):
            stats['unmeasured'] += 1
            unmeasured.append(r)

    per_group = {}
    for key, _l, g in keys:
        if key in key_kind:
            per_group[g] = per_group.get(g, 0) + 1

    # صفر «غير مقيس»: مفيش رقم أقسام مجهول في تقرير التسليم
    if unmeasured and not a.allow_unmeasured:
        sys.stderr.write('build_pack.py: %d مدخل غير مقيس (شكله مش معروف) — الحزمة مش هتتبني:\n'
                         % len(unmeasured))
        for r in unmeasured[:20]:
            sys.stderr.write('  %s  ← المفتاح %s\n' % (r, claimed.get(r, '?')))
        sys.stderr.write('  زوّد قارئ للشكل ده، أو --allow-unmeasured لو ده مقصود.\n')
        sys.exit(4)

    if a.dry_run:
        stats['bytes'] = None
        stats['sha256'] = None
    else:
        # مانيفست مؤقت بالمداخل المختارة بس، والكاتب الوحيد هو اللي بيكتب
        tmpd = tempfile.mkdtemp(prefix='build_pack.')
        stage = os.path.join(tmpd, 'stage.manifest')
        rows = []
        for r in entries:
            h = hashlib.sha256(open(os.path.join(a.src, r), 'rb').read()).hexdigest()
            rows.append('%s %s' % (h, r))
        # 2026-12-21 (عطل مقيس): الكتابة كانت ascii، فأي اسم ملف فيه حرف عربي — والمستودع فيه ٢٢ ملف
        # باسم عربي تحت vol/data/oi_lz — كان بيوقّع البناء بـUnicodeEncodeError بلا اسم الملف.
        # UTF-8 بيدّي نفس البايتات للمسارات ASCII، فبصمات الحزم القايمة ما بتتحركش.
        for r in entries:
            try:
                r.encode('utf-8')
            except UnicodeEncodeError as e:
                sys.exit('build_pack.py: اسم ملف مش قابل للترميز UTF-8: %r (%s)' % (r, e))
        body = '\n'.join(['ZPKMANIFEST2 %d' % len(rows)] + rows) + '\n'
        with open(stage, 'w', encoding='utf-8') as f:
            f.write(body + 'ZPKMANIFEST2-END %s\n'
                    % hashlib.sha256(body.encode('utf-8')).hexdigest())

        tmpout = a.out + '.building'
        cmd = [sys.executable, WRITER, '--manifest', stage, '--root', a.src, '--out', tmpout,
               '--chunk-size', str(a.chunk_size), '--preset', str(a.preset)]
        if a.manifest_out:
            cmd += ['--manifest-out', a.manifest_out]
        if a.verify:
            cmd.append('--verify')
        if a.repro:
            cmd.append('--repro')
        rc = subprocess.call(cmd)
        if rc != 0:
            if os.path.exists(tmpout):
                os.remove(tmpout)
            sys.stderr.write('build_pack.py: الكاتب فشل (كود %d) — مفيش باك اتكتب\n' % rc)
            sys.exit(6)
        os.replace(tmpout, a.out)
        stats['bytes'] = os.path.getsize(a.out)
        stats['sha256'] = hashlib.sha256(open(a.out, 'rb').read()).hexdigest()

    env_now = env_line(a.chunk_size, a.preset)
    if a.write_env:
        with open(a.write_env, 'w', encoding='utf-8') as f:
            f.write(env_now + '\n')

    # مطابقة المتوقع: معايير القبول بتمشي مع الأمر، مش في راس اللي بيشغّله
    skip = ''
    exp = []
    if a.expect_entries and stats['entries'] != a.expect_entries:
        exp.append('مداخل: متوقع %d · طلع %d' % (a.expect_entries, stats['entries']))
    man_sha = (hashlib.sha256(open(a.manifest_out, 'rb').read()).hexdigest()
               if a.manifest_out and os.path.exists(a.manifest_out) else '')
    if a.expect_manifest:
        if not man_sha:
            exp.append('مانيفست: مطلوب --manifest-out عشان يتحرس')
        elif man_sha != a.expect_manifest:
            exp.append('مانيفست: متوقع %s · طلع %s — محتوى مختلف' % (a.expect_manifest, man_sha))
    # البايت والبصمة بيتغيّروا مع إصدار liblzma: بيتقارنوا لما البيئة تطابق بس
    same_env = (not a.expect_env) or read_env(a.expect_env) == env_now
    if a.expect_bytes and stats['bytes'] != a.expect_bytes:
        if same_env:
            exp.append('بايت: متوقع %d · طلع %s' % (a.expect_bytes, stats['bytes']))
        else:
            skip = skip or ('بايت: متوقع %d (بيئة %s) · طلع %s (بيئة %s)'
                            % (a.expect_bytes, read_env(a.expect_env), stats['bytes'], env_now))
    if a.expect_sha256 and stats['sha256'] != a.expect_sha256:
        env_then = read_env(a.expect_env) if a.expect_env else ''
        if env_then and env_then != env_now:
            # مش عطل: liblzma مختلف بيغيّر البايتات. الحراسة الحقيقية = المانيفست (مستقل عن الإصدار).
            skip = ('بصمة الحزمة: متوقع %s (بيئة %s) · طلع %s (بيئة %s)'
                    % (a.expect_sha256[:16], env_then, stats['sha256'][:16], env_now))
        elif env_then:
            exp.append('sha256: نفس البيئة (%s) وبرضه مختلف: متوقع %s · طلع %s'
                       % (env_now, a.expect_sha256, stats['sha256']))
        else:
            exp.append('sha256: متوقع %s · طلع %s (مفيش --expect-env، فمش عارف أفرّق بين محتوى مختلف '
                       'وإصدار liblzma مختلف)' % (a.expect_sha256, stats['sha256']))
    if exp:
        sys.stderr.write('build_pack.py: البناء مش مطابق للمتوقع:\n')
        for e in exp:
            sys.stderr.write('  %s\n' % e)
        sys.exit(8)

    # سطر البصمة (نفس صيغة tools/PACK_SHA256.txt) — بيتحدّث، مش بيتكرر
    if a.pin_out and stats['sha256']:
        name = os.path.basename(a.out)
        line = '%s\t%d\t%s\n' % (name, stats['bytes'], stats['sha256'])
        kept, seen = [], False
        if os.path.exists(a.pin_out):
            for old in open(a.pin_out, encoding='utf-8'):
                if old.startswith(name + '\t'):
                    if not seen:
                        kept.append(line)
                        seen = True
                    continue
                kept.append(old)
        if not seen:
            if kept and not kept[-1].endswith('\n'):
                kept[-1] += '\n'
            kept.append(line)
        with open(a.pin_out, 'w', encoding='utf-8') as f:
            f.writelines(kept)

    # التقرير
    if a.json:
        out = dict(stats)
        out['keys_file'] = a.keys
        out['src'] = a.src
        out['out'] = a.out
        out['groups'] = per_group
        out['excluded_groups'] = a.exclude_group
        out['chunk_size'] = a.chunk_size
        out['preset'] = a.preset
        out['unmeasured_files'] = unmeasured[:50]
        print(json.dumps(out, ensure_ascii=False, indent=1))
        return 0

    print('== build_pack')
    print('  المفاتيح: %d من %s' % (len(keys), a.keys))
    print('  أعمال: %d' % stats['works'])
    print('  مداخل صريحة: %d' % stats['explicit'])
    if per_group:
        print('  مجموعات: %s' % ' · '.join('%s=%d' % (g or '(بلا)', n) for g, n in sorted(per_group.items())))
    if a.exclude_group:
        print('  مستبعدة: %s' % ' · '.join(a.exclude_group))
    print('  مجلدات: %d' % stats['volumes'])
    print('  كتب حديث: %d (كُتب داخلية %d)' % (stats['books'], stats['kits']))
    print('  ملفات فهرس: %d' % stats['indexes'])
    print('  ملفات مساعدة: %d' % stats['aux'])
    print('  أصول js: %d' % stats['assets'])
    print('  أقسام: %d' % stats['sections'])
    print('  غير مقيس: %d' % stats['unmeasured'])
    for r in unmeasured[:20]:
        print('    - %s ← %s' % (r, claimed.get(r, '?')))
    print('  مداخل: %d' % stats['entries'])
    if a.forbid_prefix:
        print('  ممنوع: %s (صفر)' % ' · '.join(a.forbid_prefix))
    if skip:
        print('  SKIP حجم/بصمة الحزمة: %s' % skip)
        print('  (الحراسة الصلبة: مانيفست المحتوى — مستقل عن إصدار liblzma)')
    elif a.expect_entries or a.expect_bytes or a.expect_sha256:
        print('  مطابق للمتوقع: أيوه')
    if stats['bytes'] is not None:
        print('  بايت: %d' % stats['bytes'])
        print('  sha256: %s' % stats['sha256'])
        if a.manifest_out:
            print('  مانيفست: %s' % hashlib.sha256(open(a.manifest_out, 'rb').read()).hexdigest())
    if a.under:
        print('  مقصور على: %s' % ' · '.join(a.under))
    print('  بيئة: %s' % env_now)
    return 0


if __name__ == '__main__':
    sys.exit(main())
