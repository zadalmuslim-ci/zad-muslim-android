#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""أمر واحد لتحديث المحتوى: من ملفات المصدر لحد البصمات المحدّثة، من غير ولا بصمة تتكتب بالإيد.

المشكلة اللي بيقفلها
--------------------
قبل كده: تغيير ملف محتوى كان يعني (١) بناء الباك بأداة غير موصولة، (٢) تحديث `Integrity.kt` بالإيد،
(٣) تحديث `content_manifest.txt` بالإيد، (٤) تحديث `TREE_MANIFEST.txt`، (٥) جدول `PACK_SHA256.txt`،
(٦) الختم. أي خطوة تنسى ⇒ التطبيق يرفض الباك أو البصمة تكدب. الملف ده بيعمل الستة في تشغيل واحد،
وبيمنع نفسه لو أي خطوة ما عدّتش.

السلسلة:
  1. المصادر:  --entry PATH=FILE  (مدخل جوه الباك)   ·   --asset PATH=FILE  (ملف في الشجرة/الـassets)
  2. بناء باك v2 حتمي من الباك الحالي + التغييرات (zpk_write.py) + round-trip على كل مدخل
  3. ختم v3 (zpk_encrypt.py) + نسخة v2 محفوظة في .packs/v2 (عشان إعادة البناء تفضل ممكنة)
  4. PACK_SHA256.txt من الباكات نفسها (stage_packs.write_pack_table — نفس التنفيذ اللي البوابة بتقراه)
  5. tools/sync_pins.py  ⇒ Integrity.FILES/VOL_FILES + content_manifest.txt + assets_sha256.txt
  6. tools/gen_tree_manifest.py ⇒ TREE_MANIFEST.txt
  7. البوابات: pack_verify.py · gate_pack_hash.py · sync_pins.py --check
  8. جدول قديم/جديد لكل بصمة اتغيّرت

بوابة التغطية (من هنا، مش ملاحظة في تقرير):
  أي ملف نصي جديد بيتقارن بالقديم قبل أي كتابة. لو كلماته أقل من ٩٥٪ من القديم، أو فيه مفاتيح (آيات/مداخل)
  كانت موجودة واختفت، التشغيل بيتوقف. السبب: ٢٠٢٦-١٢-١١ وصل «تحديث» للبغوي فيه ٣٥٫٥٪ من الكلمات و٤٩ آية
  بلا مدخل وعلامة `>` في كل مدخل — الفرق بين نص ونسخة مسطوحة. الموافقة الصريحة `--allow-coverage-loss`
  هي الطريقة الوحيدة لتجاوز البوابة، وبتتكتب في التقرير.

الاستخدام:
  pack_update.py --entry data/tafsir_jalalayn.js=/downloads/new.js [--apply]
  pack_update.py --asset vol/data/tafsir_jalalayn.js=/downloads/new.js --apply
  pack_update.py --pack app/src/main/assets/oi_new6.pack --entry ... --apply
  (بلا --apply: dry-run — يبني في /tmp ويطبع البصمات الجديدة وما بيكتبش في الشجرة)
