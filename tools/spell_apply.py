#!/usr/bin/env python3
# © زاد المسلم · 2026
"""يطبّق التصحيحات المؤكدة بضوابط صارمة، ويكتب diff كامل وأمر رجوع واحد.

الضوابط:
  - ما يتغيّر غير همزة/ألف/ياء (بما فيها مقعد الهمزة) والكشيدة والمحارف غير المرئية.
  - «إبن → ابن» مش من شغل الأداة أصلًا: بقت «مشتبه» في المحرك نفسه.
  - الكشيدة والمحارف غير المرئية بتتشال (تنسيق مش إملاء) — على مستوى السطر.
  - نص قرآني/اقتباس/عنوان: الماسح بيتخطاه، وهنا بنتأكد تاني.
  - المشتبه ما يتلمسش، ويتسلّم في ملف منفصل.

الاستخدام:
  python3 tools/spell_apply.py <root> --out DIR [--only PATH] [--apply]
"""
import argparse
import hashlib
import json
import re
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
import spell_audit as SA  # noqa: E402
import corpus_lz as CL  # noqa: E402

FAMILY = set('اأإآٱئؤءىي')
DROP = set('\u0640') | {chr(c) for c in range(0x064B, 0x0653)} | {'\u0670'}
LINE_RULES = ('R014', 'R016')


def sha256(path):
    h = hashlib.sha256()
    with open(path, 'rb') as f:
        for chunk in iter(lambda: f.read(1 << 20), b''):
            h.update(chunk)
    return h.hexdigest()


def norm(w):
    out = []
    for c in w:
        if c in DROP:
            continue
        if c in FAMILY:
            if not out or out[-1] != '*':
                out.append('*')
        else:
            out.append(c)
    return ''.join(out)


# أزواج معتمدة صريحة من المالك (قرار ١): بتغيّر حرف عادي، فمش بتعدّي الفحص العام.
EXPLICIT = {
    ('هذة', 'هذه'),
    ('اللة', 'الله'),          # كلمة قائمة لوحدها بس — «باللة» و«واللة» مش داخلة
    ('كذالك', 'كذلك'),
    ('ذالك', 'ذلك'),
    ('بذالك', 'بذلك'),
    ('بهاذين', 'بهذين'),
    ('علية السلام', 'عليه السلام'),   # العبارة دي بالظبط
    ('باللة', 'بالله'),
    ('واللة', 'والله'),
    ('صلى الله علية وسلم', 'صلى الله عليه وسلم'),
    ('هاذا', 'هذا'),
    ('هاذه', 'هذه'),
    ('لذالك', 'لذلك'),
    ('وكذالك', 'وكذلك'),
    ('وذالك', 'وذلك'),
}


def load_pairs(path=None):
    """الأزواج المراجَعة من tools/spell_pairs.json — المصدر الوحيد المسموح."""
    path = path or os.path.join(HERE, 'spell_pairs.json')
    if not os.path.isfile(path):
        return set()
    with open(path, encoding='utf-8') as f:
        d = json.load(f)
    fix = d.get('fix', {})
    if isinstance(fix, dict):
        out = {(a, b) for a, b in fix.items() if a and b}
        # جدول المحرك المراجَع (EXACT) مصدر مراجَع كمان — لازم يبقى مسموح
        out |= {(a, b) for a, b in SA.EXACT.items() if a and b}
        return out
    out = set()
    for row in fix:
        if isinstance(row, (list, tuple)) and len(row) >= 2:
            out.add((row[0], row[1]))
    return out


PAIRS_CACHE = {}


def _bare(t):
    """بلا تشكيل ولا كشيدة — للمطابقة مع الجدول."""
    return ''.join(c for c in t if not ('\u064B' <= c <= '\u0652')
                   and c not in ('\u0670', '\u0640'))


