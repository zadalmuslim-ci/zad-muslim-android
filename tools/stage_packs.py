#!/usr/bin/env python3
"""Seal the shipped content packs for packaging: v2 (plaintext, what the tree carries) -> v3 + keys.bin.

Why this is a step and not a script somebody remembers to run:
  - the tree carries v2 packs because the JVM tests have no keystore and read them directly;
  - the APK must carry v3 packs plus keys.bin, because KeyRing only opens sealed packs and Guard.pack_encrypted
    fails a build whose packs are plaintext;
  - Integrity.FILES pins the bytes that actually ship, so the pins must be regenerated in the same step.
  Skipping it ships an APK that opens on "المحتوى غير جاهز — هذه النسخة غير موقّعة بالمفتاح الصحيح".

Usage:
  stage_packs.py            seal the packs in place (keeps v2 copies under --backup) and re-pin
  stage_packs.py --check    exit 1 unless every shipped pack is v3 and keys.bin opens all of them
  stage_packs.py --revert   restore the v2 packs and re-pin (the tree state the tests need)
"""
import argparse, hashlib, io, os, re, shutil, struct, subprocess, sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS = os.path.join(ROOT, "app/src/main/assets")
TOOLS = os.path.join(ROOT, "tools")
PACKS = ("fatawa_plain", "oi_new6")
PIN = "96b3e0aa7fe0a2378832533440106476b2b16da9252904899b17f1a2ab199444"
# مسارات الباك مش من جهاز واحد: كل مسار بيتقرأ من البيئة ويرجع لمساره جوه المشروع،
# فالسكربت بيشتغل على أى ماكينة ومن غير /downloads. مقيس 2026-12-10: الـCI وقع على
# PermissionError: /downloads لأن المسار كان مكتوب بالإيد.
BACKUP = os.environ.get("ZAD_PACK_BACKUP") or os.path.join(ROOT, ".packs", "v2")
def _find_corpus():
    env = os.environ.get("ZAD_CORPUS")
    if env:
        return env
    up = ROOT
    for _ in range(3):
        cand = os.path.join(up, "zad_corpus.pack")
        if os.path.isfile(cand):
            return cand
        up = os.path.dirname(up)
    return os.path.join(os.path.dirname(ROOT), "zad_corpus.pack")


CORPUS = _find_corpus()
MAGIC = 0x314B505A


def version(path):
    with open(path, "rb") as f:
        h = f.read(20)
    if len(h) < 20:
        return None
    magic, ver = struct.unpack("<II", h[:8])
    return ver if magic == MAGIC else None


def sha(path):
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for b in iter(lambda: f.read(1 << 20), b""):
            h.update(b)
    return h.hexdigest()


def fingerprint():
    """sha256 over, for each shipped pack in CORPUS_PACKS order: name, a NUL byte, its sha256 as lowercase hex.
    The size is the sum of the shipped packs. Same recipe as Integrity.CORPUS_SHA/CORPUS_BYTES."""
    h = hashlib.sha256()
    total = 0
    for name in sorted(pid + ".pack" for pid in PACKS):
        f = os.path.join(ASSETS, name)
        h.update(name.encode("ascii"))
        h.update(b"\x00")
        h.update(sha(f).encode("ascii"))
        total += os.path.getsize(f)
    return h.hexdigest(), total


def write_fingerprint():
    """Keep CORPUS_SHA/CORPUS_BYTES in step with the bytes in the tree. Sealing changes both, so a build that pins
    them would otherwise compare against the previous container and fail PackPinsTest (measured 2026-12-10)."""
    fp, size = fingerprint()
    integ = os.path.join(ROOT, "app/src/main/java/com/zadmuslim/app2/Integrity.kt")
    text = io.open(integ, encoding="utf-8").read()
    new = re.sub(r'const val CORPUS_SHA = "[0-9a-f]{64}"', 'const val CORPUS_SHA = "%s"' % fp, text)
    new = re.sub(r"const val CORPUS_BYTES = [0-9]+L", "const val CORPUS_BYTES = %dL" % size, new)
    if new != text:
        io.open(integ, "w", encoding="utf-8").write(new)
        print("Integrity.kt: CORPUS_SHA=%s CORPUS_BYTES=%d" % (fp, size))
    else:
        print("Integrity.kt: corpus fingerprint already in step (%s, %d)" % (fp, size))

def write_pack_table():
    """يكتب tools/PACK_SHA256.txt من الباكات اللي في الشجرة الآن — v2 أو v3.

    السبب: الباك المختوم بصمته تتغيّر كل ختم (DEK عشوائي)، فجدول مكتوب بالإيد بيتقادم في أول ختم.
    الجدول هنا بيتولّد في نفس الخطوة اللي بتغيّر البايتات، فبوابة gate_pack_hash.py ما بتقارنش أبدًا
    حالة بحالة تانية. مقيس 2026-12-10: oi_new6 v2 2,628,773 → v3 2,628,829 (+56 بايت) ببصمة مختلفة.
    """
    import datetime
    rows = []
    corpus = CORPUS
    if os.path.isfile(corpus):
        rows.append((os.path.basename(corpus), os.path.getsize(corpus), sha(corpus)))
    else:
        print("WARN: zad_corpus.pack not found at " + corpus)
    for pid in sorted(PACKS):
        f = os.path.join(ASSETS, pid + ".pack")
        if not os.path.isfile(f):
            print("WARN: pack missing: " + f)
            continue
        rows.append((pid + ".pack", os.path.getsize(f), sha(f)))
    head = ("# كل حزمة: الاسم<TAB>البايت<TAB>sha256 — مقيسة من الملف نفسه (%s) — مكتوبة آليًا بـstage_packs.py\n"
            "# المجموعة = zad_corpus.pack + Integrity.CORPUS_PACKS. متكتبش السطور دي بالإيد.\n"
            "# الباك المختوم (v3) بصمته تتغيّر كل ختم، فالجدول بيتولّد تاني في نفس خطوة الختم.\n"
            % datetime.datetime.now().strftime("%Y-%m-%d %H:%M"))
    io.open(os.path.join(TOOLS, "PACK_SHA256.txt"), "w", encoding="utf-8").write(
        head + "".join("%s\t%d\t%s\n" % r for r in rows))
    print("PACK_SHA256.txt: %d rows" % len(rows))



