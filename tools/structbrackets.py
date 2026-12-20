#!/usr/bin/env python3
"""أقواس البنية في ملفات vol/data/oi_lz — بوابة منع رجوع.

المشكلة اللي البوابة دي بتمنعها (2026-12-12): مروّر تعامل مع `{` `}` بـregex وشال
`window.DB=window.DB||{}` كأنه «زوج اقتباس فاضي» ⇒ ١٦٨ ملف فهرس بقى JavaScript غير صالح.

القاعدة: أقواس البنية **برّه السلاسل** لازم تفضل زي خط الأساس بالحرف (العدّ والرأس)،
و`{` `}` جوّه السلاسل هي علامات اقتباس ومسموح تتغيّر.
"""
import json, lzma, os, sys

BASE = os.path.join(os.path.dirname(os.path.abspath(__file__)), 'struct_baseline.json')


def read(p):
    b = open(p, 'rb').read()
    if p.endswith('.lzma'):
        b = lzma.decompress(b, format=lzma.FORMAT_ALONE)
    return b.decode('utf-8', 'replace')


def counts(text):
    """(فتح, إغلاق) برّه السلاسل — مُحلِّل بسيط يفهم `"` `'` `` ` `` و`\\`."""
    so = sc = 0
    q = None
    esc = False
    for ch in text:
        if q:
            if esc:
                esc = False
            elif ch == '\\':
                esc = True
            elif ch == q:
                q = None
            continue
        if ch in '"\'`':
            q = ch
        elif ch == '{':
            so += 1
        elif ch == '}':
            sc += 1
    return so, sc


def facts(p):
    t = read(p)
    so, sc = counts(t)
    return {'struct_open': so, 'struct_close': sc, 'head': t[:80], 'len': len(t)}


def write_baseline(data_dir, path=BASE):
    files = sorted(f for f in os.listdir(data_dir) if f.endswith('.lzma'))
    out = {f: facts(os.path.join(data_dir, f)) for f in files}
    json.dump(out, open(path, 'w'), ensure_ascii=False, indent=0)
    return len(out)


def check(data_dir, baseline=BASE):
    """يرجع (bad, lines, totals)."""
    base = json.load(open(baseline))
    files = sorted(f for f in os.listdir(data_dir) if f.endswith('.lzma'))
    bad, lines, to = 0, [], [0, 0]
    for f in files:
        c = facts(os.path.join(data_dir, f))
        to[0] += c['struct_open']
        to[1] += c['struct_close']
        if c['struct_open'] != c['struct_close']:
            lines.append('IMBALANCED-STRUCT %s %d/%d' % (f, c['struct_open'], c['struct_close']))
            bad += 1
        b = base.get(f)
        if not b:
            lines.append('NEW-FILE %s (مش في خط الأساس)' % f)
            bad += 1
            continue
        if b['struct_open'] != c['struct_open'] or b['struct_close'] != c['struct_close']:
            lines.append('STRUCT-CHANGED %s %d/%d -> %d/%d' % (
                f, b['struct_open'], b['struct_close'], c['struct_open'], c['struct_close']))
            bad += 1
        if b['head'] != c['head']:
            lines.append('HEAD-CHANGED %s' % f)
            bad += 1
    return bad, lines, to


def selftest(data_dir, baseline=BASE):
    """كاناري: نشيل `{}` من رأس ملف ونشوف البوابة بتحمر."""
    import shutil, tempfile
    src = os.path.join(data_dir, 'bagh_idx.lzma')
    if not os.path.exists(src):
        src = os.path.join(data_dir, sorted(os.listdir(data_dir))[0])
    tmp = tempfile.mkdtemp()
    dst = os.path.join(tmp, os.path.basename(src))
    t = read(src)
    planted = t.replace('||{}', '||', 1)
    if planted == t:
        planted = t.replace('{}', '', 1)
    open(dst, 'wb').write(lzma.compress(planted.encode('utf-8'), format=lzma.FORMAT_ALONE))
    shutil.copyfile(baseline, os.path.join(tmp, 'struct_baseline.json'))
    bad, lines, _ = check(tmp, os.path.join(tmp, 'struct_baseline.json'))
    shutil.rmtree(tmp)
    return bad > 0, lines


def gate(root):
    d = os.path.join(root, 'app/src/main/assets/vol/data/oi_lz')
    if not os.path.isdir(d):
        # الشجرة المصنوعة (fixture) مالهاش كوربس oi_lz أصلًا ⇒ «غير مقيس» بصدق، مش FAIL.
        # على أي شجرة حقيقية (بلا علامة SYNTHETIC) الغياب عيب ⇒ FAIL.
        if os.path.isfile(os.path.join(root, 'tools', 'SYNTHETIC_TREE.txt')):
            return None, 'G170: غير مقيس — الشجرة المصنوعة مالهاش مجلد oi_lz (مقيس في الـCI على الحقيقة)'
        return False, 'G170: مجلد oi_lz مش موجود'
    # خط الأساس بيتقري من الشجرة اللي بتتقاس، مش من الشجرة اللي الأداة ساكنة فيها:
    # غير كده الكاناري على شجرة مصنوعة بيحمر لسبب غلط (ملف مش في خط الأساس الحقيقي).
    b = os.path.join(root, 'tools', 'struct_baseline.json')
    if not os.path.isfile(b):
        if os.path.isfile(os.path.join(root, 'tools', 'SYNTHETIC_TREE.txt')):
            return None, 'G170: غير مقيس — الشجرة المصنوعة مالهاش خط أساس ولا كوربس (مقيس في الـCI على الحقيقة)'
        return False, 'G170: خط الأساس مش موجود في الشجرة (%s)' % b
    bad, lines, to = check(d, b)
    ok_canary, clines = selftest(d, b)
    msg = 'G170: أقواس بنية %d/%d · ملفات سيئة=%d · كاناري=%s' % (to[0], to[1], bad, 'أحمر ✔' if ok_canary else 'أخضر ✘')
    if not ok_canary:
        return False, msg + ' — الكاناري مش بتحمر (البوابة مش بتعض)'
    if bad:
        return False, msg + ' | ' + ' ; '.join(lines[:6])
    return True, msg


if __name__ == '__main__':
    root = sys.argv[1] if len(sys.argv) > 1 else '.'
    ok, msg = gate(root)
    print(msg)
    sys.exit(0 if ok else 1)
