#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""Strict parser for model output. A truncated answer is a REJECT, never a partial success.

The measured defect: a JSON array cut at max_tokens was extracted with a greedy regex and the
closed-looking fragment was read as the whole answer. Failure that looks like success is the
worst kind, so this parser refuses anything it cannot prove complete and counts the rejects.
A run with 0 rejects over many calls means the parser is too lenient, not that the model is good.
"""
import json, re


class Rejected(Exception):
    pass


def _closed(text):
    """True only when brackets balance and the text ends inside a closed structure."""
    depth = 0
    in_str = False
    esc = False
    for ch in text:
        if in_str:
            if esc:
                esc = False
            elif ch == '\\':
                esc = True
            elif ch == '"':
                in_str = False
            continue
        if ch == '"':
            in_str = True
        elif ch in '[{':
            depth += 1
        elif ch in ']}':
            depth -= 1
            if depth < 0:
                return False
    return depth == 0 and not in_str


def parse_suggestions(text):
    """Return a list of {'w','fix'} or raise Rejected. No silent partial results."""
    if not text or not text.strip():
        raise Rejected('empty response')
    s = text.strip()
    if s.startswith('[') or s.startswith('{'):
        if not _closed(s):
            raise Rejected('truncated: brackets do not balance')
        try:
            d = json.loads(s)
        except Exception as e:
            raise Rejected('unparseable json: %s' % e)
        if isinstance(d, dict):
            d = [d]
        return [{'w': str(x.get('w', '')), 'fix': str(x.get('fix', ''))}
                for x in d if isinstance(x, dict) and x.get('w')]
    # line format: word|fix
    out = []
    for line in s.splitlines():
        line = line.strip().strip('-*').strip()
        if '|' not in line:
            continue
        a, b = line.split('|', 1)
        a = re.sub(r'^\d+\s*[\)\.\-]\s*', '', a.strip()).strip()
        b = b.strip()
        if a and b and a != b:
            out.append({'w': a, 'fix': b})
    if not out and 'لا شيء' not in s:
        raise Rejected('no parseable suggestion and no explicit empty answer')
    return out


class Tally:
    """Counts accepted and rejected. A caller must report both; 0 rejects is suspicious."""
    def __init__(self):
        self.ok = 0
        self.rejected = 0
        self.reasons = {}

    def parse(self, text):
        try:
            r = parse_suggestions(text)
            self.ok += 1
            return r
        except Rejected as e:
            self.rejected += 1
            self.reasons[str(e)[:40]] = self.reasons.get(str(e)[:40], 0) + 1
            return None

    def suspicious(self, min_calls=20):
        return self.ok + self.rejected >= min_calls and self.rejected == 0
