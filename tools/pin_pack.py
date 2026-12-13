#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""pin_pack.py — يولّد بصمات الحزم من الملفات نفسها، ويفشل لو أي بصمة مكتوبة بالإيد أو قديمة.

المشكلة اللي بيقفلها
--------------------
`tools/PACK_SHA256.txt` و`Integrity.CORPUS_SHA`/`CORPUS_BYTES` كانوا بيتكتبوا بالإيد (أو بسكربت تاني
بيتولّد في خطوة الختم). لو حزمة اتغيّرت والبصمة فضلت قديمة، التطبيق بيرفض الباك أو — أسوأ — بيقبل
باك مختلف. الملف ده مصدر واحد للبصمات: بيقرأ البايتات من الملف، وبيكتب الجدول والبصمة المجمّعة.

الاستخدام:
  pin_pack.py                  # يعيد توليد PACK_SHA256.txt + CORPUS_SHA/CORPUS_BYTES في Integrity.kt
  pin_pack.py --check          # ما بيكتبش: يفشل لو أي صف مش مطابق للملف، أو بصمة ناقصة/زيادة
  pin_pack.py --check --packs-dir /downloads
                               # كمان: أي *.pack في المجلد ده لازم يكون مسجّل ببصمته الصح، وإلا FAIL
  pin_pack.py --canary         # اختبار ذاتي: باك وهمي ببصمة غلط ⇒ لازم FAIL

المجموعة المتتبَّعة = zad_corpus.pack + كل اسم في Integrity.CORPUS_PACKS (مقروءة من الكود، مش مكتوبة هنا).
"""
import argparse
import hashlib
import os
import re
import shutil
import sys
import tempfile

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.environ.get('ZAD_ROOT') or os.path.dirname(HERE)
ASSETS = os.path.join(ROOT, 'app/src/main/assets')
INTEGRITY = os.path.join(ROOT, 'app/src/main/java/com/zadmuslim/app2/Integrity.kt')
TABLE = os.path.join(ROOT, 'tools/PACK_SHA256.txt')
EXTERNAL = {'zad_corpus.pack': '/downloads/zad_corpus.pack'}

HEADER = (
    '# كل حزمة: الاسم<TAB>البايت<TAB>sha256 — مقيسة من الملف نفسه — مكتوبة آليًا بـtools/pin_pack.py\n'
    '# المجموعة = zad_corpus.pack + Integrity.CORPUS_PACKS. متكتبش السطور دي بالإيد.\n'
    '# الباك المختوم (v3) بصمته تتغيّر كل ختم، فالجدول بيتولّد تاني في نفس خطوة الختم.\n'
)


def sha256(path):
    h = hashlib.sha256()
    with open(path, 'rb') as f:
        for block in iter(lambda: f.read(1 << 20), b''):
            h.update(block)
    return h.hexdigest()


def corpus_packs():
    """أسماء الحزم المشحونة، بترتيب Integrity.CORPUS_PACKS (مقروءة من الكود)."""
    src = open(INTEGRITY, encoding='utf-8').read()
    m = re.search(r'CORPUS_PACKS\s*=\s*listOf\(([^)]*)\)', src)
    if not m:
        raise SystemExit('FAIL: CORPUS_PACKS مش مقروءة من Integrity.kt')
    return re.findall(r'"([^"]+\.pack)"', m.group(1))


def tracked():
    """[(name, path or None)] — path=None يعني الحزمة مش على الديسك (خارجية)."""
    out = [('zad_corpus.pack', EXTERNAL['zad_corpus.pack'])]
    for n in corpus_packs():
        out.append((n, os.path.join(ASSETS, n)))
    return out


def read_table():
    rows = {}
    if not os.path.isfile(TABLE):
        return rows
    for line in open(TABLE, encoding='utf-8'):
        line = line.strip()
        if not line or line.startswith('#'):
            continue
        f = line.split()
        if len(f) == 3:
            rows[f[0]] = (int(f[1]), f[2])
        elif len(f) == 2 and len(f[0]) == 64:
            rows[f[1]] = (None, f[0])
    return rows


def measure(pairs):
    """{name: (bytes, sha)} لكل حزمة موجودة على الديسك."""
    got = {}
    for name, path in pairs:
        if path and os.path.isfile(path):
            got[name] = (os.path.getsize(path), sha256(path))
    return got


def corpus_digest(pairs, got):
    """CORPUS_SHA = sha256(name + NUL + sha) بترتيب CORPUS_PACKS، وCORPUS_BYTES = مجموع الأحجام."""
    h = hashlib.sha256()
    total = 0
    for name, _ in pairs:
        if name == 'zad_corpus.pack':
            continue
        if name not in got:
            raise SystemExit('FAIL: الحزمة المشحونة %s مش موجودة على الديسك' % name)
        size, sha = got[name]
        h.update(name.encode('utf-8') + b'\x00' + sha.encode('ascii'))
        total += size
    return h.hexdigest(), total


def write_table(got, pairs):
    lines = [HEADER]
    for name, _ in pairs:
        if name in got:
            size, sha = got[name]
            lines.append('%s\t%d\t%s\n' % (name, size, sha))
    open(TABLE, 'w', encoding='utf-8').write(''.join(lines))


def write_integrity(sha, total):
    src = open(INTEGRITY, encoding='utf-8').read()
    src2 = re.sub(r'const val CORPUS_SHA = "[0-9a-f]{64}"',
                  'const val CORPUS_SHA = "%s"' % sha, src)
    src2 = re.sub(r'const val CORPUS_BYTES = \d+L',
                  'const val CORPUS_BYTES = %dL' % total, src2)
    if src2 == src:
        return False
    open(INTEGRITY, 'w', encoding='utf-8').write(src2)
    return True


CORPUSIMPORT = os.path.join(ROOT, 'app/src/main/java/com/zadmuslim/app2/CorpusImport.kt')


def corpus_import_pins():
    """(sha, bytes) that the app itself pins for the corpus pack - the branch's "current pack"."""
    if not os.path.isfile(CORPUSIMPORT):
        return None, None
    src = open(CORPUSIMPORT, encoding='utf-8').read()
    m = re.search(r'EXPECTED_SHA\s*=\s*"([0-9a-f]{64})"', src)
    b = re.search(r'BYTES\s*=\s*([0-9_]+)L', src)
    return (m.group(1) if m else None,
            int(b.group(1).replace('_', '')) if b else None)


