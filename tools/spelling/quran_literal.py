#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""Literal Quran gate: a paragraph that contains Quranic text is never edited.

The rule (13 Dec 2026): a Quran quote can arrive with no marker at all, and a spelling tool
that only trusts markers is blind. So the text itself is matched, literally, against the
mushaf:

  1. both sides go through the SAME normaliser (marks stripped, hamza forms unified,
     alif maqsura -> ya, tatweel removed, punctuation to spaces);
  2. a paragraph is protected if ANY 3-word run in it appears verbatim in the mushaf;
  3. explicit markers protect the paragraph too (﴿ ﴾ · «قال تعالى» · «قوله عز وجل» …).

Protection is whole-paragraph, never partial: a protected paragraph gets zero edits.
The gate fails closed — if the mushaf text cannot be read, every paragraph is protected.
"""
import os, re, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from gate_quran_guard import QuranGuard

MIN_RUN = int(os.environ.get('QURAN_MIN_RUN', '3'))   # words that must match in a row

STRIP = set('\u064b\u064c\u064d\u064e\u064f\u0650\u0651\u0652\u0653\u0654\u0655\u0656\u0657\u0658'
            '\u0670\u0640\u06d6\u06d7\u06d8\u06d9\u06da\u06db\u06dc\u06dd\u06de\u06df\u06e0\u06e1'
            '\u06e2\u06e3\u06e4\u06e5\u06e6\u06e7\u06e8\u06e9\u06ea\u06eb\u06ec\u06ed'
            '\u08f0\u08f1\u08f2\u200c\u200d\u200e\u200f\u0640')
MAP = str.maketrans({'أ': 'ا', 'إ': 'ا', 'آ': 'ا', 'ٱ': 'ا', 'ؤ': 'و', 'ئ': 'ي', 'ى': 'ي', 'ة': 'ه'})
SPLIT = re.compile(r'[^\u0621-\u064A]+')
MARKERS = re.compile(r'﴿|﴾|\{|\}|قال\s+الله\s+تعالى|قوله\s+عز\s+وجل|قوله\s+تعالى|'
                     r'الآية|الآيات|سورة\s|في\s+سورة|تفسير\s+قوله|صلى\s+الله\s+عليه')


def normalise(text):
    """One normaliser for both sides — the mushaf and the book paragraph."""
    t = ''.join(c for c in (text or '') if c not in STRIP)
    t = t.translate(MAP)
    return SPLIT.sub(' ', t).strip()


def runs(text, n=MIN_RUN):
    w = normalise(text).split()
    return [' '.join(w[i:i + n]) for i in range(max(0, len(w) - n + 1))]


class Gate:
    def __init__(self, mushaf_path):
        self.ok = os.path.exists(mushaf_path)
        self.shingles = set()
        self.guard = None
        if self.ok:
            src = open(mushaf_path, encoding='utf-8').read()
            # the mushaf file is JS with the ayat as strings; every quoted string is an ayah
            ayat = re.findall(r'"([^"\\]{4,})"', src)
            for a in ayat:
                self.shingles.update(runs(a))
            # Four-condition guard (marker / 3-word / 5-word / letter-skeleton). The skeleton
            # condition is what catches «وما أرسلناك إلا رحمة للعالمين» against the Uthmani رسم,
            # which a plain word match misses because of the long vowels.
            self.guard = QuranGuard(ayat)

    def protected(self, paragraph):
        if not self.ok:
            return True, 'fail-closed: mushaf unreadable'
        # Union of both marker sets, then the four match conditions. The four-condition guard
        # alone has a NARROWER marker list than this module's (it drops the braces, «سورة»,
        # «الآية» and «صلى الله عليه وسلم»), and adopting it as-is dropped protection on this
        # corpus from 48369 paragraphs to 43853. A protection gate must not lose ground when
        # it is upgraded, so the broad markers stay and the stronger matcher is added.
        if MARKERS.search(paragraph or ''):
            return True, 'explicit marker'
        return self.guard.protected(paragraph or '')
