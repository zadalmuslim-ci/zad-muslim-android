#!/usr/bin/env python3
# © زاد المسلم · 2026
"""تدقيق الإملاء بدفعات، كتاب كتاب، بنفس شكل تقرير الـ19 ملف.

بيشتغل على أي شجرة كتب (js أو lzma). بيكتب سطر لكل كتاب في by_book.jsonl أول بأول،
فلو الدفعة اتقطعت (deadline) تكمل من عند آخر كتاب بدل ما تبدأ من الأول.
بيتوقف فورًا (exit 3) عند أول ملف شكله مش متوقع: نص مش مقروء، صفر أقسام، صفر كلمات،
أو مفيش أي تعريف قاعدة بيانات جوّاه — بدل ما يعدّي عليه ويحسبه «نظيف».

الاستخدام:
  python3 tools/spell_batch.py <root> --out DIR [--deadline SEC] [--freq PATH] [--min-freq 25]
المخرجات في DIR:
  by_book.jsonl   سطر لكل كتاب: كلمات · أقسام · مؤكد · مشتبه · ترقيم
  report.tsv      التقرير النهائي (نفس أعمدة تقرير الـ19) + الإجمالي
  STOP.json       لو وقف على شكل غريب: الملف والسبب
"""
import argparse
import hashlib
import json
import os
import sys
import time

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
import spell_audit as SA  # noqa: E402
import corpus_lz as CL  # noqa: E402

TYPOGRAHY_RULES = ('R011',)
KASHIDA_RULE = 'R016'          # تطويل (كشيدة): في النثر خطأ، في الشعر مش خطأ إملائي
POETRY_RATIO = 0.10            # نسبة الأسطر اللي فيها *** (فاصل بيت) اللي تخلي الملف «شعر»
POETRY_MAX_MEDIAN = 120        # ووسيط طول السطر لازم يبقى قصير — الشعر مش أسطر نثر طويلة


def is_poetry(txt):
    """شعري لو *** فاصل بيت في نسبة معتبرة من الأسطر، والأسطر قصيرة.

    «...» مش علامة شعر: موجودة في النثر (اختصار حديث) فمش بنستخدمها.
    """
    import statistics
    lines = []
    for _t, obj in SA.assignments(txt):
        for _p, b in SA.sections_of(obj):
            lines.extend(l for l in b.split('\n') if l.strip())
    if len(lines) < 20:
        return False, 0.0
    verse = sum(1 for l in lines if '***' in l)
    ratio = verse / len(lines)
    med = statistics.median(len(l) for l in lines)
    return (ratio >= POETRY_RATIO and med <= POETRY_MAX_MEDIAN), round(ratio, 3)


def sha256(p):
    h = hashlib.sha256()
    with open(p, 'rb') as f:
        for chunk in iter(lambda: f.read(1 << 20), b''):
            h.update(chunk)
    return h.hexdigest()


def load_done(path):
    done = {}
    if os.path.isfile(path):
        with open(path, encoding='utf-8') as f:
            for ln in f:
                ln = ln.strip()
                if not ln:
                    continue
                try:
                    r = json.loads(ln)
                except Exception:
                    continue
                done[r['file']] = r
    return done


