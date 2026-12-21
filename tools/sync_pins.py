#!/usr/bin/env python3
"""Regenerate every pinned hash from the files themselves. Run after ANY merge.

Pins:
  Integrity.kt          raw assets that get copied to DataStore (sha + size)
  content_manifest.txt  "<sha256> <path>" for every content file: raw tree files (as data/...)
                        plus every entry of every shipped pack. Entries with no file are dropped.

Usage: sync_pins.py [--check] [--drop-pin NAME]... [--index-work DIR] [--pin-from NAME=PATH]...
  --check         exits 1 and prints what is stale, writes nothing.
  --drop-pin NAME allows exactly this pin to disappear, by name. Repeat it per pin; no bulk or wildcard form.
                  Any other pin that would be lost still stops the write.
  --index-work DIR  build outputs of tools/search_index_build.py (oi_search.idx.gz · docs.tsv).
                    From them this writes tools/oi_search.idx.md5 and app/src/main/assets/oi_search.stamp.
                    Without it the two keep their stored values and are reported UNMEASURED by name.
  --pin-from N=P    an asset generated in the build and not in the tree (zsi_keys.tsv · a re-wrapped
                    keys.bin): pin it from P in the same run, instead of a second script writing the pin.

**The five files are one output.** `generate()` is the only place that produces the content of
Integrity.kt · tools/assets_sha256.txt · app/src/main/assets/content_manifest.txt ·
tools/oi_search.idx.md5 · app/src/main/assets/oi_search.stamp. `--write` writes what it produces,
`--check` compares what it produces with the tree, and gate G711 compares with the same function.
No other script writes any of the five (G711 scans for that and names the file and line).
"""
import apk_names
import hashlib, os, sys, re, struct, lzma

ROOT = os.environ.get('ZAD_ROOT') or os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS = os.path.join(ROOT, 'app/src/main/assets')
INTEGRITY = os.path.join(ROOT, 'app/src/main/java/com/zadmuslim/app2/Integrity.kt')
CMANIFEST = os.path.join(ASSETS, 'content_manifest.txt')
# V16: one source of truth. This file is generated here too, from the same shipped tree, so no second
# hand-kept pin list can drift and make a later audit report imaginary damage.
ASSETS_MAN = os.path.join(ROOT, 'tools/assets_sha256.txt')
NOT_DATA = ('content_manifest.txt',)
# 2026-12-21 (أمر المرجع): ملفات **مولّدة** ممنوع تتحسب بصمة أبدًا، حتى لو موجودة على القرص.
# `screens_snap.json` كاش رسم متولّد: بصمته بصمة كاذبة على ملف مش مضمون إنتاجه في كل بيئة
# (ScreensSnapPinRemovedTest بيفشل لو رجعت، وكان `sync_pins` بيرجّعها كل توليد لأنه بياخد كل ملف على القرص).
NEVER_PINNED = ('screens_snap.json',)
PIN = 'e9dfd9a4368fed0c0c47e00239a9bd767ff94c624d715fbd97ec270e34a05428'
# Pins the caller named for removal in this run. Empty unless --drop-pin was passed: a dropped pin is a decision
# someone writes down by name, never something a merge does quietly.
DROP = set()

def sha_bytes(b): return hashlib.sha256(b).hexdigest()

def sha_file(p):
    h = hashlib.sha256()
    with open(p, 'rb') as f:
        for b in iter(lambda: f.read(1 << 20), b''):
            h.update(b)
    return h.hexdigest()

def unseal(dek, pack_id, n, blob, crc):
    """v3 chunk = nonce(12) || AES-256-GCM(compressed chunk); AAD = "v3|<pack>|<index>|<crc hex>"."""
    from cryptography.hazmat.primitives.ciphers.aead import AESGCM
    aad = ('v3|%s|%d|%08x' % (pack_id, n, crc & 0xffffffff)).encode('ascii')
    return AESGCM(dek).decrypt(blob[:12], blob[12:], aad)


_KEYS = {}


def pack_dek(pack):
    """The pack's DEK, unwrapped from keys.bin with KEK_cert = HKDF-SHA256(signing-cert pin)."""
    if not _KEYS:
        import glob
        from cryptography.hazmat.primitives import hashes
        from cryptography.hazmat.primitives.ciphers.aead import AESGCM
        from cryptography.hazmat.primitives.kdf.hkdf import HKDF
        keys = os.path.join(ASSETS, 'keys.bin')
        kek = HKDF(algorithm=hashes.SHA256(), length=32, salt=b'zad-muslim-kek-v1', info=b'content-dek').derive(PIN.encode())
        for line in open(keys, encoding='ascii').read().split('\n')[1:]:
            q = line.strip().split(' ')
            if len(q) != 3:
                continue
            packed = AESGCM(kek).decrypt(bytes.fromhex(q[1]), bytes.fromhex(q[2]), b'keys.bin')
            _KEYS[q[0]] = bytes(packed[i] ^ packed[32 + i] ^ packed[64 + i] ^ packed[96 + i] for i in range(32))
    return _KEYS[os.path.basename(pack)[:-5]]


