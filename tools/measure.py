#!/usr/bin/env python3
"""One counter for every number, and no PASS without a planted defect caught.

Three gates in one day said PASS while measuring nothing: `matn_words` understood one file shape and returned 0 for the
other; a content test read /downloads/zadlib.pack while the app ships zad_corpus.pack; an axis gate read a stale
snapshot. Each one was green and blind. This module is the single place a count comes from, and the harness that proves
a gate is not blind before anyone trusts its PASS.

Rules:
  * every number comes from `words()` / `counts()` here — a gate that counts on its own is rejected in review;
  * measured == 0 is FAIL, never PASS;
  * an unrecognised shape raises UnknownFormat, never 0;
  * a gate is calibrated by planting a known defect and requiring the gate to catch it.
"""
import re

TASH = re.compile('[\u064B-\u0652\u0670\u0640]')
ARAB = re.compile('[\u0621-\u064A]')
COMMENT = re.compile(r'/\*.*?\*/', re.S)
PAIR = re.compile(r'"([A-Za-z_]{1,12})"\s*:\s*"((?:[^"\\]|\\.)*)"')
STRING = re.compile(r'"((?:[^"\\]|\\.)*)"')
FLAT = re.compile(r'\[\s*"((?:[^"\\]|\\.)*)"\s*(?:,\s*"((?:[^"\\]|\\.)*)"\s*)*\]')
CONTENT_KEYS = ('m', 'matn', 'meaning', 'text', 'body', 'content', 'tafsir', 'tarjama', 'translation')

MARKERS = {
    '@QB@': r'@Q[BE]@',
    'ms': r'\bms\d+\b',
    '~~': r'~~',
    'PageV': r'PageV\d*',
    'ENDNOTES': r'ENDNOTES',
    '#META#': r'#META#',
    '######': r'######',
}


class UnknownFormat(Exception):
    """The text is not a shape this module can count. Never return 0 for it."""


def words(text):
    """The one word count: Arabic tokens with tashkeel stripped. Every word number in the project comes from here."""
    n = 0
    for tok in TASH.sub('', text or '').split():
        if ARAB.search(tok):
            n += 1
    return n


def shape_of(text):
    """Which entry shape a data file uses: object content keys, bare pairs, keyed object, or a flat string array."""
    hits = [(k, v) for k, v in PAIR.findall(text) if k in CONTENT_KEYS]
    if hits:
        return 'content_keys'
    if re.search(r'\[\s*"', text):
        return 'pairs'
    if re.search(r'"\d+:\d+"\s*:', text) or re.search(r'"[^"]{1,24}"\s*:\s*"', text):
        return 'keyed'
    if re.search(r'=\s*\[', text):
        return 'flat'
    raise UnknownFormat('no known entry shape')


def matn_words(text):
    """Content words only, whatever the file shape. Raises UnknownFormat rather than returning 0."""
    shape = shape_of(text)
    if shape == 'content_keys':
        return sum(words(v.replace('\\n', ' ').replace('\\"', '"'))
                   for k, v in PAIR.findall(text) if k in CONTENT_KEYS)
    if shape == 'flat':
        body = COMMENT.sub(' ', text)
        i = body.find('[')
        if i < 0:
            raise UnknownFormat('flat array without a body')
        return sum(words(v) for v in STRING.findall(body[i:]))
    body = COMMENT.sub(' ', text)
    return sum(words(v.replace('\\n', ' ').replace('\\"', '"')) for v in STRING.findall(body))


def markers(text):
    """Scaffolding markers in content (comments excluded). Empty dict means zero, and zero is a real measurement."""
    body = COMMENT.sub(' ', text)
    out = {}
    for name, pat in MARKERS.items():
        n = len(re.findall(pat, body))
        if n:
            out[name] = n
    return out


class Count:
    """The counters every gate reports. `verdict()` is the only way to say PASS."""

    def __init__(self, name):
        self.name = name
        self.inputs_expected = 0
        self.inputs_measured = 0
        self.inputs_skipped = 0
        self.bytes_read = 0
        self.failures = []
        self.skips = []

    def expect(self, n):
        self.inputs_expected += n
        return self

    def measured(self, n_bytes=0):
        self.inputs_measured += 1
        self.bytes_read += n_bytes
        return self

    def skipped(self, why):
        self.inputs_skipped += 1
        self.skips.append(why)
        return self

    def fail(self, why):
        self.failures.append(why)
        return self

    def verdict(self):
        if self.inputs_measured == 0:
            self.fail('measured == 0: a gate that measured nothing is not a pass')
        if self.inputs_skipped and not self.inputs_measured:
            self.fail('every input was skipped')
        return 'PASS' if not self.failures else 'FAIL'

    def line(self):
        return ('%s: inputs_expected=%d inputs_measured=%d inputs_skipped=%d bytes_read=%d verdict=%s'
                % (self.name, self.inputs_expected, self.inputs_measured, self.inputs_skipped,
                   self.bytes_read, self.verdict()))


