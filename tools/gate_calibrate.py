#!/usr/bin/env python3
"""Prove the gates are not blind before anyone trusts a PASS.

Every check here plants a known defect and requires the gate to catch it. A gate that passes on a planted defect is
switched off and the build stops. This is the answer to the same failure three times in one day: a gate that said PASS
while measuring nothing.

Run: python3 tools/gate_calibrate.py [--xml out.xml]
"""
import argparse, os, sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import measure as M

CASES = []


def case(name):
    def deco(fn):
        CASES.append((name, fn))
        return fn
    return deco


@case('counter: a deleted word must lower the count')
def _():
    good = '["عنوان","الحمد لله رب العالمين الرحمن الرحيم"]'
    planted = good.replace(' الرحمن', '')
    a, b = M.matn_words(good), M.matn_words(planted)
    return a > b, 'clean=%d planted=%d' % (a, b)


@case('counter: a planted marker must be found')
def _():
    clean = '["عنوان","نص سليم"]'
    planted = '["عنوان","نص ms0048 سليم @QB@"]'
    return (not M.markers(clean)) and bool(M.markers(planted)), 'clean=%s planted=%s' % (M.markers(clean), M.markers(planted))


@case('counter: the smallest marker must be found (ms1, not just ms01)')
def _():
    # 2026-12-12 (الأب): النمط كان `\bms\d{2,}` — رقمين أو أكثر. `ms1` كان موجود في المحتوى والبوابة بتقول PASS.
    # المعايرة على أصغر حالة: `ms1` مش `ms01`. و`PageV` لوحده (بلا أرقام) برضه ماركر.
    probes = [('ms1', 'ms'), ('ms2', 'ms'), ('ms01', 'ms'), ('ms0048', 'ms'), ('PageV', 'PageV')]
    missed = [t for t, k in probes if not M.markers('نص %s سليم' % t).get(k)]
    return (not missed), 'missed=%s of %s' % (missed, [t for t, _ in probes])


@case('counter: an unknown shape must raise, not return zero')
def _():
    try:
        M.matn_words('plain text, no entries at all')
        return False, 'returned a number for an unknown shape'
    except M.UnknownFormat:
        return True, 'UnknownFormat raised'


@case('counter: zero measured must be FAIL')
def _():
    return M.Count('empty').expect(5).verdict() == 'FAIL', 'verdict on nothing measured'


@case('v17: a pack with a cut entry must be rejected')
def _():
    import v17_pack_noregress as V
    bad = '/tmp/out/zadlib_vol2_broken_1653.pack'
    base = 'app/src/main/assets/zadlib_vol2.pack'
    if not (os.path.exists(bad) and os.path.exists(base)):
        return None, 'known-bad pack not present'
    keys = V.load_keys('app/src/main/assets/keys.bin')
    a = V.Pack(base, keys, V.PIN); a.path_id = 'zadlib_vol2'
    b = V.Pack(bad, keys, V.PIN); b.path_id = 'zadlib_vol2'
    dropped = 0
    for e in a.entries:
        if e in b.entries:
            if V.matn_words(b.read(e).decode('utf-8', 'replace')) < V.matn_words(a.read(e).decode('utf-8', 'replace')):
                dropped += 1
    return dropped > 0, 'entries with a lower count in the planted pack: %d' % dropped


@case('corpus: the tests must read the shipped pack')
def _():
    from_tests = '/downloads/zad_corpus.pack'
    src = open('app/src/test/java/com/zadmuslim/app2/CorpusPath.kt', encoding='utf-8').read()
    shipped_const = 'zad_corpus.pack' in src
    return shipped_const and os.path.isfile(from_tests), 'CorpusPath names zad_corpus.pack=%s file_exists=%s' % (
        shipped_const, os.path.isfile(from_tests))


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--xml', default='')
    a = ap.parse_args()
    rows = []
    for name, fn in CASES:
        try:
            ok, detail = fn()
        except Exception as e:  # a calibration that cannot run is a broken calibration, not a pass
            ok, detail = False, 'raised %s: %s' % (type(e).__name__, e)
        if ok is None:
            rows.append((name, 'SKIPPED', detail))
        else:
            rows.append((name, 'PASS' if ok else 'BROKEN', detail))
    broken = [r for r in rows if r[1] != 'PASS']
    for name, verdict, detail in rows:
        print('%-52s %-7s %s' % (name, verdict, detail))
    print('CALIBRATE: cases=%d pass=%d broken=%d verdict=%s'
          % (len(rows), len(rows) - len(broken), len(broken), 'PASS' if not broken else 'BROKEN'))
    if a.xml:
        with open(a.xml, 'w', encoding='utf-8') as f:
            f.write('<?xml version="1.0" encoding="UTF-8"?>\n')
            f.write('<testsuite name="gate_calibrate" tests="%d" failures="%d" errors="0">\n' % (len(rows), len(broken)))
            for name, verdict, detail in rows:
                f.write('  <testcase name="%s" classname="calibrate">' % name.replace('"', "'"))
                if verdict != 'PASS':
                    f.write('<failure message="%s"/>' % detail.replace('"', "'"))
                f.write('</testcase>\n')
            f.write('</testsuite>\n')
    return 0 if not broken else 1


if __name__ == '__main__':
    sys.exit(main())