def pack_entries(pack):
    with open(pack, 'rb') as f:
        h = f.read(40)
        magic, ver, cs, cc, fc = struct.unpack('<IIIII', h[:20])
        assert magic == 0x314B505A and ver in (2, 3), pack
        dek = pack_dek(pack) if ver == 3 else None
        io, total = struct.unpack('<QQ', h[20:36])
        f.seek(io); idx = f.read()
        b = memoryview(idx); pos = cc * 16; pool = cc * 16 + fc * 32
        ents = {}
        for _ in range(fc):
            po, pl = struct.unpack_from('<II', b, pos)
            st, ln, crc = struct.unpack_from('<QQi', b, pos + 8); pos += 32
            ents[bytes(b[pool + po:pool + po + pl]).decode()] = (st, ln)
        for name, (st, ln) in ents.items():
            ci = st // cs; skip = st - ci * cs; need = skip + ln; tot = 0; parts = []
            while tot < need:
                o, l, _c = struct.unpack_from('<QiI', idx, ci * 16)
                f.seek(o)
                blob = f.read(l)
                if dek is not None:
                    blob = unseal(dek, os.path.basename(pack)[:-5], ci, blob, _c)
                parts.append(lzma.decompress(blob, format=lzma.FORMAT_RAW,
                                             filters=[{"id": lzma.FILTER_LZMA2, "dict_size": cs}]))
                tot += len(parts[-1]); ci += 1
            yield name, sha_bytes(b''.join(parts)[skip:skip + ln])

def _is_hadith(sub, fn):
    """`data/had_*.js` مكانها HADITH_FILES مش FILES.

    2026-12-13: الخريطة `HADITH_FILES` في Integrity.kt كانت فاضية تمامًا و`assets/data/` فيها ٣٢ ملف
    `had_*.js` (١٣٩٬٦٦٨٬٧٤٥ بايت). السبب إن الأداة دي كانت بتحط كل أصل في FILES، فتوليد البصمات
    بيمسح التوجيه اللي التطبيق بيعتمد عليه: `Guard.kt` بيقرا `Integrity.HADITH_FILES[name]` على مسار
    القراءة، والخريطة الفاضية معناها `return State.OK` — تحقق صفر على ٣٢ كتاب حديث. وفي نفس الوقت
    FILES بتخلي `Guard.init` ينسخ ١٣٩ ميجا لـfilesDir ويبصمها عند كل إقلاع، وهو بالظبط اللي
    تعليق الخريطة بيقول إنه اتشال. التوجيه بقى هنا عشان التوليد ما يرجّعش العيب.
    """
    return sub == "data" and fn.startswith("had_") and fn.endswith(".js")


def hadith_pins():
    """مفاتيح HADITH_FILES = `data/had_*.js` ببصمة وحجم من القرص."""
    out = {}
    d = os.path.join(ASSETS, "data")
    if not os.path.isdir(d):
        return out
    for fn in sorted(os.listdir(d)):
        p = os.path.join(d, fn)
        if _is_hadith("data", fn) and os.path.isfile(p):
            out["data/" + fn] = (sha_file(p), os.path.getsize(p))
    return out


def walk():
    """(integrity_name, abs_path) for raw DataStore assets; (content_key, path) for the content list"""
    integ, content = {}, {}
    for dirpath, _dirs, files in os.walk(ASSETS):
        rel = os.path.relpath(dirpath, ASSETS)
        for fn in sorted(files):
            p = os.path.join(dirpath, fn)
            if fn in NEVER_PINNED:
                continue
            if rel == '.':
                # Every file at the assets root is pinned by Integrity, the packs and the manifest included: the
                # manifest is itself an asset the app verifies, and main() writes it before Integrity so the hash
                # it pins is the one that ships.
                integ[fn] = p
                if fn.endswith('.pack') or fn.endswith('.manifest') or fn in NOT_DATA:
                    continue
                content['data/' + fn] = p
            else:
                # Fonts are raw assets too, and a missing mushaf font is invisible: the text renders in a
                # fallback face and every line break moves. Pin them so a dropped font fails the build, not the page.
                # كل أصل في مجلد فرعي بيتعمله pin، مش fonts بس.
                # 2026-12-10: الاستثناء كان لـfonts لوحدها، فـadhan/muezzins.json كان بيتشحن
                # من غير pin — يعني بايتات بتوصل للمستخدم ومفيش حاجة بتتحقق منها. البوابة
                # (gate_pins_complete.py) مسكتها لما اتصلّح قارئها. vol/ ليه VOL_FILES لوحده.
                sub = rel.replace(os.sep, '/')
                if not sub.startswith('vol') and not _is_hadith(sub, fn):
                    integ[sub + '/' + fn] = p
                if fn.endswith('.pack') or fn.endswith('.manifest') or fn in NOT_DATA:
                    continue
                key = os.path.join(rel, fn).replace(os.sep, '/')
                if not key.startswith('data/'):
                    key = 'data/' + key
                content[key] = p
    return integ, content

def build():
    integ_paths, content_paths = walk()
    integ = {n: (sha_file(p), os.path.getsize(p)) for n, p in integ_paths.items()}
    content = {k: sha_file(p) for k, p in content_paths.items()}
    clashes = []
    for pk in sorted(f for f in os.listdir(ASSETS) if f.endswith('.pack')):
        for name, sha in pack_entries(os.path.join(ASSETS, pk)):
            if name in content and content[name] != sha:
                clashes.append((name, pk))
            content[name] = sha
    return integ, content, clashes

def current_integrity():
    cur = open(INTEGRITY, encoding='utf-8').read()
    return {m.group(1): (m.group(2), int(m.group(3)))
            for m in re.finditer(r'"([^"]+)" to Pair\("([0-9a-f]{64})", (\d+)L\)', cur)}

