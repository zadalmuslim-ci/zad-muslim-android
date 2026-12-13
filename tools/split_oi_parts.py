#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""يقسّم أقسام كتاب مبني على عدد الأجزاء الأصلي — على حدود الأقسام، حتمي.
نسبة كل جزء = نسبة أقسامه الأصلية (أكبر باقٍ)، وكل جزء بياخد قسم واحد على الأقل.
  python3 split_oi_parts.py --source X.mARkdown --key majmuc --parts 35 --outdir /tmp/out
"""
import argparse, hashlib, json, lzma, os, re, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import build_oi_part as B
FILTERS = B.FILTERS


def quotas(orig, total):
    """توزيع حتمي: نسبة الأصل + أكبر باقٍ، بحد أدنى ١ لكل جزء."""
    n = len(orig)
    if total < n:
        raise SystemExit('REFUSED — أقسام %d أقل من أجزاء %d' % (total, n))
    s = float(sum(orig)) or 1.0
    exact = [total * x / s for x in orig]
    q = [max(1, int(e)) for e in exact]
    while sum(q) > total:                      # قلّل من أكبر فايض
        i = max(range(n), key=lambda j: (q[j] - exact[j], -j))
        if q[i] > 1:
            q[i] -= 1
        else:
            break
    while sum(q) < total:                      # زوّد لأكبر باقٍ
        i = max(range(n), key=lambda j: (exact[j] - q[j], -j))
        q[i] += 1
    return q


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--source', required=True)
    ap.add_argument('--key', required=True)
    ap.add_argument('--parts', type=int, required=True)
    ap.add_argument('--outdir', required=True)
    a = ap.parse_args()
    text = open(a.source, encoding='utf-8', errors='replace').read()
    # 2026-12-13: نفس قواعد الباني (`build_oi_part.py`) بالحرف — التقسيم كان بيقرا المصدر بقاعدة
    # واحدة بس (عناوين `#+ |`)، فمصدر بلا العناوين دي كان بيرجع قسم واحد ويرفض التقسيم
    # («أقسام 1 أقل من أجزاء 15» — قِيس على لسان العرب). وزي الباني: الترويسة الببليوغرافية
    # بتتشال مرة واحدة قبل التقسيم، وماركرات AUTO/EDITOR/CHECK بتتشال من أول العنوان بس.
    n_head = sum(1 for l in text.split('\n') if re.match(r'^#+\s*\|', l))
    secs = B.parse(text, fallback=(n_head == 0))
    if not secs:
        raise SystemExit('REFUSED — صفر أقسام')
    secs, _bib = B.strip_bib_header(secs)
    fixed = []
    for t, b in secs:
        t = t or ''
        if B.TITLE_MARK.match(t):
            t = B.TITLE_MARK.sub('', t, count=1).strip()
        # نفس قاعدة الباني بالحرف: تنضيف الماركر من كل عنوان، وإسقاط القسم اللي عنوانه ومتنه فاضيين.
        t = B.strip_markup(t).strip()
        if not t and not (b or '').strip():
            continue
        fixed.append((t, b))
    secs = fixed
    if a.parts == 1:
        orig = [1]
    else:
        orig = [1] * a.parts
    q = quotas(orig, len(secs))
    os.makedirs(a.outdir, exist_ok=True)
    i = 0
    rows = []
    for p in range(a.parts):
        chunk = secs[i:i + q[p]]
        i += q[p]
        name = '%s%02d' % (a.key, p + 1)
        blob = ('DB.oi=window.DB.oi||{};DB.oi["%s"]=' % name +
                json.dumps([[t, b] for t, b in chunk], ensure_ascii=False) + ';').encode('utf-8')
        out = os.path.join(a.outdir, name + '.lzma')
        open(out, 'wb').write(lzma.compress(blob, format=lzma.FORMAT_ALONE, filters=FILTERS))
        rows.append((name, len(chunk), os.path.getsize(out),
                     hashlib.sha256(open(out, 'rb').read()).hexdigest()))
    assert i == len(secs), 'أقسام ضاعت'
    print('key=%s · أقسام=%d · أجزاء=%d' % (a.key, len(secs), a.parts))
    for r in rows:
        print('%s\t%d\t%d\t%s' % r)


if __name__ == '__main__':
    main()
