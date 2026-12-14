import json, lzma, re, random, subprocess, collections

AR = 'ءآأؤإئابةتثجحخدذرزسشصضطظعغفقكلمنهوىي'
MARK = re.compile(r'@QB@|@QE@|ms\d{2,5}|PageV\d+P\d+|######OpenITI#|\$BIO_MAN\$|~~|\[\[|\]\]')
SRC = {'ihya': '/downloads/0505Ghazali.IhyaCulumDin.JK000001-ara1-dda39d43.txt',
       'qurt': '/downloads/0671AbuCabdAllahQurtubi.JamicLiAhkamQuran.JK000160-ara1-3672cff3.txt',
       'ome': '/downloads/0676Nawawi.RawdatTalibin.JK000192-ara1-c5fd3425.txt',
       'olu': '/downloads/0240SahnunIbnSacid.MudawwanaKubra.JK000227-ara1-66d39a92.txt',
       'okh': '/downloads/0751IbnQayyimJawziyya.WabilSayyib.Shamela0000216-ara1-9a1cd4c4.txt',
       'shamjk': '/downloads/0279Tirmidhi.ShamailMuhammadiyya.JK000139-ara1-450a9127.txt'}
PREF = (('x0850', 'ihya'), ('qurt', 'qurt'), ('ome', 'ome'), ('olu0', 'olu'), ('okh', 'okh'), ('shamjk', 'shamjk'))


def pref(b):
    for k, v in PREF:
        if b.startswith(k):
            return v


sc = {}


def src(p):
    if p not in sc:
        t = MARK.sub('', open(SRC[p], encoding='utf-8', errors='replace').read())
        sc[p] = re.sub(r'\s+', ' ', t)
    return sc[p]


def gitjson(path):
    out = subprocess.run(['git', 'show', '1446d93:' + path], capture_output=True, text=True).stdout
    return json.loads(out) if out.strip() else {}


rows = []
for b in ['x08501', 'x08503', 'x08504', 'qurt04', 'okh01', 'ome05']:
    d = gitjson('app/src/main/assets/vol/data/oi_fix/%s.json' % b)
    e = d.get('edits') or []
    if not e:
        continue
    try:
        raw = lzma.decompress(open('/tmp/g192/%s.lzma' % b, 'rb').read()).decode('utf-8', 'replace')
        m = re.search(r'DB\.oi\["[^"]+"\]\s*=\s*(\[.*\]);?\s*$', raw.strip(), re.S)
        parts = json.loads(m.group(1))
    except Exception:
        continue
    S = src(pref(b))
    for ed in e:
        para, fld, off, orig, fixed = ed[0], ed[1], ed[2], ed[3], ed[4]
        body = (parts[para][fld] if para < len(parts) and len(parts[para]) > fld else '') or ''
        ctx = re.sub(r'\s+', ' ', body[max(0, off - 40):off])
        at = None
        for L in (40, 25, 15, 10):
            c2 = ctx[-L:]
            if len(c2) < 8:
                continue
            hits = []
            k = 0
            while True:
                j = S.find(c2, k)
                if j < 0:
                    break
                hits.append(j)
                k = j + 1
                if len(hits) > 1:
                    break
            if len(hits) == 1:
                at = hits[0] + len(c2)
                break
            if len(hits) > 1:
                break
        if at is None:
            continue
        g = re.match(r'[' + AR + r']+', S[at:at + len(fixed) + 3])
        g = g.group(0) if g else ''
        if g != orig and g != fixed:
            continue
        lo = max(0, at - 160)
        hi = min(len(S), at + len(g) + 160)
        rows.append({'book': d.get('book'), 'part': b, 'para': para, 'orig': orig,
                     'fixed': fixed, 'srcword': g, 'sent': S[lo:hi]})

print('source-covered edits with located position:', len(rows))
random.seed(20261214)
pick = random.sample(rows, 50)
out = ['# عيّنة ٥٠ صف من الطبقة — الكلمة والمصدر', '',
       'كل صف: الكتاب · الكلمة اللي في النص (قبل) · التصحيح (بعد) · المصدر بيقول إيه في نفس الموضع · الجملة من المصدر.', '']
bad = 0
for i, r in enumerate(pick, 1):
    if r['srcword'] == r['orig']:
        bad += 1
        verdict = 'المصدر فيه الصيغة الأصلية ⇒ التصحيح غلط'
    else:
        verdict = 'المصدر فيه الصيغة المصحَّحة ⇒ التصحيح صح'
    out.append('**%d)** %s · `%s` فقرة %d — قبل: **%s** · بعد: **%s**'
               % (i, r['book'], r['part'], r['para'], r['orig'], r['fixed']))
    out.append('   - المصدر: **%s** ⇒ %s' % (r['srcword'], verdict))
    out.append('   - «…%s…»' % r['sent'].strip())
    out.append('')
out.insert(3, '**الحصيلة في العيّنة: %d من ٥٠ المصدر فيهم الصيغة الأصلية.**\n' % bad)
open('/downloads/layer_sample_50.md', 'w', encoding='utf-8').write('\n'.join(out))
print('sample bad', bad, 'of 50')
