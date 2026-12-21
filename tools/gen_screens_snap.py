#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""gen_screens_snap.py — يبني screens_snap.json من المصادر الأصلية، وبيرفض يكتب صف مش موثّق.

المبدأ: كل سطر في الملف بيتكتب معاه منين جه. مفيش سطر بلا مصدر، ومفيش نص بيتألف،
ومفيش نص مُطبَّع (فهرس البحث) بيتعرض بدل الأصل — الفهرس للبحث عن الموضع بس.

    python3 tools/gen_screens_snap.py \
        --pack /path/zad_corpus.pack \
        --topics app/src/main/assets/topics.json \
        --gen app/src/main/java/com/zadmuslim/app2/Gen713.kt \
        --screens app/src/main/java/com/zadmuslim/app2/Screens.kt \
        --routes app/src/main/java/com/zadmuslim/app2/LegacyRoutes.kt \
        --out app/src/main/assets/screens_snap.json \
        --report tools/SCREENS_SNAP_REPORT.tsv

المدخلات:
  * الباك (أو --dir لشجرة ملفات عادية، للاختبار): data/search/*.js + data/oi_lz/*.lzma
    + data/had_*.js + data/tafsir_*.js + data/riyad.js
  * topics.json من topics_build.py (كل id → مواضع أصلية). لو مش موجود: --search يبنيها في الذاكرة.
  * الشجرة نفسها: عشان نعرف بالظبط أي id جسمه ContentScreen (اللي محتاج صف).

المخرجات:
  * screens_snap.json: {id: {"n": عدد الأسطر, "l": [أسطر أصلية], "src": [{"file","rec","line"}...]}}
  * تقرير TSV: id · الحالة · السبب · عدد المواضع · عدد الأسطر

قواعد الرفض (بتخرج بكود ٢ ومش بتكتب الملف):
  * أي سطر مش لاقي له مصدر (file + موضع) ⇒ رفض.
  * أي id مالوش مواضع ⇒ «مش_محلول» في التقرير، والملف مش بيتكتب إلا بـ--allow-unresolved،
    وساعتها بيتكتب الصفوف المحلولة بس والعددين بيطبعوا.
"""
import argparse, json, lzma, os, re, sys, unicodedata
from collections import defaultdict

DIAC = re.compile(r'[\u0610-\u061A\u064B-\u065F\u0670\u06D6-\u06ED\u0640]')
STOP = set('في من على عن إلى الي هذه هذا التي الذي هو هي ما لا ثم قد كل بين مع'.split())


def norm(s):
    s = unicodedata.normalize('NFKC', s)
    s = DIAC.sub('', s)
    s = s.replace('أ', 'ا').replace('إ', 'ا').replace('آ', 'ا').replace('ى', 'ي').replace('ة', 'ه')
    s = re.sub(r'[^\w\u0600-\u06FF ]+', ' ', s)
    return re.sub(r'\s+', ' ', s).strip()


def terms_of(probe):
    n = norm(probe)
    ts = [t for t in n.split() if len(t) >= 3 and t not in STOP]
    return ts or [t for t in n.split() if len(t) >= 2]


# ------------------------------------------------------------------ المصادر
class PackSource:
    kind = 'pack'

    def __init__(self, path):
        if not os.path.isfile(path):
            sys.exit('gen_screens_snap: pack not found: %s' % path)
        sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
        from zpk_index import Pack
        self.p = Pack(path)
        self.names = sorted(self.p.entries)

    def has(self, n):
        return n in self.names

    def read(self, n):
        return self.p.read(n)


class DirSource:
    kind = 'dir'

    def __init__(self, root):
        if not os.path.isdir(root):
            sys.exit('gen_screens_snap: dir not found: %s' % root)
        self.root = root
        self.names = []
        for d, _s, fs in os.walk(root):
            for f in fs:
                self.names.append(os.path.relpath(os.path.join(d, f), root).replace(os.sep, '/'))
        self.names.sort()

    def has(self, n):
        return n in self.names or ('vol/' + n) in self.names

    def read(self, n):
        for cand in (n, 'vol/' + n):
            q = os.path.join(self.root, cand)
            if os.path.isfile(q):
                with open(q, 'rb') as f:
                    return f.read()
        raise FileNotFoundError(os.path.join(self.root, n))


class OverlaySource:
    """Pack first, then the app's own assets: some files the screens need (quran.js, riyad.js)
    ship in assets and were never packed, so a pack-only lookup calls them missing."""

    def __init__(self, primary, fallback_root):
        self.primary = primary
        self.fallback_root = fallback_root
        seen = list(primary.names)
        known = set(seen)
        for d, _s, fs in os.walk(fallback_root):
            for f in fs:
                n = os.path.relpath(os.path.join(d, f), fallback_root)
                if n not in known:
                    known.add(n)
                    seen.append(n)
        self.names = seen

    def has(self, n):
        return self.primary.has(n) or any(os.path.exists(os.path.join(self.fallback_root, c))
                                          for c in (n, 'vol/' + n))

    def read(self, n):
        if self.primary.has(n):
            return self.primary.read(n)
        for cand in (n, 'vol/' + n):
            q = os.path.join(self.fallback_root, cand)
            if os.path.isfile(q):
                with open(q, 'rb') as f:
                    return f.read()
        raise FileNotFoundError(os.path.join(self.fallback_root, n))


def raw_array(txt, marker):
    """ملفات المشروع: <marker><json> — ناخد الـJSON اللي بعد العلامة."""
    k = txt.find(marker)
    if k < 0:
        return None
    i = k + len(marker)
    try:
        return json.JSONDecoder().raw_decode(txt, i)[0]
    except Exception:
        return None


def unjs(txt):
    """ملفات المكتبة: DB.oi["<key>"]=[[عنوان, نص], ...] — ناخد المصفوفة بعد "]="."""
    m = re.search(r'\]\s*=\s*(\[)', txt)
    if not m:
        return None
    try:
        return json.JSONDecoder().raw_decode(txt, m.start(1))[0]
    except Exception:
        return None


# ------------------------------------------------------------------ الشجرة
def targets(gen_path, screens_path, routes_path):
    gen = open(gen_path, encoding='utf-8').read()
    probes = {m.group(1): m.group(2) for m in re.finditer(r'GenEntry\("([^"]+)",\s*\d+,\s*"((?:[^"\\]|\\.)*)"\)', gen)}
    if not probes:
        sys.exit('gen_screens_snap: no GenEntry rows in %s' % gen_path)
    scr = open(screens_path, encoding='utf-8').read()
    hand = set(m.group(1) for m in re.finditer(r'ScreenDef\("([^"]+)"', scr))
    routes = set(m.group(1) for m in re.finditer(r'"([A-Za-z0-9_]+)"\s+to\s+"[A-Za-z0-9_]+"', open(routes_path, encoding='utf-8').read()))
    need = [i for i in probes if i not in hand and i not in routes]
    return need, probes, hand, routes


# ------------------------------------------------------------------ مفكّكات المصادر
class Unverified(Exception):
    pass


# مسارات المصادر: الجذر أولًا (زي txtOpt("quran.js") في MainActivity)، وبعده الاحتياطيات.
QURAN_FILES = ['quran.js', 'data/quran.js']
RIYAD_FILES = ['riyad.js', 'vol/riyad.js', 'data/riyad.js']


def pick(src, candidates, what):
    for c in candidates:
        if src.has(c):
            return c
    raise Unverified('missing %s (جرّبت: %s)' % (what, ', '.join(candidates)))


# 2026-12-11: كتب الحديث في الحزمة هي كتب OpenITI بمفاتيحها، مش `data/had_*.js` الوهمية.
# الخريطة من وكيل الكوربس: ٨ من ٨ موجودين في الكتالوج.
HAD_KEY = {
    'buk': 'bk110', 'm': 'ms109', 'abu': 'daud', 'nas': 'nasi',
    'dar': 'darm', 'hib': 'olf', 'khu': 'khuz', 'mal': 'mwt',
}
# إحالات ميتة: الرقم مش موجود في الكتاب. بتتشال ومبتتحولش لكتاب تاني بالتخمين.
DEAD_REFS = {
    ('darm', 3543): 'الدارمي ٣٥٠٣ سجل — الرقم ٣٥٤٣ مش موجود',
}

HAD_FILE = {'buk': ('bukhari', 'HAD_BUKHARI'), 'm': ('muslim', 'HAD_MUSLIM'), 'abu': ('abudawud', 'HAD_ABUDAWUD'),
            'nas': ('nasai', 'HAD_NASAI'), 'maj': ('ibnmajah', 'HAD_IBNMAJAH'), 'mal': ('malik', 'HAD_MALIK'),
            'dar': ('darimi', 'HAD_DARIMI'), 'khu': ('ibnkhuzaymah', 'HAD_IBNKHUZAYMAH'),
            'hib': ('ibnhibban', 'HAD_IBNHIBBAN'), 'ada': ('adabmufrad', 'HAD_ADABMUFRAD'),
            'arb': ('arbaeen', 'HAD_ARBAEEN')}
HAD_NUMERIC = {'n': 'nasai', 'abu': 'abudawud', 'nas': 'nasai', 'maj': 'ibnmajah', 'mal': 'malik',
               'dar': 'darimi', 'khu': 'ibnkhuzaymah', 'hib': 'ibnhibban', 'ada': 'adabmufrad'}


def hadith_file(shard):
    if shard in HAD_FILE:
        return 'data/had_%s.js' % HAD_FILE[shard][0]
    if shard in HAD_NUMERIC:
        return 'data/had_%s.js' % HAD_NUMERIC[shard]
    if shard in ('m',):
        return 'data/had_muslim.js'
    raise Unverified('hadith shard %r' % shard)


def had_book(src, path):
    raw = src.read(path).decode('utf-8', 'replace')
    k = raw.find('window.HAD_')
    if k < 0:
        raise Unverified('no window.HAD_ in %s' % path)
    eq = raw.find('=', k)
    root = None
    try:
        root = json.JSONDecoder().raw_decode(raw, eq + 1)[0]
    except Exception:
        root = None
    if not isinstance(root, dict) or not isinstance(root.get('h'), list):
        raise Unverified('bad hadith json in %s' % path)
    return root


def resolve(src, ref, cache):
    """(file, rec, [أسطر أصلية]) — أو Unverified."""
    s = ref.get('src')
    if s == 'oi':
        f = 'data/oi_lz/%s%02d.lzma' % (ref['k'], ref['a'])
        if not src.has(f):
            raise Unverified('missing %s' % f)
        if f not in cache:
            raw = src.read(f)
            try:
                txt = lzma.decompress(raw, format=lzma.FORMAT_ALONE).decode('utf-8', 'replace')
            except Exception:
                txt = lzma.decompress(raw).decode('utf-8', 'replace')
            arr = unjs(txt)
            if not isinstance(arr, list):
                raise Unverified('bad book json in %s' % f)
            cache[f] = arr
        arr = cache[f]
        si = ref['b']
        if not (0 <= si < len(arr)) or not isinstance(arr[si], list) or len(arr[si]) < 2:
            raise Unverified('section %s not in %s' % (si, f))
        text = arr[si][1]
        lines = text.replace('\r', '').split('\n')
        a = ref.get('from', 0)
        b = ref.get('to', len(lines) - 1)
        return f, 'sec%d' % si, lines[a:b + 1]
    if s == 'hadith':
        k = ref.get('k', '')
        num = ref.get('a')
        if (k, num) in DEAD_REFS:
            raise Unverified('dead_ref: %s' % DEAD_REFS[(k, num)])
        if k in HAD_KEY:
            # المفتاح اتحوّل للكتاب الحقيقي، بس السجل لسه مش متحقق: ترقيم الكتب مش موحّد
            # (بعضها رقم حديث في أول القسم وبعضها رقم صفحة)، فمفيش «محلول» بلا تحقق.
            raise Unverified('hadith_unverified: %s:hadith%s' % (HAD_KEY[k], num))
        f = hadith_file(ref['k'])
        if not src.has(f):
            raise Unverified('missing %s' % f)
        if f not in cache:
            cache[f] = had_book(src, f)
        book = cache[f]
        num = ref['a']
        for row in book['h']:
            if isinstance(row, list) and len(row) >= 4 and row[0] == num:
                return f, 'hadith%d' % num, str(row[3]).replace('\r', '').split('\n')
        raise Unverified('hadith %s not in %s' % (num, f))
    if s == 'tafsir':
        k = ref.get('k', '')
        f = 'data/tafsir_%s.js' % k
        if not src.has(f):
            raise Unverified('missing %s' % f)
        if f not in cache:
            m = raw_array(src.read(f).decode('utf-8', 'replace'), 'DB.tafsir_%s=' % k)
            if not isinstance(m, dict):
                raise Unverified('bad tafsir json in %s' % f)
            cache[f] = m
        key = '%s:%s' % (ref['a'], ref['b'])
        t = cache[f].get(key)
        if not isinstance(t, str):
            raise Unverified('ayah %s not in %s' % (key, f))
        return f, 'ayah%s' % key, t.replace('\r', '').split('\n')
    if s == 'riyad':
        f = pick(src, RIYAD_FILES, 'riyad')
        if f not in cache:
            txt = src.read(f).decode('utf-8', 'replace')
            m = re.search(r'"hadiths"\s*:\s*(\[)', txt)
            if not m:
                raise Unverified('no hadiths in %s' % f)
            cache[f] = json.JSONDecoder().raw_decode(txt, m.start(1))[0]
        num = ref['a']
        for row in cache[f]:
            if isinstance(row, dict) and row.get('id') == num:
                return f, 'hadith%s' % num, str(row.get('t', '')).replace('\r', '').split('\n')
        raise Unverified('riyad hadith %s not found in %s' % (num, f))
    if s == 'quran':
        f = pick(src, QURAN_FILES, 'quran')
        if f not in cache:
            arr = raw_array(src.read(f).decode('utf-8', 'replace'), 'DB.quran=')
            if not isinstance(arr, list):
                raise Unverified('bad quran json in %s' % f)
            cache[f] = {x.get('n'): x for x in arr if isinstance(x, dict)}
        surah = cache[f].get(ref['a'])
        if not surah:
            raise Unverified('surah %s not in %s' % (ref['a'], f))
        v = surah.get('v')
        if not isinstance(v, list) or not (1 <= ref['b'] <= len(v)):
            raise Unverified('ayah %s:%s not in %s' % (ref['a'], ref['b'], f))
        return f, 'surah%d:ayah%d' % (ref['a'], ref['b']), str(v[ref['b'] - 1]).replace('\r', '').split('\n')
    raise Unverified('unknown src %r' % s)


# ------------------------------------------------------------------ البحث (لو مفيش topics.json)

def _rel(n):
    """اسم المدخل بلا بادئة `vol/`: الباك الحالي بيسمّي كل مدخل `vol/data/...`، والقارئ في
    `build_pack.py:132` بيطبّع البادئة دي في مكان واحد. من غيرها كل فلاتر الأسماء هنا بتفوت كل حاجة
    ⇒ `SEARCH shards=0 lib_sections=0` و٧٧ شاشة غير محلولة (رن 50716626686)."""
    return n[4:] if n.startswith('vol/') else n

def search_refs(src, probes, need, max_refs=3):
    sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
    import topics_build as tb
    allterms = set()
    qt = {}
    for i in need:
        qt[i] = tb.terms_of(probes[i])
        allterms.update(qt[i])
    need_sets = [set(qt[i]) for i in need if qt[i]]
    import re as _re
    _DESC = sorted(allterms, key=len, reverse=True)
    _MATCH = _re.compile('(?=(' + '|'.join(_re.escape(w) for w in _DESC) + '))') if _DESC else None
    _SUBS = {m: [w for w in allterms if w != m and w in m] for m in allterms}

    def _found(t):
        """Same set as {w for w in allterms if w in t}, in one pass: the lookahead tests every position."""
        if _MATCH is None:
            return set()
        ms = set(_MATCH.findall(t))
        if not ms:
            return ms
        out = set(ms)
        for m in list(ms):
            out.update(_SUBS.get(m, ()))
        return out
    hit_terms = defaultdict(set)
    hit_text = {}
    shards = 0
    for n in src.names:
        rel = _rel(n)
        if not rel.startswith('data/search/') or not rel.endswith('.js'):
            continue
        shard = rel[len('data/search/'):-3]
        if shard == 'manifest':
            continue
        shards += 1
        if shards % 25 == 0: print('PROGRESS shards=%d hit_terms=%d lib=%d' % (shards, len(hit_terms), len(lib)), flush=True)
        for key, a, b, text in tb.shard_entries(src.read(n).decode('utf-8', 'replace')):
            t = tb.norm(text)
            if not t:
                continue
            found = _found(t)
            if found:
                hit_terms[(shard, key, a, b)] = found
                hit_text[(shard, key, a, b)] = len(t)
    lib = {}
    # 2026-12-21: `_rel()` للفلتر بس. القراءة بـ`src.read(n)` بالاسم الأصلي — مفاتيح الباك
    # فيها البادئة `vol/`، فتمرير الاسم منزوع البادئة بيرمي KeyError: 'data/oi_lz/admuf01.lzma'.
    for n in src.names:
        rel = _rel(n)
        if not rel.startswith('data/oi_lz/') or not rel.endswith('.lzma'):
            continue
        if len(lib) and len(lib) % 50 == 0: pass
        _nf = getattr(search_refs, '_nf', 0) + 1
        search_refs._nf = _nf
        if _nf % 100 == 0:
            print('PROGRESS oi_files=%d lib=%d rss_mb=%d' % (_nf, len(lib), int(__import__('resource').getrusage(0).ru_maxrss/1024)), flush=True)
        secs = tb.sections_of(src.read(n))
        if not secs:
            continue
        key, vol = tb.book_key_vol(rel[len('data/oi_lz/'):-5])
        for si, (_t, text) in enumerate(secs):
            tn = tb.norm(text)
            if not tn:
                continue
            found = _found(tn)
            if found and any(ns <= found for ns in need_sets):
                # keep only the line window, not the whole section: 1668 volumes would not fit in RAM otherwise
                lib[(key, vol, si)] = (found, tb.line_window(text, sorted(found)[0]), len(text))
    out = {}
    for i in need:
        need_t = set(qt[i])
        if not need_t:
            continue
        refs, seen = [], set()
        for k in sorted([k for k, f in hit_terms.items() if need_t <= f], key=lambda k: hit_text[k]):
            pos = tb.position_of(*k)
            if pos is None:
                continue
            sig = json.dumps(pos, sort_keys=True)
            if sig in seen:
                continue
            seen.add(sig)
            refs.append(pos)
            if len(refs) >= max_refs:
                break
        if not refs:
            for (key, vol, si), (found, _win, _ln) in sorted(lib.items(), key=lambda kv: kv[1][2]):
                if need_t <= found:
                    a, b = _win
                    refs.append({'src': 'oi', 'k': key, 'a': vol, 'b': si, 'from': a, 'to': b})
                    if len(refs) >= max_refs:
                        break
        if refs:
            out[i] = refs
    print('SEARCH shards=%d hit_terms=%d lib_sections=%d ids_with_refs=%d' % (shards, len(hit_terms), len(lib), len(out)))
    return out


# ------------------------------------------------------------------ التجميع
HUB_MARK = '\u062a\u064f\u0641\u062a\u062d \u0645\u0646 \u062f\u0627\u062e\u0644 \u0627\u0644\u062a\u0637\u0628\u064a\u0642'  # "تُفتح من داخل التطبيق"


def is_hub(probe):
    """شاشة بلا نص من عندها: إما معلَّمة «تُفتح من داخل التطبيق»، أو نصها فاضي.

    2026-12-21 (مقاس على d507852d): ٦٩/٧٧ شاشة متسجّلة GenEntry وهي شاشات أدوات (برنامجك اليومي ·
    اتجاه القبلة · الميزانية والزكاة) مالهاش نص في الكوربس. الحالة دي كانت بتتحسب `unresolved`
    زي الشاشة الناقصة بالظبط، فالبناء كان بيفشل على حالة مشروعة. الفرق بين «شاشة مالهاش نص
    بطبيعتها» و«شاشة كان المفروض ليها نص وضاع» هو الفرق بين تسجيل غلط ونقص حقيقي.
    """
    return HUB_MARK in (probe or '') or not (probe or '').strip()


def blocking(unresolved, hubs):
    """اللي بيوقف الكتابة: الشاشات الناقصة. الـhub مش ناقص — هو مسجّل في المكان الغلط."""
    h = set(hubs)
    return [i for i in unresolved if i not in h]


def norm_ar(t):
    """Letters only, diacritics and punctuation gone: what is left is comparable text."""
    import re as _re
    t = _re.sub(r'[\u064b-\u0652\u0670\u06d6-\u06ed]', '', t or '')
    t = _re.sub(r'[^\u0621-\u064a\s]', ' ', t)
    return ' '.join(t.split())


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--pack')
    ap.add_argument('--dir', help='شجرة ملفات عادية بدل الباك (للاختبار)')
    ap.add_argument('--topics', help='topics.json من topics_build.py')
    ap.add_argument('--search', action='store_true', help='ابحث في الباك بدل topics.json')
    ap.add_argument('--gen', default='app/src/main/java/com/zadmuslim/app2/Gen713.kt')
    ap.add_argument('--screens', default='app/src/main/java/com/zadmuslim/app2/Screens.kt')
    ap.add_argument('--routes', default='app/src/main/java/com/zadmuslim/app2/LegacyRoutes.kt')
    ap.add_argument('--out', default='app/src/main/assets/screens_snap.json')
    ap.add_argument('--report', default='tools/SCREENS_SNAP_REPORT.tsv')
    ap.add_argument('--max-lines', type=int, default=120)
    ap.add_argument('--allow-unresolved', action='store_true')
    ap.add_argument('--selftest', action='store_true', help='كاناري القاعدة: hub ما يوقفش، والناقص يوقف')
    ap.add_argument('--assets', default='app/src/main/assets', help='fallback root for files the pack does not carry')
    args = ap.parse_args()
    if args.selftest:
        for name, probe, want in [('hub marked', 'هذه الصفحة تُفتح من داخل التطبيق.', True),
                                  ('hub empty', '', True),
                                  ('hub whitespace', '   ', True),
                                  ('real screen', 'متابعة القراءة', False)]:
            got = is_hub(probe)
            print('SELFTEST is_hub %-16s want=%-5s got=%-5s %s' % (name, want, got, 'OK' if got == want else 'FAIL'))
            if got != want:
                sys.exit(2)
        if blocking(['program', 'qibla'], ['program']) != ['qibla']:
            print('SELFTEST blocking: FAIL — hub لسه بيوقف')
            sys.exit(2)
        if blocking(['qibla'], []) != ['qibla']:
            print('SELFTEST blocking: FAIL — الناقص ما وقفش')
            sys.exit(2)
        print('SELFTEST blocking: OK — hub مش بيوقف، والناقص بيوقف')
        print('SELFTEST OK')
        return

    if not args.pack and not args.dir:
        sys.exit('gen_screens_snap: مطلوب --pack أو --dir')
    src = PackSource(args.pack) if args.pack else DirSource(args.dir)
    if args.assets and os.path.isdir(args.assets):
        src = OverlaySource(src, args.assets)
    need, probes, hand, routes = targets(args.gen, args.screens, args.routes)
    print('TARGETS screens=%d hand=%d routed=%d need_snap=%d' % (len(probes), len(hand), len(routes), len(need)))

    if args.topics:
        topics = json.load(open(args.topics, encoding='utf-8'))
    elif args.search:
        topics = search_refs(src, probes, need)
    else:
        sys.exit('gen_screens_snap: مطلوب --topics أو --search')

    cache = {}
    out, report = {}, []
    rows = 0
    unresolved = []
    hubs = []
    bad = []
    for i in need:
        refs = topics.get(i) or []
        if not refs:
            unresolved.append(i)
            report.append((i, 'مش_محلول', 'no_ref', 0, 0))
            continue
        lines, srow, why = [], [], ''
        # إحالة واحدة مش موجودة = المفتاح كله مش محلول، مش المفتاح ناقص سطور.
        # قبل كده كان بيعدّي على الإحالة المكسورة ويكمّل بالباقي، فطلع مفتاح بإحالات وهمية
        # (`olr01:sec23851` في ملف فيه ٢٧٧٤ سجل) وبأسطر من أماكن تانية.
        bad_ref = ''
        emitted = set()
        for ref in refs:
            try:
                f, rec, ls = resolve(src, ref, cache)
            except Unverified as e:
                bad_ref = str(e)
                why = why or bad_ref
                break
            for n, ln in enumerate(ls, 1):
                if not ln.strip():
                    continue
                if len(lines) >= args.max_lines:
                    break
                # 2026-12-11: نفس (ملف · سجل · سطر) ميتكررش. كان السجل الواحد بيغطي ٣ أسطر
                # في الشاشة الواحدة (b20Tools: hadith3927 ×٣)، وده تكرار من المولّد مش من المصدر.
                if (f, rec, n) in emitted:
                    continue
                emitted.add((f, rec, n))
                lines.append(ln)
                srow.append({'file': f, 'rec': rec, 'line': n})
            if len(lines) >= args.max_lines:
                break
        if bad_ref:
            # بنرمي اللي اتجمع: نص مبني على إحالة مكسورة أسوأ من مفتاح غايب.
            lines, srow = [], []
            unresolved.append(i)
            report.append((i, 'مش_محلول', 'bad_ref: ' + bad_ref, len(refs), 0))
            continue
        if not lines:
            unresolved.append(i)
            report.append((i, 'مش_محلول', why or 'no_lines', len(refs), 0))
            continue
        # A hub screen is opened from inside the app: it has no text of its own.
        # 2026-12-21: بيتسجّل 'hub' في التقرير، ومش بيدخل `unresolved` — الحالة مشروعة، مش فشل.
        if is_hub(probes[i]):
            hubs.append(i)
            report.append((i, 'hub', 'hub_screen', len(refs), 0))
            continue
        # The probe itself must appear in the lines it was matched to, or the match is a coincidence.
        if norm_ar(probes[i]) not in norm_ar(' '.join(lines)):
            unresolved.append(i)
            report.append((i, 'مش_محلول', 'probe_not_in_lines', len(refs), len(lines)))
            continue
        if len(srow) != len(lines):
            bad.append(i)
            report.append((i, 'خطأ', 'line_without_source', len(refs), len(lines)))
            continue
        out[i] = {'n': len(lines), 'l': lines, 'src': srow}
        rows += 1
        report.append((i, 'مقيس', refs[0].get('src', ''), len(refs), len(lines)))

    os.makedirs(os.path.dirname(args.report) or '.', exist_ok=True)
    with open(args.report, 'w', encoding='utf-8') as f:
        f.write('id\tstatus\tsrc\trefs\tlines\n')
        for r in report:
            f.write('\t'.join(str(x) for x in r) + '\n')

    print('SNAP rows=%d unresolved=%d hubs=%d line_errors=%d of %d'
          % (rows, len(unresolved), len(hubs), len(bad), len(need)))
    if bad:
        sys.exit('gen_screens_snap: رفض: %d صف فيهم سطر بلا مصدر: %s' % (len(bad), ','.join(bad[:10])))
    if unresolved and not args.allow_unresolved:
        sys.exit('gen_screens_snap: رفض الكتابة: %d شاشة مش_محلول (أول ١٠: %s). '
                 'الملف مش مكتوب. استخدم --allow-unresolved لو عايز تكتب المحلول بس.'
                 % (len(unresolved), ','.join(unresolved[:10])))
    os.makedirs(os.path.dirname(args.out) or '.', exist_ok=True)
    with open(args.out, 'w', encoding='utf-8') as f:
        json.dump(out, f, ensure_ascii=False, separators=(',', ':'))
    print('SNAP out=%s bytes=%d report=%s' % (args.out, os.path.getsize(args.out), args.report))


if __name__ == '__main__':
    main()
