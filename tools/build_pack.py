#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""build_pack.py — أمر واحد: قائمة مفاتيح + مسار المصدر ⇒ باك ZPK1 + بصمة. بلا خطوات يدوية.

ليه الملف ده
------------
كان في الشجرة كاتب واحد (`zpk_write.py`) لكن مفيش أمر واحد يبني **مجموعة كتب** منه: البناء الكامل كان
بيمر على `oi/build_all.py` (مش موصول) و`zpk_build.py` (shim)، ومحدش فيهم بياخد قائمة مفاتيح ويطلّع
باك + بصمة. النتيجة: كل تحديث محتوى = خطوات يدوية، والبصمة بتتكتب بالإيد.

الأداة دي بتعمل حاجة واحدة: تقرا قائمة المفاتيح، تحوّل كل مفتاح لملفاته، تتحقق إن **كل** مفتاح لقى ملفاته،
وتسلّم القائمة للكاتب الوحيد (`zpk_write.py`) كمانيفست — فمافيش نسخة تانية من منطق الكتابة.

الحتمية
-------
نفس (قائمة المفاتيح + محتوى المصدر + chunkSize + preset + إصدار liblzma) ⇒ نفس sha256 بالحرف.
مفيش طابع زمني ولا مسار مؤقت ولا عشوائية في المسار ده (v2). الأداة بتطبع إصدار liblzma مع كل بناء،
و`--repro` بيبني مرتين ويقارن بنفسه. التست: `tools/test_build_pack.py`.

الاستخدام
---------
  build_pack.py --keys KEYS.txt --src DIR --out PACK [--manifest-out M] [--pin-out F]
                [--under data/] [--group NAME] [--exclude-group NAME] [--forbid-prefix had_]
                [--expect-entries N] [--expect-bytes N] [--expect-sha256 H]
                [--chunk-size 2097152] [--preset 6] [--verify] [--repro] [--json] [--dry-run]

ملف المفاتيح (UTF-8، سطر لكل مفتاح، `#` تعليق، سطور فاضية بتتخطى):
  - مفتاح كتاب: `had_bukhari` أو `z144` ⇒ بيتحوّل لكل ملفاته:
      * `<key>.js` و `<key>__p*.js`   (كتب مشحونة أجزاءً)
      * `<key><NN>.lzma`              (مجلدات OpenITI: مفتاح + رقم مجلد من خانتين)
      * `<key>_idx.lzma`              (فهرس الكتاب، لو موجود)
      * `<key>/…`                     (كتاب مشحون كمجلد)
  - مسار نسبي صريح: `data/had_bukhari.js` أو `HADITH_LICENSE.txt` ⇒ المدخل ده بالظبط.
  - مجموعة: سطر `[hadith]` أو `[oi]` بيفتح مجموعة، وكل المفاتيح بعده لحد السطر اللي بعده فيها.
    `--exclude-group hadith` بيشيل المجموعة كلها، و`--group oi` بيقصر عليها. اسم مجموعة مش موجود = فشل.

صفر فقدان
---------
أي مفتاح مالوش ولا ملف واحد ⇒ **فشل بصوت عالي** (كود خروج 2) وقائمة المفاتيح الناقصة، والباك مش بيتكتب
خالص (البناء بيحصل في ملف مؤقت وبعدين بيتنقل). مفيش «تخطي بصمت» ومفيش باك ناقص.

صفر «غير مقيس»
--------------
كل مدخل بيتقاس من بايتاته (أقسام). أي ملف شكلُه مش معروف ⇒ **فشل** (كود خروج 4) ومطبوع بالمفتاح بتاعه،
لأن رقم أقسام مجهول في تقرير التسليم أسوأ من بناء واقف. `--allow-unmeasured` للاستثناء الواعي فقط.

المخرج (على الشاشة، و`--json` للـCI):
  أعمال · مداخل · مجلدات · ملفات فهرس · أقسام · بايت · sha256 · مانيفست sha256 · غير مقيس · chunk/preset/lzma
