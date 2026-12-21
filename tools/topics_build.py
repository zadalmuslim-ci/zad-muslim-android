#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""topics_build.py — يبني topics.json: كل شاشة مولّدة → موضع أصلي في الكتب المشحونة.

بيشتغل على الباك الحقيقي (زاد المسلم)، مش على نسخة مصغّرة. بياخد مسار الباك كوسيط،
وبيفشل بصوت عالي لو مش موجود — مش بيعدّي بصمت.

    python3 tools/topics_build.py --pack /downloads/zad_corpus.pack \
        --gen app/src/main/java/com/zadmuslim/app2/Gen713.kt \
        --catalogue app/src/main/assets/oi_books.json \
        --out app/src/main/assets/topics.json \
        --report /tmp/topics_report.tsv

المخرج: topics.json للقراءة وقت التشغيل + تقرير TSV سطر لكل id + ملخص على الشاشة:
  CONTENT  عنده موضع أصلي (واحد على الأقل) — النص المعروض هو نص الكتاب الأصلي
  FEATURE  صفر نتائج: الشاشة دي منطق وواجهة مش نص (حاسبة/تذكير/سجل) — مش شغل الجسر
  HUB      الـprobe نصه «هذه الصفحة تُفتح من داخل التطبيق» أو فاضي: شاشة فهرس
  NO_SOURCE عنده نتائج في الفهرس لكن مفيش موضع أصلي موثوق (f0..f3، h، j)

قواعد ثابتة:
  * النص المعروض هو الأصلي من الكتاب، مش نص الفهرس المُطبَّع (الفهرس شال التشكيل والهمزات).
  * أي hit مش بيتحوّل لموضع أصلي = NO_SOURCE، ومش بنعرض نص مُطبَّع بدلًا منه.
  * مفيش نص بيتألف. المطابقة بحث، والعرض من المصدر.
