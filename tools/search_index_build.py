#!/usr/bin/env python3
# © زاد المسلم · 2026
"""مولّد فهرس البحث المشحون (`oi_search.idx.gz`) — من أصول الشجرة للفهرس، من غير أي خطوة في الساندبوكس.

قبل الملف ده كان الفهرس بيتولد بأوامر مكتوبة في تيرمنال، فمفيش حاجة في الشجرة بتبنيه: الفهرس ممكن
يفضل زي ما هو والتطبيع يتغيّر، ومحدش ياخد باله. الملف ده هو المولّد، وبوابته `--check` هي اللي
بتمسك الانحراف.

الخطوات:
  ١. يفك ضغط `app/src/main/assets/data/oi_lz/*.lzma` (١٣ ملف `_idx` فهرسة مش نص، بتتخطى).
  ٢. يقطّع كل كتاب أقسام: التراجم (`mizan` · `ojc` · `olr` · `z153`) بتتقطّع على علامة الترجمة `$ nnnn`،
     وباقي الكتب كل زوج `[عنوان، نص]` قسم.
  ٣. يكتب `docs.tsv`: `bookKey · bookName · ordinal · title · body`.
  ٤. يبني الفهرس بـ`SearchIndex.build` من `tools/SearchIndexBuild.kt` (ZSI1). اللي بيتشحن النهارده:
     **العناوين بس، وأول ٤٠ حرف منها** (`--text title --title-cap 40` — ده الـdefault، وكل الـworkflows بتنادي من غير `--text` فبتاخده). و`--text both` — النص الكامل جوّه الفهرس — **مؤجل بقرار main في ١٤ ديسمبر ٢٠٢٦** لحد ما الحزمة تتفصل، لأن حجم الفهرس بيسابق سقف الـAPK (المقيس على الرن 49213798900: `--text title` = 13,996,134 بايت gzip). العنوان لازم يتخزن لأن
     `SearchEngine` بيبني عليه مكافأة الترتيب (`if (m.title.isEmpty()) continue`) — وبمن غير ما يتخزن
     كانت المكافأة بتتخطّى بصمت في كل بناء، والترتيب بيقع ٤-٧ مراتب في top-1 (مقيس).
  ٥. يضغطه `gzip -9n` ويكتب `oi_search.idx.gz`.

الاستخدام:
  python3 tools/search_index_build.py --tree .                      # يبني في build/
  python3 tools/search_index_build.py --tree . --check               # يعيد البناء ويقارن بالبصمة المثبّتة
  python3 tools/search_index_build.py --tree . --docs-only           # كوربس بس، من غير بناء

`--check` بيرجع exit 1 لو الفهرس اللي طلع مش مطابق لـ`tools/oi_search.idx.md5`. يعني أي تغيير في
`SearchNorm` (أو في التقطيع) من غير إعادة بناء الفهرس = فشل واضح، مش انحراف صامت.

المتطلبات: python3 · kotlinc على الـPATH (أو `--kotlinc` / `$KOTLINC`) · java.
"""
import argparse
from contextlib import nullcontext
import glob
import gzip
import hashlib
import json
import lzma
import os
import re
import shutil
import subprocess
import sys
import tempfile

# ---------- ١ · التقطيع ----------

H1 = re.compile(r'^\$\s*\d+\s*\[\s*\d+\s*\]\s*')
H2 = re.compile(r'^-\s*\d+\s*-\s*')
MARK = re.compile(r'\$\s*(?:BIO_MAN\$|\d+)\s*')
TARAJIM = {'mizan', 'ojc', 'olr', 'z153'}

def is_tarajim(key):
    return key in TARAJIM or re.fullmatch(r'ojc[1-9][0-9]*', key) is not None


def heading(t):
    t = t.strip()
    for r in (H1, H2):
        m = r.match(t)
        if m:
            return t[m.end():].strip()
    return ''


def cl(s):
    return re.sub(r'[\t\r\n]+', ' ', s)


