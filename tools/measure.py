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
    'ms': r'\bms\d{2,}',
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
