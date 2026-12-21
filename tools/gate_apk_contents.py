#!/usr/bin/env python3
"""Gate the APK as a package, not the tree it was built from.

2026-12-14 (main, measured): the apk-only run went green 24/24 steps while the APK it
uploaded carried no search index at all. Every step that night measured the tree: the pin
gate compared app/src/main/assets/oi_search.idx.gz on disk against Integrity.kt, and
nothing ever listed the archive. So a green build shipped a dead search.

This gate reads the archive itself. It fails when:
  * assets/oi_search.idx* is absent      (ZsiIndex looks for oi_search.idx.xz / .gz / .gz.gz / raw)
  * assets/keys.bin is absent
  * oi_index.js* is present              (60 MB build product for the tests; Books.kt:320 moved it
                                          out of the APK on 2026-12-13 and it came back through the
                                          debug merge copy)
  * any *Test* / testdata / mock entry under assets/  (test fixtures are not a user's download)

The forbidden-word scan reads assets/ only. res/ and META-INF/ carry library artifacts that
belong to AndroidX (`ime_*_test_activity.xml`, `androidx.compose.ui_ui-test-manifest.version`);
flagging those would make the gate red on a healthy build and train everyone to ignore it.

Every matched entry is printed with its size, so a verdict always shows what it judged.
"""
import sys
import zipfile

REQUIRED = [
    ("assets/oi_search.idx", "search index (ZsiIndex CANDIDATES are oi_search.idx.xz/.gz/.gz.gz/raw)"),
    ("assets/keys.bin", "sealed keys.bin"),
]
FORBIDDEN_PREFIX = [
    ("assets/oi_index.js", "oi_index.js is a 60 MB test build product; the app no longer carries it"),
]
FORBIDDEN_WORDS = ("test", "testdata", "mock")


def canary():
    import os
    """تبني APK وهمي: سليم، وناقص فهرس البحث، وفيه oi_index.js — والبوابة لازم تفرّق التلاتة."""
    import tempfile
    fails = []

    def check(label, want, got):
        ok = want == got
        print('%s %s (متوقع %s · طلع %s)' % ('PASS' if ok else 'FAIL', label, want, got))
        if not ok:
            fails.append(label)

    def mk(entries):
        fd, path = tempfile.mkstemp(suffix='.apk')
        os.close(fd)
        with zipfile.ZipFile(path, 'w') as z:
            for n in entries:
                z.writestr(n, b'x' * 10)
        return path

    good = [w + '.xz' if w.endswith('idx') else w for w, _ in REQUIRED]
    try:
        p = mk(good)
        check('١) APK سليم', 0, main(['x', p]))
        os.unlink(p)
        p = mk([g for g in good if not g.startswith('assets/oi_search.idx')])
        check('٢) فهرس البحث ناقص', 1, main(['x', p]))
        os.unlink(p)
        p = mk(good + [FORBIDDEN_PREFIX[0][0]])
        check('٣) oi_index.js جوّه الحزمة', 1, main(['x', p]))
        os.unlink(p)
        p = mk(good + ['assets/mock_data.json'])
        check('٤) أصل تست جوّه الحزمة', 1, main(['x', p]))
        os.unlink(p)
    finally:
        pass
    if fails:
        print('CANARY FAIL: %d حالة مش متمسكة' % len(fails))
        return 1
    print('CANARY OK — كل الحالات متمسكة')
    return 0


def main(argv):
    if len(argv) > 1 and argv[1] == '--canary':
        return canary()
    if len(argv) != 2:
        print("usage: gate_apk_contents.py <apk>", file=sys.stderr)
        return 2
    apk = argv[1]
    try:
        z = zipfile.ZipFile(apk)
    except Exception as e:
        print("GATE_APK_CONTENTS=FAIL reason=cannot-open %s: %s" % (apk, e))
        return 1
    entries = [(i.filename, i.file_size) for i in z.infolist() if not i.is_dir()]
    names = [n for n, _ in entries]

    problems = []

    print("GATE_APK_CONTENTS apk=%s entries=%d" % (apk, len(entries)))
    for want, why in REQUIRED:
        hits = [(n, s) for n, s in entries if n.startswith(want)]
        if not hits:
            problems.append("MISSING %s — %s" % (want + "*", why))
            print("  MISSING  %s*" % want)
        for n, s in hits:
            print("  PRESENT  %12d  %s" % (s, n))

    for bad, why in FORBIDDEN_PREFIX:
        for n, s in entries:
            if n.startswith(bad):
                problems.append("PRESENT %s (%d bytes) — %s" % (n, s, why))
                print("  BAD      %12d  %s" % (s, n))

    for n, s in entries:
        if not n.startswith("assets/"):
            continue
        low = n.lower()
        for w in FORBIDDEN_WORDS:
            if w in low:
                problems.append("PRESENT %s (%d bytes) — test fixture in the shipped package" % (n, s))
                print("  BAD      %12d  %s" % (s, n))
                break

    if problems:
        for p in problems:
            print("::error::GATE_APK_CONTENTS %s" % p)
        print("GATE_APK_CONTENTS=FAIL problems=%d of %d entries" % (len(problems), len(entries)))
        return 1
    print("GATE_APK_CONTENTS=PASS entries=%d" % len(entries))
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