"""
import argparse, hashlib, io, json, lzma, os, re, shutil, subprocess, sys, tempfile

MIN_WORDS_RATIO = 0.95   # أقل من كده = وقف. الموافقة الصريحة --allow-coverage-loss بس

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.environ.get('ZAD_ROOT') or os.path.dirname(HERE)
ASSETS = os.path.join(ROOT, 'app/src/main/assets')
INTEGRITY = os.path.join(ROOT, 'app/src/main/java/com/zadmuslim/app2/Integrity.kt')
PIN = '96b3e0aa7fe0a2378832533440106476b2b16da9252904899b17f1a2ab199444'

sys.path.insert(0, HERE)
import zpk_write  # noqa: E402


def sha(path):
    return zpk_write.sha256_file(path)


def run(cmd, label):
    r = subprocess.run(cmd, cwd=ROOT, capture_output=True, text=True)
    ok = r.returncode == 0
    print('  [%s] %s' % ('ok' if ok else 'FAIL', label))
    out = (r.stdout or '').strip()
    if out:
        for line in out.split('\n')[-12:]:
            print('      ' + line)
    if not ok and r.stderr.strip():
        for line in r.stderr.strip().split('\n')[-12:]:
            print('      ! ' + line)
    return ok


def pin_snapshot():
    """بصمات Integrity.kt الحالية: {name: (sha, size)} من الخريطتين."""
    text = io.open(INTEGRITY, encoding='utf-8').read()
    out = {}
    for m in re.finditer(r'"([^"]+)" to Pair\("([0-9a-f]{64})", (\d+)L\)', text):
        out[m.group(1)] = (m.group(2), int(m.group(3)))
    return out


def manifest_snapshot():
    p = os.path.join(ASSETS, 'content_manifest.txt')
    out = {}
    for line in io.open(p, encoding='utf-8'):
        line = line.rstrip('\n')
        if line:
            s, path = line.split(' ', 1)
            out[path] = s
    return out


def _lzma_text(raw):
    """نص ملف LZMA-alone (نفس صيغة ملفات vol/data/oi_lz/*.lzma) أو None لو الملف مش كده."""
    if len(raw) < 13 or raw[0] != 0x5D or raw[1:5] != b'\x00\x00\x80\x00':
        return None
    try:
        return lzma.decompress(raw, format=lzma.FORMAT_ALONE).decode('utf-8', 'replace')
    except Exception:
        return None


def matn_stats(s):
    """(حروف المتن، كلمات المتن، المفاتيح) — المتن مجرّد من الهيكل.

    البوابة بتقارن محتوى، مش تمثيل: علامات JSON (`["`, `","`, `"]`) مكانتش بتتحسب كلمات
    فبتضخّم العدّاد، وأي مقارنة «كلمات قبل/بعد» على الملف الخام كانت بتقارن ضوضاء.
    المقياس الأساسي حروف (لا يتأثر بالهيكل)، والكلمات مؤشر.
    """
    keys = None
    parts = []
    obj = None
    m = re.search(r'=\s*([\[{])', s)
    if s.startswith('DB.') and m:
        try:
            obj = json.JSONDecoder().raw_decode(s[m.start(1):])[0]
        except ValueError:
            obj = None
    if isinstance(obj, dict) and obj:
        keys = set(obj)
        parts = [str(v) for v in obj.values()]
    elif isinstance(obj, list):
        for x in obj:
            if isinstance(x, (list, tuple)):
                parts.extend(str(v) for v in x)
            elif isinstance(x, dict):
                if isinstance(x.get('secs'), list):
                    parts.extend(str(v) for v in x['secs'])
                else:
                    parts.extend(str(v) for v in x.values())
            else:
                parts.append(str(x))
    else:
        parts = [s]
    body = ' '.join(parts)
    letters = len(re.sub(r'[^\u0621-\u064Aa-zA-Z]', '', body))
    return letters, len(body.split()), keys


def text_stats(path):
    """(حروف المتن، كلمات المتن، المفاتيح) لملف نصي. None = ثنائي حقيقي — والبوابة مش بتنطبق عليه.

    ملفات `.lzma` بتتفك الأول (LZMA-alone) وبعدين البوابة بتقيس متنها — مش بتتخطاها.
    قبل كده كانت `\x00` في الهيدر (`5d 00 00 80`) بتخلّي الدالة ترجّع None، يعني ٥٥٥ ملف
    (أغلب المكتبة) كانوا بيعدّوا البوابة من غير أي قياس — وده أسوأ من مفيش بوابة لأنه بيطبع PASS."""
    try:
        raw = open(path, 'rb').read()
    except OSError:
        return None
    if b'\x00' in raw[:4096]:
        s = _lzma_text(raw)
        if s is None:
            return None
    else:
        s = raw.decode('utf-8', 'replace')
        # ملفات الـJS القديمة فيها بايتات مش UTF-8 سليمة: نسبة تعويض كبيرة = ثنائي فعلاً
        if s.count('\ufffd') > max(16, len(s) // 200):
            return None
    return matn_stats(s)


def coverage(old_path, new_path):
    """(حروف قديم، حروف جديد، كلمات قديم، كلمات جديد، مفاتيح قديم، مفاتيح جديد، أسباب الرفض).

    القرار على الحروف (لا تتأثر بهيكل الملف)؛ الكلمات مؤشر بيتطبع جانبها."""
    o, n = text_stats(old_path), text_stats(new_path)
    if not o or not n:
        return None
    oc, ow, ok_ = o
    nc, nw, nk = n
    why = []
    if oc and nc < oc * MIN_WORDS_RATIO:
        why.append('chars %d -> %d (%.1f%% of the old file, floor %.0f%%)'
                   % (oc, nc, 100.0 * nc / oc, MIN_WORDS_RATIO * 100))
    if ow and nw < ow * MIN_WORDS_RATIO:
        why.append('words %d -> %d (%.1f%% of the old file, floor %.0f%%)'
                   % (ow, nw, 100.0 * nw / ow, MIN_WORDS_RATIO * 100))
    if ok_ is not None and nk is not None:
        missing = ok_ - nk
        if missing:
            why.append('%d entries gone (e.g. %s)' % (len(missing), ', '.join(sorted(missing)[:6])))
    return (oc, nc, ow, nw, len(ok_) if ok_ is not None else None,
            len(nk) if nk is not None else None, why)


def extract_entry(pack_path, entry, dest):
    """يفك مدخل واحد من الباك لملف مؤقت — عشان بوابة التغطية تقارن الجديد باللي بيتشحن فعلًا."""
    head = open(pack_path, 'rb').read(8)
    ver = int.from_bytes(head[4:8], 'little') if len(head) == 8 else 0
    keys = os.path.join(ASSETS, 'keys.bin')
    z = zpk_write.StrictPack(pack_path,
                             dek=(zpk_write.pack_dek(pack_path, keys, PIN) if ver == 3 else None),
                             pack_id=os.path.basename(pack_path)[:-5])
    try:
        if entry not in z.by_name:
            return False
        with open(dest, 'wb') as out:
            for block in z.iter_entry(entry):
                out.write(block)
        return True
    finally:
        z.close()


def verify_sealed(pack_path, keys_path, pack_id, manifest_path):
    """الباك المختوم يتقرا بالمفتاح الجديد اللي في keys.bin، وكل مدخل يطابق بصمته في المانيفست.

    الختم لوحده مش دليل: zpk_encrypt بيفك اللي كتبه بالـDEK اللي في إيده. الفحص ده بيسأل السؤال اللي
    التطبيق هيسأله بعدين: هل المفتاح اللي هيشحنه keys.bin بيفتح البايتات اللي هيشحنها؟"""
    z = zpk_write.StrictPack(pack_path,
                             dek=zpk_write.pack_dek(pack_path, keys_path, PIN, pack_id=pack_id), pack_id=pack_id)
    try:
        want = dict(zpk_write.read_manifest(manifest_path))
        if len(want) != len(z.files):
            return 'entry count %d != manifest %d' % (len(z.files), len(want))
        for name, _st, _ln, _c in z.files:
            if name not in want:
                return 'entry not in manifest: ' + name
            h = hashlib.sha256()
            for block in z.iter_entry(name):
                h.update(block)
            if h.hexdigest() != want[name]:
                return 'sha256 mismatch after sealing: ' + name
        return None
    finally:
        z.close()


def pack_paths(pack_path):
    """مسارات الباك الحالي (فهرس فقط، بلا فك شرائح) — عشان نعرف الجديد من الموجود."""
    head = open(pack_path, 'rb').read(8)
    ver = int.from_bytes(head[4:8], 'little') if len(head) == 8 else 0
    z = zpk_write.StrictPack(pack_path,
                             dek=(zpk_write.pack_dek(pack_path, os.path.join(ASSETS, 'keys.bin'), PIN)
                                  if ver == 3 else None),
                             pack_id=os.path.basename(pack_path)[:-5])
    try:
        return set(z.by_name)
    finally:
        z.close()


def integrity_pack_list():
    text = io.open(INTEGRITY, encoding='utf-8').read()
    m = re.search(r'CORPUS_PACKS\s*=\s*listOf\(([^)]*)\)', text)
    return re.findall(r'"([^"]+\.pack)"', m.group(1)) if m else []


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--pack', default='', help='الباك اللي بيتحدّث (مسار). مطلوب لو فيه --entry')
    ap.add_argument('--entry', action='append', default=[], metavar='PATH=FILE',
                    help='مدخل جوه الباك: مساره داخل الباك = الملف اللي هيحل محله (أو يتضاف)')
    ap.add_argument('--asset', action='append', default=[], metavar='PATH=FILE',
                    help='ملف في الشجرة تحت assets/: المسار النسبي = الملف الجديد')
    ap.add_argument('--chunk-size', type=int, default=2 << 20)
    ap.add_argument('--preset', type=int, default=6)
    ap.add_argument('--no-seal', action='store_true', help='سيب الباك v2 (للتستات فقط، مش للشحن)')
    ap.add_argument('--apply', action='store_true', help='اكتب في الشجرة. بلا كده dry-run')
    ap.add_argument('--allow-coverage-loss', action='store_true',
                    help='موافقة صريحة على ملف أقل من ٩٥٪ من كلمات القديم أو ناقص مفاتيح (البوابة بتوقّف غيره)')
    a = ap.parse_args()

    if not a.entry and not a.asset:
        raise SystemExit('مفيش تغيير: --entry أو --asset')

    plan = []
    for spec in a.entry:
        if '=' not in spec:
            raise SystemExit('--entry لازم يكون PATH=FILE: ' + spec)
        path, src = spec.split('=', 1)
        if not os.path.isfile(src):
            raise SystemExit('missing source: ' + src)
        plan.append(('entry', path, src))
    for spec in a.asset:
        if '=' not in spec:
            raise SystemExit('--asset لازم يكون PATH=FILE: ' + spec)
        path, src = spec.split('=', 1)
        if not os.path.isfile(src):
            raise SystemExit('missing source: ' + src)
        plan.append(('asset', path.replace('\\', '/'), src))

    print('== plan (%s)' % ('apply' if a.apply else 'dry-run'))
    for kind, path, src in plan:
        print('  %-5s %s  <-  %s (%d B)' % (kind, path, src, os.path.getsize(src)))

    work = tempfile.mkdtemp(prefix='zadupd-')

    # ---------- ٠) بوابة التغطية: قبل أي كتابة، وقبل حتى بناء الباك
    print('== coverage gate (floor %.0f%%)' % (MIN_WORDS_RATIO * 100))
    refusals = []
    skipped_lzma = 0
    skipped_binary = 0
    for kind, path, src in plan:
        old_path = os.path.join(ASSETS, path) if kind == 'asset' else None
        if kind == 'entry':
            # المدخل القديم: من الباك نفسه لو موجود، وإلا فهو مدخل جديد ومفيش مقارنة
            if a.pack and os.path.isfile(a.pack):
                old_path = os.path.join(work, 'old-entry.bin')
                if not extract_entry(os.path.abspath(a.pack), path, old_path):
                    old_path = None
        if old_path is None or not os.path.isfile(old_path):
            print('  %-5s %s: no old file to compare (new entry)' % (kind, path))
            continue
        c = coverage(old_path, src)
        if c is None:
            if src.lower().endswith('.lzma'):
                # ملف .lzma مش بيتقرا ⇒ مفيش قياس ⇒ البوابة بتفشل، مش بتعدّي ساكت
                skipped_lzma += 1
                print('  SKIPPED: lzma %s (فك فشل — البوابة هتفشل)' % path)
                refusals.append((path, ['unreadable .lzma — gate could not measure it']))
            else:
                skipped_binary += 1
                print('  %-5s %s: binary — gate does not apply' % (kind, path))
            continue
        oc, nc, ow, nw, ok_, nk, why = c
        print('  %-5s %s: chars %d -> %d (%.1f%%) · words %d -> %d · entries %s -> %s'
              % (kind, path, oc, nc, 100.0 * nc / max(1, oc), ow, nw, ok_, nk))
        if why:
            refusals.append((path, why))

    if skipped_lzma or skipped_binary:
        print('  SKIPPED: lzma (%d) · binary (%d) — counted, not silent'
              % (skipped_lzma, skipped_binary))

    before_pins = pin_snapshot()
    before_manifest = manifest_snapshot()

    if refusals and not a.allow_coverage_loss:
        print('== REFUSED: المحتوى الجديد أقل من الحد — مفيش أي كتابة')
        for path, why in refusals:
            print('  %s:' % path)
            for w in why:
                print('    - ' + w)
        raise SystemExit('coverage gate: %d file(s) refused (--allow-coverage-loss للموافقة الصريحة)' % len(refusals))
    if refusals:
        print('== coverage gate OVERRIDDEN by --allow-coverage-loss:')
        for path, why in refusals:
            print('  %s: %s' % (path, '; '.join(why)))

    # ---------- ١) الـassets: نسخ مباشر (بيغيّر ملفات الشجرة)
    asset_changes = []
    for kind, path, src in plan:
        if kind != 'asset':
            continue
        dst = os.path.join(ASSETS, path)
        if not os.path.isfile(dst):
            raise SystemExit('asset not in the tree: ' + path)
        old = sha(dst)
        if a.apply:
            tmp = dst + '.tmp'
            shutil.copyfile(src, tmp)
            os.replace(tmp, dst)
        asset_changes.append((path, old, sha(src), os.path.getsize(src)))

    # ---------- ٢) الباك
    pack_changes = []
    pack_path = os.path.abspath(a.pack) if a.pack else ''
    entries = [(p, s) for k, p, s in plan if k == 'entry']
    if entries:
        if not pack_path:
            raise SystemExit('--entry محتاج --pack')
        if not os.path.isfile(pack_path):
            raise SystemExit('no pack: ' + pack_path)
        pack_id = os.path.basename(pack_path)[:-5]
        out_v2 = os.path.join(work, pack_id + '.v2.pack')
        man_out = os.path.join(work, pack_id + '.manifest')
        ov = os.path.join(work, 'override')
        add = os.path.join(work, 'add')
        os.makedirs(ov, exist_ok=True)
        existing = pack_paths(pack_path)
        for path, src in entries:
            base = ov if path in existing else add
            dst = os.path.join(base, path)
            os.makedirs(os.path.dirname(dst), exist_ok=True)
            shutil.copyfile(src, dst)
        cmd = [sys.executable, os.path.join(HERE, 'zpk_write.py'), '--from-pack', pack_path,
               '--out', out_v2, '--manifest-out', man_out,
               '--chunk-size', str(a.chunk_size), '--preset', str(a.preset), '--verify', '--keep-order']
        if os.path.isdir(ov) and os.listdir(ov):
            cmd += ['--override', ov]
        if os.path.isdir(add) and os.listdir(add):
            cmd += ['--add', add]
        print('== build')
        if not run(cmd, 'zpk_write.py (v2 + round-trip)'):
            raise SystemExit('البناء أو الـround-trip فشل — مفيش كتابة في الشجرة')
        old_bytes, old_sha = os.path.getsize(pack_path), sha(pack_path)

        # ---------- ٣) الختم
        final = os.path.join(work, pack_id + '.final.pack')
        if a.no_seal:
            shutil.copyfile(out_v2, final)
            seal_label = 'v2 (no seal)'
        else:
            # keys.bin بيتكتب في نسخة مؤقتة الأول: الـdry-run ممنوع يلمس الشجرة، والختم بيضيف مفتاح جديد
            # (2026-12-11: أول نسخة من الأداة كتبت في keys.bin أثناء dry-run فالباك المشحون بقى ما يفتحش).
            keys_work = os.path.join(work, 'keys.bin')
            shutil.copyfile(os.path.join(ASSETS, 'keys.bin'), keys_work)
            cmd = [sys.executable, os.path.join(HERE, 'zpk_encrypt.py'), '--in', out_v2, '--out', final,
                   '--id', pack_id, '--keys', keys_work, '--pin', PIN, '--verify']
            if not run(cmd, 'zpk_encrypt.py (v3 seal)'):
                raise SystemExit('الختم فشل')
            seal_label = 'v3'
        problem = verify_sealed(final, (os.path.join(work, 'keys.bin') if not a.no_seal else os.path.join(ASSETS, 'keys.bin')),
                                pack_id, man_out)
        if problem:
            raise SystemExit('الباك المختوم مش مقروء بمفتاحه: ' + problem)
        print('  [ok] written pack opens with its key and every entry matches its manifest')
        new_bytes, new_sha = os.path.getsize(final), sha(final)
        pack_changes.append((pack_id + '.pack', old_bytes, old_sha, new_bytes, new_sha, seal_label))
        if a.apply:
            if not a.no_seal:
                shutil.copyfile(keys_work, os.path.join(ASSETS, 'keys.bin'))
            backup = os.path.join(ROOT, '.packs', 'v2', pack_id + '.pack.v2')
            os.makedirs(os.path.dirname(backup), exist_ok=True)
            shutil.copyfile(out_v2, backup)
            shutil.copyfile(man_out, os.path.join(ASSETS, pack_id + '.manifest'))
            shutil.copyfile(final, pack_path)
            print('  [ok] written: %s (%s) · backup: %s' % (pack_path, seal_label, backup))

    # ---------- ٤..٧) البصمات والبوابات (بس لما نكتب فعليًا؛ الـdry-run بيطبع المتوقع)
    if a.apply:
        print('== pins')
        import stage_packs
        stage_packs.write_pack_table()
        print('  [ok] PACK_SHA256.txt')
        if not run([sys.executable, os.path.join(HERE, 'sync_pins.py'), '--write'], 'sync_pins.py --write (Integrity + content_manifest + assets)'):
            raise SystemExit('sync_pins.py فشل')
        if not run([sys.executable, os.path.join(HERE, 'gen_tree_manifest.py')], 'gen_tree_manifest.py (TREE_MANIFEST.txt)'):
            raise SystemExit('gen_tree_manifest.py فشل')

        print('== gates')
        ok = True
        packs_to_verify = [os.path.join(ASSETS, p) for p in integrity_pack_list()]
        if pack_path and pack_path not in packs_to_verify:
            packs_to_verify.append(pack_path)
        for pack in packs_to_verify:
            if os.path.isfile(pack):
                ok = run([sys.executable, os.path.join(HERE, 'pack_verify.py'), pack], 'pack_verify ' + os.path.basename(pack)) and ok
        ok = run([sys.executable, os.path.join(HERE, 'gate_pack_hash.py'), ROOT], 'gate_pack_hash.py') and ok
        ok = run([sys.executable, os.path.join(HERE, 'sync_pins.py'), '--check'], 'sync_pins.py --check') and ok
        if not ok:
            raise SystemExit('بوابة سقطت — الشجرة مش متسقة')

    # ---------- ٨) الجدول
    after_pins = pin_snapshot()
    after_manifest = manifest_snapshot()
    print('== pins: old -> new')
    if pack_changes:
        for name, ob, osh, nb, nsh, label in pack_changes:
            print('  %-22s %12d B  %s' % (name, ob, osh))
            print('  %-22s %12d B  %s  [%s]' % ('', nb, nsh, label))
    for path, old, new, size in asset_changes:
        print('  asset %-46s %s -> %s  (%d B)' % (path, old[:16], new[:16], size))
    changed = 0
    for name, val in sorted(after_pins.items()):
        if before_pins.get(name) != val:
            changed += 1
            print('  Integrity.kt  "%s" to Pair("%s", %dL)' % (name, val[0], val[1]))
    print('  Integrity.kt entries changed: %d' % changed)
    mchanged = [p for p, s in after_manifest.items() if before_manifest.get(p) != s]
    print('  content_manifest.txt lines changed: %d' % len(mchanged))
    for p in mchanged[:10]:
        print('    %s %s' % (after_manifest[p], p))
    print('== %s' % ('done' if a.apply else 'dry-run: مفيش أي كتابة في الشجرة (زوّد --apply)'))
    return 0


if __name__ == '__main__':
    sys.exit(main())
