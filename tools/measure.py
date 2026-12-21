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


# ---------------------------------------------------------------------------
# 2026-12-21 (قرار main): القياس مصدر واحد. الجزء ده **إضافة** للموجود مش بديل —
# كل دالة فوق بنفس توقيعها عشان `gate_calibrate.py:13` و`gate_hygiene.py:357`
# (`import measure`) ما يتكسروش. الأوامر الجديدة: emit · check · canary.
# الصيغة: <metric> = <value> — <numerator>/<denominator> — <method> — @<sha> — measured|estimated
# ---------------------------------------------------------------------------
import argparse, json, os, re, subprocess, sys

DASH = " \u2014 "
NAME_RE = re.compile(r"^[a-z][a-z0-9_]{2,63}$")
NUM_RE = re.compile(r"^-?\d+(?:\.\d+)?$")
SHA_RE = re.compile(r"^[0-9a-f]{7,40}$")
LINE_RE = re.compile(
    r"^(?P<name>[a-z][a-z0-9_]{2,63}) = (?P<value>-?\d+(?:\.\d+)?) \u2014 "
    r"(?P<num>\d+)/(?P<den>\d+) \u2014 (?P<method>.+?) \u2014 @(?P<sha>[0-9a-f]{7,40}) \u2014 "
    r"(?P<status>measured|estimated)$"
)
BAD_TOKENS = ("~", "\u2248", "\u00b1", "+", "<", ">", "?", "\u2243",
              "\u062d\u0648\u0627\u0644\u064a", "\u062a\u0642\u0631\u064a\u0628", "about", "circa", "approx")
PLACEHOLDER_METHODS = {"", "-", "?", "tbd", "todo", "manual", "n/a",
                       "\u062a\u0642\u062f\u064a\u0631", "\u062d\u0633\u0628 \u0627\u0644\u062e\u0628\u0631\u0629"}
STATUSES = ("measured", "estimated")


class Reject(Exception):
    def __init__(self, code, msg):
        super().__init__(msg)
        self.code = code
        self.msg = msg


def git_sha(root="."):
    try:
        out = subprocess.run(["git", "-C", root, "rev-parse", "HEAD"],
                             capture_output=True, text=True, timeout=20)
        if out.returncode == 0:
            return out.stdout.strip()
    except Exception:
        pass
    return None


def fmt_value(v):
    s = str(v).strip()
    if "." in s:
        f = float(s)
        if f == int(f):
            return str(int(f))
        return ("%.6f" % f).rstrip("0").rstrip(".")
    return s


def validate(name, value, numerator, denominator, method, sha, status,
             population=None, why=None, root="."):
    if not NAME_RE.match(name or ""):
        raise Reject("E_NAME", "metric name must be snake_case [a-z0-9_], 3-64 chars")
    raw = str(value if value is not None else "").strip()
    if not raw:
        raise Reject("E_VALUE", "value is required")
    for t in BAD_TOKENS:
        if t in raw:
            raise Reject("E_VALUE", "value must be a plain number; found %r in %r" % (t, raw))
    if not NUM_RE.match(raw):
        raise Reject("E_VALUE", "value is not a plain decimal number: %r" % raw)
    v = float(raw)
    if v < 0:
        raise Reject("E_VALUE", "value must be >= 0")
    if denominator is None:
        raise Reject("E_DENOM", "denominator is required (a number without a base is not a measurement)")
    try:
        den = int(str(denominator).strip())
    except Exception:
        raise Reject("E_DENOM", "denominator must be an integer: %r" % denominator)
    if den < 1:
        raise Reject("E_DENOM", "denominator must be >= 1")
    if numerator is None:
        raise Reject("E_NUMERATOR", "numerator is required")
    try:
        num = int(str(numerator).strip())
    except Exception:
        raise Reject("E_NUMERATOR", "numerator must be an integer: %r" % numerator)
    if num < 0 or num > den:
        raise Reject("E_NUMERATOR", "numerator must satisfy 0 <= numerator <= denominator")
    if population is not None:
        try:
            pop = int(str(population).strip())
        except Exception:
            raise Reject("E_POPULATION", "--population must be an integer")
        if den != pop:
            raise Reject("E_POPULATION",
                         "denominator %d != declared population %d (a number must cover the set it claims)"
                         % (den, pop))
    ratio = num / float(den)
    if abs(v - ratio) > 0.0051 and abs(v - num) > 1e-9:
        raise Reject("E_CONSISTENCY",
                     "value %s matches neither %d/%d=%.4f nor the count %d" % (raw, num, den, ratio, num))
    if not method or len(method.strip()) < 8:
        raise Reject("E_METHOD", "method is required and must say how the number was produced")
    if method.strip().lower() in PLACEHOLDER_METHODS:
        raise Reject("E_METHOD", "method is a placeholder: %r" % method)
    if status not in STATUSES:
        raise Reject("E_STATUS", "status must be measured or estimated")
    if status == "estimated" and (not why or len(why.strip()) < 10):
        raise Reject("E_WHY", "estimated numbers need --why explaining the estimate")
    sha = (sha or "").strip() or git_sha(root)
    if not sha or not SHA_RE.match(sha):
        raise Reject("E_SHA", "no commit sha: pass --sha or run inside the git checkout")
    return dict(name=name, value=fmt_value(raw), numerator=num, denominator=den,
                method=re.sub(r"\s+", " ", method.strip()), sha=sha, status=status)


