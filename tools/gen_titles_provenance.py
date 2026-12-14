#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""مولّد `tools/TITLES_PROVENANCE.tsv` — كل عنوان بيتسند لسطر في مصدره، أو يتعلن بلا سطر.

القاعدة (2026-12-14): **مفيش قيمة بتتكتب من غير قراءة سطر من المصدر.** لكل قسم مشحون:
`ملف · فهرس · رقم السطر في المصدر · sha256 للسطر · العنوان · سند-المتن-الفاضي`.

**مش پارسر جديد.** بيستخدم `tools/build_oi_part.py` نفسه: `parse()` و`strip_markup()` ونفس
تنقية العنوان (`AUTO|EDITOR|CHECK`) عشان العنوان المشحون والمصدر يتقارنوا بنفس الشكل.
مطابقة العنوان بسطر المصدر **بالترتيب** (طابور لكل عنوان): العنوان المتكرر بيتستهلك مرة واحدة.

الملفات اللي مالهاش مصدر في البيئة: **`UNMEASURED` بالاسم**، ومش بتتكتب صفوف كاذبة.

  python3 tools/gen_titles_provenance.py --tree . --sources /tmp/sources --out tools/TITLES_PROVENANCE.tsv
  python3 tools/gen_titles_provenance.py --tree . --sources … --check     # ٠ = صفر فرق بايت
  python3 tools/gen_titles_provenance.py --tree . --sources … --report    # التقسيم التلاتي بلا كتابة

