#!/usr/bin/env python3
"""Mechanical tashkeel audit for the reviewed text files, plus a word-level diff against a reference copy.

  tashkeel_audit.py FILE [--ref OLDFILE]

Rules that need no external source (each is a defect by construction):
  orphan  a mark standing alone between two spaces (or at a text edge) — the old "starts with a
          diacritic" rule was wrong: a mark that starts a word after a space is normal in a
          mid-word split, and the shadda rule was dropped because a shadda with no vowel after it
          is correct at the end of a word.
  double  two vowel marks stacked on one letter
  sukun   sukun followed by another mark on the same letter
  tatweel tatweel (ـ) inside a word
Diff vs --ref: every word whose letters are equal but whose marks differ, and every word whose letters differ.
"""
import json, re, sys

AR = '\u0621-\u064a'
MARK = '\u064b-\u0652\u0670\u0640'          # tanween, harakat, dagger alif, tatweel
VOWEL = '\u064b-\u0650\u0652'                # tanween + fatha damma kasra sukun
SHADDA = '\u0651'
WORD = re.compile('[' + AR + MARK + ']+')
RULES = {
    'orphan': re.compile('(?:(?<=\\s)|^)[' + MARK + '](?=\\s|$)'),
    'double': re.compile('[' + AR + '][\u064b-\u0650]{2,}'),
    'sukun': re.compile('[\u064b-\u0650]\u0652'),
    'tatweel': re.compile('[' + AR + ']\u0640|\u0640[' + AR + ']'),
}


def words(text):
    return WORD.findall(text)


def strip_marks(w):
    return ''.join(c for c in w if c not in MARK)


def audit(path, ref=None):
    t = open(path, encoding='utf-8').read()
    out = {'file': path, 'chars': len(t), 'words': len(words(t)), 'rules': {}}
    for name, rx in RULES.items():
        hits = [m.group(0) for m in rx.finditer(t)]
        out['rules'][name] = {'count': len(hits), 'samples': hits[:5]}
    if ref:
        a, b = words(open(ref, encoding='utf-8').read()), words(t)
        sa, sb = {}, {}
        for w in a:
            sa.setdefault(strip_marks(w), []).append(w)
        for w in b:
            sb.setdefault(strip_marks(w), []).append(w)
        marks_changed = []
        for k in sa:
            if k in sb and sorted(sa[k]) != sorted(sb[k]):
                marks_changed.append([sa[k][0], sb[k][0]])
        letters = sorted(set(sa) ^ set(sb))
        out['diff'] = {'words_ref': len(a), 'words_now': len(b),
                       'same_letters_marks_changed': len(marks_changed),
                       'samples': marks_changed[:20],
                       'letter_set_diff': len(letters), 'letter_samples': letters[:20]}
    return out


if __name__ == '__main__':
    args = sys.argv[1:]
    path = args[0]
    ref = args[args.index('--ref') + 1] if '--ref' in args else None
    print(json.dumps(audit(path, ref), ensure_ascii=False, indent=1))