def current_manifest():
    out = {}
    for line in open(CMANIFEST, encoding='utf-8'):
        line = line.rstrip('\n')
        if line:
            sha, path = line.split(' ', 1); out[path] = sha
    return out

def all_assets():
    """Every file under assets/, path relative to assets -> (sha256, size). The single source of asset pins."""
    out = {}
    for root, dirs, files in os.walk(ASSETS):
        files = [f for f in files if f not in NEVER_PINNED]
        for f in files:
            full = os.path.join(root, f)
            rel = os.path.relpath(full, ASSETS).replace(os.sep, '/')
            out[rel] = (sha_file(full), os.path.getsize(full))
    return out

def current_assets_manifest():
    """name -> (size, sha256) from the generated assets list, or {} when it does not exist yet."""
    if not os.path.isfile(ASSETS_MAN): return {}
    out = {}
    for line in open(ASSETS_MAN, encoding='utf-8'):
        if line.startswith('#'): continue
        p = line.rstrip('\n').split('\t')
        if len(p) == 3: out[p[0]] = (int(p[1]), p[2])
    return out


def walk_vol():
    """name relative to assets/vol -> abs path, for every file under it, recursive."""
    base = os.path.join(ASSETS, 'vol')
    out = {}
    for root, dirs, files in os.walk(base):
        for f in files:
            full = os.path.join(root, f)
            out[os.path.relpath(full, base).replace(os.sep, '/')] = full
    return out


def vol_pins():
    """مفاتيح VOL_FILES **بالبادئة `vol/`** — ده الشكل اللي التطبيق بيقرا بيه:
    `Integrity.VOL_FILES.containsKey("vol/" + path)` في Books.kt. النسخة القديمة كانت بتكتب
    الاسم نسبةً لـassets/vol بلا بادئة، فكل تشغيل كان بيحوّل ١٤٩+ مفتاح لشكل ما بيتقراش،
    ويكسر G44 وG47 ويحتاج تصليح يدوي بعد كل تشغيل."""
    return {"vol/" + n: (sha_file(p), os.path.getsize(p)) for n, p in walk_vol().items()}


def parse_map(cur, name):
    m = re.search(r'val %s: Map<String, Pair<String, Long>> = mapOf\(\n(.*?)\n    \)\n' % name, cur, re.S)
    if not m:
        return {}
    return {x.group(1): (x.group(2), int(x.group(3)))
            for x in re.finditer(r'"([^"]+)" to Pair\("([0-9a-f]{64})", (\d+)L\)', m.group(1))}


def current_vol():
    return parse_map(open(INTEGRITY, encoding='utf-8').read(), 'VOL_FILES')


def current_expected_missing():
    cur = open(INTEGRITY, encoding='utf-8').read()
    m = re.search(r'val EXPECTED_MISSING: Set<String> = setOf\((.*?)\n    \)', cur, re.S)
    return set(re.findall(r'"([^"]+)"', m.group(1))) if m else set()


def render_block(name, mapping):
    out = '    val %s: Map<String, Pair<String, Long>> = mapOf(\n' % name
    for n in sorted(mapping):
        sha, size = mapping[n]
        out += '        "%s" to Pair("%s", %dL),\n' % (n, sha, size)
    return out + '    )\n'


def write_block(src, name, mapping):
    """Replace one generated map in place. Everything else in the file (CORPUS_SHA, EXPECTED_MISSING) is kept:
    this script owns the two pin maps, not the whole file."""
    # 2026-12-13: كان لازم سطر واحد على الأقل جوه الخريطة، فخريطة فاضية (`mapOf(\n    )`) مكانتتش
    # بتتلقى والكتابة عليها كانت بتفشل بالـassert. `(?:.*?\n)?` بيسمح بالفاضي عشان HADITH_FILES تتعمّر أول مرة.
    # 2026-12-14 (مسكها سيلفتست --pin-from): النمط القديم `(?:.*?\n)?` كان **بيبلع الخريطة اللي بعدها**
    # لما الخريطة تكون فاضية (`mapOf(\n    )`): المجموعة الاختيارية بتاخد سطر الإقفال نفسه وتكمّل
    # لحد `    )` التالي ⇒ VOL_FILES تختفي من الملف. الصفوف شكلها ثابت، فالنمط بيعدّها بالشكل.
    pat = re.compile(r'    val %s: Map<String, Pair<String, Long>> = mapOf\(\n'
                     r'(?:        "[^"]+" to Pair\([^\n]*\n)*    \)\n' % name)
    assert pat.search(src), 'block %s not found' % name
    return pat.sub(lambda m: render_block(name, mapping), src, count=1)


# 2026-12-14 (قرار main): بصمات ملفات البناء — الملف مش في الشجرة عن قصد، فغيابه مش «فقدان بصمة».
# `zsi_keys.tsv` بيولّده `tools/zsi_openable.py` في كل بناء، وبصمته بتتكتب في البناء بـ
# `tools/zsi_keys_pins.py --repin`. من غير الاستثناء ده، كل `sync_pins --write` بيحاول يشيل البصمة،
# والبناء اللي بعدها بيلاقيها مش موجودة.
BUILD_GENERATED = {'zsi_keys.tsv'}


