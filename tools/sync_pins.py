#!/usr/bin/env python3
"""Regenerate every pinned hash from the files themselves. Run after ANY merge.

Pins:
  Integrity.kt          raw assets that get copied to DataStore (sha + size)
  content_manifest.txt  "<sha256> <path>" for every content file: raw tree files (as data/...)
                        plus every entry of every shipped pack. Entries with no file are dropped.

Usage: sync_pins.py [--check] [--drop-pin NAME]...
  --check         exits 1 and prints what is stale, writes nothing.
  --drop-pin NAME allows exactly this pin to disappear, by name. Repeat it per pin; no bulk or wildcard form.
                  Any other pin that would be lost still stops the write.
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
    pat = re.compile(r'    val %s: Map<String, Pair<String, Long>> = mapOf\(\n(?:.*?\n)?    \)\n' % name, re.S)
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


def main():
    args = sys.argv[1:]
    check = '--check' in args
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
    # vol/ is generated and checked the same way as the root assets, and a file under vol/ with no pin is a release
    # failure. It needs no pack reading, so it runs first and --vol-only can use it on a tree without the sealed packs.
    vol = vol_pins()
    cv = current_vol()
    stale = []
    for n in sorted(vol):
        if n not in cv: stale.append('VOL_FILES missing ' + n)
        elif cv[n] != vol[n]: stale.append('VOL_FILES stale ' + n)
    for n in sorted(cv):
        if n not in vol: stale.append('VOL_FILES orphan ' + n)
    if '--vol-only' in args:
        if check:
            print('\n'.join(stale) if stale else 'vol pins in step')
            return 1 if stale else 0
        s = write_block(open(INTEGRITY, encoding='utf-8').read(), 'VOL_FILES', vol)
        _write_pins(INTEGRITY, s, 'VOL_FILES')
        print('VOL_FILES=%d written' % len(vol))
        return 0
    had = hadith_pins()
    ch = parse_map(open(INTEGRITY, encoding='utf-8').read(), 'HADITH_FILES')
    for n in sorted(had):
        if n not in ch: stale.append('HADITH_FILES missing ' + n)
        elif ch[n] != had[n]: stale.append('HADITH_FILES stale ' + n)
    for n in sorted(ch):
        if n not in had: stale.append('HADITH_FILES orphan ' + n)
    integ, content, clashes = build()
    # A name declared absent has no file to hash, so build() cannot see it. Carry its stored pin over instead of
    # dropping it: EXPECTED_MISSING means "absent on purpose", not "delete the fingerprint".
    _ci_all = parse_map(open(INTEGRITY, encoding='utf-8').read(), 'FILES')
    _carried = []
    for n in sorted(current_expected_missing()):
        if n not in integ and n in _ci_all:
            integ[n] = _ci_all[n]
            _carried.append(n)
    # A name declared absent must still be pinned, and must really be absent.
    for n in sorted(current_expected_missing()):
        if n not in integ: stale.append('EXPECTED_MISSING not pinned ' + n)
        if os.path.isfile(os.path.join(ASSETS, n)): stale.append('EXPECTED_MISSING present in assets ' + n)
    # Compare the FILES map with the FILES map. current_integrity() parses the whole file, so using it here made
    # every VOL_FILES pin look like an Integrity orphan (21 false positives on this tree).
    ci = parse_map(open(INTEGRITY, encoding='utf-8').read(), 'FILES')
    # 2026-12-13 (main): `integ` مفاتيحه أسماء **ملفات الشجرة**، و`ci` مفاتيحه أسماء **مداخل الـAPK**.
    # AGP بيفك `*.gz` وقت التعبئة، فـ`X.gz` في الـAPK = `X.gz.gz` على القرص. الطبقة في الاتجاهين.
    for n, (sha, size) in integ.items():
        apk = apk_names.apk_name(n)
        if apk not in ci and n not in ci:
            stale.append('Integrity missing ' + n)
        elif ci.get(apk, ci.get(n)) != (sha, size):
            stale.append('Integrity stale ' + n)
    for n in ci:
        if n not in integ and apk_names.tree_name(n) not in integ:
            stale.append('Integrity orphan ' + n)
    cm = current_manifest()
    for path, sha in content.items():
        if cm.get(path) != sha: stale.append('manifest stale ' + path)
    for path in cm:
        if path not in content: stale.append('manifest orphan ' + path)
    fast = '--check-fast' in sys.argv
    am = current_assets_manifest()
    if fast:
        # Fast loop check: size + mtime, no hashing of the 92 MB of assets. The full --check (sha256 of every
        # asset) is the build gate; this one is for the inner loop and says which mode it ran in.
        aa = {}
        for root, dirs, files in os.walk(ASSETS):
            for f in files:
                full = os.path.join(root, f)
                rel = os.path.relpath(full, ASSETS).replace(os.sep, '/')
                aa[rel] = (am.get(rel, ('', -1))[1], os.path.getsize(full))
        print('CHECK_MODE fast (size only; the build gate uses the full sha256 check)')
    else:
        aa = all_assets()
        print('CHECK_MODE full (sha256 of every asset)')
    for n, (sha, size) in aa.items():
        if am.get(n) != (size, sha): stale.append('assets_sha256 stale ' + n)
    for n in am:
        if n not in aa: stale.append('assets_sha256 orphan ' + n)
    for name, pk in clashes: stale.append('CLASH %s in %s' % (name, pk))
    if check:
        print('\n'.join(stale) if stale else 'pins in step')
        return 1 if stale else 0
    with open(CMANIFEST, 'w', encoding='utf-8') as f:
        for path in sorted(content):
            f.write('%s %s\n' % (content[path], path))
    # The manifest is written first so its own pin is the file that ships.
    integ['content_manifest.txt'] = (sha_file(CMANIFEST), os.path.getsize(CMANIFEST))
    # Both maps are written together so the two can never disagree with the tree or with each other.
    s = open(INTEGRITY, encoding='utf-8').read()
    # 2026-12-13 (main): مفتاح FILES = **اسم مدخل الـAPK**. AGP بيفك `*.gz` وقت التعبئة،
    # فملف `X.gz.gz` على القرص بيشحن `X.gz` — والاسم ده هو اللي التطبيق بيدوّر بيه وقت التشغيل.
    s = write_block(s, 'FILES', {apk_names.apk_name(k): v for k, v in integ.items()})
    s = write_block(s, 'VOL_FILES', vol)
    s = write_block(s, 'HADITH_FILES', had)
    _write_pins(INTEGRITY, s, 'Integrity.kt FILES+VOL_FILES+HADITH_FILES')
    aa = all_assets()
    with open(ASSETS_MAN, 'w', encoding='utf-8') as f:
        f.write('# assets manifest: <path inside assets>\t<bytes>\t<sha256>\n')
        for n in sorted(aa):
            sha, size = aa[n]
            f.write('%s\t%d\t%s\n' % (n, size, sha))
    print('integrity=%d hadith=%d content=%d assets_sha256=%d stale_fixed=%d clashes=%d carried=%d' % (len(integ), len(had), len(content), len(aa), len(stale), len(clashes), len(_carried)))
    if _carried: print('  carried (EXPECTED_MISSING, pinned but not on disk):', ' '.join(_carried))
    for x in stale[:12]: print('  fixed:', x)
    for name, pk in clashes[:10]: print('  CLASH:', name, pk)
    return 0

if __name__ == '__main__':
    _rc = main()
    # 2026-12-11 (الأب): `sync_pins` بيكتب Integrity.FILES من الشجرة، وفيه مسارات بتتكرر
    # (٣٠٩ صف مقابل ٢٠٧ مسار فريد) — والتكرار بيخلي نص البصمات ميتة. `pin_sync` هو اللي
    # بيضمن إن كل مسار مرة واحدة وبصمته من القرص، فبيتشغّل بعد الكتابة مباشرة.
    # 2026-12-12: `--check` كان بيكتب. pin_sync بينده بعد main() من غير شرط، فـ`--check` كان بيصلّح
    # الشجرة ويسيبها متسخة بدل ما يبلّغ. مقيس: `--check` على c0e804f عدّل Integrity.kt (v7_names.tsv
    # 02f472ec/44803 → b8879d48/46205) ورجّع rc=1 في نفس اللحظة. الفحص ما بيكتبش.
    if '--check' not in sys.argv and '--check-fast' not in sys.argv:
        try:
            import pin_sync
            pin_sync.main(['pin_sync', ROOT])
        except BaseException as e:
            print('pin_sync: ' + str(e)[:80])
    sys.exit(_rc)
