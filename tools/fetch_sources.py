#!/usr/bin/env python3
# -*- coding: utf-8 -*-
# © زاد المسلم · 2026
"""ينزّل مصادر OpenITI الخام للكتب اللي معرّفها معلن — من الـCI، من غير أي جهاز.

السبب: `provenance_trace.py` بيقيس ٦٠٪ من الأقسام «غير مقيسة» لأن ملف المصدر مش موجود.
المصدر مش أرتيفاكت خاص: كل معرّف ليه URL ثابت في OpenITI/RELEASE على sha مثبّت.

  python3 tools/fetch_sources.py --root . --out /tmp/srcs --sha <release-sha>
  python3 tools/fetch_sources.py --root . --out /tmp/srcs --sha <sha> --limit 5      # تجربة
  python3 tools/fetch_sources.py --root . --out /tmp/srcs --sha <sha> --only ojl,ishq

قواعد:
  * ٤٠٤ على كتاب = صف في `tools/SOURCE_404.tsv` والتنزيل **يكمل** — ٤٠٤ واحد ميفشّلش الخطوة.
  * ملف موجود ومش فاضي = يتخطى (الرن يتكرر بأمان).
  * الملف بيتحفظ باسم `<source_id>.txt` — نفس اللي `provenance_trace.py` بيدوّر عليه.
  * كود الخروج: ٠ = نزّل أو لقى كل حاجة · ١ = فيه فشل شبكة (مش ٤٠٤) · ٢ = مفيش كتب ليها معرّف.
"""
import argparse, json, os, re, sys, urllib.request, urllib.error

PAT = re.compile(r'\b\d{4}[A-Za-z][A-Za-z0-9]*(?:\.[A-Za-z0-9]+)+-ara\d(?:\.completed)?')
BASE = 'https://raw.githubusercontent.com/OpenITI/RELEASE/%s/data/%s/%s/%s'
UA = {'User-Agent': 'zad-muslim-ci/1.0'}


def source_ids(root):
    """key → source_id من حقل الترخيص في الفهرس (نفس القاعدة اللي في provenance_trace)."""
    p = os.path.join(root, 'app/src/main/assets/oi_books.json')
    books = json.load(open(p, encoding='utf-8')).get('books') or []
    out = {}
    for b in books:
        lic = b.get('lic') or ''
        sid = ''
        for marker in ('الملف:', 'معرّف OpenITI:'):
            i = lic.find(marker)
            if i >= 0:
                m = PAT.search(lic, i)
                if m:
                    sid = m.group(0)
                    break
        if not sid:
            m = PAT.search(lic)
            sid = m.group(0) if m else ''
        if sid:
            out[b['key']] = sid
    return out


def url_of(sid, sha):
    parts = sid.split('.')
    if len(parts) < 2:
        return None
    author, book = parts[0], parts[0] + '.' + parts[1]
    return BASE % (sha, author, book, sid)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--root', default='.')
    ap.add_argument('--out', required=True)
    ap.add_argument('--sha', required=True)
    ap.add_argument('--only', default='')
    ap.add_argument('--limit', type=int, default=0)
    ap.add_argument('--timeout', type=int, default=60)
    a = ap.parse_args()

    ids = source_ids(a.root)
    if a.only:
        want = [x.strip() for x in a.only.split(',') if x.strip()]
        ids = {k: v for k, v in ids.items() if k in want}
    if not ids:
        print('UNMEASURED: مفيش كتب ليها معرّف مصدر — مش ناجح، ده صفر مدخلات')
        return 2
    os.makedirs(a.out, exist_ok=True)
    keys = sorted(ids)
    if a.limit:
        keys = keys[:a.limit]

    got = skipped = notfound = failed = 0
    rows404 = []
    for k in keys:
        sid = ids[k]
        dst = os.path.join(a.out, sid.replace('/', '_') + '.txt')
        if os.path.isfile(dst) and os.path.getsize(dst) > 0:
            skipped += 1
            continue
        u = url_of(sid, a.sha)
        if not u:
            rows404.append((k, sid, '-', 'معرّف مش صالح للبناء'))
            notfound += 1
            continue
        # 2026-12-14: كتير من ملفات OpenITI متخزّنة بامتداد `.completed` والاسم المجرّد 404.
        # مقيس: 0346Mascudi.MurujDhahab.JK010344-ara1 ⇒ 404 · نفس الاسم + .completed ⇒ 200.
        # 2026-12-14: أربع صيغ دايمًا + تطبيع البادئة المكرّرة.
        # مقيس: 0256Bukhari.Sahih.0256Bukhari.Sahih.JK000110-ara1 ⇒ 404 في كل صيغة،
        # و0256Bukhari.Sahih.JK000110-ara1.completed ⇒ 200. نفس الشيء للترمذي.
        base_sid = sid[:-len('.completed')] if sid.endswith('.completed') else sid
        forms = []
        for v in (base_sid, re.sub(r'-ara\d+$', '-ara1', base_sid)):
            if v not in forms:
                forms.append(v)
        for v in list(forms):
            if v + '.completed' not in forms:
                forms.append(v + '.completed')
        for v in list(forms):
            parts = v.split('.')
            if len(parts) >= 4 and parts[0] == parts[2] and parts[1] == parts[3]:
                fixed = '.'.join(parts[:2] + parts[4:])
                if fixed not in forms:
                    forms.append(fixed)
                    if not fixed.endswith('.completed'):
                        forms.append(fixed + '.completed')
        cands = [url_of(f, a.sha) for f in forms]
        cands = [c for c in cands if c]
        data = None; u_hit = None
        try:
            for cand in cands:
                try:
                    req = urllib.request.Request(cand, headers=UA)
                    with urllib.request.urlopen(req, timeout=a.timeout) as r:
                        data = r.read()
                    u_hit = cand
                    break
                except urllib.error.HTTPError as e:
                    if e.code == 404:
                        continue
                    raise
            if data is None:
                rows404.append((k, sid, u, '404 (جرّبت الشكلين)'))
                notfound += 1
                continue
            u = u_hit
            if not data.strip():
                rows404.append((k, sid, u, 'ملف فاضي'))
                notfound += 1
                continue
            with open(dst, 'wb') as fh:
                fh.write(data)
            got += 1
            print('%s\t%s\t%d' % (k, sid, len(data)), flush=True)
        except urllib.error.HTTPError as e:
            if e.code == 404:
                rows404.append((k, sid, u, '404'))
                notfound += 1
            else:
                rows404.append((k, sid, u, 'HTTP %d' % e.code))
                failed += 1
        except Exception as e:
            rows404.append((k, sid, u, type(e).__name__))
            failed += 1

    rec = os.path.join(a.root, 'tools', 'SOURCE_404.tsv')
    if rows404:
        new = not os.path.isfile(rec)
        with open(rec, 'a', encoding='utf-8') as fh:
            if new:
                fh.write('book\tsource_id\turl\treason\n')
            for r in rows404:
                fh.write('\t'.join(r) + '\n')
    print('نزّل=%d · موجود=%d · مش موجود(404/فاضي)=%d · فشل شبكة=%d · من %d' % (
        got, skipped, notfound, failed, len(keys)))
    print('سجل 404: %s (%d صف)' % (rec, len(rows404)))
    return 1 if failed else 0


if __name__ == '__main__':
    sys.exit(main())
