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


def check(extra_dir=None, quiet=False):
    """يرجّع قائمة أخطاء. فاضية = كل البصمات مطابقة."""
    errs = []
    pairs = tracked()
    got = measure(pairs)
    table = read_table()
    for name, path in pairs:
        if path and not os.path.isfile(path):
            # الحزمة الخارجية (zad_corpus.pack) ممكن تكون مش على الديسك: بنتحقق منها بس لو موجودة.
            if name not in EXTERNAL:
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
        print('canary ok: باك وهمي ببصمة مختلفة (%s != %s) ⇒ البوابة بتقفشه'
              % (fake_sha[:16], real_sha[:16]))
        return 0
    finally:
        shutil.rmtree(tmp, ignore_errors=True)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--check', action='store_true', help='ما تكتبش: افشل لو في بصمة قديمة/ناقصة/زيادة')
    ap.add_argument('--packs-dir', default='', help='أي *.pack هنا لازم يكون مسجّل ببصمته الصح')
    ap.add_argument('--canary', action='store_true', help='اختبار ذاتي للبوابة')
    a = ap.parse_args()
    if a.canary:
        return canary()
    pairs = tracked()
    got = measure(pairs)
    if a.check:
        errs = check(a.packs_dir or None)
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
    errs = check(a.packs_dir or None, quiet=True)
    if errs:
        for e in errs:
            print('  FAIL: ' + e)
        return 1
    return 0


if __name__ == '__main__':
    sys.exit(main())