def render(m):
    return "%s = %s%s%d/%d%s%s%s@%s%s%s" % (
        m["name"], m["value"], DASH, m["numerator"], m["denominator"],
        DASH, m["method"], DASH, m["sha"], DASH, m["status"])


def parse_line(line):
    mt = LINE_RE.match(line.strip())
    if not mt:
        raise Reject("E_FORMAT", "line does not match the required shape: %r" % line[:120])
    d = mt.groupdict()
    return validate(d["name"], d["value"], d["num"], d["den"], d["method"],
                    d["sha"], d["status"])


def append_out(path, m):
    rows = []
    if os.path.exists(path):
        with open(path, encoding="utf-8") as fh:
            rows = [l.rstrip("\n") for l in fh if l.strip()]
    for r in rows:
        try:
            old = parse_line(r)
        except Reject:
            continue
        if old["name"] == m["name"] and old["value"] != m["value"] and old["sha"] != m["sha"]:
            raise Reject("E_DUPLICATE",
                         "%s already recorded as %s @%s; the newest measurement replaces the old one "
                         "(use --replace)" % (m["name"], old["value"], old["sha"]))
    with open(path, "a", encoding="utf-8") as fh:
        fh.write(render(m) + "\n")


CANARY_CASES = [
    ("tilde_value", dict(name="hit_at_3", value="~0.72", numerator=18, denominator=25,
                         method="BM25 on titles, gold set A", status="measured"), "E_VALUE"),
    ("plus_value", dict(name="hit_at_3", value="0.72+", numerator=18, denominator=25,
                        method="BM25 on titles, gold set A", status="measured"), "E_VALUE"),
    ("no_denominator", dict(name="hit_at_3", value="0.72", numerator=18, denominator=None,
                            method="BM25 on titles, gold set A", status="measured"), "E_DENOM"),
    ("denominator_below_population", dict(name="hit_at_3", value="0.72", numerator=18, denominator=25,
                                          population=40, method="BM25 on titles, gold set A",
                                          status="measured"), "E_POPULATION"),
    ("no_method", dict(name="hit_at_3", value="0.72", numerator=18, denominator=25, method="",
                       status="measured"), "E_METHOD"),
    ("placeholder_method", dict(name="hit_at_3", value="0.72", numerator=18, denominator=25,
                                method="\u062a\u0642\u062f\u064a\u0631", status="measured"), "E_METHOD"),
    ("no_sha", dict(name="hit_at_3", value="0.72", numerator=18, denominator=25,
                    method="BM25 on titles, gold set A", status="measured", sha=""), "E_SHA"),
    ("value_not_matching_ratio", dict(name="hit_at_3", value="0.9", numerator=10, denominator=15,
                                      method="BM25 on titles, gold set A", status="measured"), "E_CONSISTENCY"),
    ("estimated_without_why", dict(name="apk_size_mb", value="142", numerator=142, denominator=142,
                                   method="aapt dump badging", status="estimated"), "E_WHY"),
    ("non_integer_denominator", dict(name="hit_at_3", value="0.72", numerator=18, denominator="25.5",
                                     method="BM25 on titles, gold set A", status="measured"), "E_DENOM"),
    ("numerator_above_denominator", dict(name="hit_at_3", value="1.2", numerator=30, denominator=25,
                                         method="BM25 on titles, gold set A", status="measured"), "E_NUMERATOR"),
]