def _no_loss(old_text, new_text, label):
    """An entry this tool cannot see is not an entry to delete: EXPECTED_MISSING names have no file on purpose.
    Losing a pin silently is how the sealed pack fingerprints disappeared once. Fail instead of shrinking."""
    n_old = len(re.findall(r'"[^"]+" to Pair\(', old_text))
    n_new = len(re.findall(r'"[^"]+" to Pair\(', new_text))
    if n_new < n_old:
        lost = set(re.findall(r'"([^"]+)" to Pair\(', old_text)) - set(re.findall(r'"([^"]+)" to Pair\(', new_text))
        unnamed = sorted(lost - DROP - BUILD_GENERATED)
        if unnamed:
            raise SystemExit('%s would drop %d pin(s) not named by --drop-pin (%s): refusing to write'
                             % (label, len(unnamed), ', '.join(unnamed[:5])))
        print('drop-pin: %s loses %d named pin(s): %s' % (label, len(lost), ', '.join(sorted(lost))))
    return new_text


def _write_pins(path, text, label):
    """Every pin write goes through the no-loss guard: a write that would drop a pin is refused, not applied."""
    _no_loss(open(path, encoding='utf-8').read(), text, label)
    open(path, 'w', encoding='utf-8').write(text)


# ---------------------------------------------------------------- الملفات الخمسة: مولّد واحد

# 2026-12-14 (أمر main): البصمة كانت مكتوبة في خمسة مواضع، وكل موضع بيتصلّح لوحده:
#   app/src/main/java/.../Integrity.kt · tools/assets_sha256.txt · app/src/main/assets/content_manifest.txt
#   · tools/oi_search.idx.md5 · app/src/main/assets/oi_search.stamp
# واتنين من الخمسة (oi_search.stamp وoi_search.idx.md5) مكانش ليهم مولّد أصلًا — بيتكتبوا بالإيد من لوج
# رن CI. والنتيجة اتشافت مرتين في يوم واحد: الفهرس يتغيّر، خمسة مواضع تتغيّر، والمانيفست فيه بصمة
# oi_search.stamp فبصمته هو تتغيّر، فبصمة المانيفست في Integrity.kt تبقى بايتة ⇒ «ملف تالف» عند كل إقلاع.
#
# القاعدة دلوقتي: `generate()` هي الدالة الوحيدة اللي بتطلّع محتوى الخمسة. `--write` بيكتب اللي
# طلع منها، و`--check` بيقارن اللي طلع منها بالشجرة، وبوابة G711 بتقارن بنفس الدالة. يعني اللي
# بيكتب هو اللي بيقيس — مفيش نسخة تانية من القاعدة تتفرّع عنها.
FIVE = (
    'app/src/main/java/com/zadmuslim/app2/Integrity.kt',
    'tools/assets_sha256.txt',
    'app/src/main/assets/content_manifest.txt',
    'tools/oi_search.idx.md5',
    'app/src/main/assets/oi_search.stamp',
)
IDX_LINE = re.compile(r'^([0-9a-f]{32})[ \t]+(\S+)[ \t]*$')
# أصول مولّدة في البناء ومش في الشجرة: بصمتها لازم تفضل موجودة، وتتقاس من مخرج البناء لو معانا.
# غيابها من الشجرة مش سبب لشيل بصمتها — ده بالظبط اللي كان بيخلّي `--write` يرفض على شجرة نضيفة،
# فاللي بيعمل إصلاح سريع يعدّل البصمة بالإيد بدل ما يشغّل المولّد.
BUILD_ASSETS = ('oi_search.idx.gz', 'zsi_keys.tsv')


def _md5_file(p):
    h = hashlib.md5()
    with open(p, 'rb') as f:
        for b in iter(lambda: f.read(1 << 20), b''):
            h.update(b)
    return h.hexdigest()


def _opt(args, name):
    for i, a in enumerate(args):
        if a == name and i + 1 < len(args):
            return args[i + 1]
    return None


def _pins_from(args):
    out = {}
    for i, a in enumerate(args):
        if a == '--pin-from' and i + 1 < len(args):
            spec = args[i + 1]
            if '=' not in spec:
                raise SystemExit('--pin-from محتاج NAME=PATH (اسم الأصل في الشجرة = الملف اللي اتولّد)')
            n, p = spec.split('=', 1)
            out[n.strip()] = p
    return out


def _set_tree(root):
    """كل المسارات في الملف ده مربوطة بالشجرة اللي فوق. `generate()` بيوجّهها مرة واحدة،
    فمفيش دالة بتقرا شجرة وتكتب في شجرة تانية."""
    global ROOT, ASSETS, INTEGRITY, CMANIFEST, ASSETS_MAN
    ROOT = os.path.abspath(root)
    ASSETS = os.path.join(ROOT, 'app/src/main/assets')
    INTEGRITY = os.path.join(ROOT, 'app/src/main/java/com/zadmuslim/app2/Integrity.kt')
    CMANIFEST = os.path.join(ASSETS, 'content_manifest.txt')
    ASSETS_MAN = os.path.join(ROOT, 'tools/assets_sha256.txt')


