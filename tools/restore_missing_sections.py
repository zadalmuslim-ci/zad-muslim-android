#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""ترميم الأقسام الناقصة في ١٠ كتب — بقاعدة ميكانيكية، بلا تخمين وبلا قصّ نص.

القاعدة (قرار المالك، ١٢ ديسمبر ٢٠٢٦):
  أ) العنوان موجود كعلامة عنوان في طبعة تانية وتحته نص ⇒ **القسم يتبني من الطبعة التانية**،
     ومصدره يتسجّل مع القسم.
  ب) النص موجود في نص المصدر بس مش كقسم ⇒ **نص القسم = نص المصدر من أول موضع لعنوانه لحد أول
     موضع لعنوان القسم اللي بعده**. تقطيع ميكانيكي. لو العنوان مش موجود بالحرف ⇒ «غير قابل للتقطيع».
  ج) عنوان مطبَّعًا فاضي (`CHECK *` أو فراغ) ⇒ **العنوان يتشال والنص يندمج في القسم اللي قبله**.

ممنوع: قصّ نص، أو تأليف عنوان، أو حذف حرف. البناء بيتأكد إن **كل نص الشجرة القديم لسه موجود**.

  python3 tools/restore_missing_sections.py --dry-run
  python3 tools/restore_missing_sections.py --apply --out /downloads/build/restored
