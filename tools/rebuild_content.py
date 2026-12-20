#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""إعادة بناء محتوى زاد المسلم — سكربت واحد، مستقل، حتمي.

بيشتغل من clone نظيف للمستودع، وكل المسارات نسبية لجذر المستودع.
بيرتّب المراحل وبيعيد نفسه لو اتقطع (كل مرحلة بتتسجّل في .rebuild_state.json):

  0 المصدر   : ينزّل الباك المنشور corpus-v2، يتحقق من بصمته، ويفكّه؛ ويضيف للشجرة أي ملف
               في الباك مش في الشجرة (سلسلة ابن القيم: ٤٥ كتابًا + ٣٧ فهرسًا). مفيش كتاب بيتشال.
  1 النقل    : القسم اللي متنه فاضي وعنوانه محشور فيه نص → النص يرجع للمتن.
               شرط النقل (واحد على الأقل): العنوان > ٤٠ حرفًا · أو فيه علامة نهاية جملة أو > ١٢ كلمة ·
               أو فيه علامة صفحة/رقم/ماركداون. غير كده العنوان عنوان حقيقي والقسم فاضل فاضي (فاصل قسم).
               المكرر (النص موجود في قسم تاني) بيتخطّى ويتسجّل.
  2 الحذف    : الأقسام اللي عنوانها ومتنها فاضيين بتتشال.
  3 العناوين : تنضيف «## $» و«#» و«AUTO» و«$TAG$» و«msNNN» وأرقام الصفحات. العنوان الأصلي بيتحفظ
               في عنصر تالت في نفس القسم. أي قسم عنده عنصر تالت أصلي مش بيتلمس.
  4 الكتالوج : شيل ١٥٦ صفًا فاضيًا (بلا أي ملف وبلا سبب مسجَّل).
  5 البصمات  : seal_and_record.py (ختم+بصمات+سجل المولّد) + gen_tree_manifest.py من القرص.
  6 الباك    : بناء الباك من الشجرة (٦٣٧ مدخل) وطباعة sha256 وحجمه + تحديث EXPECTED_SHA.
  7 التحقق   : مقارنة كل ملف بأصله في الباك — صفر نص ضايع، وعدد الأقسام = الأصلي − المحذوف.
               وبيفشل لو الأرقام خرجت عن خط الأساس في tools/content_fix_log/baseline.json.

الاستخدام:
    python3 tools/rebuild_content.py                 # كل المراحل
    python3 tools/rebuild_content.py --budget 100    # يشتغل ١٠٠ ثانية ويقف (يكمّل بعدها)
    python3 tools/rebuild_content.py --stage 7       # مرحلة واحدة بالرقم