def stop(out, rel, why, extra=None):
    rec = {'file': rel, 'why': why}
    if extra:
        rec.update(extra)
    p = os.path.join(out, 'STOP.json')
    with open(p, 'w', encoding='utf-8') as f:
        json.dump(rec, f, ensure_ascii=False, indent=1)
    print('STOP: %s — %s' % (rel, why), file=sys.stderr)
    return 3


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('root')
    ap.add_argument('--out', required=True)
    ap.add_argument('--deadline', type=float, default=0)
    ap.add_argument('--freq', default='')
    ap.add_argument('--min-freq', type=int, default=25)
    ap.add_argument('--ledger', action='store_true', help='يكتب كل ملاحظة (مؤكد/مشتبه) في ledger.jsonl')
    ap.add_argument('--only', default='', help='مسار جزئي: يقتصر على الوحدات اللي مسارها فيه')
    a = ap.parse_args()
    t0 = time.time()
    os.makedirs(a.out, exist_ok=True)
    book = os.path.join(a.out, 'by_book.jsonl')
    stop_p = os.path.join(a.out, 'STOP.json')
    if os.path.isfile(stop_p):
        os.remove(stop_p)
    src = CL.Source(a.root)
    fpath = a.freq or os.path.join(a.out, 'spell_freq.json')
    if not a.freq and not os.path.isfile(fpath):
        SA.cmd_freq(src, a.out)
    freq = SA.load_freq(fpath)
    opts = {'min_freq': a.min_freq, 'vocalized': False}
    files, skipped = SA.tree_files(a.root)
    units = sorted(set(files + SA.pack_entries(src)))
    if a.only:
        units = [u for u in units if a.only in u]
    index = SA.load_index(a.root)
    textless = []
    done = load_done(book)
    todo = [u for u in units if u not in done]
    print(json.dumps({'units': len(units), 'done': len(done), 'todo': len(todo),
                      'title_protection': 'on' if index else 'off'}, ensure_ascii=False))
    stopped = False
    with open(book, 'a', encoding='utf-8') as fh:
        for i, rel in enumerate(todo, 1):
            if a.deadline and (time.time() - t0) > a.deadline:
                print(json.dumps({'incomplete': True, 'remaining': len(todo) - i + 1,
                                  'reason': 'deadline'}, ensure_ascii=False))
                return 2
            txt, how = SA.read_unit(src, rel)
            if not txt:
                return stop(a.out, rel, 'النص مش مقروء: ' + str(how)[:60])
            recs, st = SA._audit_unit(rel, txt, freq, opts, index=index)
            idx_hits = 0
            if index:
                for _t, obj in SA.assignments(txt):
                    for _p, b in SA.sections_of(obj):
                        if b.strip() in index:
                            idx_hits += 1
            if not st['dbkeys']:
                if SA.assignments(txt):
                    # إسنادات موجودة بس كلها أرقام/مفاتيح بلا نص ⇒ بيانات مش نص
                    textless.append({'file': rel, 'chars': len(txt)})
                    continue
                return stop(a.out, rel, 'مفيش أي تعريف قاعدة بيانات جوّاه (شكل غير متوقع)',
                            {'chars': len(txt), 'head': txt[:120]})
            if st['sections'] == 0:
                return stop(a.out, rel, 'صفر أقسام', {'chars': len(txt)})
            if st['words'] == 0:
                return stop(a.out, rel, 'صفر كلمات', {'sections': st['sections']})
            poetry, verse_ratio = is_poetry(txt)
            typo = sum(1 for r in recs if r['rule'] in TYPOGRAHY_RULES)
            kashida = sum(1 for r in recs if r['severity'] == 'fix' and r['rule'] == KASHIDA_RULE)
            confirmed = st['fix'] - (kashida if poetry else 0)
            if poetry:
                typo += kashida
            row = {'file': rel, 'poetry': poetry, 'verse_ratio': verse_ratio,
                   'words': st['words'], 'sections': st['sections'],
                   'confirmed': confirmed,
                   'suspected': sum(1 for r in recs if r['severity'] == 'review'
                                    and r['rule'] not in TYPOGRAHY_RULES),
                   'kashida_in_verse': kashida if poetry else 0,
                   'index_matches': idx_hits,
                   'typography': typo,
                   'fix_in_titles': sum(1 for r in recs if r['severity'] == 'fix' and r['in_title']),
                   'dbkeys': st['dbkeys'],
                   'sha256': sha256(os.path.join(a.root, rel)) if os.path.isfile(
                       os.path.join(a.root, rel)) else '',
                   'source': how}
            fh.write(json.dumps(row, ensure_ascii=False, sort_keys=True) + '\n')
            if a.ledger:
                with open(os.path.join(a.out, 'ledger.jsonl'), 'a', encoding='utf-8') as lf:
                    for r in recs:
                        lf.write(json.dumps(r, ensure_ascii=False, sort_keys=True) + '\n')
            fh.flush()
            print('[%d/%d] %s%s — أقسام %d · كلمات %d · مؤكد %d · مشتبه %d · ترقيم %d'
                  % (i, len(todo), rel.split('/')[-1], ' (شعر)' if poetry else '',
                     row['sections'], row['words'], row['confirmed'], row['suspected'],
                     row['typography']), file=sys.stderr)
    rows = load_done(book)
    order = sorted(rows)
    lines = ['\t'.join(['الملف', 'شعر', 'الكلمات', 'الأقسام', 'أخطاء_مؤكدة',
                        'مشتبه_فيها', 'ترقيم_وتنسيق', 'في_العنوان'])]
    tot = {'words': 0, 'sections': 0, 'confirmed': 0, 'suspected': 0, 'typography': 0,
           'fix_in_titles': 0}
    for k in order:
        r = rows[k]
        for f in tot:
            tot[f] += r.get(f, 0)
        lines.append('\t'.join(str(x) for x in (k.replace('app/src/main/assets/vol/data/', ''),
                                                'نعم' if r.get('poetry') else 'لا',
                                                r['words'], r['sections'], r['confirmed'],
                                                r['suspected'], r['typography'],
                                                r.get('fix_in_titles', 0))))
    for label, want in (('إجمالي النثر', False), ('إجمالي الشعر', True)):
        sub = {'words': 0, 'sections': 0, 'confirmed': 0, 'suspected': 0, 'typography': 0,
               'fix_in_titles': 0}
        for k in order:
            r = rows[k]
            if bool(r.get('poetry')) != want:
                continue
            for f in sub:
                sub[f] += r.get(f, 0)
        lines.append('\t'.join([label, '', str(sub['words']), str(sub['sections']),
                                 str(sub['confirmed']), str(sub['suspected']),
                                 str(sub['typography']), str(sub['fix_in_titles'])]))
    lines.append('\t'.join(['الإجمالي', ''] + [str(tot[f]) for f in ('words', 'sections', 'confirmed',
                                                                 'suspected', 'typography',
                                                                 'fix_in_titles')]))
    risk = []
    if index:
        risk.append('حماية العناوين: مفعّلة على %s عنوانًا من oi_index.js — %d تصحيح مؤكد '
                    'جوّه عنوان.' % (format(len(index), ','), tot['fix_in_titles']))
        bare = [k.split('/')[-1] for k in order if not rows[k].get('index_matches')]
        if bare:
            risk.append('كتب بلا أي تغطية في الفهرس (%d): %s — تصحيحاتهم مش متحقق منها '
                        'بالفهرس.' % (len(bare), '، '.join(bare)))
    if not index:
        risk.append('خطر: حماية العناوين مقفولة (oi_index.js مش موجود) — أي عنوان اتصلح '
                    'مش مضمون إنه مايكسرش مطابقة الفهرس، والعمود «في_العنوان» مش مقيس.')
    if any(rows[k].get('poetry') for k in order):
        risk.append('الشعر مفصول: الكشيدة جوه بيت متعدّش تنسيق مش خطأ إملائي، '
                    'ومجموعه متحسبش مع النثر.')
    with open(os.path.join(a.out, 'report.tsv'), 'w', encoding='utf-8') as f:
        f.write('\n'.join(lines) + '\n')
        if risk:
            f.write('\n# تنبيهات\n')
            for r_ in risk:
                f.write('# ' + r_ + '\n')
    print(json.dumps({'books': len(order), 'totals': tot, 'report':
                      os.path.join(a.out, 'report.tsv'), 'incomplete': False,
                      'skipped': len(skipped)}, ensure_ascii=False))
    return 0


if __name__ == '__main__':
    sys.exit(main())