def clean(t):
    t = re.sub(r'^[\s\-\$\d\(\)\[\]\.]+', '', t)
    t = re.sub(r'\(\s*[\d\.\s]*[تخمسق]*\s*\)', '', t)
    return re.sub(r'^[\s\-\$\.]+', '', t).strip()[:70]


def book_names(names_path):
    names = {}
    if not os.path.exists(names_path):
        return names
    books = json.load(open(names_path, encoding='utf-8'))
    for b in (books if isinstance(books, list) else books.get('books', [])):
        if isinstance(b, dict) and 'key' in b:
            names[b['key']] = b.get('name') or b['key']
    return names


def parse_payload(path):
    """`DB.oi["key"]=[[title, body], …]` ← (key, list) أو (None, None) لو الملف مش نص."""
    d = lzma.open(path).read().decode('utf-8', errors='replace')
    m = re.search(r'DB\.oi\["([^"]+)"\]\s*=\s*', d)
    if not m:
        return None, None
    key = m.group(1)
    body = d[m.end():]
    start = body.index('[')
    i = start
    depth = 0
    instr = False
    esc = False
    while i < len(body):
        c = body[i]
        if instr:
            if esc:
                esc = False
            elif c == '\\':
                esc = True
            elif c == '"':
                instr = False
        else:
            if c == '"':
                instr = True
            elif c == '[':
                depth += 1
            elif c == ']':
                depth -= 1
                if depth == 0:
                    break
        i += 1
    return key, json.loads(body[start:i + 1])


# ٢١ ديسمبر (قرار main): المتن لازم يدخل الفهرس، والحجم بيتحدد بالقياس مش بالتخمين.
# 0 = المتن كامل. أي رقم > 0 = أول N حرف من متن كل قسم — بلا ما نرمي أي قسم.
BODY_CAP = 0


def cap_body(b):
    return b[:BODY_CAP] if BODY_CAP > 0 and len(b) > BODY_CAP else b