def generate(root=None, index_work=None, pins_from=None):
    """محتوى الملفات الخمسة من القرص ومن مخرجات البناء — بلا كتابة.

    index_work: مجلد مخرجات `tools/search_index_build.py` (فيه `oi_search.idx.gz` و`docs.tsv`).
                لو مش موجود، البصمات اللي محتاجة الفهرس بتتقرا من المخزن القائم وتتسجّل UNMEASURED.
    pins_from : {اسم الأصل: مساره} لأصل مولّد في البناء ومش في الشجرة (زي `zsi_keys.tsv`).

    بيرجّع dict:
      files     {مسار نسبي: نص} — الملفات الخمسة كما المفروض تكون
      measured  {اسم: True/False} — True اتقاست من بايتات، False اتقرت من مخزن تاني
      notes     سطور بالاسم لأي بصمة مش مقاسة (UNMEASURED)، مش PASS
      counts    أعداد للطبع
    """
    _set_tree(root or ROOT)
    pins_from = {k: os.path.abspath(v) for k, v in (pins_from or {}).items()}
    work = os.path.abspath(index_work) if index_work else None
    notes, measured = [], {}

    # ---- ١. الفهرس المشحون: gz + بصمات md5 في tools/oi_search.idx.md5
    idx_path = os.path.join(ROOT, 'tools/oi_search.idx.md5')
    idx_old = open(idx_path, encoding='utf-8').read() if os.path.isfile(idx_path) else None
    gz = None
    for cand in ([os.path.join(work, 'oi_search.idx.gz')] if work else []) + \
                [os.path.join(ASSETS, 'oi_search.idx.gz')]:
        if os.path.isfile(cand):
            gz = cand
            break
    idx_new = idx_old
    if idx_old is not None and work:
        lines = []
        for line in idx_old.split('\n'):
            m = IDX_LINE.match(line)
            if not m:
                lines.append(line)
                continue
            name = m.group(2)
            src = os.path.join(work, name)
            if os.path.isfile(src):
                lines.append('%s  %s' % (_md5_file(src), name))
                measured['oi_search.idx.md5:' + name] = True
            else:
                lines.append(line)
                measured['oi_search.idx.md5:' + name] = False
                notes.append('UNMEASURED oi_search.idx.md5 %s — مش في مخرجات البناء (%s)' % (name, work))
        idx_new = '\n'.join(lines)
    elif idx_old is not None:
        notes.append('UNMEASURED oi_search.idx.md5 — مفيش --index-work؛ القيم دي مقاسة على المخزن '
                     'القائم، ومفيش دليل من البناء في الرن ده')

    # ---- ٢. oi_search.stamp = md5(الفهرس المشحون). من البايتات لو معانا، وإلا من سطر gz (نفس العقد)
    stamp_path = os.path.join(ASSETS, 'oi_search.stamp')
    stamp_old = open(stamp_path, encoding='utf-8').read() if os.path.isfile(stamp_path) else ''
    if gz:
        gz_md5 = _md5_file(gz)
        measured['oi_search.stamp'] = True
    else:
        m = re.search(r'(?m)^([0-9a-f]{32})[ \t]+oi_search\.idx\.gz[ \t]*$', idx_new or '')
        if m:
            gz_md5 = m.group(1)
            measured['oi_search.stamp'] = False
            notes.append('UNMEASURED oi_search.stamp — مفيش بايتات الفهرس في الشجرة؛ اتطابق مع سطر '
                         'oi_search.idx.gz في tools/oi_search.idx.md5')
        else:
            gz_md5 = stamp_old.strip() or None
            measured['oi_search.stamp'] = False
            notes.append('UNMEASURED oi_search.stamp — لا فهرس ولا سطر gz في oi_search.idx.md5')
    stamp_new = (gz_md5 + '\n') if gz_md5 else stamp_old

    # ---- ٣. الخرائط من القرص
    vol = vol_pins()
    had = hadith_pins()
    integ, content, clashes = build()
    src_now = open(INTEGRITY, encoding='utf-8').read()
    ci_now = parse_map(src_now, 'FILES')
    carried = []
    # أصل مولّد في البناء: بصمته من مخرجه لو معانا (اللي بيتشحن فعلًا)، وإلا بتتنقل زي EXPECTED_MISSING.
    gen_paths = dict(pins_from)
    if gz:
        gen_paths['oi_search.idx.gz'] = gz
    for name, p in sorted(gen_paths.items()):
        integ[name] = (sha_file(p), os.path.getsize(p))
        measured['Integrity.kt:' + name] = True
    for name in BUILD_ASSETS:
        if name in integ:
            continue
        if name in ci_now:
            integ[name] = ci_now[name]
            carried.append(name)
            measured.setdefault('Integrity.kt:' + name, False)
            notes.append('UNMEASURED Integrity.kt %s — مش في الشجرة ولا في مخرجات البناء؛ البصمة القائمة '
                         'اتنقلت زي ما هي (مش بصمة مقاسة)' % name)
    for n in sorted(current_expected_missing()):
        if n not in integ and n in ci_now:
            integ[n] = ci_now[n]
            carried.append(n)

    # ---- ٤. الختم الجديد يدخل الخريطة والمانيفست قبل أي بصمة بتتحسب منه.
    # 2026-12-14 (مقاس): لو اتكتب بعد المانيفست، سطر `data/oi_search.stamp` في المانيفست يفضل على
    # بصمة الختم القديم، فبصمة المانيفست وبصمتها في Integrity.kt تطلع من بايتات مش هي اللي بتتشحن.
    if stamp_new:
        sb = stamp_new.encode('utf-8')
        integ['oi_search.stamp'] = (hashlib.sha256(sb).hexdigest(), len(sb))
        content['data/oi_search.stamp'] = integ['oi_search.stamp'][0]
    # أصل اتثبت من مخرج بناء (--pin-from): المانيفست بيتبع نفس البايتات، زي ما التطبيق بيتحقق.
    for name in sorted(pins_from):
        if 'data/' + name in content:
            content['data/' + name] = integ[name][0]

    # ---- ٥. المانيفست الأول: بصمته هي اللي بتتثبت في Integrity
    manifest_text = ''.join('%s %s\n' % (content[path], path) for path in sorted(content))
    mb = manifest_text.encode('utf-8')
    integ['content_manifest.txt'] = (hashlib.sha256(mb).hexdigest(), len(mb))

    # ---- ٦. Integrity.kt: الخرائط التلاتة بس؛ CORPUS_SHA وEXPECTED_MISSING وكل حاجة تانية زي ما هي
    src = write_block(src_now, 'FILES', {apk_names.apk_name(k): v for k, v in integ.items()})
    src = write_block(src, 'VOL_FILES', vol)
    src = write_block(src, 'HADITH_FILES', had)

    # ---- ٧. assets_sha256: كل ملف تحت assets/ (بما فيهم الخمسة نفسهم)
    aa = all_assets()
    # الأصل المولّد في البناء مش على القرص، لكن بصمته في assets_sha256 موجودة وبتشحن. سقوطها من
    # القائمة كان بيزحزح كل سطر بعدها (مقاس على bd9cf87: oi_search.idx.gz سطر 97، والقائمة اتزحزحت ١).
    for name in list(gen_paths) + [n for n in BUILD_ASSETS if n in integ]:
        if name not in aa and name in integ:
            aa[name] = (integ[name][0], integ[name][1])
    for name in ('content_manifest.txt', 'oi_search.stamp'):
        if name in integ:
            aa[name] = (integ[name][0], integ[name][1])
    ast = '# assets manifest: <path inside assets>\t<bytes>\t<sha256>\n'
    ast += ''.join('%s\t%d\t%s\n' % (n, aa[n][1], aa[n][0]) for n in sorted(aa))

    files = {
        'app/src/main/java/com/zadmuslim/app2/Integrity.kt': src,
        'tools/assets_sha256.txt': ast,
        'app/src/main/assets/content_manifest.txt': manifest_text,
        'tools/oi_search.idx.md5': idx_new,
        'app/src/main/assets/oi_search.stamp': stamp_new,
    }
    counts = {'integrity': len(integ), 'hadith': len(had), 'content': len(content),
              'assets_sha256': len(aa), 'carried': len(carried), 'clashes': len(clashes)}
    return {'files': files, 'measured': measured, 'notes': notes, 'counts': counts,
            'carried': carried, 'clashes': clashes, 'root': ROOT,
            'overrides': sorted(pins_from)}