"""
import argparse, json, lzma, os, re, sys, unicodedata
from collections import defaultdict

# ---------------------------------------------------------------- تطبيع البحث
_DIAC = re.compile(r'[\u0610-\u061A\u064B-\u065F\u0670\u06D6-\u06ED\u0640]')
STOP = set('في من على عن إلى الي هذه هذا التي الذي هو هي ما لا ثم قد كل بين مع'.split())

def norm(s: str) -> str:
    s = unicodedata.normalize('NFKC', s)
    s = _DIAC.sub('', s)
    s = s.replace('أ', 'ا').replace('إ', 'ا').replace('آ', 'ا').replace('ى', 'ي').replace('ة', 'ه')
    s = re.sub(r'[^\w\u0600-\u06FF ]+', ' ', s)
    return re.sub(r'\s+', ' ', s).strip()

def terms_of(probe: str):
    n = norm(probe)
    ts = [t for t in n.split() if len(t) >= 3 and t not in STOP]
    return ts or [t for t in n.split() if len(t) >= 2]

# ---------------------------------------------------------------- قراءة الباك
def open_pack(path):
    if not os.path.isfile(path):
        sys.exit('topics_build: pack not found: %s (بيفشل بصوت عالي، مش بيعدّي بصمت)' % path)
    sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
    from zpk_index import Pack
    return Pack(path)

def unjs(txt):
    """الملفات في الباك هي إسناد JS واحد فيه مصفوفة JSON؛ ناخد المصفوفة ونفكّها."""
    m = re.search(r'\]\s*=\s*(\[)', txt)
    if not m:
        return None
    i = m.start(1)
    try:
        return json.JSONDecoder().raw_decode(txt, i)[0]
    except Exception:
        pass
    j = txt.rfind(']')
    if j < i:
        return None
    body = txt[i:j + 1]
    body = re.sub(r'([{,]\s*)([A-Za-z_$][\w$]*)\s*:', r'\1"\2":', body)
    body = body.replace("\\'", "'")
    try:
        return json.loads(body)
    except Exception:
        return None

SHARD_RE = re.compile(r'\["((?:[^"\\]|\\.)*)",(-?\d+),(-?\d+),"((?:[^"\\]|\\.)*)"\]')

def shard_entries(js: str):
    """مدخلات شارد بحث: [key, a, b, نص مُطبَّع]."""
    out = []
    for m in SHARD_RE.finditer(js):
        out.append((m.group(1), int(m.group(2)), int(m.group(3)), m.group(4)))
    return out

# ---------------------------------------------------------------- المواضع الأصلية
QURAN_SHARDS = {'q'}
TAFSIR_SHARDS = {'t'}
HADITH_SHARDS = {'buk', 'm', 'n', 'abu', 'nas', 'maj', 'mal', 'dar', 'khu', 'hib', 'ada', 'arb'}
RIYAD_SHARDS = {'r'}
NO_POSITION_SHARDS = {'h', 'j', 'f0', 'f1', 'f2', 'f3'}

def position_of(shard: str, key: str, a: int, b: int):
    """(الموضع الأصلي) أو None لو مش موثوق. الشكل مقروء من الفهرس المشحون نفسه."""
    if shard in QURAN_SHARDS:
        # q:1:1 -> سورة ١ آية ١
        p = key.split(':')
        if len(p) == 3 and p[1].isdigit() and p[2].isdigit():
            return {'src': 'quran', 'a': int(p[1]), 'b': int(p[2])}
        return None
    if shard in RIYAD_SHARDS:
        # r:1 -> حديث رقم ١ في رياض الصالحين (a=باب، b=حديث)
        p = key.split(':')
        if len(p) == 2 and p[1].isdigit():
            return {'src': 'riyad', 'a': int(p[1]), 'b': b}
        return None
    if shard in TAFSIR_SHARDS:
        # t:jalalayn:1:1 -> تفسير، سورة، آية
        p = key.split(':')
        if len(p) == 4 and p[2].isdigit() and p[3].isdigit():
            return {'src': 'tafsir', 'k': p[1], 'a': int(p[2]), 'b': int(p[3])}
        return None
    if shard in HADITH_SHARDS:
        # buk:1 -> حديث رقم ١ في صحيح البخاري (الرقمين صفر: مانعتمدش عليهم)
        p = key.split(':')
        if len(p) == 2 and p[1].isdigit():
            return {'src': 'hadith', 'k': shard, 'a': int(p[1]), 'b': 0}
        return None
    return None  # h / j / f0..f3: مفيش موضع أصلي موثوق


# ---------------------------------------------------------------- كتب المكتبة (OpenITI)
def sections_of(raw: bytes):
    """أسطر كتاب واحد من المكتبة: DB.oi["<key><vol>"]=[[عنوان, نص], ...]."""
    try:
        try:
            txt = lzma.decompress(raw, format=lzma.FORMAT_ALONE)
        except Exception:
            txt = lzma.decompress(raw)
        txt = txt.decode('utf-8', 'replace')
    except Exception:
        return None
    arr = unjs(txt)
    if not isinstance(arr, list):
        return None
    out = []
    for row in arr:
        if isinstance(row, list) and len(row) >= 2 and isinstance(row[1], str):
            out.append((row[0] if isinstance(row[0], str) else '', row[1]))
    return out

def book_key_vol(stem: str):
    """admuf01 -> ('admuf', 1) · admuf -> ('admuf', 0)."""
    m = re.fullmatch(r'(.+?)(\d{2})', stem)
    return (m.group(1), int(m.group(2))) if m else (stem, 0)

def line_window(text: str, term: str, span: int = 6, cap: int = 20):
    """نطاق أسطر حول أول موضع للكلمة: مفيش سطر بيتقطع، والنطاق محدود."""
    lines = [x.strip() for x in text.replace('\r', '').split('\n')]
    hit = 0
    for i, ln in enumerate(lines):
        if term in norm(ln):
            hit = i
            break
    a = max(0, hit - span)
    b = min(len(lines) - 1, hit + span)
    while b - a + 1 > cap:
        b -= 1
    return a, b

# ---------------------------------------------------------------- المسح
def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--pack', required=True, help='مسار zad_corpus.pack')
    ap.add_argument('--gen', default='app/src/main/java/com/zadmuslim/app2/Gen713.kt')
    ap.add_argument('--catalogue', default='app/src/main/assets/oi_books.json')
    ap.add_argument('--out', default='app/src/main/assets/topics.json')
    ap.add_argument('--report', default='/tmp/topics_report.tsv')
    ap.add_argument('--max-refs', type=int, default=3, help='أقصى عدد مواضع لكل شاشة')
    ap.add_argument('--min-terms', type=int, default=1, help='أقل عدد كلمات لازم تتطابق')
    ap.add_argument('--no-library', action='store_true', help='اقفل مسح كتب المكتبة (أسرع، لكن NO_SOURCE أكتر)')
    args = ap.parse_args()

    pack = open_pack(args.pack)
    names = sorted(pack.entries)

    # ١) الشاشات من الجدول المولّد
    gen = open(args.gen, encoding='utf-8').read()
    entries = re.findall(r'GenEntry\("([^"]+)",\s*(\d+),\s*"((?:[^"\\]|\\.)*)"\)', gen)
    if not entries:
        sys.exit('topics_build: no GenEntry rows in %s' % args.gen)
    probes = {i: p for i, _n, p in entries}

    # ٢) كلمات البحث: كل probe مرة واحدة
    qterms = {}
    allterms = set()
    for i, p in probes.items():
        ts = terms_of(p)
        qterms[i] = ts
        allterms.update(ts)
    if not allterms:
        sys.exit('topics_build: no searchable terms')

    # ٣) مسح واحد للفهرس: شارد → مقطع → الكلمات اللي فيه من كلماتنا
    hit_terms = defaultdict(set)   # (shard,key,a,b) -> set(term)
    hit_text = {}
    shards_scanned, entries_scanned = [], 0
    for n in names:
        n = n[4:] if n.startswith('vol/') else n  # الباك بيسمّي كل مدخل vol/data/... (build_pack.py:132)
        if not n.startswith('data/search/') or not n.endswith('.js'):
            continue
        shard = n[len('data/search/'):-3]
        if shard == 'manifest':
            continue
        js = pack.read(n).decode('utf-8', 'replace')
        shards_scanned.append(shard)
        for key, a, b, text in shard_entries(js):
            t = norm(text)
            if not t:
                continue
            entries_scanned += 1
            found = {w for w in allterms if w in t}
            if found:
                hit_terms[(shard, key, a, b)] = found
                hit_text[(shard, key, a, b)] = len(t)

    # ٣-ب) مسح كتب المكتبة: المصدر التاني للمواضع الأصلية (١٦٦٨ ملفًا في الباك)
    lib_hits = {}
    if not args.no_library:
        files = [(n[4:] if n.startswith('vol/') else n) for n in names if (n[4:] if n.startswith('vol/') else n).startswith('data/oi_lz/') and n.endswith('.lzma')]
        for idx, n in enumerate(files, 1):
            stem = n[len('data/oi_lz/'):-5]
            secs = sections_of(pack.read(n))
            if not secs:
                continue
            key, vol = book_key_vol(stem)
            for si, (_title, text) in enumerate(secs):
                tn = norm(text)
                if not tn:
                    continue
                found = {w for w in allterms if w in tn}
                if found:
                    lib_hits[(key, vol, si)] = (found, text)
            if idx % 200 == 0:
                print('LIB %d/%d books' % (idx, len(files)))
        print('LIB scanned=%d hit_sections=%d' % (len(files), len(lib_hits)))

    # ٤) كل شاشة → مواضعها الأصلية
    topics, report = {}, []
    counts = defaultdict(int)
    for i in sorted(probes):
        ts = qterms[i]
        probe = probes[i]
        hub = (not probe.strip()) or probe.strip() in ('undefined',) or 'تُفتح من داخل التطبيق' in probe
        if hub:
            counts['HUB'] += 1
            report.append((i, 'HUB', '', 0, 0, 'probe فهرس/فاضي'))
            continue
        if not ts:
            counts['NO_SOURCE'] += 1
            report.append((i, 'NO_SOURCE', '', 0, 0, 'probe بلا كلمات قابلة للبحث'))
            continue
        need = set(ts)
        cands = []
        for k, found in hit_terms.items():
            if need <= found:
                cands.append(k)
        if not cands:
            counts['FEATURE'] += 1
            report.append((i, 'FEATURE', '', 0, 0, 'صفر نتائج في %d شاردًا' % len(shards_scanned)))
            continue
        cands.sort(key=lambda k: hit_text[k])
        refs, seen_pos, no_pos = [], set(), 0
        for k in cands:
            shard, key, a, b = k
            pos = position_of(shard, key, a, b)
            if pos is None:
                no_pos += 1
                continue
            sig = json.dumps(pos, sort_keys=True, ensure_ascii=False)
            if sig in seen_pos:
                continue
            seen_pos.add(sig)
            refs.append(pos)
            if len(refs) >= args.max_refs:
                break
        if not refs and lib_hits:
            lc = [(k, v) for k, v in lib_hits.items() if need <= v[0]]
            lc.sort(key=lambda kv: len(kv[1][1]))
            for (key, vol, si), (found, text) in lc:
                a, b = line_window(text, sorted(found)[0])
                refs.append({'src': 'oi', 'k': key, 'a': vol, 'b': si, 'from': a, 'to': b})
                if len(refs) >= args.max_refs:
                    break
        if refs:
            topics[i] = refs
            counts['CONTENT'] += 1
            report.append((i, 'CONTENT', refs[0].get('src', ''), len(cands), len(refs), json.dumps(refs[0], ensure_ascii=False)))
        else:
            counts['NO_SOURCE'] += 1
            report.append((i, 'NO_SOURCE', '', len(cands), 0, 'نتائج في %d شاردًا لكن مفيش موضع أصلي موثوق' % len(set(k[0] for k in cands))))

    os.makedirs(os.path.dirname(args.out) or '.', exist_ok=True)
    with open(args.out, 'w', encoding='utf-8') as f:
        json.dump(topics, f, ensure_ascii=False, separators=(',', ':'))
    with open(args.report, 'w', encoding='utf-8') as f:
        f.write('id\tclass\tsrc\tcandidates\trefs\tevidence\n')
        for row in report:
            f.write('\t'.join(str(x) for x in row) + '\n')

    print('TOPICS pack=%s shards=%d entries=%d ids=%d' % (os.path.basename(args.pack), len(shards_scanned), entries_scanned, len(probes)))
    for k in ('CONTENT', 'FEATURE', 'HUB', 'NO_SOURCE'):
        print('TOPICS %-9s %d' % (k, counts[k]))
    print('TOPICS out=%s report=%s' % (args.out, args.report))

if __name__ == '__main__':
    main()