def build_corpus(assets, names_path, out_path, only=None, routes=None, pairs_path=None):
    names = book_names(names_path)
    files = sorted(f for f in glob.glob(os.path.join(assets, '*.lzma')) if '_idx' not in os.path.basename(f))
    # 2026-12-12 (قرار main): ملف مسجّل في `tools/ORPHANS.tsv` بلا صف ظاهر بيتشحن ومش بيتفتح.
    # لو دخل فهرس البحث، المستخدم بيلاقي نتيجة ويضغط عليها وما بتفتحش — أسوأ من إنها ما تظهرش.
    # القاعدة: المشحون-غير-القابل-للفتح يخرج من البحث، مش يدخل خط أساس.
    _orph = set()
    _op = os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))), "tools", "ORPHANS.tsv")
    if os.path.isfile(_op):
        for _ln in open(_op, encoding="utf-8"):
            if not _ln.strip() or _ln.startswith("#"):
                continue
            _c = _ln.rstrip("\n").split("\t")
            _k = _c[0].strip()
            # بس اللي حالته `shipped-unreachable` — مش كل ORPHANS (فيه `superseded` و`alias`
            # وملفات مش lzma، وكلهم مالهمش علاقة بقرار البحث ده).
            _st = (_c[1].strip() if len(_c) > 1 else "")
            if _k.endswith(".lzma") and _st == "shipped-unreachable":
                _orph.add(_k)
    if _orph:
        _before = len(files)
        files = [f for f in files if os.path.basename(f) not in _orph]
        if _before != len(files):
            print("ORPHANS excluded from the search index: %d file(s) -> %s"
                  % (_before - len(files), sorted(os.path.basename(f) for f in glob.glob(os.path.join(assets, '*.lzma')) if os.path.basename(f) in _orph)))
    if routes:
        expected = {os.path.basename(v): k for k, v in routes.items()}
        actual = {os.path.basename(f) for f in files}
        missing = set(expected) - actual - _orph
        if missing:
            raise ValueError(f'Routing table has missing files: {sorted(missing)}')
        files = [f for f in files if os.path.basename(f) in expected]
    n = 0
    chars = 0
    per = {}
    skipped = []
    cnt = {}
    raw_bio = {}
    skipped_empty = 0
    hidden_empty = 0
    pairs_io = open(pairs_path, 'w', encoding='utf-8') if pairs_path else nullcontext()
    with open(out_path, 'w', encoding='utf-8') as out, pairs_io as source:

        for f in files:
            key, arr = parse_payload(f)
            if routes and key is not None:
                route = expected[os.path.basename(f)]
                if route != key and not (key == 'ojc' and re.fullmatch(r'ojc[1-9][0-9]*', route)):
                    raise ValueError(f'Route {route} disagrees with payload {key} in {f}')
                key = route
            if only is not None and key is not None and key not in only and os.path.basename(f)[:-5] not in only:
                skipped.append(os.path.basename(f) + ':not-in-keys')
                continue
            if key is None:
                if routes:
                    raise ValueError(f'Text route contains no parseable payload: {f}')
                skipped.append(os.path.basename(f))
                continue
            bn = names.get(key, key)
            for pair in arr:
                if not isinstance(pair, list) or len(pair) < 2 or not all(isinstance(v, str) for v in pair[:2]):
                    if routes:
                        raise ValueError(f'Malformed text pair for {key} in {f}')
                    continue
                t, x = pair[0], pair[1]
                if source is not None:
                    # Preserve tabs and line breaks losslessly across the JVM boundary.
                    source.write(f'{key}\t{t.encode().hex()}\t{x.encode().hex()}\n')
                h = heading(t) or heading(x)
                body = cl(t + ' ' + x)
                # BIO contract: marked pairs emit only spans >=40; unmarked pairs emit one explicit RAW row.
                if is_tarajim(key):
                    pos = [m.start() for m in MARK.finditer(body)]
                    if pos:
                        for i, p in enumerate(pos):
                            e = pos[i + 1] if i + 1 < len(pos) else len(body)
                            seg = body[p:e].strip()
                            if len(seg) < 40:
                                continue
                            c = cnt.get(key, 0)
                            cnt[key] = c + 1
                            out.write('\t'.join([key, bn, str(c), cl(clean(MARK.sub('', seg)[:120])), seg]) + '\n')
                            n += 1
                            chars += len(seg)
                            per[key] = per.get(key, 0) + 1
                        continue
                    raw_bio[key] = raw_bio.get(key, 0) + 1
                c = cnt.get(key, 0)
                cnt[key] = c + 1
                # 21 Dec (main): a section with both title and body empty has nothing to index.
                # It is dropped from the index, and the ordinal counter still advances so that
                # `ordinal` stays equal to the section's position in the source.
                # 21 Dec (main): a section with no body cannot answer anything — showing it means
                # the user taps through to an empty screen. It leaves the index; ordinals still
                # advance so `ordinal` stays equal to the section's position in the source.
                if not str(x).strip():
                    if not str(t).strip():
                        skipped_empty += 1
                    else:
                        hidden_empty += 1
                    continue
                out.write('\t'.join([key, bn, str(c), search_key(cl(h if h else t), body, assets), cap_body(body)]) + '\n')
                n += 1
                chars += len(cap_body(body))
                per[key] = per.get(key, 0) + 1
    return dict(files=len(files), docs=n, chars=chars, per=per, skipped=skipped, raw_bio=raw_bio, skipped_empty=skipped_empty, hidden_empty=hidden_empty)



# ---------- عنوان البحث: مفتاح لكل قسم ----------
# 2026-12-21 (قياس): ٣٨٬٤٩٨ قسمًا في الفهرس المشحون عنوانهم فاضي — وكلهم عنوانهم فاضي في المصدر
# كمان (صفر ضاع في البناء، `tools/bench/empty_titles.py`). و١٬٩٩٨ عنوان شكلهم نطاق آية (`18.1-7`)
# فمش بيلاقوا سؤال. القاعدة هنا بتحط **مفتاح بحث** لكل قسم من غير ما تلمس النص المعروض:
#   عنوان فاضي  ⇒ أول ١٢ كلمة من المتن.
#   نطاق آية    ⇒ اسم السورة قبله، والاسم من رقمه في `quran.js`.
VERSE_RANGE = re.compile(r'^\s*(\d{1,3})\s*[\.\-]\s*\d')
KEY_WORDS = 12
SURA_NAMES = {}