أكواد الخروج: 0 تمام · 2 مفتاح ناقص · 3 اسم في أكتر من مسار · 4 ملف غير مقيس · 5 مجموعة مش موجودة · 6 الكاتب فشل · 7 مفتاح ممنوع · 8 مش مطابق للمتوقع.
"""
import argparse, hashlib, json, lzma, os, re, subprocess, sys, tempfile

HERE = os.path.dirname(os.path.abspath(__file__))
WRITER = os.path.join(HERE, 'zpk_write.py')

VOL_LZMA = re.compile(r'^(?P<key>.+?)(?P<id>\d{2})\.lzma$')
AUX_EXT = ('.txt', '.tsv', '.json', '.md', '.csv')


# ---------------------------------------------------------------- قائمة المفاتيح
def read_keys(path):
    """[(مفتاح, رقم السطر, المجموعة)] — تكرار المفتاح بيتحسب مرة، والترتيب محفوظ."""
    out, seen = [], set()
    group = ''
    with open(path, encoding='utf-8') as f:
        for i, line in enumerate(f, 1):
            s = line.strip()
            if not s or s.startswith('#'):
                continue
            if s.startswith('[') and s.endswith(']'):
                group = s[1:-1].strip()
                continue
            if s in seen:
                continue
            seen.add(s)
            out.append((s, i, group))
    return out


# ---------------------------------------------------------------- تحويل المفتاح لملفات
def index_source(src):
    """كل الملفات تحت المصدر: basename → [مسارات نسبية] (مرة واحدة، عشان الألف مفتاح ما يمشوش الشجرة)."""
    by_base = {}
    for root, dirs, files in os.walk(src):
        dirs.sort()
        for name in sorted(files):
            rel = os.path.relpath(os.path.join(root, name), src).replace(os.sep, '/')
            by_base.setdefault(name, []).append(rel)
    return by_base


def resolve(key, src, by_base):
    """(مسارات نسبية, نوع) — نوع: exact | book | missing."""
    # مسار صريح
    if '/' in key or key in by_base or os.path.isfile(os.path.join(src, key)):
        if os.path.isfile(os.path.join(src, key)):
            return [key], 'exact'
        if key in by_base and '/' not in key:
            return list(by_base[key]), 'exact'
        return [], 'missing'

    hits = []
    for name, rels in by_base.items():
        if name == key + '.js' or (name.startswith(key + '__p') and name.endswith('.js')):
            hits.extend(rels)
        else:
            m = VOL_LZMA.match(name)
            if m and m.group('key') == key:
                hits.append((m.group('id'), rels[0]))
            elif name == key + '_idx.lzma':
                hits.extend(rels)
    if not hits:
        pref = key + '/'
        for name, rels in by_base.items():
            for r in rels:
                if r.startswith(pref):
                    hits.append(r)
    vols = sorted([h for h in hits if isinstance(h, tuple)])
    rest = sorted([h for h in hits if not isinstance(h, tuple)])
    out = [r for _id, r in vols] + rest
    return out, ('book' if out else 'missing')


# ---------------------------------------------------------------- عدّ الأقسام من البايتات
def sections_oi_volume(path):
    """مجلد OpenITI: `DB.oi["<key>"]=[[عنوان,نص],…]` بعد فك LZMA ⇒ عدد الأقسام."""
    raw = lzma.decompress(open(path, 'rb').read(), format=lzma.FORMAT_ALONE)
    txt = raw.decode('utf-8', 'replace')
    m = re.search(r'DB\.oi\s*\[[^\]]*\]\s*=\s*(\[.*)', txt, re.S)
    if not m:
        return None
    s = m.group(1)
    k = s.rfind(';')
    if k >= 0:
        s = s[:k]
    try:
        arr = json.loads(s)
    except Exception:
        return None
    return len(arr) if isinstance(arr, list) else None


def sections_hadith(path):
    """كتاب حديث: `window.HAD_X={…}` ⇒ (أقسام = أبواب, كُتب = kits)."""
    txt = open(path, encoding='utf-8').read()
    m = re.search(r'window\.HAD_\w+\s*=\s*(\{.*)', txt, re.S)
    if not m:
        return None, None
    s = m.group(1)
    k = s.rfind(';')
    if k >= 0:
        s = s[:k]
    try:
        obj = json.loads(s)
    except Exception:
        return None, None
    babs = obj.get('babs')
    kits = obj.get('kits')
    return (len(babs) if isinstance(babs, list) else None,
            len(kits) if isinstance(kits, list) else None)


def measure(src, rel):
    """(أقسام, كُتب, نوع) — أقسام None يعني غير مقيس. النوع: volume | index | book | aux | unknown."""
    name = rel.rsplit('/', 1)[-1]
    p = os.path.join(src, rel)
    if name.endswith('_idx.lzma'):
        return None, None, 'index'
    if name.endswith('.lzma'):
        return sections_oi_volume(p), None, 'volume'
    if name.endswith('.js') and name.startswith('had_'):
        s, k = sections_hadith(p)
        return s, k, 'book'
    if name.endswith(AUX_EXT):
        return None, None, 'aux'
    return None, None, 'unknown'


# ---------------------------------------------------------------- البناء
def main():
    ap = argparse.ArgumentParser(description='بناء باك ZPK1 من قائمة مفاتيح — أمر واحد، حتمي.')
    ap.add_argument('--keys', required=True, help='ملف المفاتيح (سطر لكل مفتاح، # تعليق، [مجموعة])')
    ap.add_argument('--src', required=True, help='جذر المصدر (مسارات المداخل نسبية له)')
    ap.add_argument('--out', required=True, help='ملف الباك الناتج')
    ap.add_argument('--manifest-out', default='', help='مانيفست ZPKMANIFEST2 الناتج')
    ap.add_argument('--pin-out', default='', help='جدول البصمات (اسم<TAB>بايت<TAB>sha256) — السطر بيتحدّث مش يتكرر')
    ap.add_argument('--under', action='append', default=[],
                    help='اقصر الحل على المسارات اللي تبدأ بالبادئة دي (مثال: data/). يتكرر.')
    ap.add_argument('--group', action='append', default=[], help='اقصر على المجموعات دي (يتكرر)')
    ap.add_argument('--exclude-group', action='append', default=[], help='استبعد المجموعات دي (يتكرر)')
    ap.add_argument('--chunk-size', type=int, default=2 << 20)
    ap.add_argument('--preset', type=int, default=6)
    ap.add_argument('--verify', action='store_true', help='round-trip على الباك الناتج')
    ap.add_argument('--repro', action='store_true', help='ابني مرتين وقارن البايتات')
    ap.add_argument('--forbid-prefix', action='append', default=[],
                    help='افشل لو أي مفتاح بيبدأ بالبادئة دي (مثال: had_ عشان الحديث مش في حزمة المحتوى)')
    ap.add_argument('--allow-unmeasured', action='store_true',
                    help='اقبل ملفات غير مقيسة (الافتراضي: فشل)')
    ap.add_argument('--json', action='store_true', help='ملخص للـCI بصيغة JSON')
    ap.add_argument('--dry-run', action='store_true', help='حلّل المفاتيح واطبع الأرقام بلا كتابة باك')
    ap.add_argument('--expect-entries', type=int, default=0, help='افشل لو عدد المداخل مش الرقم ده')
    ap.add_argument('--expect-bytes', type=int, default=0, help='افشل لو حجم الباك مش الرقم ده')
    ap.add_argument('--expect-sha256', default='', help='افشل لو بصمة الباك مش دي')
    a = ap.parse_args()

    if not os.path.isdir(a.src):
        sys.exit('build_pack.py: المصدر مش مجلد: %s' % a.src)
    keys = read_keys(a.keys)
    if not keys:
        sys.exit('build_pack.py: ملف المفاتيح فاضي: %s' % a.keys)

    # مفتاح ممنوع في القائمة = فشل (الحديث في assets/data، مش في حزمة المحتوى)
    for pre in a.forbid_prefix:
        bad = [(k, l) for k, l, _g in keys if k.startswith(pre)]
        if bad:
            sys.stderr.write('build_pack.py: %d مفتاح ممنوع في القائمة (بادئة «%s»):\n'
                             % (len(bad), pre))
            for k, l in bad[:20]:
                sys.stderr.write('  سطر %d: %s\n' % (l, k))
            sys.exit(7)

    # المجموعات: استبعاد مجموعة كاملة (مثال: الحديث في assets/data مش في حزمة المحتوى)
    groups = sorted({g for _k, _l, g in keys})
    for g in a.exclude_group + a.group:
        if g not in groups:
            sys.exit('build_pack.py: المجموعة «%s» مش موجودة في %s — المجموعات: %s'
                     % (g, a.keys, ' · '.join(groups) or '(بلا)'))
    if a.group:
        keys = [t for t in keys if t[2] in a.group]
    if a.exclude_group:
        keys = [t for t in keys if t[2] not in a.exclude_group]
    if not keys:
        sys.exit('build_pack.py: بعد الاستبعاد مفيش ولا مفتاح — مفيش حزمة فاضية')

    by_base = index_source(a.src)
    if a.under:
        pref = tuple(a.under)
        by_base = {n: [r for r in rels if r.startswith(pref)] for n, rels in by_base.items()}
        by_base = {n: rels for n, rels in by_base.items() if rels}

    entries, missing, claimed, key_kind = [], [], {}, {}
    for key, line, _g in keys:
        rels, kind = resolve(key, a.src, by_base)
        if kind == 'missing' or not rels:
            missing.append((key, line))
            continue
        key_kind[key] = kind
        for r in rels:
            if r in claimed:
                continue
            claimed[r] = key
            entries.append(r)

    # نفس الاسم في مكانين = خطر تكرار صامت (المستودع فيه data/oi_lz و vol/data/oi_lz بمحتوى مختلف):
    # مش بنختار بالنيابة — بنفشل ونطلب --under.
    by_name = {}
    for r in entries:
        by_name.setdefault(r.rsplit('/', 1)[-1], []).append(r)
    dup = {n: rs for n, rs in by_name.items() if len(rs) > 1}
    if dup:
        sys.stderr.write('build_pack.py: %d اسم موجود في أكتر من مسار — مش هختار بالنيابة:\n' % len(dup))
        for n, rs in sorted(dup.items())[:10]:
            sys.stderr.write('  %s: %s\n' % (n, ' · '.join(rs)))
        sys.stderr.write('  حدّد الشجرة بـ --under data/ (أو المسار الصح) وأعد التشغيل.\n')
        sys.exit(3)

    # صفر فقدان: أي مفتاح بلا ملفات = فشل، والباك ما يتكتبش
    if missing:
        sys.stderr.write('build_pack.py: %d مفتاح من %d مالهاش أي ملف — الحزمة مش هتتبني:\n'
                         % (len(missing), len(keys)))
        for key, line in missing:
            sys.stderr.write('  سطر %d: %s  (مفيش %s.js ولا %s__p*.js ولا %s<NN>.lzma ولا %s/)\n'
                             % (line, key, key, key, key, key))
        sys.exit(2)

    # القياس من البايتات
    stats = {'works': sum(1 for k in key_kind if key_kind[k] == 'book'),
             'explicit': sum(1 for k in key_kind if key_kind[k] == 'exact'),
             'volumes': 0, 'indexes': 0, 'books': 0, 'sections': 0, 'kits': 0,
             'aux': 0, 'unmeasured': 0, 'entries': len(entries)}
    unmeasured = []
    for r in entries:
        sec, kits, kind = measure(a.src, r)
        if kind == 'volume':
            stats['volumes'] += 1
        elif kind == 'index':
            stats['indexes'] += 1
        elif kind == 'book':
            stats['books'] += 1
            stats['kits'] += kits or 0
        elif kind == 'aux':
            stats['aux'] += 1
        else:
            stats['unmeasured'] += 1
            unmeasured.append(r)
        if sec:
            stats['sections'] += sec
        elif kind in ('volume', 'book'):
            stats['unmeasured'] += 1
            unmeasured.append(r)

    per_group = {}
    for key, _l, g in keys:
        if key in key_kind:
            per_group[g] = per_group.get(g, 0) + 1

    # صفر «غير مقيس»: مفيش رقم أقسام مجهول في تقرير التسليم
    if unmeasured and not a.allow_unmeasured:
        sys.stderr.write('build_pack.py: %d مدخل غير مقيس (شكله مش معروف) — الحزمة مش هتتبني:\n'
                         % len(unmeasured))
        for r in unmeasured[:20]:
            sys.stderr.write('  %s  ← المفتاح %s\n' % (r, claimed.get(r, '?')))
        sys.stderr.write('  زوّد قارئ للشكل ده، أو --allow-unmeasured لو ده مقصود.\n')
        sys.exit(4)

    if a.dry_run:
        stats['bytes'] = None
        stats['sha256'] = None
    else:
        # مانيفست مؤقت بالمداخل المختارة بس، والكاتب الوحيد هو اللي بيكتب
        tmpd = tempfile.mkdtemp(prefix='build_pack.')
        stage = os.path.join(tmpd, 'stage.manifest')
        rows = []
        for r in entries:
            h = hashlib.sha256(open(os.path.join(a.src, r), 'rb').read()).hexdigest()
            rows.append('%s %s' % (h, r))
        body = '\n'.join(['ZPKMANIFEST2 %d' % len(rows)] + rows) + '\n'
        with open(stage, 'w', encoding='ascii') as f:
            f.write(body + 'ZPKMANIFEST2-END %s\n'
                    % hashlib.sha256(body.encode('ascii')).hexdigest())

        tmpout = a.out + '.building'
        cmd = [sys.executable, WRITER, '--manifest', stage, '--root', a.src, '--out', tmpout,
               '--chunk-size', str(a.chunk_size), '--preset', str(a.preset)]
        if a.manifest_out:
            cmd += ['--manifest-out', a.manifest_out]
        if a.verify:
            cmd.append('--verify')
        if a.repro:
            cmd.append('--repro')
        rc = subprocess.call(cmd)
        if rc != 0:
            if os.path.exists(tmpout):
                os.remove(tmpout)
            sys.exit('build_pack.py: الكاتب فشل (كود %d) — مفيش باك اتكتب' % rc)
        os.replace(tmpout, a.out)
        stats['bytes'] = os.path.getsize(a.out)
        stats['sha256'] = hashlib.sha256(open(a.out, 'rb').read()).hexdigest()

    # مطابقة المتوقع: معايير القبول بتمشي مع الأمر، مش في راس اللي بيشغّله
    exp = []
    if a.expect_entries and stats['entries'] != a.expect_entries:
        exp.append('مداخل: متوقع %d · طلع %d' % (a.expect_entries, stats['entries']))
    if a.expect_bytes and stats['bytes'] != a.expect_bytes:
        exp.append('بايت: متوقع %d · طلع %s' % (a.expect_bytes, stats['bytes']))
    if a.expect_sha256 and stats['sha256'] != a.expect_sha256:
        exp.append('sha256: متوقع %s · طلع %s' % (a.expect_sha256, stats['sha256']))
    if exp:
        sys.stderr.write('build_pack.py: البناء مش مطابق للمتوقع:\n')
        for e in exp:
            sys.stderr.write('  %s\n' % e)
        sys.exit(8)

    # سطر البصمة (نفس صيغة tools/PACK_SHA256.txt) — بيتحدّث، مش بيتكرر
    if a.pin_out and stats['sha256']:
        name = os.path.basename(a.out)
        line = '%s\t%d\t%s\n' % (name, stats['bytes'], stats['sha256'])
        kept, seen = [], False
        if os.path.exists(a.pin_out):
            for old in open(a.pin_out, encoding='utf-8'):
                if old.startswith(name + '\t'):
                    if not seen:
                        kept.append(line)
                        seen = True
                    continue
                kept.append(old)
        if not seen:
            if kept and not kept[-1].endswith('\n'):
                kept[-1] += '\n'
            kept.append(line)
        with open(a.pin_out, 'w', encoding='utf-8') as f:
            f.writelines(kept)

    # التقرير
    lzma_ver = lzma.__dict__.get('_lzma', 'liblzma')
    if a.json:
        out = dict(stats)
        out['keys_file'] = a.keys
        out['src'] = a.src
        out['out'] = a.out
        out['groups'] = per_group
        out['excluded_groups'] = a.exclude_group
        out['chunk_size'] = a.chunk_size
        out['preset'] = a.preset
        out['unmeasured_files'] = unmeasured[:50]
        print(json.dumps(out, ensure_ascii=False, indent=1))
        return 0

    print('== build_pack')
    print('  المفاتيح: %d من %s' % (len(keys), a.keys))
    print('  أعمال: %d' % stats['works'])
    print('  مداخل صريحة: %d' % stats['explicit'])
    if per_group:
        print('  مجموعات: %s' % ' · '.join('%s=%d' % (g or '(بلا)', n) for g, n in sorted(per_group.items())))
    if a.exclude_group:
        print('  مستبعدة: %s' % ' · '.join(a.exclude_group))
    print('  مجلدات: %d' % stats['volumes'])
    print('  كتب حديث: %d (كُتب داخلية %d)' % (stats['books'], stats['kits']))
    print('  ملفات فهرس: %d' % stats['indexes'])
    print('  ملفات مساعدة: %d' % stats['aux'])
    print('  أقسام: %d' % stats['sections'])
    print('  غير مقيس: %d' % stats['unmeasured'])
    for r in unmeasured[:20]:
        print('    - %s ← %s' % (r, claimed.get(r, '?')))
    print('  مداخل: %d' % stats['entries'])
    if a.forbid_prefix:
        print('  ممنوع: %s (صفر)' % ' · '.join(a.forbid_prefix))
    if a.expect_entries or a.expect_bytes or a.expect_sha256:
        print('  مطابق للمتوقع: أيوه')
    if stats['bytes'] is not None:
        print('  بايت: %d' % stats['bytes'])
        print('  sha256: %s' % stats['sha256'])
        if a.manifest_out:
            print('  مانيفست: %s' % hashlib.sha256(open(a.manifest_out, 'rb').read()).hexdigest())
    if a.under:
        print('  مقصور على: %s' % ' · '.join(a.under))
    print('  chunkSize=%d preset=%d lzma=%s' % (a.chunk_size, a.preset, lzma_ver))
    return 0


if __name__ == '__main__':
    sys.exit(main())