def _name_of(line):
    """اسم المدخل اللي السطر بيثبّته — عشان الرسالة تقول الملف اللي اختلف، مش بس رقم سطر."""
    m = re.search(r'"([^"]+)" to Pair\(', line)
    if m:
        return m.group(1)
    m = IDX_LINE.match(line)
    if m:
        return m.group(2)
    parts = line.split()
    if len(parts) >= 2 and re.fullmatch(r'[0-9a-f]{64}', parts[0]):
        return parts[-1]
    return line.strip()[:40] or '<فاضي>'


def compare(root, gen):
    """كل فرق بين الشجرة واللي المولّد بيطلعه، بسطر: الملف:السطر · المدخل · الشجرة · المولّد."""
    problems = []
    for rel in FIVE:
        want = gen['files'].get(rel)
        if want is None:
            continue
        full = os.path.join(root, rel)
        if not os.path.isfile(full):
            problems.append('STALE %s — المولّد بيطلعه والملف مش في الشجرة' % rel)
            continue
        have = open(full, encoding='utf-8').read()
        if have == want:
            continue
        hl, wl = have.split('\n'), want.split('\n')
        shown = 0
        for i in range(max(len(hl), len(wl))):
            h = hl[i] if i < len(hl) else '<مفيش سطر>'
            w = wl[i] if i < len(wl) else '<مفيش سطر>'
            if h == w:
                continue
            shown += 1
            problems.append('STALE %s:%d [%s] الشجرة=%s · المولّد=%s'
                            % (rel, i + 1, _name_of(h if h != '<مفيش سطر>' else w), h[:200], w[:200]))
            if shown >= 40:
                problems.append('STALE %s — فيه فروق تانية بعد ٤٠ سطر' % rel)
                break
    return problems


def _selftest_tree(tmp):
    """شجرة صغيرة كفاية: أصلين + vol + الخمسة + الخرائط التلاتة."""
    A = os.path.join(tmp, 'app/src/main/assets')
    os.makedirs(os.path.join(A, 'vol/data'))
    os.makedirs(os.path.join(tmp, 'app/src/main/java/com/zadmuslim/app2'))
    os.makedirs(os.path.join(tmp, 'tools'))
    open(os.path.join(A, 'keys.bin'), 'wb').write(b'MAIN-KEYS')
    open(os.path.join(A, 'a.js'), 'wb').write(b'A')
    open(os.path.join(A, 'vol/data/v.js'), 'wb').write(b'V')
    open(os.path.join(A, 'oi_search.stamp'), 'w', encoding='utf-8').write('0' * 32 + '\n')
    open(os.path.join(A, 'content_manifest.txt'), 'w', encoding='utf-8').write('')
    open(os.path.join(tmp, 'tools/oi_search.idx.md5'), 'w', encoding='utf-8').write('0' * 32 + '  oi_search.idx.gz\n')
    open(os.path.join(tmp, 'tools/assets_sha256.txt'), 'w', encoding='utf-8').write('# empty\n')
    open(os.path.join(tmp, 'app/src/main/java/com/zadmuslim/app2/Integrity.kt'), 'w', encoding='utf-8').write(
        'package x\n\nobject Integrity {\n'
        '    val FILES: Map<String, Pair<String, Long>> = mapOf(\n    )\n'
        '    val VOL_FILES: Map<String, Pair<String, Long>> = mapOf(\n    )\n'
        '    val HADITH_FILES: Map<String, Pair<String, Long>> = mapOf(\n    )\n'
        '    val EXPECTED_MISSING: Set<String> = emptySet()\n}\n')
    return tmp


