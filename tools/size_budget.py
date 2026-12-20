#!/usr/bin/env python3
# © زاد المسلم · 2026
"""ميزانية حجم الـAPK — قياس يتكرر، مش رقم بيتكتب في تقرير وبعدين يصدأ.

الاستخدام:
    python3 tools/size_budget.py <apk> [--pack <zad_corpus.pack>] [--gate] [--json out.json] [--top N]

بيطبع:
  · الحجم الكلي بالبايت والميجا، عدد المداخل، مجموع المضغوط وغير المضغوط
  · تجميع لكل مجلد أصول (assets/vol · assets/data · assets/other · res · dex)
  · أكبر N مدخل
  · لو اتمرر --pack: عدد وحجم ملفات الأصول اللي بايتاتها **مطابقة بالبصمة** لمدخل جوه الباك
    (التكرار المقيس، مش المقدَّر) — وبيفشل لو الباك مش قابل للفتح (مفيش «مش مقيس» بيتحسب PASS)

المخرج JSON في الملف لو اتمرر --json، ومناسب لـRESULTS/.

سبب وجود الأداة: ١١٨ ميجا من المحتوى المكرر عاشت في الشجرة شهور لأن مفيش حاجة كانت بتقيسها.
الأداة دي بتقيس نفسها بنفس الأرقام اللي بتتسلّم، من الـAPK اللي اتولد فعلًا.
"""
import hashlib, json, os, sys, zipfile

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))


def sha256_bytes(b):
    return hashlib.sha256(b).hexdigest()


def sha256_file(p):
    h = hashlib.sha256()
    with open(p, 'rb') as f:
        while True:
            c = f.read(1 << 20)
            if not c:
                break
            h.update(c)
    return h.hexdigest()


def group_of(name):
    if name.startswith('assets/'):
        parts = name.split('/')
        if len(parts) > 2:
            return 'assets/' + parts[1]
        return 'assets'
    if name.endswith('.dex'):
        return 'dex'
    if name == 'resources.arsc' or name.startswith('res/'):
        return 'resources'
    return 'other'


def open_pack(path):
    """يفتح باك v2 بمحرك المشروع المستقل (tools/zpk_v2.py). باك v3 مختوم مش مقروء بلا مفاتيح."""
    try:
        from zpk_v2 import Zpk
    except Exception as e:
        raise SystemExit('size_budget: مش لاقي tools/zpk_v2.py (%s)' % e)
    try:
        return Zpk(path)
    except SystemExit:
        raise
    except Exception as e:
        raise SystemExit('size_budget: الباك مش قابل للفتح (%s) — الباك المختوم v3 محتاج فك ختم قبل القياس' % e)


# data/ فيه ملفين مش محتوى كتب: content-lines.json (أعداد أسطر صفحات المصحف للواجهة) وHADITH_LICENSE.txt (نص رخصة).
# دول بيفضلوا في الـAPK — البوابة بتمسك كتب الحديث بس (data/had_*).
CONTENT_PREFIXES = ('assets/vol/', 'assets/data/had_')
# حزم المحتوى الصغيرة (fatawa_plain · oi_new6) لسه جوّه الـAPK لأن Packs.ready بيقراها من الأصول —
# نقلها للحزمة خطوة تانية ببرنامجها، والرقم بتاعها مكتوب في RESULTS/size_report.md.
CONTENT_FILES = ('assets/mushaf_pages.pack',)


def content_entries(names):
    """مسارات المحتوى اللي المفروض تبقى في الحزمة، مش في الـAPK (قرار محمد ٢٩ نوفمبر: APK تحت ١٠٠ + حزمة منفصلة)."""
    out = []
    for n in names:
        if n in CONTENT_FILES or any(n.startswith(p) for p in CONTENT_PREFIXES):
            out.append(n)
    return out