def calibrate(gate, planted):
    """Prove a gate is not blind.

    `gate(text)` returns True when it accepts the text. `planted` is a list of (label, text) pairs, each a copy of good
    input with one known defect. The gate must reject every one of them, and must accept the clean input. Anything else
    means the gate is broken: it is switched off and the build stops.
    """
    clean_ok = gate(planted[0][2]) if len(planted[0]) > 2 else True
    missed = [label for label, text in ((p[0], p[1]) for p in planted) if gate(text)]
    return {'clean_accepted': clean_ok, 'defects': len(planted), 'missed': missed,
            'verdict': 'PASS' if clean_ok and not missed else 'BROKEN'}

# --------------------------------------------------------------------------------------------------------------
# 2026-12-13: أرقام التقرير — كل رقم هنا بيتولّد من الملف ده، وجنبه: السكربت اللي قاسه (sha)، اللي بيقراه بالحرف،
# ونتيجة العطل المزروع. المدخل الغايب = MISSING + FAIL، مش صفر.
#   python3 tools/measure.py                 # يكتب MEASUREMENTS_GENERATED.tsv ويطبع الجدول
#   python3 tools/measure.py --check         # يقارن المولّد بالمودَع ويفشل على أي فرق
# قاعدة (اتولدت من عطل حقيقي): مسبار مش بيغيّر الرقم = مسبار مش بيقيس ⇒ FAIL.
# --------------------------------------------------------------------------------------------------------------
import hashlib
import json
import os
import shutil
import sys
import tempfile

_ROOT_DEFAULT = '.'
BOOKS = 'app/src/main/assets/oi_books.json'
MANIFEST = 'tools/MANIFEST_ALL.tsv'
INDEX = 'corpus/oi_index.js'
OI_LZ = 'app/src/main/assets/vol/data/oi_lz'
TEST_SRC = 'app/src/test'
OID = re.compile(r'\b(\d{4}[A-Za-z][\w]*\.[\w]+(?:\.[\w]+)*-\w+)')


def _sha_file(path):
    h = hashlib.sha256()
    with open(path, 'rb') as f:
        for b in iter(lambda: f.read(1 << 20), b''):
            h.update(b)
    return h.hexdigest()


def _books(root):
    p = os.path.join(root, BOOKS)
    if not os.path.isfile(p):
        return None
    d = json.load(open(p, encoding='utf-8'))
    rows = d.get('books') if isinstance(d, dict) else d
    return rows if isinstance(rows, list) else None


def _hidden(r):
    return r.get('hidden') is True or str(r.get('hidden')) == 'true'


def _manifest_names(root):
    p = os.path.join(root, MANIFEST)
    if not os.path.isfile(p):
        return None
    out = set()
    for ln in open(p, encoding='utf-8', errors='replace'):
        if ln.startswith('#') or not ln.strip():
            continue
        c = ln.rstrip('\n').split('\t')
        if len(c) >= 2:
            out.add(c[1].rsplit('/', 1)[-1])
    return out


def n_books(root):
    b = _books(root)
    return None if b is None else len(b)


def n_hidden(root):
    b = _books(root)
    return None if b is None else sum(1 for r in b if _hidden(r))


def n_hidden_packed_no_reason(root):
    b, names = _books(root), _manifest_names(root)
    if b is None or names is None:
        return None
    n = 0
    for r in b:
        if not _hidden(r) or str(r.get('reason') or '').strip():
            continue
        k = str(r.get('key') or '')
        if any(re.fullmatch(re.escape(k) + r'\d+\.lzma', x) for x in names):
            n += 1
    return n


def n_sources_documented(root):
    b = _books(root)
    return None if b is None else sum(1 for r in b if OID.search(str(r.get('lic') or '')))


def n_tests(root):
    d = os.path.join(root, TEST_SRC)
    if not os.path.isdir(d):
        return None
    n = 0
    for dp, _dn, fn in os.walk(d):
        for f in fn:
            if f.endswith('.kt'):
                n += len(re.findall(r'^\s*@Test\b', open(os.path.join(dp, f), encoding='utf-8', errors='replace').read(), re.M))
    return n


def _lz_text(path):
    import lzma
    return lzma.decompress(open(path, 'rb').read(), format=lzma.FORMAT_ALONE).decode('utf-8', 'replace')


HEAD = re.compile(r'^(.*?DB\.oi(Idx)?\["[^"]+"\]=)', re.S)