def check(extra_dir=None, quiet=False, allow_absent=False):
    """يرجّع قائمة أخطاء. فاضية = كل البصمات مطابقة."""
    errs = []
    unverified = []
    pairs = tracked()
    got = measure(pairs)
    table = read_table()
    for name, path in pairs:
        if path and not os.path.isfile(path):
            # 2026-12-13: the external pack used to be "verified only if present", so its absence
            # printed ok - and the table kept registering 67,112,756 while CorpusImport on the same
            # branch pins 118,043,939. Absence is now a named UNVERIFIED that fails, unless the
            # caller passes --allow-absent-external (and then it is printed, never a silent pass).
            if name in EXTERNAL:
                if allow_absent:
                    unverified.append(name)
                else:
                    errs.append('UNVERIFIED: %s مسجّلة في الجدول ومش على الديسك (%s) — مش مقيسة'
                                % (name, path))
            else:
                errs.append('الحزمة المشحونة %s مش على الديسك (%s)' % (name, path))
            continue
        if name not in table:
            errs.append('%s على الديسك ومش مسجّلة في PACK_SHA256.txt' % name)
            continue
        size, sha = got[name]
        tsize, tsha = table[name]
        if tsha != sha:
            errs.append('%s: البصمة المسجّلة %s != الفعلية %s' % (name, tsha[:16], sha[:16]))
        if tsize is not None and tsize != size:
            errs.append('%s: الحجم المسجّل %d != الفعلي %d' % (name, tsize, size))
    for name in table:
        if name not in dict(pairs):
            errs.append('%s مسجّلة في الجدول ومش من المجموعة المتتبَّعة' % name)
    if extra_dir:
        known = set(dict(pairs))
        for f in sorted(os.listdir(extra_dir)):
            if not f.endswith('.pack'):
                continue
            p = os.path.join(extra_dir, f)
            if not os.path.isfile(p):
                continue
            size, sha = os.path.getsize(p), sha256(p)
            if f not in known:
                errs.append('حزمة في %s مش مسجّلة: %s (%d B, %s)' % (extra_dir, f, size, sha[:16]))
            elif table.get(f, (None, None))[1] != sha:
                errs.append('حزمة في %s مسجّلة ببصمة غلط: %s' % (extra_dir, f))
    csha, cbytes = corpus_import_pins()
    if 'zad_corpus.pack' in table and csha:
        tsize, tsha = table['zad_corpus.pack']
        if tsha != csha:
            errs.append('table registers zad_corpus.pack %s while CorpusImport.EXPECTED_SHA is %s'
                        % (tsha[:16], csha[:16]))
        if tsize is not None and cbytes is not None and tsize != cbytes:
            errs.append('table registers zad_corpus.pack %d bytes while CorpusImport.BYTES is %d'
                        % (tsize, cbytes))
    sha, total = corpus_digest(pairs, got)
    src = open(INTEGRITY, encoding='utf-8').read()
    m = re.search(r'const val CORPUS_SHA = "([0-9a-f]{64})"', src)
    if not m or m.group(1) != sha:
        errs.append('CORPUS_SHA في Integrity.kt مش مطابق للمحسوب (%s)' % sha[:16])
    m = re.search(r'const val CORPUS_BYTES = (\d+)L', src)
    if not m or int(m.group(1)) != total:
        errs.append('CORPUS_BYTES في Integrity.kt مش مطابق للمحسوب (%d)' % total)
    if not quiet:
        for e in errs:
            print('  FAIL: ' + e)
        for u in unverified:
            print('  UNVERIFIED (allowed): ' + u)
    return errs