def main(argv):
    if len(argv) < 2:
        raise SystemExit(__doc__)
    apk = argv[1]
    pack = None
    out = None
    top = 20
    gate = False
    i = 2
    while i < len(argv):
        a = argv[i]
        if a == '--pack':
            pack = argv[i + 1]; i += 2
        elif a == '--json':
            out = argv[i + 1]; i += 2
        elif a == '--gate':
            gate = True; i += 1
        elif a == '--top':
            top = int(argv[i + 1]); i += 2
        else:
            raise SystemExit('وسيط مش معروف: ' + a)
    if not os.path.isfile(apk):
        raise SystemExit('size_budget: مفيش APK على المسار ' + apk)

    size = os.path.getsize(apk)
    z = zipfile.ZipFile(apk)
    inf = z.infolist()
    comp = sum(x.compress_size for x in inf)
    raw = sum(x.file_size for x in inf)

    groups = {}
    entries = []
    for x in inf:
        g = group_of(x.filename)
        d = groups.setdefault(g, {'files': 0, 'compressed': 0, 'raw': 0})
        d['files'] += 1
        d['compressed'] += x.compress_size
        d['raw'] += x.file_size
        entries.append((x.compress_size, x.file_size, x.filename))

    print('APK      %s' % apk)
    print('bytes    %d  = %.2f MiB' % (size, size / 1048576.0))
    print('entries  %d   compressed %d   raw %d' % (len(inf), comp, raw))
    print('--- per group (compressed / raw / files) ---')
    for g, d in sorted(groups.items(), key=lambda kv: -kv[1]['compressed']):
        print('  %-16s %9.2f MiB  raw %9.2f MiB  %4d files' %
              (g, d['compressed'] / 1048576.0, d['raw'] / 1048576.0, d['files']))
    print('--- top %d entries ---' % top)
    for c, r, n in sorted(entries, reverse=True)[:top]:
        print('  %8.2f MiB  raw %8.2f MiB  %s' % (c / 1048576.0, r / 1048576.0, n))

    report = {
        'apk': apk, 'bytes': size, 'MiB': round(size / 1048576.0, 2),
        'entries': len(inf), 'compressed_total': comp, 'uncompressed_total': raw,
        'groups': groups,
        'top': [{'compressed': c, 'raw': r, 'name': n} for c, r, n in sorted(entries, reverse=True)[:top]],
    }

    if pack:
        if not os.path.isfile(pack):
            raise SystemExit('size_budget: مفيش باك على المسار ' + pack)
        pk = open_pack(pack)
        by_sha = {}
        for name in pk.files:
            by_sha.setdefault(sha256_bytes(pk.read(name)), []).append(name)
        dup_files = []
        dup_bytes = 0
        for c, r, n in entries:
            if not n.startswith('assets/'):
                continue
            h = sha256_bytes(z.read(n))
            if h in by_sha:
                dup_files.append({'asset': n, 'pack_entry': by_sha[h][0], 'bytes': r})
                dup_bytes += r
        report['pack'] = {
            'path': pack, 'bytes': os.path.getsize(pack), 'entries': len(pk.files),
            'sha256': sha256_file(pack),
            'duplicate_files': len(dup_files), 'duplicate_bytes': dup_bytes,
            'duplicate_MiB': round(dup_bytes / 1048576.0, 2),
        }
        print('--- duplication against pack ---')
        print('  pack %s  %d bytes  %d entries' % (pack, os.path.getsize(pack), len(pk.files)))
        print('  assets byte-identical to a pack entry: %d files = %d bytes = %.2f MiB'
              % (len(dup_files), dup_bytes, dup_bytes / 1048576.0))
        print('  the same bytes ship twice in the delivery (APK + content pack): %.2f MiB'
              % (dup_bytes / 1048576.0))

    if gate:
        inside = content_entries([x.filename for x in inf])
        gate_report = {'files': len(inside), 'bytes': sum(x.file_size for x in inf if x.filename in set(inside))}
        report['gate'] = gate_report
        print('--- content-in-APK gate ---')
        if inside:
            print('  FAIL: %d ملف محتوى رجع للـAPK = %d بايت = %.2f MiB'
                  % (len(inside), gate_report['bytes'], gate_report['bytes'] / 1048576.0))
            for n in sorted(inside)[:10]:
                print('    ' + n)
            raise SystemExit('size_budget: بوابة المحتوى فشلت — المحتوى مكانه الحزمة، مش الـAPK')
        print('  PASS: صفر ملف محتوى في الـAPK (vol · data · packs)')

    if out:
        os.makedirs(os.path.dirname(os.path.abspath(out)) or '.', exist_ok=True)
        with open(out, 'w', encoding='utf-8') as f:
            json.dump(report, f, ensure_ascii=False, indent=1)
        print('json     ' + out)
    return 0


if __name__ == '__main__':
    sys.exit(main(sys.argv))