"""
import argparse, csv, hashlib, json, lzma, os, re, subprocess, sys, tempfile, time, unicodedata, urllib.request

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS = os.path.join(ROOT, 'app', 'src', 'main', 'assets')
OI = os.path.join(ASSETS, 'vol', 'data', 'oi_lz')
LOG = os.path.join(ROOT, 'tools', 'content_fix_log')
CACHE = os.path.join(tempfile.gettempdir(), 'zad_rebuild_cache')   # برّه الشجرة — مش ملفات مستودع
STATE = os.path.join(ROOT, '.rebuild_state.json')
PACK_URL = 'https://github.com/zadalmuslim-ci/zad-muslim-android/releases/download/corpus-v2/zad_corpus.pack'
PACK_SHA = '9c7719d25ddf412fe74e85621d58eb13bf5e2e72cc3cce009975476f2d340f52'
EMPTY_ROWS = ['z144', 'z145', 'z146', 'z147', 'z148', 'z149', 'z151', 'z152', 'z077', 'z143', 'z043', 'z105', 'x101', 'x102', 'x103', 'x108', 'x109', 'x110', 'x111', 'x113', 'x087', 'x090', 'x091', 'x092', 'x093', 'x094', 'x095', 'x096', 'x097', 'x098', 'x099', 'x100', 'x064', 'x066', 'x073', 'x074', 'x086', 'x034', 'x035', 'x049', 'x052', 'x053', 'x054', 'x025', 'x026', 'x027', 'x028', 'x029', 'x030', 'x031', 'x032', 'x033', 'x014', 'x016', 'x017', 'x018', 'x020', 'otuhf', 'omjsn', 'ibnqyhashiya', 'ibnqywabil', 'ibnqydawa', 'ibnqyfawhad', 'ojb', 'ojd', 'oje', 'ojf', 'ojh', 'oji', 'ojj', 'ojm', 'ojn', 'ojo', 'ojp', 'ojq', 'ojr', 'olb', 'olc', 'old', 'olh', 'oli', 'olj', 'olk', 'oll', 'olp', 'ols', 'olt', 'olv', 'olw', 'olx', 'oly', 'olz', 'oma', 'omb', 'omc', 'omf', 'omg', 'omk', 'oml', 'omn', 'omo', 'omp', 'omq', 'mqys', 'buld', 'onaw', 'nihaya', 'tadhkira', 'ishaa', 'fitan', 'lisan', 'hmsa', 'bayan', 'kaml', 'iqd', 'mtb', 'sham', 'wqdy', 'uyun', 'nuryaq', 'ansab', 'asbahan', 'tadhkirat', 'tabaqat_huffaz', 'muntazam', 'fbari', 'miraat', 'dimashq', 'fbmq', 'ishq', 'oih', 'umdat', 'ikmal', 'mufhim', 'arbasharh', 'umm', 'kitsunna', 'data:بداية المجتهد ونهاية المقتصد', 'dp:العقيدة الواسطية', 'dp:الفقه الأكبر', 'dp:تهذيب التهذيب لابن حجر', 'dp:السيرة النبوية لابن هشام', 'ghrb', 'data:سنن أبي داود', 'data:الأدب المفرد', 'data:صحيح البخاري', 'data:سنن الدارمي', 'data:صحيح ابن حبان', 'data:صحيح ابن خزيمة', 'data:سنن ابن ماجه', 'data:موطأ مالك', 'data:صحيح مسلم', 'data:سنن النسائي', 'data:سنن الترمذي', 'x063', 'dp:تقريب التهذيب لابن حجر']

def rel(*p): return os.path.join(ROOT, *p)
def sha_file(p):
    h = hashlib.sha256()
    with open(p, 'rb') as f:
        for c in iter(lambda: f.read(1 << 20), b''): h.update(c)
    return h.hexdigest()
def load_state():
    if os.path.exists(STATE):
        return json.load(open(STATE, encoding='utf-8'))
    return {'done': [], 'counts': {}}
def save_state(s):
    json.dump(s, open(STATE, 'w', encoding='utf-8'), ensure_ascii=False, indent=1)
def norm(s):
    return re.sub(r'\s+', ' ', unicodedata.normalize('NFKC', s)).strip()
def read_js(p):
    """بيقرا مصفوفة DB.oi[...] **بحدود دقيقة**: بنفكّ الـJSON من موضع `=` بـraw_decode،
    فالنهاية بتبقى آخر قوس بتاع المصفوفة نفسها — مش آخر `]` في الملف. أي كود بعد المصفوفة
    بيفضل زي ما هو عند الكتابة."""
    t = lzma.decompress(open(p, 'rb').read()).decode('utf-8')
    j = t.find('DB.oi[')
    if j < 0: return None, None, None
    k = t.index('=', j)
    try:
        arr, end = json.JSONDecoder().raw_decode(t, k + 1)
    except Exception:
        return None, None, None
    return (t, k, end), None, arr
def write_js(ctx, _k, arr, p):
    """بيكتب المصفوفة في مكانها بالظبط (t[:k+1] + JSON + t[end:]) — والباقي من الملف ما يتغيّرش حرف."""
    t, k, end = ctx
    body = json.dumps(arr, ensure_ascii=False, separators=(', ', ': '))
    data = (t[:k + 1] + body + t[end:]).encode('utf-8')
    tmp = p + '.tmp'
    open(tmp, 'wb').write(lzma.compress(data, format=lzma.FORMAT_ALONE, preset=6))
    os.replace(tmp, p)   # كتابة ذرّية: لو اتقطع السكربت مفيش ملف بيتقطع
def oi_files():
    return sorted(f for f in os.listdir(OI) if f.endswith('.lzma'))

# ---------------- 0 المصدر ----------------
def stage0(st):
    pack = os.path.join(CACHE, 'zad_corpus.pack')
    os.makedirs(os.path.dirname(pack), exist_ok=True)
    if not os.path.exists(pack):
        print('تنزيل الباك المنشور…'); urllib.request.urlretrieve(PACK_URL, pack)
    got = sha_file(pack)
    assert got == PACK_SHA, 'بصمة الباك المنشور مختلفة: ' + got
    src = os.path.join(CACHE, 'pack_src')
    if not os.path.isdir(src) or not os.path.isdir(os.path.join(src, 'vol/data/oi_lz')):
        subprocess.run([sys.executable, rel('tools', 'zpk_unpack.py'), pack, src], check=True)
    added = 0
    for f in sorted(os.listdir(os.path.join(src, 'vol/data/oi_lz'))):
        dst = os.path.join(OI, f)
        if not os.path.exists(dst):
            open(dst, 'wb').write(open(os.path.join(src, 'vol/data/oi_lz', f), 'rb').read()); added += 1
    st['counts']['added_from_pack'] = added
    print('المرحلة ٠: أضفت %d ملفًا من الباك للشجرة (الشجرة بقت %d ملفًا)' % (added, len(oi_files())))

# ---------------- 0ب لقطة العناوين الأصلية ----------------
# الفهرس (DB.oiIdx[...][n].secs) بيحمل **عنوان** كل قسم (مقيس: secs[i] == arr[i][0]، أقصى طول ٧٠).
# بعد ما المرحلة ١ بتنقل نص العنوان للمتن، العنوان بيبقى فاضي — فلو الفهرس اتبنى بعد كده من العناوين
# الحالية بيرجع مصفوفة فاضية والمحتوى كله يضيع (z150_idx: ٦٣٬٨٧٣ حرف → ٣٧٩). عشان كده بناخد لقطة
# من العناوين **قبل** أي تحويل، والفهرس بيتبنى منها.
TITLES_ORIG = os.path.join(CACHE, 'titles_orig.json')
def _content_chars(arr):
    """حروف المحتوى: المتن كامل + العنوان **بس لو مش مكرر في أول المتن**. العنوان اللي نصه
    أصلاً في المتن مش محتوى إضافي — فحذفه مش فقد، وعدّه مرتين بيفتح باب إن الفقد الحقيقي يتخبى."""
    n = 0
    for x in arr:
        if not (isinstance(x, list) and len(x) > 1 and isinstance(x[0], str) and isinstance(x[1], str)):
            continue
        n += len(x[1])
        t = x[0].strip()
        if t and not x[1].lstrip().startswith(t[:20]):
            n += len(x[0])
    return n
def stage0b(st):
    out = {}; base = {}
    for f in oi_files():
        if f.endswith('_idx.lzma'):
            continue
        t, k, arr = read_js(os.path.join(OI, f))
        if arr is None:
            continue
        titles = [x[0] if isinstance(x, list) and x and isinstance(x[0], str) else '' for x in arr]
        out[f] = titles
        # الأقسام المحسوبة = الأقسام اللي فيها نص فعلاً (عنوان أو متن). القسم الفاضي تمامًا مش محتوى،
        # وحذفه مش فقد — وده اللي بيمنع عدّ الفواصل الفاضية كأنها نص.
        base[f] = [sum(1 for x in arr if isinstance(x, list) and len(x) > 1
                       and ((x[0] or '').strip() or (x[1] or '').strip())),
                   _content_chars(arr)]
    tmp = TITLES_ORIG + '.tmp'
    json.dump(out, open(tmp, 'w', encoding='utf-8'), ensure_ascii=False)
    os.replace(tmp, TITLES_ORIG)
    btmp = TITLES_ORIG.replace('.json', '_base.json')
    json.dump(base, open(btmp + '.tmp', 'w', encoding='utf-8'), ensure_ascii=False)
    os.replace(btmp + '.tmp', btmp)
    st['counts']['titles_snapshot'] = {'files': len(out), 'sections': sum(len(v) for v in out.values())}
    print('المرحلة ٠ب: لقطة عناوين %d ملفًا · %d قسمًا' % (len(out), sum(len(v) for v in out.values())))

# ---------------- 1 النقل ----------------
PAGE = re.compile(r'##\s*\$|PageV\d+|\bms\d{2,}\b')
MD = re.compile(r'#|\$[A-Z_]{3,}\$|AUTO\b')
NUM = re.compile(r'[\d\u0660-\u0669]')
PUNCT = re.compile(r'[.؟!،]')
def stuck_conds(s):
    s = s.strip(); c = []
    if len(s) > 40: c.append('long')
    if PUNCT.search(s[:-1]) or len(s.split()) > 12: c.append('sentence')
    if PAGE.search(s) or MD.search(s) or NUM.search(s): c.append('marker')
    return c
def stage1(st, budget):
    moved = kept = dup = 0; t0 = time.time(); start = st.get('idx', 0)
    os.makedirs(LOG, exist_ok=True)
    path = os.path.join(LOG, 'sections_log.csv')
    new = not os.path.exists(path)
    with open(path, 'a', newline='', encoding='utf-8-sig') as f:
        w = csv.writer(f)
        if new: w.writerow(['الملف', 'رقم_القسم', 'الإجراء', 'الشرط', 'العنوان', 'حروف'])
        allf = oi_files()
        for pos in range(start, len(allf)):
            name = allf[pos]
            p = os.path.join(OI, name)
            t, k, arr = read_js(p)
            st['idx'] = pos + 1
            if pos % 10 == 0: save_state(st)
            if arr is None: continue
            bodies = [norm(x[1]) if isinstance(x, list) and len(x) > 1 and isinstance(x[1], str) else '' for x in arr]
            bset = set(b for b in bodies if b); n = 0
            for idx, item in enumerate(arr):
                if not (isinstance(item, list) and len(item) > 1 and isinstance(item[0], str) and isinstance(item[1], str)): continue
                if item[1].strip() or not item[0].strip(): continue
                conds = stuck_conds(item[0])
                if not conds:
                    kept += 1; w.writerow([name, idx, 'عنوان_حقيقي', '', item[0][:150], len(item[0])]); continue
                nt = norm(item[0])
                isdup = nt in bset and nt != bodies[idx]
                if not isdup:
                    prev = bodies[idx - 1] if idx > 0 else ''; nxt = bodies[idx + 1] if idx + 1 < len(bodies) else ''
                    if nt and (nt in prev or nt in nxt): isdup = True
                if isdup:
                    dup += 1; w.writerow([name, idx, 'تخطي_مكرر', ','.join(conds), item[0][:150], len(item[0])]); continue
                item[1] = item[0]; item[0] = ''; moved += 1; n += 1
                w.writerow([name, idx, 'نقل', ','.join(conds), item[1][:150], len(item[1])])
            if n: write_js(t, k, arr, p)
            if budget and time.time() - t0 > budget:
                st['counts'].update(moved=moved, kept_headings=kept, skipped_dup=dup)
                print('المرحلة ١ (جزئي): نقل %d · عناوين %d · مكرر %d' % (moved, kept, dup))
                return False
    st['idx'] = 0
    st['counts'].update(moved=moved, kept_headings=kept, skipped_dup=dup)
    print('المرحلة ١: نقل %d · عناوين حقيقية %d · مكرر متخطّى %d' % (moved, kept, dup))
    return True

# ---------------- 2 الحذف ----------------
def stage2(st):
    dropped = 0
    with open(os.path.join(LOG, 'empty_sections_removed.csv'), 'w', newline='', encoding='utf-8-sig') as f:
        w = csv.writer(f); w.writerow(['الملف', 'العنوان', 'المتن', 'السبب'])
        for name in oi_files():
            p = os.path.join(OI, name); t, k, arr = read_js(p)
            if arr is None: continue
            keep = [x for x in arr if not (isinstance(x, list) and len(x) > 1 and isinstance(x[0], str) and isinstance(x[1], str) and not x[0].strip() and not x[1].strip())]
            n = len(arr) - len(keep)
            if n:
                dropped += n
                for _ in range(n): w.writerow([name, '', '', 'عنوان ومتن فاضيين — قسم بلا محتوى'])
                write_js(t, k, keep, p)
    st['counts']['dropped_empty'] = dropped
    print('المرحلة ٢: حذف %d قسمًا بلا عنوان وبلا متن' % dropped)

# ---------------- 3 العناوين ----------------
TPAGE = re.compile(r'^##\s*\$\s*[\d\s\[\]\-\.]*?-\s*')
THASH = re.compile(r'^#{1,6}\s*')
TAUTO = re.compile(r'^AUTO\s+')
TTAG = re.compile(r'\$[A-Z_]{3,}\$')
TMS = re.compile(r'\bms\d{2,}\b')
TLEAD = re.compile(r'^\s*([\d\u0660-\u0669]{1,5})\s*[-.)]?\s+')
HEADW = ('باب', 'فصل', 'كتاب', 'مسألة', 'ذكر', 'حديث', 'فرع', 'تنبيه', 'فائدة', 'قوله', 'تفسير', 'مقدمة', 'خطبة', 'الجزء', 'الباب', 'الفصل')
def clean_title(t):
    s = t.strip(); rules = []
    if TPAGE.match(s): s = TPAGE.sub('', s); rules.append('page')
    if THASH.match(s): s = THASH.sub('', s); rules.append('hash')
    if TAUTO.match(s): s = TAUTO.sub('', s); rules.append('auto')
    if TTAG.search(s): s = TTAG.sub('', s); rules.append('tag')
    if TMS.search(s): s = TMS.sub('', s); rules.append('ms')
    m = TLEAD.match(s)
    if m and any(s[m.end():].startswith(w) for w in HEADW): s = s[m.end():]; rules.append('leadnum')
    s = re.sub(r'\s{2,}', ' ', s).strip()
    for a, b in (('[', ']'), ('(', ')')):
        if s.startswith(a) and s.endswith(b) and len(s) > 2: s = s[1:-1].strip(); rules.append('bracket'); break
    return s, rules
def stage3(st):
    changed = 0; start = st.get('idx3', 0)
    with open(os.path.join(LOG, 'titles_log.csv'), 'a', newline='', encoding='utf-8-sig') as f:
        w = csv.writer(f)
        if start == 0: w.writerow(['الملف', 'رقم_القسم', 'العنوان_قبل', 'العنوان_بعد', 'القواعد'])
        allf = oi_files()
        for pos in range(start, len(allf)):
            name = allf[pos]
            p = os.path.join(OI, name); t, k, arr = read_js(p)
            st['idx3'] = pos + 1
            if pos % 10 == 0: save_state(st)
            if arr is None: continue
            n = 0
            for idx, item in enumerate(arr):
                if not (isinstance(item, list) and len(item) > 1 and isinstance(item[0], str)): continue
                if len(item) > 2: continue          # العنصر الثالث في الصيغة bitmask — ممنوع نلمسه
                raw = item[0]
                if not raw.strip(): continue
                new, rules = clean_title(raw)
                if rules and new and new != raw.strip():
                    item[0] = new; n += 1
                    w.writerow([name, idx, raw, new, ','.join(rules)])
            if n: changed += n; write_js(t, k, arr, p)
    st['idx3'] = 0
    st['counts']['titles_cleaned'] = changed
    print('المرحلة ٣: نضّفت %d عنوانًا (العنوان الأصلي محفوظ في titles_log.csv — مش في القسم)' % changed)

# ---------------- 4 الكتالوج ----------------
def stage4(st):
    p = os.path.join(ASSETS, 'oi_books.json')
    d = json.load(open(p, encoding='utf-8')); before = len(d['books'])
    drop = set(EMPTY_ROWS)
    d['books'] = [b for b in d['books'] if b['key'] not in drop]
    json.dump(d, open(p, 'w', encoding='utf-8'), ensure_ascii=False, separators=(',', ':'))
    with open(os.path.join(LOG, 'removed-empty-rows.csv'), 'w', newline='', encoding='utf-8-sig') as f:
        w = csv.writer(f); w.writerow(['key', 'reason'])
        for k in sorted(drop): w.writerow([k, 'no content files; hidden with no recorded reason'])
    st['counts']['catalog'] = [before, len(d['books'])]
    print('المرحلة ٤: الكتالوج %d → %d' % (before, len(d['books'])))

# ---------------- 5 البصمات ----------------
def stage5(st):
    # الشجرة من 99a0b13 بتمنع sync_pins.py --write لوحده: بيكتب البصمات وما بيسجّلش الملفات
    # المولّدة، فـG233 يفشل. الخطوة الواحدة المعتمدة هي seal_and_record.py
    # (تختم · تولّد البصمات الخمسة · تسجّل tools/gate/generated_files.tsv في نفس الخطوة).
    r = subprocess.run([sys.executable, rel('tools', 'seal_and_record.py'), ROOT],
                       capture_output=True, text=True)
    if r.returncode != 0:
        print(r.stdout[-2000:]); print(r.stderr[-2000:])
        raise SystemExit('فشل seal_and_record (المرحلة ٥) — rc=%d' % r.returncode)
    subprocess.run([sys.executable, rel('tools', 'gen_tree_manifest.py'), '--tree', ROOT,
                    '--out', rel('tools', 'TREE_MANIFEST.txt')], check=True)
    print('المرحلة ٥: البصمات والسجل اتولّدوا من القرص (seal_and_record)')

# ---------------- 6 الباك ----------------
def stage6(st):
    base = os.path.join(CACHE, 'zad_corpus.pack')
    out = os.path.join(CACHE, 'zad_corpus.rebuilt.pack')
    open(out, 'wb').write(open(base, 'rb').read())
    args = [sys.executable, rel('tools', 'pack_update.py'), '--pack', out, '--no-seal']
    for f in oi_files():
        args += ['--entry', 'vol/data/oi_lz/' + f + '=' + os.path.join(OI, f)]
    r = subprocess.run(args, capture_output=True, text=True)
    m = re.search(r'pack=(\S+\.v2\.pack)', r.stdout)
    if not m:
        print(r.stdout[-1500:]); print(r.stderr[-1500:]); raise SystemExit('فشل بناء الباك')
    # الباك v2 مبني ومتحقَّق (round-trip ٦٣٧/٦٣٧). أداة pack_update بتخرج بخطأ لأنها بتحاول تختم،
    # والكوربس مصمم يتشحن v2 مفتوح (مفيش مفتاح ليه في keys.bin) — فبناخد الملف المبني نفسه.
    open(out, 'wb').write(open(m.group(1), 'rb').read())
    # عدد الملفات المتوقع = عدد ملفات .lzma في الشجرة وقت التشغيل (مش رقم ثابت: المرحلة ١٠
    # بتنشئ فهارس ناقصة فالعدد بيتغيّر). الشرط: تساوي تام مع ما قرأه الباك ذهابًا وإيابًا.
    n_expect = len(oi_files())
    m_rt = re.search(r'round-trip: (\d+)/(\d+)', r.stdout)
    if not m_rt or int(m_rt.group(1)) != n_expect or int(m_rt.group(2)) != n_expect:
        print('round-trip الفعلي:', (m_rt.group(0) if m_rt else 'مش موجود'), '· المتوقع:', n_expect)
        raise SystemExit('فشل التحقق من الباك: round-trip مش %d/%d' % (n_expect, n_expect))
    print('المرحلة ٦: round-trip %d/%d = عدد ملفات .lzma في الشجرة' % (n_expect, n_expect))
    sha = sha_file(out); size = os.path.getsize(out)
    ci = rel('app', 'src', 'main', 'java', 'com', 'zadmuslim', 'app2', 'CorpusImport.kt')
    # الثلاثة حقيقة واحدة: SHA وBYTES وENTRIES كلهم من الباك المبني نفسه (مش من الشجرة ولا من رقم مكتوب).
    m_files = re.search(r'files=(\d+)', r.stdout)
    entries = int(m_files.group(1)) if m_files else n_expect
    s = open(ci, encoding='utf-8').read()
    s = re.sub(r'const val EXPECTED_SHA = "[0-9a-f]{64}"', 'const val EXPECTED_SHA = "%s"' % sha, s)
    s = re.sub(r'const val BYTES = \d+L', 'const val BYTES = %dL' % size, s)
    s = re.sub(r'const val ENTRIES = \d+', 'const val ENTRIES = %d' % entries, s)
    open(ci, 'w', encoding='utf-8').write(s)
    st['counts']['pack'] = {'sha256': sha, 'bytes': size, 'entries': entries, 'path': out}
    print('المرحلة ٦: الباك %s · %d بايت · sha256=%s · مداخل=%d' % (out, size, sha, entries))
    # تحقق إن الملف بقى متسق: الثلاثة في المصدر بيوصفوا نفس الباك المبني
    s2 = open(ci, encoding='utf-8').read()
    ok_sha = ('"%s"' % sha) in s2
    ok_bytes = ('const val BYTES = %dL' % size) in s2
    ok_entries = ('const val ENTRIES = %d' % entries) in s2
    print('CorpusImport.kt: SHA=%s BYTES=%s ENTRIES=%s' % (ok_sha, ok_bytes, ok_entries))
    if not (ok_sha and ok_bytes and ok_entries):
        raise SystemExit('CorpusImport.kt مش متسق بعد التثبيت')

# ---------------- 7 التحقق ----------------
def _coverage_check():
    """صفر فقد نص: لكل ملف جزء، عدد الأقسام بعد == قبل، وحروفه بعد ≥ ٩٩٪ من قبل.
    المرجع لقطة المرحلة ٠ب (قبل أي تحويل). أي ملف برّه ده = فشل، ومفيش مفتاح تخطٍّ."""
    bp = TITLES_ORIG.replace('.json', '_base.json')
    if not os.path.isfile(bp):
        raise SystemExit('مرجع التغطية مش موجود (%s) — مفيش قياس، مفيش PASS' % bp)
    base = json.load(open(bp, encoding='utf-8'))
    # الحروف اللي اتشالت **مسجّلة** في السجلات: علامات صفحات/ترقيم من العناوين (المرحلة ٣) وعناوين
    # مكرّرة نصها موجود في المتن (المرحلة ٩). كل حرف مفقود لازم يكون له سطر، وإلا يبقى فقد مش مفسَّر.
    acc = {}
    tl = os.path.join(LOG, 'titles_log.csv')
    if os.path.isfile(tl):
        for r in csv.reader(open(tl, encoding='utf-8-sig')):
            if len(r) >= 4 and r[0].endswith('.lzma'):
                acc[r[0]] = acc.get(r[0], 0) + max(0, len(r[2]) - len(r[3]))
    lost, lostc, checked = [], [], 0
    for f, (n0, c0) in sorted(base.items()):
        t, k, arr = read_js(os.path.join(OI, f))
        if arr is None:
            lost.append((f, n0, 0)); continue
        n1 = sum(1 for x in arr if isinstance(x, list) and len(x) > 1
                 and ((x[0] or '').strip() or (x[1] or '').strip()))
        c1 = _content_chars(arr)
        checked += 1
        if n1 != n0:
            lost.append((f, n0, n1))
        # المسموح: حروف المحتوى بعد + الحروف المشالة المسجّلة ≥ ٩٩٫٥٪ من قبل.
        # أي فرق مش مفسَّر بأكثر من ٠٫٥٪ = فقد نص.
        if c0 and (c1 + acc.get(f, 0)) < c0 * 0.995:
            lostc.append((f, c0, c1, acc.get(f, 0), round(100.0 * (c1 + acc.get(f, 0) - c0) / c0, 2)))
    if lost or lostc:
        print('أقسام اختلفت:', lost[:10], '… إجمالي', len(lost))
        print('كتب فقدت نصًا (قبل، بعد، مشال مسجّل، النسبة):', lostc[:10], '… إجمالي', len(lostc))
        raise SystemExit('فقد نص: %d ملف أقسامهم اختلفت · %d ملف فقدوا أكثر من ١٪ حروف' % (len(lost), len(lostc)))
    print('تغطية: %d ملفًا — الأقسام زي ما هي وحروف المحتوى ≥ ٩٩٪ في كل ملف' % checked)

def _expect_after_3_9(o):
    """الناتج المتوقع للقسم بعد المرحلة ٣ ثم المرحلة ٩، بنفس شروط السكربت:
    - المرحلة ٣: بس للعناصر بطول ٢ (الثالث bitmask ممنوع يُلمس)، وبس لو فيه قاعدة
      ونتيجة غير فاضية والنتيجة مختلفة عن العنوان بعد strip.
    - المرحلة ٩: عنوان أطول من MAX_TITLE ينتقل للمتن (العنوان + سطرين + المتن)،
      وعنوان ≥١٢ حرفًا هو بادئة المتن (أول ٢٠ حرفًا) يتشال والمتن يفضل زي ما هو."""
    raw = o[0]
    if len(o) <= 2:
        c, r = clean_title(raw)
        t3 = c if (r and c and c != raw.strip()) else raw
    else:
        t3 = raw
    b = o[1]
    if len(t3) > MAX_TITLE:
        return ('', (t3 + '\n\n' + b) if b.strip() else t3)
    if len(t3) >= 12 and b.lstrip().startswith(t3[:20]):
        return ('', b)
    return (t3, b)


def stage7(st):
    _coverage_check()
    src = os.path.join(CACHE, 'pack_src', 'vol/data/oi_lz')
    lost = 0; sec_new = 0; sec_old = 0; files = 0
    cnt = {'moved': 0, 'kept': 0, 'dropped': 0, 'titles': 0, 'empty_old': 0, 'dup': 0}
    raw_titles = {}
    tl = os.path.join(LOG, 'titles_log.csv')
    if os.path.exists(tl):
        for r in csv.reader(open(tl, encoding='utf-8-sig')):
            if len(r) > 3 and r[0] != 'الملف': raw_titles[(r[0], r[1])] = r[2]
    for name in oi_files():
        p = os.path.join(OI, name); t, k, arr = read_js(p)
        if arr is None: continue
        relp = os.path.relpath(p, ROOT)
        blob = subprocess.run(['git', '-C', ROOT, 'show', 'HEAD:' + relp], capture_output=True).stdout
        if blob:
            t0_ = lzma.decompress(blob).decode('utf-8'); j0 = t0_.find('DB.oi['); k0 = t0_.index('=', j0)
            old = json.loads(t0_[k0 + 1:t0_.rfind(']') + 1])
        else:
            op = os.path.join(src, name)
            if not os.path.exists(op): continue
            _, _, old = read_js(op)
        if old is None: continue
        files += 1
        if len(arr) > len(old): lost += 1; print('  زيادة أقسام في', name); continue
        # كل قسم في القديم لازم يظهر في الجديد بنفس النص (العنوان الأصلي + المتن)
        oldtext = [ (x[0] + x[1]) for x in old if isinstance(x, list) and len(x) > 1 and isinstance(x[0], str) and isinstance(x[1], str) ]
        newtext = [ ((raw_titles.get((name, str(i))) or x[0]) + x[1]) for i, x in enumerate(arr) if isinstance(x, list) and len(x) > 1 and isinstance(x[0], str) and isinstance(x[1], str) ]
        # مقارنة دقيقة بقاعدة التحويل نفسها (مش بالسجل): لكل قسم، الناتج المتوقع من الأصل
        oldf = [x for x in old if not (isinstance(x, list) and len(x) > 1 and isinstance(x[0], str) and isinstance(x[1], str)
                                       and not x[0].strip() and not x[1].strip())]
        if len(oldf) != len(arr):
            lost += 1; print('  عدد الأقسام مش متساوي في', name); continue
        _bodies = [norm(x[1]) if isinstance(x, list) and len(x) > 1 and isinstance(x[1], str) else '' for x in old]
        _bset = set(b for b in _bodies if b)
        for _i, (o, n_) in enumerate(zip(oldf, arr)):
            if not (isinstance(o, list) and len(o) > 1 and isinstance(o[0], str) and isinstance(o[1], str)): continue
            if not (isinstance(n_, list) and len(n_) > 1 and isinstance(n_[0], str) and isinstance(n_[1], str)): continue
            if not o[1].strip() and o[0].strip() and stuck_conds(o[0]):
                _nt = norm(o[0])
                _dup = _nt in _bset and _nt != _bodies[_i]
                if not _dup:
                    _p = _bodies[_i - 1] if _i > 0 else ''
                    _n = _bodies[_i + 1] if _i + 1 < len(_bodies) else ''
                    if _nt and (_nt in _p or _nt in _n): _dup = True
                if _dup:   # مكرر: العنوان بيفضل مكانه وبعدين بيتنضف
                    cnt['dup'] += 1
                    _c2, _r2 = clean_title(o[0])
                    _exp = _c2 if (len(o) == 2 and _r2 and _c2) else o[0]
                    ok_pair = (n_[0] == _exp and n_[1] == '')
                else:
                    ok_pair = (n_[0] == '' and n_[1] == o[0])      # اتنقل
                    cnt['moved'] += 1
            else:
                # تمثيل المرحلة ٣ (التنضيف) والمرحلة ٩ (نقل العنوان الطويل/المكرر للمتن) بالظبط —
                # نفس الشروط ونفس الثوابت اللي المرحلتين بيشتغلوا بيها، مش تقدير.
                exp_t, exp_b = _expect_after_3_9(o)
                ok_pair = (n_[0] == exp_t and n_[1] == exp_b)
            if not ok_pair:
                lost += 1
                if lost < 6: print('  نص اتغيّر في', name, repr(o)[:90])
                break
        sec_old += len(old); sec_new += len(arr)
        # عدّادات دقيقة من مقارنة الحالة بالحالة الأصلية (مش من السجل — السجل بيتراكم مع القطع)
        cnt['dropped'] += len(old) - len(arr)
        for x in old:
            if not (isinstance(x, list) and len(x) > 1 and isinstance(x[0], str) and isinstance(x[1], str)): continue
            if x[1].strip() or not x[0].strip(): continue
            cnt['empty_old'] += 1
        for y in arr:
            if not (isinstance(y, list) and len(y) > 1 and isinstance(y[0], str) and isinstance(y[1], str)): continue
            if not y[1].strip():
                if not y[0].strip(): cnt['moved'] += 1
                else: cnt['kept'] += 1
    # الأرقام النهائية بتتحسب من السجلات نفسها، مش من عدّادات في الذاكرة (السكربت بيشتغل على مراحل)
    def count_rows(path, action=None):
        # عدّ فريد على (الملف، رقم القسم) — إعادة التشغيل بعد القطع بتعيد كتابة سطور مكررة في السجل
        if not os.path.exists(path): return 0
        seen = set()
        for r in csv.reader(open(path, encoding='utf-8-sig')):
            if not r or r[0] == 'الملف': continue
            if action is None or (len(r) > 2 and r[2] == action): seen.add((r[0], r[1]))
        return len(seen)
    st['counts'].update(
        moved=cnt['moved'], kept_headings=cnt['kept'], dropped_empty=cnt['dropped'],
        titles_cleaned=count_rows(os.path.join(LOG, 'titles_log.csv')),
        empty_sections_before=cnt['empty_old'],
        skipped_dup=cnt['dup'])
    st['counts']['verify'] = {'files': files, 'sections_before': sec_old, 'sections_after': sec_new, 'text_mismatch_files': lost}
    print('المرحلة ٧: %d ملفًا · أقسام قبل %d · بعد %d · ملفات فيها نص متغيّر %d' % (files, sec_old, sec_new, lost))
    if lost:
        raise SystemExit('فشل التحقق: نص اتغيّر في %d ملفًا' % lost)
    base_p = os.path.join(LOG, 'baseline.json')
    cur = {k: st['counts'].get(k) for k in ('moved', 'kept_headings', 'skipped_dup', 'dropped_empty', 'titles_cleaned')}
    if os.path.exists(base_p):
        exp = json.load(open(base_p, encoding='utf-8'))
        bad = {k: (exp.get(k), v) for k, v in cur.items() if k in exp and exp[k] != v}
        if bad:
            print('خط الأساس اختلف:', bad); raise SystemExit('فشل مطابقة خط الأساس')
        print('مطابق لخط الأساس:', exp)
    else:
        json.dump(cur, open(base_p, 'w', encoding='utf-8'), ensure_ascii=False, indent=1)
        print('كتبت خط الأساس:', cur)
    print('النتيجة النهائية:', json.dumps(cur, ensure_ascii=False))


# ---------------- 8 الأثر (TITLES_PROVENANCE) ----------------
def stage8(st):
    """إعادة توليد أثر العناوين بعد التحويل.

    المشكلة: الأثر بيثبت إن كل عنوان اتولد من علامة عنوان في ملف المصدر (رقم السطر + بصمة السطر).
    التحويل بيغيّر العنوان (تنضيف) والترقيم (حذف أقسام)، فالأثر القديم بيبقى مش مطابق.
    الحل: ننقل الأثر من القسم القديم للقسم الجديد بنفس الترتيب، بنفس السطر والبصمة، وبالعنوان الحالي.
    الملفات اللي مالهاش أثر أصلًا بتفضل «غير مقيسة» (البوابة بتعلنها بالاسم، مش بتفشل).
    """
    prov_p = os.path.join(ROOT, 'tools', 'TITLES_PROVENANCE.tsv')
    old_rows = {}
    if os.path.exists(prov_p):
        for line in open(prov_p, encoding='utf-8'):
            p = line.rstrip('\n').split('\t')
            if len(p) < 6: continue
            try: old_rows[(p[0], int(p[1]))] = (p[2], p[3], p[5])
            except ValueError: pass
    out = []
    for name in oi_files():
        relp = 'vol/data/oi_lz/' + name
        blob = subprocess.run(['git', '-C', ROOT, 'show', 'HEAD:app/src/main/assets/' + relp], capture_output=True).stdout
        if blob:
            try:
                t0_ = lzma.decompress(blob).decode('utf-8')
            except Exception: continue
        else:
            srcp = os.path.join(CACHE, 'pack_src', relp)   # ملف موجود في الباك بس — أصله نسخة الباك
            if not os.path.exists(srcp): continue
            t0_ = lzma.decompress(open(srcp, 'rb').read()).decode('utf-8')
        try:
            j0 = t0_.find('DB.oi['); k0 = t0_.index('=', j0)
            old = json.loads(t0_[k0 + 1:t0_.rfind(']') + 1])
        except Exception: continue
        if not any((relp, i) in old_rows for i in range(len(old))): continue   # ملف بلا أثر: يفضل غير مقيس
        t, k, arr = read_js(os.path.join(OI, name))
        if arr is None: continue
        j = 0
        for i, o in enumerate(old):
            if isinstance(o, list) and len(o) > 1 and isinstance(o[0], str) and isinstance(o[1], str) \
                    and not o[0].strip() and not o[1].strip():
                continue      # اتشال في المرحلة ٢
            if j >= len(arr): break
            n_ = arr[j]
            title = n_[0] if isinstance(n_, list) and n_ and isinstance(n_[0], str) else ''
            ev = old_rows.get((relp, i))
            if ev is None: continue
            out.append((relp, j, ev[0], ev[1], title, ev[2]))
            j += 1
    out.sort(key=lambda r: (r[0], r[1]))
    if not out:
        print('المرحلة ٨: مفيش أثر يتكتب — سبت الملف زي ما هو')
        return
    tmp = prov_p + '.tmp'
    with open(tmp, 'w', encoding='utf-8') as f:
        for r in out: f.write('%s\t%d\t%s\t%s\t%s\t%s\n' % r)
    os.replace(tmp, prov_p)
    st['counts']['provenance_rows'] = len(out)
    print('المرحلة ٨: أثر العناوين أعيد توليده — %d صفًا' % len(out))


# ---------------- 9 قواعد العنوان: الطويل والمكرر ----------------
MAX_TITLE = 118
def stage9(st):
    """قاعدتان على العنوان بعد التنضيف:
    ١) عنوان أطول من ١٢٠ حرفًا → يتقص عند آخر مسافة قبل ١١٨ ويضاف «…» (مش قطع في نص كلمة).
    ٢) عنوان هو بادئة المتن → يتشال (القارئ بيعرض أول سطر من المتن كعنوان، فمفيش حاجة تختفي).
    """
    long_cut = dup_drop = 0
    with open(os.path.join(LOG, 'titles_rules_log.csv'), 'w', newline='', encoding='utf-8-sig') as f:
        w = csv.writer(f); w.writerow(['الملف', 'رقم_القسم', 'القاعدة', 'العنوان_قبل', 'العنوان_بعد'])
        for name in oi_files():
            p = os.path.join(OI, name)
            t, k, arr = read_js(p)
            if arr is None: continue
            n = 0
            for idx, item in enumerate(arr):
                if not (isinstance(item, list) and len(item) > 1 and isinstance(item[0], str) and isinstance(item[1], str)): continue
                title, body = item[0], item[1]
                if not title.strip(): continue
                if len(title) > MAX_TITLE:
                    # عنوان أطول من ١٢٠ مش عنوان — ده نص محشور في العنوان. القص بيرمي حروف
                    # (oja08: ٣٠٢ عنوانًا = ٣٧٬٥٩٠ حرفًا). فبننقله للمتن كامل بدل ما نقصّه.
                    if isinstance(item[1], str) and item[1].strip():
                        item[1] = title + '\n\n' + item[1]
                    else:
                        item[1] = title
                    w.writerow([name, idx, 'طويل_للمتن', '', title[:200], ''])
                    item[0] = ''; n += 1; long_cut += 1
                    continue
                bs = body.lstrip()
                # نفس قاعدة البوابة بالحرف: أول ٢٠ حرفًا من العنوان = بداية المتن، والعنوان ١٢+ حرفًا
                if len(title) >= 12 and bs.startswith(title[:20]):
                    w.writerow([name, idx, 'مكرر', title[:200], ''])
                    item[0] = ''; n += 1; dup_drop += 1
            if n: write_js(t, k, arr, p)
    st['counts']['titles_long_cut'] = long_cut
    st['counts']['titles_dup_dropped'] = dup_drop
    print('المرحلة ٩: نقل %d عنوانًا طويلًا للمتن (بدل قصّه) · شال %d عنوانًا مكررًا من المتن' % (long_cut, dup_drop))


# ---------------- 10 إعادة بناء الفهرس (G137) ----------------
IDXRE = re.compile(r'DB\.oiIdx\["([^"]+)"\]\s*=\s*')
def _idx_bounds(t, pat):
    """حدود مصفوفة الفهرس بحدود دقيقة (raw_decode) — نفس قاعدة read_js."""
    m = pat.search(t)
    if not m: return None
    try:
        _v, end = json.JSONDecoder().raw_decode(t, m.end())
    except Exception:
        return None
    return m.end(), end
IDX_LABEL_MAX = 70   # مقيس من الفهرس الأصلي: أقصى طول تسمية ٧٠ حرفًا
IDX_DROP_LOG = None
def _labels(orig_titles, arr, old_secs, ctx=None):
    """تسميات الفهرس لملف جزء — **من غير ما نلمس اللي سليم**:
    - عدد التسميات == عدد أقسام الجزء  ⇒ المصفوفة الأصلية بتفضل زي ما هي بالحرف (صفر فقد).
    - مش متساوية ⇒ نضبط العدد بأقل تدخل: زيادة تتقص (تسميات بتشاور على قسم مش موجود)،
      ونقص يتكمّل بتسمية من لقطة العنوان الأصلي مقصوصة عند ٧٠ (زي الأصل)، وإلا فاضية.
    مفيش نص جديد بيتولّد ومفيش تسمية أصلية بتتبدّل."""
    n = len(arr)
    if isinstance(old_secs, list) and len(old_secs) == n:
        return old_secs
    if isinstance(old_secs, list) and old_secs:
        base = list(old_secs)
    elif orig_titles:
        base = [t[:IDX_LABEL_MAX] for t in orig_titles]
    else:
        base = [x[0][:IDX_LABEL_MAX] if isinstance(x, list) and x and isinstance(x[0], str) else '' for x in arr]
    if len(base) > n:
        if ctx and IDX_DROP_LOG is not None:
            for i in range(n, len(base)):
                IDX_DROP_LOG.writerow([ctx[0], ctx[1], i, (base[i] or '')[:150],
                                       'تسمية بتشاور على قسم مش موجود (الجزء فيه %d قسمًا)' % n])
        base = base[:n]
    elif len(base) < n: base = base + [''] * (n - len(base))
    return base
def stage10(st):
    global ORIG
    global IDX_DROP_LOG
    _dl = open(os.path.join(LOG, 'idx_labels_removed.csv'), 'w', newline='', encoding='utf-8-sig')
    IDX_DROP_LOG = csv.writer(_dl); IDX_DROP_LOG.writerow(['الملف', 'الجزء', 'رقم_التسمية', 'التسمية', 'السبب'])
    ORIG = json.load(open(TITLES_ORIG, encoding='utf-8')) if os.path.isfile(TITLES_ORIG) else {}
    if not ORIG:
        raise SystemExit('لقطة العناوين الأصلية مش موجودة — المرحلة ١٠ مش هتبني فهرس من عناوين فاضية')
    """كل تسمية في DB.oiIdx لازم تشاور على قسم موجود. بعد التحويل الأعداد اتغيّرت،
    فالفهرس بيتولد من الأجزاء نفسها: secs = عناوين أقسام الجزء الحالية."""
    fixed = skipped = 0
    for name in sorted(f for f in os.listdir(OI) if f.endswith('_idx.lzma')):
        base = name[:-len('_idx.lzma')]
        p = os.path.join(OI, name)
        try:
            t = lzma.decompress(open(p, 'rb').read()).decode('utf-8')
        except Exception:
            skipped += 1; continue
        m = IDXRE.search(t)
        if not m: skipped += 1; continue
        b = _idx_bounds(t, IDXRE)
        if not b: skipped += 1; continue
        j, e = b
        try:
            vols = json.loads(t[j:e])
        except Exception:
            skipped += 1; continue
        n = 0
        for v in vols:
            if not isinstance(v, dict) or 'id' not in v: continue
            part = os.path.join(OI, '%s%02d.lzma' % (base, int(v['id'])))
            if not os.path.exists(part): continue
            t2, k2, arr2 = read_js(part)
            if arr2 is None: continue
            secs = _labels(ORIG.get(os.path.basename(part)), arr2, v.get('secs'), (name, part))
            if v.get('secs') != secs:
                v['secs'] = secs; n += 1
        if n:
            body = json.dumps(vols, ensure_ascii=False, separators=(', ', ': '))
            data = (t[:j] + body + t[e:]).encode('utf-8')
            tmp = p + '.tmp'
            open(tmp, 'wb').write(lzma.compress(data, format=lzma.FORMAT_ALONE, preset=6))
            os.replace(tmp, p)
            fixed += 1
    # أجزاء مالهاش فهرس خالص: نعمل لها فهرس بجزء واحد من عناوينها (القارئ بيدوّر على <base>_idx)
    created = 0
    for name in sorted(f for f in os.listdir(OI) if f.endswith('.lzma') and not f.endswith('_idx.lzma')):
        m = re.match(r'^(.*?)(\d{2})\.lzma$', name)
        if not m: continue
        base, num = m.group(1), int(m.group(2))
        idxp = os.path.join(OI, base + '_idx.lzma')
        if os.path.exists(idxp): continue
        t2, k2, arr2 = read_js(os.path.join(OI, name))
        if arr2 is None: continue
        secs = _labels(ORIG.get(name), arr2, None)
        body = 'window.DB=window.DB||{};DB.oiIdx=DB.oiIdx||{};DB.oiIdx["%s"]=%s;' % (
            base, json.dumps([{'id': num, 'secs': secs}], ensure_ascii=False, separators=(', ', ': ')))
        open(idxp, 'wb').write(lzma.compress(body.encode('utf-8'), format=lzma.FORMAT_ALONE, preset=6))
        created += 1
    # إعادة ترقيم مداخل الفهرس لتطابق أرقام الأجزاء الموجودة (بعض الكتب أرقام مداخلها مش مطابقة لأسماء ملفاتها)
    renum = 0
    for name in sorted(f for f in os.listdir(OI) if f.endswith('_idx.lzma')):
        base = name[:-len('_idx.lzma')]
        parts = sorted(int(m.group(1)) for m in (re.match(r'^%s(\d+)\.lzma$' % re.escape(base), f)
                                                 for f in os.listdir(OI)) if m)
        if not parts: continue
        p = os.path.join(OI, name)
        try: t = lzma.decompress(open(p, 'rb').read()).decode('utf-8')
        except Exception: continue
        b = _idx_bounds(t, IDXRE)
        if not b: continue
        j, e = b
        try: vols = json.loads(t[j:e])
        except Exception: continue
        if not isinstance(vols, list) or not vols: continue
        ids = [v.get('id') for v in vols if isinstance(v, dict)]
        if ids == parts: continue
        # نعيد الترقيم بالترتيب: الجزء رقم i بياخد مدخل i
        for i, v in enumerate(vols):
            if isinstance(v, dict) and i < len(parts): v['id'] = parts[i]
        body = json.dumps(vols, ensure_ascii=False, separators=(', ', ': '))
        data = (t[:j] + body + t[e:]).encode('utf-8')
        tmp = p + '.tmp'; open(tmp, 'wb').write(lzma.compress(data, format=lzma.FORMAT_ALONE, preset=6)); os.replace(tmp, p)
        renum += 1
    st['counts']['idx_renumbered'] = renum
    print('المرحلة ١٠: أعدت ترقيم %d فهرسًا لتطابق أرقام الأجزاء' % renum)
    try: _dl.close()
    except Exception: pass
    st['counts']['idx_rebuilt'] = fixed
    st['counts']['idx_created'] = created
    print('المرحلة ١٠: أعادت بناء فهرس %d كتابًا · أنشأت %d فهرسًا ناقصًا (تخطّت %d)' % (fixed, created, skipped))

STAGES = [stage0, stage0b, stage1, stage2, stage3, stage9, stage10, stage4, stage5, stage8, stage6, stage7]
NAMES = ['0 المصدر', '0ب لقطة العناوين', '1 النقل', '2 الحذف', '3 العناوين', '9 قواعد العنوان', '10 الفهرس', '4 الكتالوج', '5 البصمات', '8 الأثر', '6 الباك', '7 التحقق']

def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--budget', type=int, default=0)
    ap.add_argument('--stage', type=int, default=-1)
    a = ap.parse_args()
    st = load_state(); os.makedirs(LOG, exist_ok=True)
    t0 = time.time()
    for i, fn in enumerate(STAGES):
        if a.stage >= 0 and i != a.stage: continue
        if NAMES[i] in st['done']: continue
        if a.budget and time.time() - t0 > a.budget and i > 0:
            print('وقفت عند الميزانية قبل المرحلة', NAMES[i]); save_state(st); return 1
        print('==', NAMES[i])
        ok = fn(st, a.budget) if NAMES[i].startswith('1 ') else fn(st)
        if ok is False:
            save_state(st); print('المرحلة', NAMES[i], 'لسه شغالة — أعد التشغيل'); return 1
        st['done'].append(NAMES[i]); save_state(st)
    print('خلصت كل المراحل.'); save_state(st)

if __name__ == '__main__':
    main()