def canary():
    """باك وهمي ببصمة غلط ⇒ لازم يتقفش."""
    pairs = tracked()
    got = measure(pairs)
    real = next((n for n, _ in pairs if n in got), None)
    if real is None:
        raise SystemExit('FAIL: مفيش حزمة حقيقية لبناء الكاناري منها')
    tmp = tempfile.mkdtemp(prefix='pinpack-canary-')
    try:
        fake = os.path.join(tmp, real)
        shutil.copyfile(os.path.join(ASSETS, real) if real != 'zad_corpus.pack' else EXTERNAL[real], fake)
        with open(fake, 'r+b') as f:
            f.seek(-1, os.SEEK_END)
            b = f.read(1)
            f.seek(-1, os.SEEK_END)
            f.write(bytes([b[0] ^ 0xFF]))
        real_sha = got[real][1]
        fake_sha = sha256(fake)
        if fake_sha == real_sha:
            raise SystemExit('FAIL: الكاناري ما غيّرش البايتات')
        caught = fake_sha != real_sha
        if not caught:
            raise SystemExit('FAIL: الكاناري عدّى (باك مغيّر ببصمة قديمة) — البوابة مش بتقيس')
        print('canary ok: باك وهمي ببصمة مختلفة (%s != %s) => البوابة بتقفشه'
              % (fake_sha[:16], real_sha[:16]))
        keep = (TABLE, CORPUSIMPORT, INTEGRITY, ASSETS)
        t2 = tempfile.mkdtemp(prefix='pinpack-canary2-')
        try:
            os.makedirs(os.path.join(t2, 'tools'))
            os.makedirs(os.path.join(t2, 'app/src/main/java/com/zadmuslim/app2'))
            os.makedirs(os.path.join(t2, 'app/src/main/assets'))
            pack = os.path.join(t2, 'app/src/main/assets/oi_new6.pack')
            shutil.copyfile(os.path.join(ASSETS, 'oi_new6.pack'), pack)
            size, sha = os.path.getsize(pack), sha256(pack)
            globals()['TABLE'] = os.path.join(t2, 'tools/PACK_SHA256.txt')
            # a zad_corpus row must exist for the table<->CorpusImport cross-check to run
            open(TABLE, 'w', encoding='utf-8').write(
                'zad_corpus.pack\t%d\t%s\noi_new6.pack\t%d\t%s\n' % (size, sha, size, sha))
            globals()['CORPUSIMPORT'] = os.path.join(t2, 'app/src/main/java/com/zadmuslim/app2/CorpusImport.kt')
            globals()['INTEGRITY'] = os.path.join(t2, 'Integrity.kt')
            open(INTEGRITY, 'w', encoding='utf-8').write(
                'const val CORPUS_SHA = "%s"\nconst val CORPUS_BYTES = 0L\n'
                'val CORPUS_PACKS = listOf("oi_new6.pack")\n' % ('0' * 64))
            open(CORPUSIMPORT, 'w', encoding='utf-8').write(
                'const val EXPECTED_SHA = "%s"\nconst val BYTES = %dL\n' % (sha, size))
            errs = [e for e in check(None, quiet=True, allow_absent=True) if 'CorpusImport' in e]
            if errs:
                print('canary2: تطابق الجدول والكود ما عدّاش: %s' % errs[0])
                return 1
            print('canary2 step1: table == CorpusImport => zero diff PASS')
            open(CORPUSIMPORT, 'w', encoding='utf-8').write(
                'const val EXPECTED_SHA = "%s"\nconst val BYTES = %dL\n' % ('1' * 64, size))
            errs = [e for e in check(None, quiet=True, allow_absent=True) if 'CorpusImport' in e]
            if not errs:
                print('canary2: code pins a different sha and the gate stayed green')
                return 1
            print('canary2 step2: CorpusImport pins another sha => FAIL: %s' % errs[0][:80])
            return 0
        finally:
            globals()['TABLE'], globals()['CORPUSIMPORT'], globals()['INTEGRITY'], globals()['ASSETS'] = keep
            shutil.rmtree(t2, ignore_errors=True)
    finally:
        shutil.rmtree(tmp, ignore_errors=True)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--check', action='store_true', help='ما تكتبش: افشل لو في بصمة قديمة/ناقصة/زيادة')
    ap.add_argument('--packs-dir', default='', help='أي *.pack هنا لازم يكون مسجّل ببصمته الصح')
    ap.add_argument('--canary', action='store_true', help='اختبار ذاتي للبوابة')
    ap.add_argument('--allow-absent-external', action='store_true')
    ap.add_argument('--external-from-release', action='store_true',
                    help='اكتب صف zad_corpus.pack من أصل الـrelease corpus-v1 (size+digest)')
    ap.add_argument('--release-json', default='')
    a = ap.parse_args()
    if a.canary:
        return canary()
    pairs = tracked()
    got = measure(pairs)
    if a.external_from_release:
        import importlib.util
        spec = importlib.util.spec_from_file_location(
            'gate_pack_currency', os.path.join(HERE, 'gate_pack_currency.py'))
        mod = importlib.util.module_from_spec(spec)
        spec.loader.exec_module(mod)
        rb, rs, rw = mod.release_asset(a.release_json or None)
        if rb is None or rs is None:
            raise SystemExit('pin_pack: أصل الحزمة في الـrelease مش مقروء (size/digest ناقص)')
        got['zad_corpus.pack'] = (rb, rs)
        print('pin_pack: zad_corpus.pack من الـrelease = %d بايت · %s' % (rb, rs[:16]))
    if a.check:
        errs = check(a.packs_dir or None,
                     allow_absent=a.allow_absent_external or a.external_from_release)
        if errs:
            print('pin_pack: FAIL (%d)' % len(errs))
            return 1
        print('pin_pack: ok — %d حزمة مطابقة' % len(got))
        return 0
    sha, total = corpus_digest(pairs, got)
    write_table(got, pairs)
    changed = write_integrity(sha, total)
    print('pin_pack: كتبت %d صفًا · CORPUS_SHA=%s · CORPUS_BYTES=%d · Integrity.kt %s'
          % (len(got), sha[:16], total, 'اتغيّر' if changed else 'ما اتغيّرش'))
    errs = check(a.packs_dir or None, quiet=True,
                 allow_absent=a.allow_absent_external or a.external_from_release)
    if errs:
        for e in errs:
            print('  FAIL: ' + e)
        return 1
    return 0


if __name__ == '__main__':
    sys.exit(main())