def load_sura_names(assets):
    """اسم السورة من رقمها — من `quran.js` نفسه، مش جدول مكتوب بالإيد."""
    if SURA_NAMES:
        return SURA_NAMES
    path = None
    d = os.path.abspath(assets)
    for _ in range(5):
        cand = os.path.join(d, 'quran.js')
        if os.path.isfile(cand):
            path = cand
            break
        d = os.path.dirname(d)
    if path is None:
        return SURA_NAMES
    try:
        s = open(path, encoding='utf-8').read()
    except OSError:
        return SURA_NAMES
    for m in re.finditer(r'\{\s*"n"\s*:\s*(\d{1,3})\s*,\s*"name"\s*:\s*"([^"]+)"', s):
        SURA_NAMES[int(m.group(1))] = m.group(2)
    return SURA_NAMES


def search_key(title, body, assets):
    """مفتاح البحث للقسم: العنوان لو موجود، وإلا أول كلمات المتن، ونطاق الآية باسم سورته."""
    k = title
    if not k:
        k = ' '.join(cl(body).split()[:KEY_WORDS])
    m = VERSE_RANGE.match(k)
    if m:
        nm = load_sura_names(assets).get(int(m.group(1)))
        if nm:
            k = nm + ' ' + k
    return k


# ---------- ٢ · البناء ----------

CORE = ['SearchNorm.kt', 'SearchIndex.kt', 'SearchEngine.kt']


def find_kotlinc(explicit):
    k = explicit or os.environ.get('KOTLINC') or shutil.which('kotlinc')
    if not k:
        sys.exit('مفيش kotlinc. حدّده بـ--kotlinc أو $KOTLINC.')
    return k


def compile_builder(tree, kotlinc, work):
    classes = os.path.join(work, 'classes')
    os.makedirs(classes, exist_ok=True)
    srcs = [os.path.join(tree, 'core/src/main/kotlin/zadcore', f) for f in CORE]
    srcs.append(os.path.join(tree, 'tools/SearchIndexBuild.kt'))
    for s in srcs:
        if not os.path.exists(s):
            sys.exit('مصدر ناقص: %s' % s)
    r = subprocess.run([kotlinc, '-nowarn', '-d', classes] + srcs, capture_output=True, text=True)
    if r.returncode != 0:
        sys.exit('فشل ترجمة الباني:\n' + (r.stderr or r.stdout)[-2000:])
    stdlib = os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(kotlinc))), 'lib', 'kotlin-stdlib.jar')
    cp = classes + (os.pathsep + stdlib if os.path.exists(stdlib) else '')
    return cp


def run_builder(cp, docs, out, tmp, text='both', store_title=True, title_cap=40):
    r = subprocess.run([os.environ.get('JAVA', 'java'), os.environ.get('ZSI_BUILD_HEAP', '-Xmx2g'), '-Dfile.encoding=UTF-8', '-cp', cp,
                        'SearchIndexBuildKt', '--docs', docs, '--out', out, '--tmp', tmp, '--text', text,
                        '--store-title', 'true' if store_title else 'false', '--title-cap', str(title_cap)],
                       capture_output=True, text=True)
    if r.returncode != 0:
        sys.exit('فشل بناء الفهرس:\n' + (r.stderr or r.stdout)[-2000:])
    return r.stdout.strip()


def gzip_index(raw, gz_path):
    with open(raw, 'rb') as fi, gzip.GzipFile(filename='', mode='wb', fileobj=open(gz_path, 'wb'),
                                              compresslevel=9, mtime=0) as fo:
        shutil.copyfileobj(fi, fo)


def xz_index(raw, xz_path):
    """2026-12-13 (قياس): نفس الفهرس بـxz بدل gzip — 6,726,783 → 4,961,312 بايت في الـAPK (−1,765,471).
    القرار: الزيادة في أول فك ضغط +0.21 ث مرة واحدة بعد التثبيت. الـdecoder (org.tukaani:xz) مشحون أصلًا."""
    with open(raw, 'rb') as fi, open(xz_path, 'wb') as fo:
        fo.write(lzma.compress(fi.read(), format=lzma.FORMAT_XZ,
                               preset=9 | lzma.PRESET_EXTREME))