def selftest():
    """كاناري `--pin-from`: بصمة أصل مولّد في البناء لازم تتحط في الملف، مش قيمة القرص.

    2026-12-14 (رن 49266360098): الـoverride كان بيتقرا ويتطبع، وpost-pass بيقرا القرص فيمسحه،
    والأداة تقول PASS. الحالتين اللي بيتقاسوا هنا: (١) البصمة الجديدة في الملف، (٢) لو الملف
    اختلف عن مخرَج المولّد، الفحص بيقول FAIL بالاسم — يعني مستحيل يطلع PASS بقيمة قديمة.
    """
    import shutil
    import tempfile
    cases = []
    env = dict(os.environ)
    os.environ['ZAD_SEAL_RECORD'] = '1'
    try:
        d = _selftest_tree(tempfile.mkdtemp(prefix='pinsft-'))
        ov = os.path.join(d, 'debug-keys.bin')
        open(ov, 'wb').write(b'DEBUG-KEYS')          # ١٠ بايت، مش زي اللي في الشجرة
        want = hashlib.sha256(open(ov, 'rb').read()).hexdigest()
        rc = _run(['sync_pins.py', '--write', d, '--pin-from', 'keys.bin=' + ov])
        text = open(os.path.join(d, 'app/src/main/java/com/zadmuslim/app2/Integrity.kt'), encoding='utf-8').read()
        cases.append(('override_value_lands', rc == 0 and want in text,
                      'rc=%d · البصمة في الملف: %s' % (rc, 'الـoverride' if want in text else 'قيمة القرص')))

        # (٢) الملف اتغيّر بعد الكتابة ⇒ الفحص لازم يمسكه بالاسم (ده اللي بيمنع PASS بقيمة قديمة)
        disk = hashlib.sha256(open(os.path.join(d, 'app/src/main/assets/keys.bin'), 'rb').read()).hexdigest()
        clob = text.replace(want, disk)
        open(os.path.join(d, 'app/src/main/java/com/zadmuslim/app2/Integrity.kt'), 'w', encoding='utf-8').write(clob)
        left = compare(d, generate(d, None, {'keys.bin': ov}))
        cases.append(('clobbered_pin_is_caught', any('keys.bin' in x for x in left),
                      'فروق=%d · أولها: %s' % (len(left), (left[0][:70] if left else 'مفيش'))))

        # (٣) بلا override: البصمة من القرص، والتحقق يعدّي
        d2 = _selftest_tree(tempfile.mkdtemp(prefix='pinsft-'))
        rc2 = _run(['sync_pins.py', '--write', d2])
        text2 = open(os.path.join(d2, 'app/src/main/java/com/zadmuslim/app2/Integrity.kt'), encoding='utf-8').read()
        want2 = hashlib.sha256(b'MAIN-KEYS').hexdigest()
        cases.append(('no_override_uses_disk', rc2 == 0 and want2 in text2, 'rc=%d' % rc2))
        shutil.rmtree(d, ignore_errors=True)
        shutil.rmtree(d2, ignore_errors=True)
    finally:
        os.environ.clear()
        os.environ.update(env)
    bad = 0
    for name, ok, note in cases:
        print('SELFTEST %-28s %s %s' % (name, 'PASS' if ok else 'FAIL', note))
        bad += 0 if ok else 1
    print('SELFTEST %d/%d' % (len(cases) - bad, len(cases)))
    return 1 if bad else 0


def _run(argv):
    old = sys.argv
    sys.argv = argv
    try:
        return main()
    finally:
        sys.argv = old