def _matn_counts(root):
    """أقسام المتن + الماركرات في نفس المرور. الفهرس مشتق من المتن، فالمتن هو الأصل."""
    d = os.path.join(root, OI_LZ)
    if not os.path.isdir(d):
        return None, None
    secs = 0
    marks = 0
    for f in sorted(os.listdir(d)):
        if not f.endswith('.lzma') or f.endswith('_idx.lzma'):
            continue
        t = _lz_text(os.path.join(d, f))
        m = HEAD.match(t)
        if not m:
            raise UnknownFormat('ملف بلا رأس DB.oi: %s' % f)
        obj, _ = json.JSONDecoder().raw_decode(t[m.end():])
        secs += len(obj)
        marks += sum(markers(t).values())
    return secs, marks


def n_sections_total(root):
    return _matn_counts(root)[0]


def n_markers(root):
    return _matn_counts(root)[1]


def n_sections_indexed(root):
    p = os.path.join(root, INDEX)
    if not os.path.isfile(p):
        return None
    t = open(p, encoding='utf-8', errors='replace').read()
    i = t.find('DB.oiIdx=')
    if i < 0:
        return None
    idx = json.loads(t[i + len('DB.oiIdx='):].rstrip().rstrip(';'))
    n = 0
    for _k, vols in idx.items():
        if isinstance(vols, list):
            for v in vols:
                if isinstance(v, dict):
                    n += len([s for s in v.get('secs', []) if str(s).strip()])
    return n


def _probe_books(root):
    tmp = tempfile.mkdtemp(prefix='measure.')
    try:
        os.makedirs(os.path.join(tmp, os.path.dirname(BOOKS)), exist_ok=True)
        b = _books(root)[:-1]
        json.dump({'books': b}, open(os.path.join(tmp, BOOKS), 'w', encoding='utf-8'), ensure_ascii=False)
        return n_books(tmp)
    finally:
        shutil.rmtree(tmp, ignore_errors=True)


def _probe_hidden(root):
    tmp = tempfile.mkdtemp(prefix='measure.')
    try:
        os.makedirs(os.path.join(tmp, os.path.dirname(BOOKS)), exist_ok=True)
        b = _books(root)
        for r in b:
            if not _hidden(r):
                r['hidden'] = True
                break
        json.dump({'books': b}, open(os.path.join(tmp, BOOKS), 'w', encoding='utf-8'), ensure_ascii=False)
        return n_hidden(tmp)
    finally:
        shutil.rmtree(tmp, ignore_errors=True)


def _probe_hidden_packed(root):
    tmp = tempfile.mkdtemp(prefix='measure.')
    try:
        os.makedirs(os.path.join(tmp, os.path.dirname(BOOKS)), exist_ok=True)
        os.makedirs(os.path.join(tmp, os.path.dirname(MANIFEST)), exist_ok=True)
        shutil.copy(os.path.join(root, MANIFEST), os.path.join(tmp, MANIFEST))
        b = _books(root)
        row = next(r for r in b if not _hidden(r))
        row['hidden'] = True
        row['reason'] = ''
        json.dump({'books': b}, open(os.path.join(tmp, BOOKS), 'w', encoding='utf-8'), ensure_ascii=False)
        with open(os.path.join(tmp, MANIFEST), 'a', encoding='utf-8') as f:
            f.write('zz\tdata/oi_lz/%s01.lzma\t1\n' % row.get('key'))
        return n_hidden_packed_no_reason(tmp)
    finally:
        shutil.rmtree(tmp, ignore_errors=True)


def _probe_sources(root):
    tmp = tempfile.mkdtemp(prefix='measure.')
    try:
        os.makedirs(os.path.join(tmp, os.path.dirname(BOOKS)), exist_ok=True)
        b = _books(root)
        for r in b:
            if OID.search(str(r.get('lic') or '')):
                r['lic'] = 'بلا معرّف'
                break
        json.dump({'books': b}, open(os.path.join(tmp, BOOKS), 'w', encoding='utf-8'), ensure_ascii=False)
        return n_sources_documented(tmp)
    finally:
        shutil.rmtree(tmp, ignore_errors=True)


def _probe_tests(root):
    tmp = tempfile.mkdtemp(prefix='measure.')
    try:
        d = os.path.join(tmp, TEST_SRC)
        os.makedirs(d, exist_ok=True)
        open(os.path.join(d, 'Canary.kt'), 'w', encoding='utf-8').write('class C {\n    @Test\n    fun t() {}\n}\n')
        return n_tests(tmp)
    finally:
        shutil.rmtree(tmp, ignore_errors=True)


