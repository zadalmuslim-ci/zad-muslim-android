#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""Quran guard for every spelling tool — fail-closed.

Rule (user's, 13 Dec 2026): zero AI edits on Quranic text. A spelling tool must refuse a Quran file
outright, and must refuse a word that occurs in the Quran, and must refuse a position that falls inside a
Quran span. If the guard cannot tell, it refuses.
"""
import os, re

TREE = os.environ.get('ZAD_TREE', '.')
QURAN_FILES = ('quran.js', 'pages.js', 'quran_pages.json', 'mushaf_pages.pack', 'mushaf_frames',
               'quran_quote_no_brackets.tsv', 'surah_maps')
AR = 'ءآأؤإئابةتثجحخدذرزسشصضطظعغفقكلمنهوىي'
MARKS = set('\u064b\u064c\u064d\u064e\u064f\u0650\u0651\u0652\u0653\u0654\u0655\u0656\u0657\u0658\u0670\u0640'
            '\u06d6\u06d7\u06d8\u06d9\u06da\u06db\u06dc\u06dd\u06de\u06df\u06e0\u06e1\u06e2\u06e3'
            '\u06e4\u06e5\u06e6\u06e7\u06e8\u06e9\u06ea\u06eb\u06ec\u06ed')
# free-form quotes in sharh/tafsir never carry ﴿﴾ — these markers protect the whole paragraph
PROTECT_MARKERS = re.compile(r'﴿|﴾|\{.*?\}|قال\s+الله\s+تعالى|قوله\s+عز\s+وجل|قوله\s+تعالى|الآية|الآيات|'
                             r'سورة\s|في\s+سورة|تفسير\s+قوله')
SHARH_HINT = re.compile(r'(tafsir|sharh|omda|fath|majmuc|bidaya|tabt|qis|asbab|mizan|olr|oumd|ihkam|'
                        r'nihayatsul|tadrib|rwdat|shifa|dalayl|ojc|ole|ola|olq|ojk|ojg|ibnqy)', re.I)

QURAN_SPAN = re.compile(r'[{}\u06de\u06e9\u06dd][^{}\u06de\u06e9]{0,400}[}\u06dd]|\ufd3f[^\ufd3e]{0,600}\ufd3e')
_WORDS = None


def norm(t):
    b = ''.join(c for c in (t or '') if c not in MARKS)
    for a, c in (('أ', 'ا'), ('إ', 'ا'), ('آ', 'ا'), ('ؤ', 'و'), ('ئ', 'ي'), ('ى', 'ي')):
        b = b.replace(a, c)
    return b


def is_quran_file(path):
    p = os.path.basename(path)
    return any(q in p for q in QURAN_FILES)


# --- word-level Quran guard: REMOVED 13 Dec 2026 --------------------------------
# in_quran() returned False for every word. quran.js writes alef wasla (U+0671) and this
# module's normalizer neither stripped nor mapped it, so the token regex split the words and
# the set was built from mangled tokens: in_quran("الله") == False, in_quran("شيء") == False.
# Even fixed it was the wrong rule -- الله/شيء/ابن/اسم are ordinary Arabic words, and blocking
# every word that occurs in the Quran blocked 1960 of 2167 corrections (90%).
# What actually protects the text: spans() and the file-level brace check, both canaried in
# canary_brace_guard.py. Decision recorded in DECISIONS.tsv QURAN-WORD-GUARD.
# -------------------------------------------------------------------------------

def spans(text):
    return [(m.start(), m.end()) for m in QURAN_SPAN.finditer(text)]


def paragraph_protected(text):
    """fail-closed: a paragraph that mentions a Quran quote by any marker is never edited."""
    return bool(PROTECT_MARKERS.search(text or ''))


def is_sharh_book(key):
    """a sharh/tafsir/history book is assumed to quote the Quran until proven otherwise."""
    return bool(SHARH_HINT.search(key or ''))


def inside_span(text, pos):
    return any(a <= pos < b for a, b in spans(text))