كود الخروج: ٠ = اتكتب/متزامن · ١ = `--check` لقى فرق · ٢ = صفر ملفات مقيسة (مش PASS).
"""
import argparse, collections, hashlib, io, json, lzma, os, re, sys

HERE = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
sys.path.insert(0, os.path.join(HERE, 'tools'))
import build_oi_part as B

IDS = re.compile(r'([0-9]{4}[A-Z][A-Za-z]+\.[A-Za-z]+\.[A-Za-z0-9]+-ara\d)')
VOLMARK = re.compile(r'^\[الجزء\s*[٠-٩0-9]+\]$')
PAGETITLE = re.compile(r'^\s*[٠-٩0-9]*\s*\(|PageV\d+P\d+')


_FAST = re.compile(r'^(?![#\s])(?!.*\b(?:AUTO|EDITOR|CHECK)\b)(?!.*\s\s)')


def clean_title(t):
    t = t or ''
    if _FAST.match(t):                 # مسار سريع: الأغلبية الساحقة عناوين نظيفة أصلًا
        return t if t == t.strip() else t.strip()
    t = B.TITLE_MARK_ANY.sub(' ', t)
    t = B.TITLE_HASH.sub('', t)
    return ' '.join(t.split())


def index_path(index_dir, src):
    return os.path.join(index_dir, os.path.basename(src) + '.idx')


def build_index_file(src, index_dir):
    """فهرس مصدر واحد على القرص: `عنوان<TAB>رقم السطر` لكل سطر غير فاضي، بلا شرط `#`.

    البناء مرة واحدة ويتعاد استخدامه في كل تشغيل — عشان الفهرسة الكاملة متبقاش هي العائق.
    """
    text = io.open(src, encoding='utf-8', errors='replace').read()
    out = []
    for i, l in enumerate(text.split('\n'), 1):
        if not l.strip():
            continue
        h = re.sub(r'^#+\s*\|*\s*', '', l).strip()
        k = clean_title(h)
        if k:
            k = k.replace('\t', ' ')
            out.append('%s\t%d' % (k, i))
            if len(k) > 40:                      # مطابقة بالبادئة: العنوان المشحون مقصوص عند ١٢٠
                out.append('%s\t%d' % (k[:40], i))
        # علامة صفحة بنص: `### $ 21 - <نص>`. الباني القديم كان بياخد أول ١٢٠ حرف عنوانًا،
        # فالعنوان المشحون بادئة لنص العلامة — لازم يتفهرس النص نفسه كمان.
        mp = B.PAGE_NUM.match(h)
        if mp:
            rest = clean_title(B.strip_markup(h[mp.end():]).strip()).replace('\t', ' ')
            if rest:
                out.append('%s\t%d' % (rest, i))
                out.append('%s\t%d' % (rest[:40], i))
                out.append('%s\t%d' % (rest[:120], i))
    os.makedirs(index_dir, exist_ok=True)
    tmp = index_path(index_dir, src) + '.tmp'
    io.open(tmp, 'w', encoding='utf-8', newline='\n').write('\n'.join(out) + '\n')
    os.replace(tmp, index_path(index_dir, src))
    return len(out)


def load_index(src, index_dir):
    p = index_path(index_dir, src)
    q = collections.defaultdict(collections.deque)
    lines = None
    if not os.path.isfile(p):
        return None, None
    for row in io.open(p, encoding='utf-8'):
        t, _, n = row.rstrip('\n').rpartition('\t')
        if n.isdigit():
            q[t].append(int(n) - 1)
    return q, None


def source_index(path, index_dir=None):
    if index_dir:
        q, _ = load_index(path, index_dir)
        if q is not None:
            text = io.open(path, encoding='utf-8', errors='replace').read()
            return q, text.split('\n')
    """فهرس سطور المصدر: نص السطر المنزوع العلامات ← مواضع السطور (بالترتيب).

    ملاحظة (WIP): النسخة دي بتفهرس سطور `###`/علامة صفحة بس. القياس على asbahan01 بيقول إن
    **كل** عناوينه (٢٠٩٠) موجودة نصًا في المصدر لكن ٥٧ ألف عنوان في الشجرة ما بيلاقوش سطر
    بالفهرس ده ⇒ المطابقة نفسها محتاجة تتوسّع (سطر متن `#` كمان، ومؤشر متحرك) قبل ما الرقم يطلع.
    """
    text = io.open(path, encoding='utf-8', errors='replace').read()
    lines = text.split('\n')
    q = collections.defaultdict(collections.deque)
    for i, l in enumerate(lines):
        if not l.strip():
            continue
        if l.startswith('#'):
            # كل سطر يبدأ بـ`#` (بأي مستوى) — مش `### |` بس. ملفات اتبنت بقاعدة أقدم عناوينها
            # طلعت من سطور متن `#`، فحصر الفهرس في `### |` كان بيرميها ويطلّع «غياب» كاذب.
            h = re.sub(r'^#+\s*\|*\s*', '', l).strip()
            if h:
                q[clean_title(h)].append(i)
                q[clean_title(B.strip_markup(h))].append(i)
        if B.PAGE.match(l):
            m = B.PAGE_NUM.match(l)
            rest = l[m.end():].strip() if m else ''
            if rest:
                q[clean_title(B.strip_markup(rest))].append(i)
    return q, lines


def load_shipped(path):
    raw = lzma.decompress(open(path, 'rb').read(), format=lzma.FORMAT_AUTO).decode('utf-8', 'replace')
    m = re.search(r'DB\.oi\["([^"]+)"\]=', raw)
    if not m:
        return None, None
    return m.group(1), json.loads(raw[m.end():].rstrip().rstrip(';'))


def build(tree, sources, index_dir=''):
    books = {b['key']: b for b in json.load(
        open(os.path.join(tree, 'app/src/main/assets/oi_books.json'), encoding='utf-8'))['books']}
    d = os.path.join(tree, 'app/src/main/assets/vol/data/oi_lz')
    files = sorted(f for f in os.listdir(d) if f.endswith('.lzma') and '_idx' not in f)
    src_files = []
    for s in sources:
        if os.path.isdir(s):
            src_files += [os.path.join(s, f) for f in os.listdir(s)]
    rows = []
    scanned = 0
    unmeasured = []
    stat = collections.Counter()
    absent = collections.Counter()
    # تجميع بالمصدر: الكتاب متعدد المجلدات بيستخدم نفس المصدر ٣٠ مرة. فهرس واحد لكل مصدر
    # وبيتفضّي بعده — الكاش العام كان بيبلع ١.٦ جيجا نص وبيتقفل OOM.
    by_src = collections.OrderedDict()
    meta = {}
    for fn in files:
        key, _arr = load_shipped(os.path.join(d, fn))
        b = books.get(key)
        k2 = key or ''
        while b is None and k2 and k2[-1].isdigit():
            k2 = k2[:-1]
            b = books.get(k2)
        ids = IDS.findall(str((b or {}).get('lic') or ''))
        path = next((p for i in ids for p in src_files if os.path.basename(p).startswith(i)), None)
        if not path:
            unmeasured.append(fn)
            continue
        by_src.setdefault(path, []).append(fn)
    for path, items in by_src.items():
        q, lines = source_index(path, index_dir or None)
        for fn in items:
            _k, arr = load_shipped(os.path.join(d, fn))   # ملف ملف: مصفوفة واحدة في الرام
            scanned += 1
            for i, it in enumerate(arr):
                if not isinstance(it, list) or len(it) < 2:
                    continue
                t = (it[0] or '').strip()
                if not t:
                    continue
                k = clean_title(t)
                dq = q.get(k)
                if not dq and ' · ' in t:
                    dq = q.get(clean_title(t.split(' · ')[-1]))
                if not dq and len(k) >= 25:
                    dq = q.get(k[:40]) if len(k) > 40 else q.get(k)
                if dq:
                    ln = dq.popleft()
                    esrc = 1 if not (it[1] or '').strip() else 0
                    rows.append(('vol/data/oi_lz/' + fn, i, ln + 1,
                                 hashlib.sha256(lines[ln].encode('utf-8')).hexdigest(), t, esrc))
                    stat['traced'] += 1
                else:
                    stat['untraced'] += 1
                    if VOLMARK.match(t):
                        stat['مجلد_مولّد'] += 1
                    elif PAGETITLE.search(t):
                        stat['علامة_صفحة'] += 1
                    else:
                        stat['غياب_حقيقي'] += 1
                        absent[(fn, t[:40])] += 1
        del q, lines
    return rows, files, scanned, unmeasured, stat, absent


def render(rows):
    return '\n'.join('%s\t%d\t%d\t%s\t%s\t%d' % r for r in rows) + '\n'


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--tree', default='.')
    ap.add_argument('--sources', action='append', default=[])
    ap.add_argument('--out', default=os.path.join('tools', 'TITLES_PROVENANCE.tsv'))
    ap.add_argument('--check', action='store_true')
    ap.add_argument('--report', action='store_true')
    ap.add_argument('--index-dir', default='')
    ap.add_argument('--build-index', type=int, default=0)
    a = ap.parse_args()
    if not a.sources:
        print('مدخل ناقص: --sources مطلوب (مصادر OpenITI) — مفيش قياس', file=sys.stderr)
        return 2
    if a.build_index:
        srcs = []
        for sd in a.sources:
            if os.path.isdir(sd):
                srcs += [os.path.join(sd, f) for f in sorted(os.listdir(sd))]
        todo = [x for x in srcs if not os.path.isfile(index_path(a.index_dir, x))]
        n = 0
        for x in todo[:a.build_index]:
            build_index_file(x, a.index_dir)
            n += 1
        left = len(todo) - n
        print('INDEX built=%d · باقي=%d من %d مصدر' % (n, left, len(srcs)))
        return 0 if left else 0
    rows, files, scanned, unmeasured, stat, absent = build(a.tree, a.sources, a.index_dir)
    print('SCANNED=%d files of %d' % (scanned, len(files)))
    print('عناوين: مسنودة=%d · بلا سطر=%d (مجلد_مولّد=%d · علامة_صفحة=%d · **غياب_حقيقي=%d**)'
          % (stat['traced'], stat['untraced'], stat['مجلد_مولّد'], stat['علامة_صفحة'], stat['غياب_حقيقي']))
    if unmeasured:
        print('UNMEASURED %d ملف بلا مصدر في البيئة (أول ٦): %s'
              % (len(unmeasured), ', '.join(unmeasured[:6])))
    if absent:
        print('أمثلة غياب حقيقي: ' + ' · '.join('%s «%s»' % (f, t) for f, t in list(absent)[:5]))
    if a.report:
        return 0
    if scanned == 0:
        print('صفر ملف مقيس — مش PASS', file=sys.stderr)
        return 2
    want = render(rows)
    p = os.path.join(a.tree, a.out)
    have = io.open(p, encoding='utf-8').read() if os.path.isfile(p) else ''
    if a.check:
        if have == want:
            print('PASS — الأثر متزامن (%d صف)' % len(rows))
            return 0
        hl = set(have.splitlines())
        first = next((l for l in want.splitlines() if l not in hl), '')
        print('FAIL — الأثر متأخر: %d صف متوقّع مقابل %d موجود · أول فرق: %s'
              % (len(rows), len(hl), first[:90]))
        return 1
    io.open(p, 'w', encoding='utf-8', newline='\n').write(want)
    print('كتبت %s · %d صف' % (p, len(rows)))
    return 0


if __name__ == '__main__':
    sys.exit(main())