def allowed(orig, prop):
    if (orig, prop) in EXPLICIT:
        return True, ''
    if orig == prop:
        return False, 'مفيش تغيير'
    pairs = PAIRS_CACHE.get('fix')
    if pairs is None:
        pairs = PAIRS_CACHE['fix'] = load_pairs()
    if pairs:
        a, b = _bare(orig), _bare(prop)
        if (orig, prop) in pairs or (a, b) in pairs:
            return True, ''
        for pre in ('وال', 'بال', 'فال', 'كال', 'لل', 'ال', 'و', 'ف', 'ب', 'ل', 'ك'):
            if a.startswith(pre) and b.startswith(pre) and (a[len(pre):], b[len(pre):]) in pairs:
                return True, ''
        return False, 'قاعدة بره spell_pairs.json — مرفوضة'
    if norm(orig) == norm(prop):
        return True, ''
    return False, 'فيه حرف غير همزة/ياء/كشيدة اتغيّر — بره نطاق التصحيح الإملائي'


def fix_line(line):
    """(السطر بعد التنظيف, عدد الكشيدة, عدد المحارف غير المرئية) — «هـ» الهجرية محفوظة."""
    k = line.count(SA.TATWEEL)
    line = SA.strip_tatweel(line)
    inv = sum(1 for c in line if c in SA.INVISIBLE)
    line = ''.join(c for c in line if c not in SA.INVISIBLE)
    return line, k, inv


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('root')
    ap.add_argument('--out', required=True)
    ap.add_argument('--only', default='')
    ap.add_argument('--apply', action='store_true')
    ap.add_argument('--freq', default='')
    ap.add_argument('--manifest', default='', help='json: rel → sha256 للمرجع. أي ملف بصمته مختلفة بيتخطى.')
    ap.add_argument('--write-manifest', default='', help='يكتب بصمات الشجرة الحالية ويقف')
    ap.add_argument('--strict-manifest', action='store_true',
                    help='يتخطى أي ملف مش في المانيفست (الافتراضي: يعالجه ويسجّله)')
    ap.add_argument('--allow-skip-over', action='store_true',
                    help='يسمح بالتخطي فوق 10%% (الافتراضي: يوقف قبل أي كتابة)')
    a = ap.parse_args()
    os.makedirs(a.out, exist_ok=True)
    src = CL.Source(a.root)
    fpath = a.freq or os.path.join(a.out, 'spell_freq.json')
    if not os.path.isfile(fpath):
        SA.cmd_freq(src, a.out)
    freq = SA.load_freq(fpath)
    opts = {'min_freq': 25, 'vocalized': False}
    index = SA.load_index(a.root)
    files, _sk = SA.tree_files(a.root)
    units = sorted(files + SA.pack_entries(src))
    if a.only:
        units = [u for u in units if a.only in u]
    rows, blocked, suspects, patched, skipped_units = [], [], [], [], []
    quran_skipped = 0
    residual = []
    exempt = []
    manifest = {}
    if a.manifest and os.path.isfile(a.manifest):
        with open(a.manifest, encoding='utf-8') as f:
            manifest = json.load(f)

    def cut(t, n=120):
        t = ' '.join(str(t).split())
        return t if len(t) <= n else t[:n] + '…'

    if a.write_manifest:
        man = {}
        for rel in units:
            fp = os.path.join(a.root, rel)
            if os.path.isfile(fp):
                man[rel] = sha256(fp)
        with open(a.write_manifest, 'w', encoding='utf-8') as f:
            json.dump(man, f, ensure_ascii=False, indent=1, sort_keys=True)
        print(json.dumps({'manifest': a.write_manifest, 'files': len(man)}, ensure_ascii=False))
        return 0
    # ---- خطة العمل قبل أي كتابة: يعالج إيه، يتخطى إيه، وليه ----
    pack_names = set(SA.pack_entries(src))
    plan = {'process': [], 'new': [], 'skip': [], 'pack': []}
    for rel in units:
        if rel in pack_names:
            plan['pack'].append(rel)
            continue
        want = manifest.get(rel) if manifest else None
        fp = os.path.join(a.root, rel)
        if manifest and want is None:
            (plan['skip'] if a.strict_manifest else plan['new']).append(rel)
            continue
        if manifest and (not os.path.isfile(fp) or sha256(fp) != want):
            plan['skip'].append(rel)
            continue
        plan['process'].append(rel)
    total = len(units) or 1
    skip_ratio = (len(plan['skip']) + len(plan['pack'])) / total
    pre = {'units': len(units), 'to_process': len(plan['process']) + len(plan['new']),
           'new_outside_manifest': len(plan['new']), 'skipped_hash_mismatch': len(plan['skip']),
           'refused_pack_members': len(plan['pack']),
           'skip_ratio': round(skip_ratio, 3), 'strict_manifest': bool(a.strict_manifest)}
    print(json.dumps(pre, ensure_ascii=False))
    if plan['pack']:
        for rel in plan['pack']:
            skipped_units.append({'file': rel, 'why': 'جوّه باك — إعادة التغليف مش مدعومة'})
    for rel in plan['skip']:
        skipped_units.append({'file': rel,
                              'why': 'بصمة مختلفة عن المرجع — اتخطى' if rel in manifest
                              else 'مش في المرجع (وضع --strict-manifest)'})
    if skip_ratio > 0.10 and not a.allow_skip_over:
        print(json.dumps({'aborted': True, 'skip_ratio': round(skip_ratio, 3),
                          'reason': 'نسبة التخطي أكبر من 10% — وقفت قبل أي كتابة. '
                                    'لو ده متوقع استعمل --allow-skip-over'},
                         ensure_ascii=False), file=sys.stderr)
        if skipped_units:
            with open(os.path.join(a.out, 'skipped_units.json'), 'w', encoding='utf-8') as f:
                json.dump(skipped_units, f, ensure_ascii=False, indent=1)
        return 4
    new_files = []
    for rel in plan['new']:
        fp = os.path.join(a.root, rel)
        new_files.append({'file': rel, 'sha256': sha256(fp) if os.path.isfile(fp) else ''})
    if new_files:
        with open(os.path.join(a.out, 'new_files.json'), 'w', encoding='utf-8') as f:
            json.dump(new_files, f, ensure_ascii=False, indent=1)

    for rel in plan['process'] + plan['new']:
        txt, _how = SA.read_unit(src, rel)
        if txt is None:
            skipped_units.append({'file': rel, 'why': 'قراءة فشلت: ' + str(_how)})
            continue
        recs, st = SA._audit_unit(rel, txt, freq, opts, index=index)
        exempt.extend(dict(r, file=rel) for r in recs if r['severity'] == 'exempt')
        suspects.extend(r for r in recs if r['severity'] == 'review')
        approved = {}
        for r in recs:
            if r['severity'] != 'fix':
                continue
            if r['rule'] in LINE_RULES:
                approved.setdefault((r['sec'], r['line']), []).append(r)
                continue
            ok, why = allowed(r['original'], r['proposed'])
            if not ok:
                blocked.append(dict(r, why=why))
                continue
            approved.setdefault((r['sec'], r['line']), []).append(r)
        if not approved:
            continue
        out_txt, cursor = txt, 0
        for _target, obj in SA.assignments(txt):
            tp = SA.title_paths(obj, index=index)
            for path, body in SA.sections_of(obj):
                enc = SA._enc(body)
                quran_lines = {k + 1 for k, ln in enumerate(body.split('\n'))
                               if SA._qprot(ln, {})}
                quran_skipped += len(quran_lines)
                i = out_txt.find(enc, cursor)
                if i < 0:
                    skipped_units.append({'file': rel, 'sec': path,
                                          'why': 'النص مش موجود بعد المؤشر (نص مكرر أو ترميز)'})
                    continue
                new = body
                in_title = path in tp
                if True:
                    lines = new.split('\n')
                    line_start = [0]
                    for ln in lines[:-1]:
                        line_start.append(line_start[-1] + len(ln) + 1)
                    # ١) تصحيحات الكلمات (همزة/ياء) — من الآخر للأول
                    edits = []
                    for (sec, ln), rs in approved.items():
                        if sec != path:
                            continue
                        for r in rs:
                            if r['rule'] in LINE_RULES:
                                continue
                            pos = r['off']
                            if lines[ln - 1][pos - line_start[ln - 1]:
                                              pos - line_start[ln - 1] + len(r['original'])] \
                                    != r['original']:
                                blocked.append(dict(r, why='الموضع اتغيّر — اتخطى'))
                                continue
                            edits.append((ln, pos - line_start[ln - 1], r))
                    seen_pos = set()
                    dedup = []
                    for ln, col, r in sorted(edits, key=lambda x: (-x[0], -x[1])):
                        if (ln, col) in seen_pos:
                            continue
                        seen_pos.add((ln, col))
                        dedup.append((ln, col, r))
                    for ln, col, r in dedup:
                        cur = lines[ln - 1]
                        lines[ln - 1] = cur[:col] + r['proposed'] + cur[col + len(r['original']):]
                        rows.append({'file': rel, 'line': r['line'], 'off': r['off'],
                                     'rule': r['rule'], 'before': r['original'],
                                     'after': r['proposed'],
                                     'reason': ('داخل عنوان — ' if in_title else '') + r['reason'],
                                     'sec': path, 'in_title': in_title})
                    # ٢) الكشيدة والمحارف غير المرئية — على مستوى السطر
                    for (sec, ln), rs in approved.items():
                        if sec != path:
                            continue
                        if not any(r['rule'] in LINE_RULES for r in rs):
                            continue
                        if ln in quran_lines or os.path.basename(rel) in SA.QURAN_FILES:
                            quran_skipped += 1
                            continue

                        before = lines[ln - 1]
                        after, k, inv = fix_line(before)
                        if after != before:
                            lines[ln - 1] = after
                            rules = sorted({r['rule'] for r in rs if r['rule'] in LINE_RULES})
                            rows.append({'file': rel, 'line': ln, 'off': line_start[ln - 1],
                                         'rule': '+'.join(rules), 'before': before,
                                         'after': after,
                                         'reason': ('داخل عنوان — ' if in_title else '')
                                                   + 'كشيدة ×%d، محارف غير مرئية ×%d' % (k, inv),
                                         'sec': path, 'in_title': in_title})
                    new = '\n'.join(lines)
                if new != body:
                    nenc = SA._enc(new)
                    out_txt = out_txt[:i] + nenc + out_txt[i + len(enc):]
                    cursor = i + len(nenc)
                else:
                    cursor = i + len(enc)
        _blocked_keys = {(b['file'], b['sec'], b['line'], b['original'], b['proposed']):
                         b.get('why', '') for b in blocked}
        _recs2, _st2 = SA._audit_unit(rel, out_txt, freq, opts, index=index)
        for _r in _recs2:
            if _r['severity'] != 'fix':
                continue
            if _r['rule'] in LINE_RULES:
                _why = 'قاعدة سطر — محمي/مش مطبّق'
            else:
                _k = (rel, _r['sec'], _r['line'], _r['original'], _r['proposed'])
                _ok, _w = allowed(_r['original'], _r['proposed'])
                if _k in _blocked_keys:
                    _why = _blocked_keys[_k]
                elif not _ok:
                    _why = 'مش في الجدول: ' + _w
                else:
                    _why = 'غير مفسّر'
            residual.append(dict(_r, why=_why))
        if out_txt != txt:
            n = sum(1 for r in rows if r['file'] == rel)
            patched.append({'file': rel, 'changes': n,
                            'md5_before': hashlib.md5(txt.encode('utf-8')).hexdigest(),
                            'md5_after': hashlib.md5(out_txt.encode('utf-8')).hexdigest()})
            if a.apply:
                dst = os.path.join(a.out, 'fixed', rel)
                os.makedirs(os.path.dirname(dst), exist_ok=True)
                if rel.endswith('.lzma'):
                    import lzma as _lz
                    data = _lz.compress(out_txt.encode('utf-8'), format=_lz.FORMAT_ALONE,
                                        filters=SA.LZ_FILTERS)
                    open(dst, 'wb').write(data)
                else:
                    open(dst, 'w', encoding='utf-8').write(out_txt)

    with open(os.path.join(a.out, 'diff.tsv'), 'w', encoding='utf-8') as f:
        f.write('\t'.join(['الملف', 'السطر', 'الموضع', 'القاعدة', 'قبل', 'بعد', 'داخل_عنوان',
                            'المسار', 'السبب']) + '\n')
        for r in rows:
            f.write('\t'.join([r['file'].replace('app/src/main/assets/vol/data/', ''),
                               str(r['line']), str(r['off']), r['rule'],
                               cut(r['before']), cut(r['after']),
                               'نعم' if r.get('in_title') else 'لا', r.get('sec', ''),
                               r['reason']]) + '\n')
    typo = [r for r in suspects if r['rule'] == 'R011']
    spell = [r for r in suspects if r['rule'] != 'R011']
    for name, rs, head in (('suspects_spelling.tsv', spell, 'مشتبه_فيها'),
                           ('typography.tsv', typo, 'ترقيم_وتنسيق')):
        with open(os.path.join(a.out, name), 'w', encoding='utf-8') as f:
            f.write('\t'.join(['الملف', 'السطر', 'الموضع', 'القاعدة', head,
                               'المقترح', 'السبب']) + '\n')
            for r in rs:
                f.write('\t'.join([r['file'].replace('app/src/main/assets/vol/data/', ''),
                                   str(r['line']), str(r['off']), r['rule'],
                                   cut(r['original']), cut(r['proposed']),
                                   r['reason']]) + '\n')
    with open(os.path.join(a.out, 'blocked.tsv'), 'w', encoding='utf-8') as f:
        f.write('\t'.join(['الملف', 'السطر', 'الموضع', 'القاعدة', 'قبل', 'بعد', 'ليه اتساب']) + '\n')
        for r in blocked:
            f.write('\t'.join([r['file'].replace('app/src/main/assets/vol/data/', ''),
                               str(r['line']), str(r['off']), r['rule'],
                               cut(r['original']), cut(r['proposed']),
                               r.get('why', '')]) + '\n')
    with open(os.path.join(a.out, 'patch_report.json'), 'w', encoding='utf-8') as f:
        json.dump(patched, f, ensure_ascii=False, indent=1, sort_keys=True)
    if skipped_units:
        with open(os.path.join(a.out, 'skipped_units.json'), 'w', encoding='utf-8') as f:
            json.dump(skipped_units, f, ensure_ascii=False, indent=1)
    with open(os.path.join(a.out, 'residual.tsv'), 'w', encoding='utf-8') as f:
        f.write('\t'.join(['الملف', 'السطر', 'الموضع', 'القاعدة', 'قبل', 'بعد',
                            'ليه فاضل']) + '\n')
        for r in residual:
            f.write('\t'.join([r['file'].replace('app/src/main/assets/vol/data/', ''),
                               str(r['line']), str(r['off']), r['rule'],
                               cut(r['original']), cut(r['proposed']), r['why']]) + '\n')
    def _clean(t):
        return str(t).replace('\t', ' ').replace('\n', ' ').replace('\r', ' ')

    with open(os.path.join(a.out, 'exemptions.tsv'), 'w', encoding='utf-8') as f:
        f.write('\t'.join(['الملف', 'السطر', 'الموضع', 'القاعدة', 'قبل', 'بعد',
                            'السبب والدليل']) + '\n')
        for r in exempt:
            f.write('\t'.join([r['file'].replace('app/src/main/assets/vol/data/', ''),
                               str(r['line']), str(r['off']), r['rule'],
                               _clean(r['original']), _clean(r['proposed']),
                               _clean(r.get('reason', ''))]) + '\n')
    if a.apply:
        print('wrote: ' + os.path.abspath(os.path.join(a.out, 'fixed')))
    _unexp = sum(1 for r in residual if r['why'] == 'غير مفسّر')
    print(json.dumps({'units': len(units), 'skipped_units': len(skipped_units),
                      'quran_protected': quran_skipped,
                      'books_changed': len(patched),
                      'changes': len(rows), 'blocked': len(blocked),
                      'suspects_spelling': len(spell), 'typography': len(typo),
                      'applied': bool(a.apply),
                      'title_protection': 'on' if index else 'off',
                      'residual_total': len(residual), 'residual_unexplained': _unexp,
                      'exemptions_total': len(exempt),
                      'freq_sha256': (sha256(fpath)[:16] if os.path.isfile(fpath) else ''),
                      'pairs_sha256': sha256(os.path.join(HERE, 'spell_pairs.json'))[:16]},
                     ensure_ascii=False))
    return 0


if __name__ == '__main__':
    sys.exit(main())