def repin():
    r = subprocess.run([sys.executable, os.path.join(TOOLS, "sync_pins.py")], capture_output=True, text=True)
    sys.stdout.write(r.stdout[-400:] + r.stderr[-400:])
    if r.returncode != 0:
        raise SystemExit("sync_pins.py failed")


def seal():
    os.makedirs(BACKUP, exist_ok=True)
    keys = os.path.join(ASSETS, "keys.bin")
    for pid in PACKS:
        pack = os.path.join(ASSETS, pid + ".pack")
        v2 = os.path.join(BACKUP, pid + ".pack.v2")
        if version(pack) == 2:
            if not os.path.exists(v2):
                shutil.copyfile(pack, v2)
            src = v2
        elif version(pack) == 3:
            if not os.path.exists(v2):
                raise SystemExit("%s is v3 and no v2 copy exists under %s: cannot re-seal reproducibly" % (pack, BACKUP))
            src = v2
        else:
            raise SystemExit("not a ZPK container: " + pack)
        r = subprocess.run([sys.executable, os.path.join(TOOLS, "zpk_encrypt.py"),
                            "--in", src, "--out", pack, "--id", pid,
                            "--keys", keys, "--pin", PIN, "--verify"], capture_output=True, text=True)
        sys.stdout.write(r.stdout)
        if r.returncode != 0:
            sys.stdout.write(r.stderr)
            raise SystemExit("zpk_encrypt failed for " + pid)
    write_fingerprint()
    write_pack_table()
    repin()


def revert():
    for pid in PACKS:
        v2 = os.path.join(BACKUP, pid + ".pack.v2")
        if not os.path.exists(v2):
            raise SystemExit("no v2 copy to restore for " + pid)
        shutil.copyfile(v2, os.path.join(ASSETS, pid + ".pack"))
        print("restored v2: %s %d B" % (pid, os.path.getsize(os.path.join(ASSETS, pid + ".pack"))))
    keys = os.path.join(ASSETS, "keys.bin")
    if os.path.exists(keys):
        os.remove(keys)
        print("removed keys.bin (a packaging artifact, never carried in the tree)")
    # sync_pins.py refuses any write that would drop a pin, and that is right: a pin disappearing must be an explicit
    # decision. Dropping the keyring pin is that decision, so it is made here, by name, before re-pinning.
    integ = os.path.join(ROOT, "app/src/main/java/com/zadmuslim/app2/Integrity.kt")
    text = io.open(integ, encoding="utf-8").read()
    lines = text.split("\n")
    kept = [l for l in lines if not l.lstrip().startswith('"keys.bin" to Pair(')]
    if len(kept) != len(lines):
        io.open(integ, "w", encoding="utf-8").write("\n".join(kept))
        print("dropped the keys.bin pin (the keyring is not in the tree)")
    write_fingerprint()
    write_pack_table()
    repin()


def check():
    ok = True
    keys = os.path.join(ASSETS, "keys.bin")
    if not os.path.isfile(keys):
        print("MISSING keys.bin"); ok = False
    ids = set()
    if os.path.isfile(keys):
        ids = {l.split(" ")[0] for l in io.open(keys, encoding="ascii").read().split("\n")[1:] if l.strip()}
    for pid in PACKS:
        pack = os.path.join(ASSETS, pid + ".pack")
        v = version(pack)
        sealed = (v == 3)
        haskey = pid in ids
        print("%-14s version=%s sealed=%s key=%s sha256=%s size=%d"
              % (pid, v, sealed, haskey, sha(pack), os.path.getsize(pack)))
        ok = ok and sealed and haskey
    if not ok:
        print("NOT READY: run tools/stage_packs.py before packaging")
        return 1
    fp, size = fingerprint()
    print("fingerprint=%s bytes=%d" % (fp, size))
    print("READY: both packs are v3 and keys.bin opens them")
    return 0


if __name__ == "__main__":
    ap = argparse.ArgumentParser()
    ap.add_argument("--check", action="store_true")
    ap.add_argument("--revert", action="store_true")
    # 2026-12-13: إعادة توليد CORPUS_SHA/CORPUS_BYTES من البايتات اللي في الشجرة، من غير ختم ولا تعديل باكات.
    # السبب: 28e43636 شال كتابين من oi_new6.pack (2,628,829 ← 2,542,145) ومحدش أعاد توليد الرقم،
    # فـPackPinsTest فضل فاشل. الأمر ده بيخلي التوليد خطوة بتتكرر، مش تعديل بالإيد.
    ap.add_argument("--repin", action="store_true")
    a = ap.parse_args()
    if a.repin:
        write_fingerprint()
    elif a.check:
        raise SystemExit(check())
    elif a.revert:
        revert()
    else:
        seal()
        raise SystemExit(check())