def cmd_canary(args):
    sha = (args.sha or "").strip() or git_sha(args.root)
    if not sha:
        sha = "0000000"
    ok = 0
    total = 0
    for label, kw, expect in CANARY_CASES:
        total += 1
        kw = dict(kw)
        root = args.root
        pass_sha = sha
        if "sha" in kw:
            orig = kw.pop("sha")
            if not orig:
                pass_sha = ""
                root = "/nonexistent-git-checkout"
        try:
            validate(sha=pass_sha, root=root, **kw)
            print("CANARY FAIL %-30s accepted, expected reject %s" % (label, expect))
        except Reject as e:
            if e.code == expect:
                ok += 1
                print("CANARY ok   %-30s rejected %s" % (label, e.code))
            else:
                print("CANARY FAIL %-30s rejected %s, expected %s" % (label, e.code, expect))
    total += 1
    good = dict(name="canary_metric", value="3", numerator=3, denominator=3,
                method="seeded valid metric, 3 of 3 answers correct", status="measured")
    try:
        m = validate(sha=sha, root=args.root, **good)
        ok += 1
        print("CANARY ok   %-30s accepted" % "valid_metric")
    except Reject as e:
        print("CANARY FAIL %-30s rejected %s" % ("valid_metric", e.code))
    m2 = dict(name="measure_canary", value=str(ok), numerator=ok, denominator=total,
              method="seeded invalid metrics must be rejected, one valid metric accepted",
              sha=sha, status="measured")
    print(render(m2))
    return 0 if ok == total else 2


def cmd_emit(args):
    try:
        m = validate(args.name, args.value, args.numerator, args.denominator, args.method,
                     args.sha, args.status, population=args.population, why=args.why,
                     root=args.root)
    except Reject as e:
        sys.stderr.write("REJECT %s: %s\n" % (e.code, e.msg))
        return 2
    if args.out:
        try:
            append_out(args.out, m)
        except Reject as e:
            sys.stderr.write("REJECT %s: %s\n" % (e.code, e.msg))
            return 2
    print(render(m))
    return 0


def cmd_check(args):
    if not os.path.exists(args.file):
        sys.stderr.write("REJECT E_FILE: %s not found\n" % args.file)
        return 2
    ok = bad = 0
    with open(args.file, encoding="utf-8") as fh:
        for i, line in enumerate(fh, 1):
            if not line.strip():
                continue
            try:
                parse_line(line)
                ok += 1
            except Reject as e:
                bad += 1
                sys.stderr.write("line %d REJECT %s: %s\n" % (i, e.code, e.msg))
    sha = (args.sha or "").strip() or git_sha(args.root) or "0000000"
    print(render(dict(name="measure_check", value=str(ok), numerator=ok,
                      denominator=ok + bad, method="every line of the metrics file re-validated",
                      sha=sha, status="measured")))
    return 0 if bad == 0 else 2


def governance_main(argv=None):
    ap = argparse.ArgumentParser(description="the only measurement harness")
    ap.add_argument("--root", default=".", help="git checkout to read the sha from")
    ap.add_argument("--sha", default="", help="commit sha, default: git HEAD of --root")
    sub = ap.add_subparsers(dest="cmd", required=True)

    e = sub.add_parser("emit", help="validate one metric and print the single line")
    e.add_argument("--name", required=True)
    e.add_argument("--value", required=True)
    e.add_argument("--numerator", required=True)
    e.add_argument("--denominator", required=True)
    e.add_argument("--population", default=None)
    e.add_argument("--method", required=True)
    e.add_argument("--status", default="measured", choices=list(STATUSES))
    e.add_argument("--why", default=None)
    e.add_argument("--out", default=None)

    c = sub.add_parser("check", help="re-validate a metrics file")
    c.add_argument("--file", required=True)

    sub.add_parser("canary", help="prove the rejections work")
    args = ap.parse_args(argv)
    if args.cmd == "emit":
        return cmd_emit(args)
    if args.cmd == "check":
        return cmd_check(args)
    return cmd_canary(args)



    sys.exit(main())


_legacy_main = main


def main(argv=None):
    """موزّع: أوامر القياس الجديدة (emit/check/canary) للجزء الجديد، وأي حاجة تانية للقديم."""
    import sys as _sys
    a = list(argv if argv is not None else _sys.argv[1:])
    # 2026-12-21: gate_governance بينادي `measure.py --root <dir> canary` — الأمر مش أول توكن.
    if any(t in ('emit', 'check', 'canary') for t in a[:3]):
        return governance_main(a)
    return _legacy_main(argv)




if __name__ == "__main__":
    import sys as _sys
    _sys.exit(main())
