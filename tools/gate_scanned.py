# -*- coding: utf-8 -*-
"""SCANNED — كل بوابة تقول كام حاجة فحصتها، والرقم مقيس من التشغيل مش مكتوب.

السبب (2026-12-14): ١٨٢ بوابة من ١٨٦ كانت بتطبع PASS بلا أي رقم، يعني «نجحت» ومش عارفين
فحصت إيه. بوابة مابتقولش كام حاجة شافت هي بوابة مابتثبتش إنها شافت حاجة أصلًا.

العقد:
  1. مخرجات كل بوابة فيها سطر `SCANNED=<رقم> <وحدة>` — مثال: `SCANNED=286 books`.
  2. الرقم بيتقاس وقت التشغيل: إما البوابة بتحسبه من اللي بتعدّيه، أو العدّاد المركزي
     (Probe) بيعدّ الملفات اللي البوابة قريتها فعلًا من الشجرة.
  3. بوابة مابتطبعش SCANNED ⇒ FAIL بالاسم (NO_SCANNED)، مش PASS صامت.
  4. SCANNED=0 ⇒ FAIL (MISSING): صفر مدخل مش نجاح — نفس قاعدة G303/G400.

الاستخدام في بوابة:
    from gate_scanned import scanned
    return True, "... · " + scanned(len(rows), "books")

والعدّاد المركزي (`Probe`) بيشتغل في `gates.run` حوالين كل بوابة، فالبوابة اللي مابتطبعش
رقم بتاخد عدد الملفات اللي قريتها فعلًا — واللي ماقرتش ولا ملف بتفشل.
"""
import builtins
import glob as _glob
import io
import os
import re
import sys

PAT = re.compile(r'SCANNED=(\d+)\s+(\S+)')


def scanned(n, unit):
    """السطر المعياري: SCANNED=<n> <unit>."""
    return 'SCANNED=%d %s' % (int(n), unit)


def has_scanned(detail):
    return bool(PAT.search(detail or ''))


def measure(detail):
    """(n, unit) من مخرجات البوابة، أو (None, None)."""
    m = PAT.search(detail or '')
    return (int(m.group(1)), m.group(2)) if m else (None, None)


def enforce(gid, ok, detail):
    """بوابة بلا SCANNED ⇒ FAIL. وSCANNED=0 ⇒ FAIL.

    N/A (ok is None) بتفضل N/A: «غير مقيس» إعلان صريح، مش نجاح ولا فشل.
    """
    if ok is None:
        return ok, detail
    n, unit = measure(detail)
    if n is None:
        return False, 'NO_SCANNED: البوابة مابتطبعش عدد ما فحصته (SCANNED=<رقم> <وحدة>) — ' + (detail or '')
    if n == 0:
        return False, 'MISSING: SCANNED=0 — صفر مدخل مش نجاح — ' + (detail or '')
    return ok, detail


class Probe(object):
    """يعدّ الملفات والمجلدات اللي البوابة قريتها من الشجرة أثناء تشغيلها.

    بيتخطّى ملفات البايثون المستوردة (دي استيراد مش فحص)، وملفات خارج الشجرة.
    """

    def __init__(self, root):
        self.root = os.path.abspath(root)
        self.files = set()
        self.dirs = set()
        self._saved = []

    def _inside(self, p):
        try:
            ap = os.path.abspath(p)
        except Exception:
            return False
        return ap == self.root or ap.startswith(self.root + os.sep)

    def _note_file(self, p):
        if isinstance(p, bytes):
            p = p.decode('utf-8', 'replace')
        if isinstance(p, str) and self._inside(p):
            self.files.add(os.path.abspath(p))

    def _note_dir(self, p):
        if isinstance(p, bytes):
            p = p.decode('utf-8', 'replace')
        if isinstance(p, str) and self._inside(p):
            self.dirs.add(os.path.abspath(p))

    def __enter__(self):
        probe = self
        real_open, real_io_open = builtins.open, io.open
        real_listdir, real_scandir = os.listdir, os.scandir
        real_glob = _glob.glob
        real_walk = os.walk

        def my_open(file, *a, **k):
            if isinstance(file, (str, bytes, os.PathLike)):
                try:
                    probe._note_file(os.fspath(file))
                except Exception:
                    pass
            return real_open(file, *a, **k)

        def my_listdir(path='.'):
            probe._note_dir(os.fspath(path) if isinstance(path, (str, bytes, os.PathLike)) else path)
            return real_listdir(path)

        def my_scandir(path='.'):
            probe._note_dir(os.fspath(path) if isinstance(path, (str, bytes, os.PathLike)) else path)
            return real_scandir(path)

        def my_glob(pattern, *a, **k):
            out = real_glob(pattern, *a, **k)
            for x in out:
                probe._note_file(x)
            return out

        def my_walk(top, *a, **k):
            probe._note_dir(top if isinstance(top, str) else '.')
            return real_walk(top, *a, **k)

        self._saved = [(builtins, 'open', real_open), (io, 'open', real_io_open),
                       (os, 'listdir', real_listdir), (os, 'scandir', real_scandir),
                       (_glob, 'glob', real_glob), (os, 'walk', real_walk)]
        builtins.open = my_open
        io.open = my_open
        os.listdir = my_listdir
        os.scandir = my_scandir
        _glob.glob = my_glob
        os.walk = my_walk
        return self

    def __exit__(self, *exc):
        for mod, name, fn in self._saved:
            setattr(mod, name, fn)
        self._saved = []
        return False

    def count(self):
        """عدد الملفات المقروءة فعلًا — ناقص ملفات البايثون اللي اتستوردت أثناء البوابة."""
        imported = set()
        for m in list(sys.modules.values()):
            f = getattr(m, '__file__', None)
            if f:
                imported.add(os.path.abspath(f))
        return len(self.files - imported), len(self.dirs)


def summarise(results):
    """٣ أرقام للتقفيلة: بيطبع · فشل لأنها مش عارفة · لسه على العدّاد المركزي.

    results: [(gid, verdict, detail)] — verdict من PASS/FAIL/N/A/EXC/BROKEN.
    """
    printed, no_scanned, generic = 0, 0, 0
    for row in results:
        gid, verdict, detail = row[0], row[1], row[2]
        auto = row[3] if len(row) > 3 else False
        if verdict in ('EXC', 'BROKEN', 'N/A', 'SKIP'):
            continue
        if (detail or '').startswith('NO_SCANNED:'):
            no_scanned += 1
            continue
        n, unit = measure(detail)
        if n is None:
            no_scanned += 1
        elif auto:
            # السطر أضافه العدّاد المركزي: رقم مقيس، بس البوابة لسه ماحددتش وحدتها.
            generic += 1
            printed += 1
        else:
            printed += 1
    return {'printed': printed, 'no_scanned': no_scanned, 'generic': generic}


def capture_stdout(fn):
    """ينفّذ fn ويرجّع (rc, النص) — النص بيتطبع زي ما هو، والبوابة بتقرا منه رقمها المقيس.

    البوابات اللي بتشغّل سيلفست جوّاها (G234 · G235) بتقيس في شجرة مؤقتة بره الشجرة، فالعدّاد
    المركزي مابيشوفش ملفاتها. رقمها الصح من مخرج السيلفست نفسه (عدد الحالات المقيسة).
    """
    import contextlib
    import io as _io
    buf = _io.StringIO()
    with contextlib.redirect_stdout(buf):
        rc = fn()
    txt = buf.getvalue()
    print(txt, end='')
    return rc, txt