def md5(path):
    h = hashlib.md5()
    with open(path, 'rb') as f:
        for b in iter(lambda: f.read(1 << 20), b''):
            h.update(b)
    return h.hexdigest()


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--tree', default=os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
    ap.add_argument('--assets', default=None, help='افتراضي: <tree>/app/src/main/assets/data/oi_lz')
    ap.add_argument('--names', default=None, help='افتراضي: <tree>/app/src/main/assets/oi_books.json')
    ap.add_argument('--work', default=None, help='افتراضي: <tree>/build/search_index')
    # 2026-12-12 (وكيل البحث): صفوف جاهزة تتضاف لـdocs.tsv قبل البناء — الكتب الـ١٦ اللي
    # محوّلها tools/extra_books_docs.py. مفيش فلاج = صفر تغيير في السلوك.
    ap.add_argument('--extra-docs', action='append', default=[],
                    help='ملفات صفوف تتضاف لـdocs.tsv قبل البناء (يتكرر)')
    ap.add_argument('--docs-only', action='store_true')
    # 2026-12-21 (قرار main): `tools/index_meta.tsv` كان مكتوب بالإيد، فـ`gate_index_fresh` كان بيقارن
    # رقم مكتوب بالإيد برقم مكتوب بالإيد. الباني هو اللي بيعرف عدد الأقسام — بقى هو اللي يكتب الصف.
    ap.add_argument('--write-meta', default=None, help='اكتب صف tools/index_meta.tsv من الأرقام المقاسة في البناء ده')
    ap.add_argument('--verify-source', action='store_true', help='check JVM source projection and every ZSI1 row')
    ap.add_argument('--check', action='store_true', help='قارن بالبصمة المثبّتة في tools/oi_search.idx.md5')
    ap.add_argument('--text', default='title', choices=['title', 'body', 'both'])
    ap.add_argument('--body-cap', type=int, default=0,
                    help='أقصى حروف من متن كل قسم تدخل الفهرس (0 = كامل). الحجم بيتحدد من القياس في CI')
    ap.add_argument('--title-cap', type=int, default=40, help='أول كام حرف من العنوان يتخزن في جدول المستندات (0 = كامل)')
    ap.add_argument('--no-store-title', action='store_true')
    ap.add_argument('--kotlinc', default=None)
    ap.add_argument('--keys', default=None,
                    help='ملف مفاتيح (مفتاح في كل سطر، أو جدول zsi_keys.tsv) — الفهرس يتبني من المفاتيح دي بس')
    a = ap.parse_args()
    global BODY_CAP
    BODY_CAP = a.body_cap

    tree = os.path.abspath(a.tree)
    assets = a.assets
    if not assets:
        for cand in ('app/src/main/assets/vol/data/oi_lz', 'app/src/main/assets/data/oi_lz'):
            if os.path.isdir(os.path.join(tree, cand)):
                assets = os.path.join(tree, cand)
                break
    names = a.names or os.path.join(tree, 'app/src/main/assets/oi_books.json')
    work = os.path.abspath(a.work or os.path.join(tree, 'build/search_index'))
    os.makedirs(work, exist_ok=True)
    docs = os.path.join(work, 'docs.tsv')

    only = None
    routes = {}
    if a.keys:
        only = {l.split('\t')[0].strip() for l in open(a.keys, encoding='utf-8')
                if l.strip() and not l.startswith('#')}
        # عمود الكتاب الفاضي **مش** معناه «مش قابل للفتح»: التطبيق بيفتح المفتاح من ملفه ويعرضه
        # باسم مؤقت «كتاب غير مسمّى · <المفتاح>» (ZsiBooks.entry → rawSections → unknownName)،
        # والقاعدة الموثقة هناك: «نتيجة مجهولة المصدر أنفع من لا نتيجة».
        # فالمعيار الحقيقي للفتح = الملف موجود. المفاتيح دي بتتطبع بالاسم العربي عشان تتحوّل
        # لمدخل كتالوج، ومش بتوقف البناء؛ واللي بيوقف البناء = مسار ملفه مش موجود.
        placeholder = []
        for line in open(a.keys, encoding='utf-8'):
            if not line.strip() or line.startswith('#'):
                continue
            fields = line.rstrip('\n').split('\t')
            if len(fields) >= 4 and fields[3].startswith('data/oi_lz/'):
                if len(fields) < 2 or not fields[1].strip():
                    placeholder.append(fields[0])
                if fields[0] in routes or fields[3] in routes.values():
                    raise ValueError(f'Duplicate search route: {fields[0]} {fields[3]}')
                routes[fields[0]] = fields[3]
        print('KEYS filter=%d routes=%d placeholder=%d' % (len(only), len(routes), len(placeholder)))
        if placeholder:
            book_name = {}
            try:
                for b in json.load(open(names, encoding='utf-8'))['books']:
                    if b.get('key'):
                        book_name[b['key']] = b.get('name') or ''
            except Exception:
                pass
            for k in placeholder:
                base = k.rstrip('0123456789')
                print('  PLACEHOLDER-KEY %s\t%s' % (k, book_name.get(k) or book_name.get(base) or '(مش في الكتالوج)'))
        # مسار الملف في الجدول نسبي لجذر الأصول (`.../assets/vol`)، و`assets` هو مجلد `data/oi_lz` نفسه.
        root = assets[:-len('/data/oi_lz')] if assets.endswith('/data/oi_lz') else os.path.dirname(assets)
        missing = sorted(f for f in routes.values() if not os.path.exists(os.path.join(root, f)))
        if missing:
            for f in missing[:10]:
                print('  MISSING-FILE %s' % f)
            ap.error('مسارات بحث ملفها مش موجود (%d) — المستخدم بيشوف نتيجة وما بيقدرش يفتحها.' % len(missing))
    pairs = os.path.join(work, 'raw_pairs.tsv') if a.verify_source else None
    if a.verify_source and (a.docs_only or not routes or a.extra_docs or a.text != 'title' or a.no_store_title):
        ap.error('--verify-source requires an LZMA routing table and the normal title-only index build')
    st = build_corpus(assets, names, docs, only, routes, pairs)
    print('RAW_BIO total=%d keys=%s' % (sum(st['raw_bio'].values()), st['raw_bio']))
    print('SKIPPED_EMPTY=%d' % st.get('skipped_empty', 0))
    print('HIDDEN_EMPTY=%d' % st.get('hidden_empty', 0))
    print('CORPUS files=%d docs=%d chars=%d bytes=%d md5=%s' % (st['files'], st['docs'], st['chars'],
                                                               os.path.getsize(docs), md5(docs)))
    print('CORPUS books=%d unparsed=%d' % (len(st['per']), len(st['skipped'])))
    print('CORPUS per_book=' + ' '.join('%s:%d' % (k, v) for k, v in sorted(st['per'].items(), key=lambda x: -x[1])))
    for _p in a.extra_docs:
        with open(docs, 'a', encoding='utf-8') as _out, open(_p, encoding='utf-8') as _src:
            shutil.copyfileobj(_src, _out)
        print('EXTRA_DOCS added=%s total=%d' % (_p, os.path.getsize(docs)))
    if a.docs_only:
        return 0

    kotlinc = find_kotlinc(a.kotlinc)
    cp = compile_builder(tree, kotlinc, work)
    raw = os.path.join(work, 'oi_search.idx')
    build_out = run_builder(cp, docs, raw, os.path.join(work, 'tmp'), a.text, not a.no_store_title, a.title_cap)
    print(build_out)
    if pairs:
        gate = [os.path.join(tree, 'tools', 'ZsiSourceParity.kt'),
                os.path.join(tree, 'core/src/main/kotlin/zadcore/ZsiDocs.kt')]
        classes = cp.split(os.pathsep)[0]
        subprocess.run([kotlinc, '-cp', cp, '-d', classes, *gate], check=True)
        subprocess.run([os.environ.get('JAVA', 'java'), '-Xmx480m', '-cp', cp, 'ZsiSourceParityKt',
                        pairs, docs, raw, str(a.title_cap)], check=True)
        os.unlink(pairs)  # Do not include an extracted text copy in build artifacts.
    gz = os.path.join(work, 'oi_search.idx.gz')
    gzip_index(raw, gz)
    xz = os.path.join(work, 'oi_search.idx.xz')
    xz_index(raw, xz)
    # بصمة الأصل المشحون — بيقراها ZsiIndex وقت التشغيل عشان يعرف إن المفكوك في filesDir
    # بتاع نسخة قديمة فيشيله ويفك من جديد. رقم من البناء، مش مكتوب بالإيد في الكود.
    stamp = os.path.join(work, 'oi_search.stamp')
    with open(stamp, 'w', encoding='utf-8') as f:
        f.write(md5(gz) + '\n')
    print('STAMP ' + md5(gz) + ' oi_search.stamp')
    print('INDEX raw=%d bytes raw_md5=%s' % (os.path.getsize(raw), md5(raw)))
    print('INDEX gz=%d bytes gz_md5=%s' % (os.path.getsize(gz), md5(gz)))
    print('INDEX xz=%d bytes xz_md5=%s' % (os.path.getsize(xz), md5(xz)))

    if a.write_meta:
        import hashlib as _h, re as _re
        m = _re.search(r'BUILD docs=(\d+) terms=(\d+) pairs=(\d+) bytes=(\d+)', build_out)
        if not m:
            print('META_FAIL مش لاقي سطر BUILD في مخرج الباني — مش هكتب صف بأرقام مخمّنة')
            return 1
        gz_sha = _h.sha256(open(gz, 'rb').read()).hexdigest()
        row = [
            '# أرقام فهرس البحث المشحون — بيتحقق منها tools/gate_index_fresh.py (sections(index) >= sections(corpus))',
            '# المصدر: tools/search_index_build.py --write-meta · القياس: من البناء نفسه، مفيش رقم مكتوب بالإيد',
            '\t'.join(['corpus_sha', 'sections_corpus', 'sections_index', 'terms', 'pairs', 'bytes_raw',
                       'bytes_gzip', 'sha256_index', 'built_by', 'config']),
            '\t'.join([md5(docs), str(st['docs']), m.group(1), m.group(2), m.group(3),
                       str(os.path.getsize(raw)), str(os.path.getsize(gz)), gz_sha,
                       'SearchIndexBuildKt', '--text %s --store-title %s --title-cap %d'
                       % (a.text, str(not a.no_store_title).lower(), a.title_cap)]),
        ]
        with open(a.write_meta, 'w', encoding='utf-8') as f:
            f.write('\n'.join(row) + '\n')
        print('META wrote=%s sections_corpus=%s sections_index=%s' % (a.write_meta, st['docs'], m.group(1)))

    pin_path = os.path.join(tree, 'tools/oi_search.idx.md5')
    if a.check:
        if not os.path.exists(pin_path):
            print('CHECK لا بصمة مثبّتة في %s — اكتبها من بناء مقبول.' % pin_path)
            return 1
        pin = {}
        for line in open(pin_path, encoding='utf-8'):
            line = line.strip()
            if line and not line.startswith('#'):
                parts = line.split()
                if len(parts) == 2:
                    pin[parts[1]] = parts[0]
        bad = []
        for name, path in (('oi_search.idx', raw), ('oi_search.idx.gz', gz), ('oi_search.idx.xz', xz), ('docs.tsv', docs)):
            want = pin.get(name)
            got = md5(path)
            print('CHECK %s want=%s got=%s %s' % (name, want, got, 'OK' if want == got else 'DRIFT'))
            if want != got:
                bad.append(name)
        if bad:
            print('CHECK FAIL — الفهرس مش مطابق للبصمة المثبّتة: ' + ', '.join(bad))
            return 1
        print('CHECK PASS')
    return 0


if __name__ == '__main__':
    sys.exit(main())