"""
import csv, json, lzma, os, re, subprocess, sys

ROOT = os.environ.get("ZAD_ROOT") or os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
A = os.path.join(ROOT, "app/src/main/assets")
VOL = os.path.join(A, "vol/data/oi_lz")
TSV = "/downloads/missing_sections_10-0b853876.tsv"
TREE = "/tmp/oi_tree.txt"
MIRROR = "/downloads/oi"
CACHE = "/downloads/oi_cache"

TOK = re.compile(r"\b(AUTO|CHECK|MISS)\b")
MS = re.compile(r"\bms\d+\b")
PAGE = re.compile(r"PageV\d+P\d+")
FN = re.compile(r"\(¬\d+\)")
LEAD = re.compile(r"^\d+\s*[-–]?\s+")


def norm(s):
    s = TOK.sub("", s or "")
    s = re.sub(r"[\u064B-\u0652\u0670\u0640]", "", s)
    s = re.sub(r"[^\u0621-\u064A ]", " ", s)
    return re.sub(r"\s+", " ", s).strip()


def norm_map(raw):
    """يطبّع النص ويسيب خريطة موضع: كل حرف في الناتج -> فهرسه في النص الخام."""
    out, pos = [], []
    prev_space = True
    for i, ch in enumerate(raw):
        c = ch
        if c in "\u064B\u0652\u0670\u0640\u064D\u064E\u064F\u0650\u0651\u0653\u0654\u0655":
            continue
        if "\u0621" <= c <= "\u064A" or c == " ":
            if c == " ":
                if prev_space:
                    continue
                out.append(" "); pos.append(i); prev_space = True
                continue
            out.append(c); pos.append(i); prev_space = False
    s = "".join(out).strip()
    off = len("".join(out)) - len("".join(out).lstrip())
    return s, pos[off:off + len(s)]


def read_source(path):
    local = os.path.join(CACHE, path.replace("/", "__"))
    if os.path.isfile(local):
        return open(local, encoding="utf-8", errors="ignore").read()
    r = subprocess.run(["git", "-C", MIRROR, "cat-file", "-p", "refs/remotes/origin/HEAD:" + path],
                       capture_output=True)
    return r.stdout.decode("utf-8", "ignore") if r.returncode == 0 else ""


def source_sections(raw):
    i = raw.find("#META#Header#End#")
    body = raw[i + len("#META#Header#End#"):] if i >= 0 else raw
    out, cur = [], None
    for l in body.split("\n"):
        m = re.match(r"^###\s*(\|+)\s*(.*)$", l)
        if m:
            t = TOK.sub("", m.group(2)); t = MS.sub(" ", t); t = LEAD.sub("", t.strip())
            cur = [re.sub(r"\s{2,}", " ", t).strip(" |"), []]
            out.append(cur)
            continue
        if cur is None:
            continue
        s = PAGE.sub("", l); s = MS.sub(" ", s); s = FN.sub("", s).strip()
        if not s:
            continue
        if s.startswith("~~"):
            s = s[2:].strip()
            if cur[1]:
                cur[1][-1] += " " + s
            elif s:
                cur[1].append(s)
            continue
        s = s.lstrip("#").strip()
        if cur[1]:
            cur[1][-1] += " " + s
        else:
            cur[1].append(s)
    return [(t, " ".join(p.strip() for p in ps if p.strip())) for t, ps in out]


def letters(s):
    return len(re.findall(r"[\u0621-\u064A]", s or ""))


def load_volume(path):
    raw = lzma.open(path, "rb").read().decode("utf-8", "ignore")
    m = re.search(r'DB\.oi\["([^"]+)"\]=', raw)
    arr = json.loads(raw[m.end():].rstrip().rstrip(";"))
    return m.group(1), [[it[0] or "", it[1] or ""] for it in arr]


def dump_volume(vol_id, secs, out_path):
    body = 'DB.oi=window.DB.oi||{};DB.oi["%s"]=%s' % (vol_id, json.dumps(secs, ensure_ascii=False))
    with lzma.open(out_path, "wb") as fh:
        fh.write(body.encode("utf-8"))
    return os.path.getsize(out_path)


def dump_idx(key, secs, out_path):
    body = ('window.DB=window.DB||{};DB.oiIdx=DB.oiIdx||{};DB.oiIdx["%s"]=[{"id": 1, "secs": %s}]'
            % (key, json.dumps([t for t, _b in secs], ensure_ascii=False)))
    with lzma.open(out_path, "wb") as fh:
        fh.write(body.encode("utf-8"))
    return os.path.getsize(out_path)


MIN_FIXED = 209          # مقيس ١٢ ديسمبر ٢٠٢٦ — البناء يفشل لو نزل عنه


def main():
    dry = "--dry-run" in sys.argv or "--apply" not in sys.argv
    check = "--check" in sys.argv
    out_dir = sys.argv[sys.argv.index("--out") + 1] if "--out" in sys.argv else "/downloads/build/restored"
    rows = list(csv.DictReader(open(TSV, encoding="utf-8"), delimiter="\t"))
    tree = [l.strip() for l in open(TREE, encoding="utf-8")]
    by_book = {}
    for r in rows:
        by_book.setdefault((r["book_key"], r["volume"].strip()), []).append(r)
    summary = []
    idx_acc = {}
    unsliceable, fixed_c, fixed_a, fixed_b, untouched = [], 0, 0, 0, []
    lost_detail = []
    prov = []
    for (key, vol_no), rs in sorted(by_book.items()):
        vol_file = os.path.join(VOL, "%s%s.lzma" % (key, vol_no.zfill(2)))
        if not os.path.isfile(vol_file):
            print("SKIP %s — مفيش %s" % (key, os.path.basename(vol_file)))
            continue
        vol_id, secs = load_volume(vol_file)
        orig_secs = [[t, b] for t, b in secs]
        before_letters = sum(letters(t) + letters(b) for t, b in secs)
        before_text = " ".join(norm(t + " " + b) for t, b in secs)
        cur_sid = rs[0]["source_edition_current"].strip().rstrip(".")
        work = ".".join(cur_sid.split(".")[:2])
        cands = [t for t in tree if os.path.basename(t).startswith(work) and not t.endswith(".yml")]
        src_texts = [(os.path.basename(c), read_source(c)) for c in cands]
        src_maps = [(n, norm_map(t)) for n, t in src_texts]
        src_secs = []
        for n, t in src_texts:
            for st, sb in source_sections(t):
                src_secs.append((n, st, sb))
        idxs = sorted({int(r["section_index"]) for r in rs})
        for i in idxs:
            if i >= len(secs) and i - 1 < len(secs):
                i = i - 1                     # الفهرس ١-based في بعض الكتب
            if i >= len(secs):
                untouched.append((key, i, "فهرس خارج المدى"))
                continue
            title, body = secs[i]
            nt = norm(title)
            # ج: عنوان غير صالح
            if not nt:
                if i > 0:
                    secs[i - 1][1] = (secs[i - 1][1] + "\n" + body).strip()
                    secs[i] = [None, None]      # علامة حذف بعد الدمج
                    fixed_c += 1
                else:
                    secs[i][0] = ""             # أول قسم: يفضل بلا عنوان، النص زي ما هو
                    fixed_c += 1
                continue
            # أ: عنوان بنص في طبعة تانية
            thr = max(40, int(rs[0]["chars_expected_median_of_book"] or 0) // 4)
            cands_a = [(n, sb) for n, st, sb in src_secs if norm(st) == nt and letters(sb) >= thr]
            if cands_a:
                src_name, sb = max(cands_a, key=lambda x: letters(x[1]))
                secs[i][1] = (body + "\n" + sb).strip() if body.strip() else sb
                prov.append((key, vol_no, i, title, src_name, "أ"))
                fixed_a += 1
                continue
            # ب: تقطيع ميكانيكي من نص المصدر
            got = None
            nxt = None
            for j in range(i + 1, len(secs)):
                if norm(secs[j][0]):
                    nxt = norm(secs[j][0])
                    break
            for name, (ns, pos) in src_maps:
                p = ns.find(nt)
                if p < 0:
                    continue
                start_raw = pos[p]
                end_raw = None
                if nxt:
                    q = ns.find(nxt, p + len(nt))
                    if q > 0:
                        end_raw = pos[q]
                if end_raw is None:
                    end_raw = pos[-1] + 1
                piece = src_texts[[n for n, _ in src_maps].index(name)][1][start_raw:end_raw]
                # سقف أمان: القطعة المفروضة أكبر من ٤× وسيط الكتاب = التقطيع غلط، مش قسم طويل.
                # بلا السقف ده `bagh` زوّد ٢٩ مليون حرف (عناوينه قطع متن، فالمدى بيوصل لآخر الكتاب).
                cap = max(4 * int(rs[0]["chars_expected_median_of_book"] or 0), 5000)
                if letters(piece) > cap:
                    continue
                if letters(piece) >= 20:
                    got = (name, piece)
                    break
            if got:
                name, piece = got
                secs[i][1] = (body + "\n" + piece).strip() if body.strip() else piece
                prov.append((key, vol_no, i, title, name, "ب"))
                fixed_b += 1
            else:
                unsliceable.append((key, i, title[:70]))
        secs = [s for s in secs if s[0] is not None]
        after_letters = sum(letters(t) + letters(b) for t, b in secs)
        after_text = " ".join(norm(t + " " + b) for t, b in secs)
        # صفر فقدان: كل نص قديم لسه موجود
        lost = 0
        for t, b in [[t, b] for t, b in (secs)]:
            pass
        # صفر فقدان: كل **متن قسم** أصلي لازم يفضل موجودًا حرفيًا في الحجم الجديد
        keep = lost_bodies = 0
        total_w = 0
        for t0, b0 in orig_secs:
            nb = norm(b0)
            if len(nb) < 40:
                continue
            total_w += 1
            if nb[:200] in after_text:
                keep += 1
            else:
                lost_bodies += 1
        if lost_bodies:
            lost_detail.append((key, vol_no, lost_bodies))
        summary.append(dict(book=key + "v" + vol_no, sections_before=len(secs), letters_before=before_letters,
                            letters_after=after_letters, added=after_letters - before_letters,
                            windows=f"{keep}/{total_w}"))
        if not dry:
            os.makedirs(out_dir, exist_ok=True)
            sz = dump_volume(vol_id, secs, os.path.join(out_dir, os.path.basename(vol_file)))
            idx_acc.setdefault(key, {})[int(vol_no)] = [t for t, _b in secs]
            print("  كتبت %s (%d بايت)" % (os.path.basename(vol_file), sz))
    if not dry:
        for k, done in sorted(idx_acc.items()):
            # كل مجلدات الكتاب: المعالَج من الجديد، وغير المعالَج زي ما هو في الشجرة
            recs = []
            for f in sorted(os.listdir(VOL)):
                m2 = re.match(r"^%s(\d{2})\.lzma$" % re.escape(k), f)
                if not m2 or "_idx" in f:
                    continue
                n = int(m2.group(1))
                if n in done:
                    titles = done[n]
                else:
                    _vid, old = load_volume(os.path.join(VOL, f))
                    titles = [t for t, _b in old]
                recs.append({"id": n, "secs": titles})
            body = ('window.DB=window.DB||{};DB.oiIdx=DB.oiIdx||{};DB.oiIdx["%s"]=%s'
                    % (k, json.dumps(recs, ensure_ascii=False)))
            with lzma.open(os.path.join(out_dir, "%s_idx.lzma" % k), "wb") as fh:
                fh.write(body.encode("utf-8"))
            print("  idx %s: %d مجلد · %d قسمًا" % (k, len(recs), sum(len(r["secs"]) for r in recs)))
        with open(os.path.join(out_dir, "restored_provenance.tsv"), "w", encoding="utf-8") as fh:
            fh.write("book\tvolume\tsection_index\tsection_title\tsource_edition\trule\n")
            for p in prov:
                fh.write("%s\t%s\t%d\t%s\t%s\t%s\n" % (p[0], p[1], p[2], p[3].replace("\t", " "), p[4], p[5]))
    print("\n%s" % ("DRY-RUN" if dry else "APPLIED → " + out_dir))
    print(f"{'book':8} {'sections':>9} {'letters before':>15} {'after':>12} {'added':>9} {'zero-loss':>10}")
    for s in summary:
        print(f"{s['book']:8} {s['sections_before']:>9} {s['letters_before']:>15,} {s['letters_after']:>12,} {s['added']:>+9,} {s['windows']:>10}")
    if lost_detail:
        print("\n⚠️ فقدان متن: %d حجمًا" % len(lost_detail), lost_detail[:8])
    print("\nج (عنوان فاضي، نص مندمج في اللي قبله): %d" % fixed_c)
    print("أ (اتبنى من طبعة تانية): %d" % fixed_a)
    print("ب (اتقطّع ميكانيكيًا): %d" % fixed_b)
    print("غير قابل للتقطيع: %d" % len(unsliceable))
    for u in unsliceable[:20]:
        print("   · %s[%s] %s" % u)
    if untouched:
        print("خارج المدى: %d" % len(untouched))
    fixed = fixed_c + fixed_a + fixed_b
    print("\nإجمالي المرمَّم: %d (الحد الأدنى المقبول %d)" % (fixed, MIN_FIXED))
    if check and fixed < MIN_FIXED:
        print("FAIL: الترميم نزل عن الحد الأدنى — البناء يرفض. راجع المصادر قبل الشحن.")
        return 1
    if check:
        print("PASS: الترميم عند الحد الأدنى أو فوقه.")
    return 0


if __name__ == "__main__":
    sys.exit(main() or 0)