def main():
    args = sys.argv[1:]
    if '--selftest' in args:
        return selftest()
    check = '--check' in args
    root = _opt(args, '--tree') or next((a for a in args if not a.startswith('-') and os.path.isdir(a)), ROOT)
    index_work = _opt(args, '--index-work')
    pins_from = _pins_from(args)
    # 2026-12-14 (أمر main): `--write` لوحده بيكتب Integrity.kt و**مابيحدّثش** سجل الملفات المولّدة
    # (tools/gate/generated_files.tsv)، فـG233 يقول HAND_EDITED — وهي عيلة «اتغيّر بعد الختم» كلها.
    # الخطوة الواحدة اللي بتختم وتولّد وتسجّل هي tools/seal_and_record.py؛ والكتابة اليدوية بترفض.
    if not check and '--vol-only' not in args and not os.environ.get('ZAD_SEAL_RECORD'):
        raise SystemExit(
            'sync_pins --write ممنوع لوحده: بيكتب البصمات ومابيسجّلش الملفات المولّدة، فـG233 هيفشل.\n'
            '  شغّل: python3 tools/seal_and_record.py .\n'
            '  (وبيسجّل tools/gate/generated_files.tsv في نفس الخطوة)')
    global DROP
    DROP = {args[i + 1] for i, a in enumerate(args) if a == '--drop-pin' and i + 1 < len(args)}
    if '--drop-pin' in args and not DROP:
        raise SystemExit('--drop-pin needs a pin name')
    _set_tree(root)

    # vol/ بيتولّد ويتقاس زي أصول الجذر، وبلا قراءة باكات — عشان --vol-only يشتغل على شجرة بلا باكات.
    if '--vol-only' in args:
        vol = vol_pins()
        cv = current_vol()
        stale = ['VOL_FILES missing ' + n for n in sorted(vol) if n not in cv]
        stale += ['VOL_FILES stale ' + n for n in sorted(vol) if n in cv and cv[n] != vol[n]]
        stale += ['VOL_FILES orphan ' + n for n in sorted(cv) if n not in vol]
        if check:
            print('\n'.join(stale) if stale else 'vol pins in step')
            return 1 if stale else 0
        _write_pins(INTEGRITY, write_block(open(INTEGRITY, encoding='utf-8').read(), 'VOL_FILES', vol),
                    'VOL_FILES')
        print('VOL_FILES=%d written' % len(vol))
        return 0

    gen = generate(root, index_work, pins_from)
    for note in gen['notes']:
        print(note)

    if check:
        problems = compare(root, gen)
        c = gen['counts']
        print('CHECKED five=5 · integrity=%d · hadith=%d · content=%d · assets_sha256=%d'
              % (c['integrity'], c['hadith'], c['content'], c['assets_sha256']))
        for x in problems:
            print(x)
        if gen['clashes']:
            for name, pk in gen['clashes'][:10]:
                print('CLASH %s in %s' % (name, pk))
        print('pins in step' if not problems else 'pins OUT OF STEP (%d)' % len(problems))
        return 0 if not problems else 1

    # الكتابة: كل المحتوى اتولّد في الذاكرة الأول، وبعدين يتكتب. مفيش كتابة جزئية:
    # 2026-12-14 (مقاس على bd9cf87): النسخة القديمة كانت بتكتب content_manifest.txt وبعدين
    # ترفض على Integrity.kt، فتسيب الشجرة نصها متولّد ونصها قديم — ودي نفس السلسلة اللي بنقفلها.
    written = []
    for rel in FIVE:
        text = gen['files'].get(rel)
        if text is None:
            continue
        full = os.path.join(root, rel)
        old = open(full, encoding='utf-8').read() if os.path.isfile(full) else ''
        if old == text:
            continue
        _write_pins(full, text, rel)
        written.append(rel)
    c = gen['counts']
    print('integrity=%d hadith=%d content=%d assets_sha256=%d clashes=%d carried=%d written=%d'
          % (c['integrity'], c['hadith'], c['content'], c['assets_sha256'], c['clashes'],
             c['carried'], len(written)))
    for rel in written:
        print('  wrote: ' + rel)
    if gen['carried']:
        print('  carried (بصمة مش مقاسة من بايتات، مش من الشجرة):', ' '.join(gen['carried']))
    for name, pk in gen['clashes'][:10]:
        print('  CLASH:', name, pk)

    # 2026-12-14 (رن 49266360098): post-pass `pin_sync` بيقرا كل بصمة من القرص، فبيمسح بصمة
    # أصل مولّد في البناء (`--pin-from`) ويكتب قيمة القرص، والأداة تقول PASS. الـoverride بيتخطّى
    # بالاسم، وبعد كل الكتابة فيه تحقق: الشجرة لازم تكون **حرفيًا** اللي المولّد طلعه.
    try:
        import pin_sync
        _argv = ['pin_sync', root]
        for n in gen.get('overrides', []):
            _argv += ['--skip', n]
        pin_sync.main(_argv)
    except BaseException as e:
        print('pin_sync: ' + str(e)[:120])

    left = compare(root, generate(root, index_work, pins_from))
    if left:
        print('FAIL — الشجرة بعد الكتابة مش زي مخرَج المولّد (%d فرق):' % len(left))
        for x in left[:8]:
            print('  ' + x)
        return 1
    print('VERIFIED — الشجرة = مخرَج المولّد، بالاسم والقيمة')
    return 0


if __name__ == '__main__':
    _rc = main()
    # 2026-12-11 (الأب): `sync_pins` بيكتب Integrity.FILES من الشجرة، وفيه مسارات بتتكرر
    # (٣٠٩ صف مقابل ٢٠٧ مسار فريد) — والتكرار بيخلي نص البصمات ميتة. `pin_sync` هو اللي
    # بيضمن إن كل مسار مرة واحدة وبصمته من القرص، فبيتشغّل بعد الكتابة مباشرة.
    # 2026-12-12: `--check` كان بيكتب. pin_sync بينده بعد main() من غير شرط، فـ`--check` كان
    # بيصلّح الشجرة ويسيبها متسخة بدل ما يبلّغ. مقيس: `--check` على c0e804f عدّل Integrity.kt
    # (v7_names.tsv 02f472ec/44803 → b8879d48/46205) ورجّع rc=1 في نفس اللحظة. الفحص ما بيكتبش.
    sys.exit(_rc)