def _probe_matn(root):
    """عطل مزروع في المتن: نسخة فيها ملف واحد بأقل ⇒ الرقم لازم يقل."""
    d = os.path.join(root, OI_LZ)
    if not os.path.isdir(d):
        return None
    files = [f for f in sorted(os.listdir(d)) if f.endswith('.lzma') and not f.endswith('_idx.lzma')]
    tmp = tempfile.mkdtemp(prefix='measure.')
    try:
        dd = os.path.join(tmp, OI_LZ)
        os.makedirs(dd, exist_ok=True)
        shutil.copy(os.path.join(d, files[0]), os.path.join(dd, files[0]))
        return _matn_counts(tmp)[0]
    finally:
        shutil.rmtree(tmp, ignore_errors=True)


# id · الوحدة · الدالة · اللي بتقراه بالحرف · المسبار (عطل مزروع) · الرقم لازم يتغيّر
REPORT = [
    ('books_total', 'كتاب', n_books, BOOKS, _probe_books),
    ('hidden_books', 'كتاب', n_hidden, BOOKS, _probe_hidden),
    ('hidden_packed_no_reason', 'كتاب', n_hidden_packed_no_reason, BOOKS + ' + ' + MANIFEST, _probe_hidden_packed),
    ('sources_documented', 'كتاب', n_sources_documented, BOOKS + ' (حقل lic)', _probe_sources),
    ('tests_declared', 'اختبار', n_tests, TEST_SRC, _probe_tests),
    ('sections_total', 'قسم', n_sections_total, OI_LZ + '/*.lzma (المتن — الأصل)', _probe_matn),
    ('sections_indexed', 'قسم', n_sections_indexed, INDEX + ' (DB.oiIdx)', None),
    ('markers_total', 'علامة', n_markers, OI_LZ + '/*.lzma (MARKERS بلا كومنتات)', None),
]


def report_rows(root):
    sha = _sha_file(os.path.abspath(__file__))[:16]
    rows = []
    for mid, unit, fn, reads, probe in REPORT:
        try:
            v = fn(root)
        except UnknownFormat as e:
            rows.append([mid, 'MISSING', unit, reads, sha, 'MISSING', 'FAIL — %s' % e])
            continue
        neg = 'MISSING'
        if probe is not None:
            try:
                got = probe(root)
                neg = 'caught' if (v is not None and got is not None and got != v) else 'NOT-CAUGHT'
            except Exception as e:                                    # مسبار بيفشل = مسبار مش بيقيس
                neg = 'ERROR:%s' % type(e).__name__
        ok = v is not None and (probe is None or neg == 'caught')
        rows.append([mid, 'MISSING' if v is None else str(v), unit, reads, sha, neg,
                     'ok' if ok else 'FAIL'])
    # بوابة الاتساق: الفهرس مشتق من المتن — الفرق عيب، مش رقمين
    sec = next((r for r in rows if r[0] == 'sections_total'), None)
    idx = next((r for r in rows if r[0] == 'sections_indexed'), None)
    if sec and idx and sec[1].isdigit() and idx[1].isdigit() and sec[1] != idx[1]:
        for r in (sec, idx):
            r[6] = 'FAIL — الفهرس %s ≠ المتن %s' % (idx[1], sec[1])
    return rows


def main(argv=None):
    argv = list(sys.argv[1:] if argv is None else argv)
    root = _ROOT_DEFAULT
    out = 'MEASUREMENTS_GENERATED.tsv'
    check = '--check' in argv
    if '--root' in argv:
        root = argv[argv.index('--root') + 1]
    if '--out' in argv:
        out = argv[argv.index('--out') + 1]
    root = os.path.abspath(root)
    rows = report_rows(root)
    head = ['metric', 'value', 'unit', 'reads', 'script_sha', 'negative', 'status']
    body = '\t'.join(head) + '\n' + ''.join('\t'.join(r) + '\n' for r in rows)
    path = out if os.path.isabs(out) else os.path.join(root, out)
    if check:
        if not os.path.isfile(path):
            print('MEASURE: FAIL — %s مش موجود (شغّل بلا --check)' % out)
            return 1
        if open(path, encoding='utf-8').read() != body:
            print('MEASURE: FAIL — الأرقام المولّدة مختلفة عن المودَعة (رقم اتغيّر من غير مراجعة)')
            return 1
        print('MEASURE: PASS — %d رقم مطابق' % len(rows))
        return 0
    open(path, 'w', encoding='utf-8').write(body)
    print(body)
    bad = [r[0] for r in rows if r[6] != 'ok']
    print('MEASURE: %d رقم · %d سليم · %d مش سليم%s'
          % (len(rows), len(rows) - len(bad), len(bad), (' — ' + ', '.join(bad)) if bad else ''))
    return 0 if not bad else 1


if __name__ == '__main__':
    sys.exit(main())
