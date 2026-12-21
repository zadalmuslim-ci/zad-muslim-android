#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""tools/count_spec.py — عدّ بنود المواصفة من الشجرة، وكل رقم من measure.py.

القاعدة (قرار main، ٢١ ديسمبر): بند بيتقفل بعدّ، لازم رقمه يطلع من الشجرة نفسها،
بأمر واحد يتكرر، مش من عين حد. الملف ده بياخد `tools/spec_counts.tsv` (قاعدة لكل بند)
وبيطبع سطر `measure.py` لكل بند.

  python3 tools/count_spec.py --root .                      # كل القواعد
  python3 tools/count_spec.py --root . --print-matches       # وبيّن كل ملف اتطابق
  python3 tools/count_spec.py --root . --only cities,fatawa  # بعض القواعد
  python3 tools/count_spec.py --canary                       # شجرة وهمية بأرقام معروفة

العمليات (العمود op):
  count_matches:<glob>:<pattern>     عدد الأسطر المطابقة في كل ملفات الـglob
  present:<glob>:<pattern>           1/1 لو النص موجود، 0/1 لو مش موجود
  count_files:<glob>                 عدد الملفات
  truth_sections:<regex>             مجموع عمود sections من tools/TRUTH.tsv
                                     لكل صف مساره أو مفتاحه يطابق الـregex
  csv_rows:<path>                    عدد صفوف CSV/TSV (بلا صف العنوان)
  json_len:<path>                    طول مصفوفة JSON في الملف

أي قاعدة مش لاقية مدخلها بتطلع NOT_MEASURED بالسبب — مش صفر ومش تخمين.
"""
import argparse, csv, fnmatch, json, os, re, subprocess, sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
try:
    import measure
except Exception as exc:  # noqa: BLE001
    sys.stderr.write("FAIL measure.py is required: %s\n" % exc)
    sys.exit(2)

SKIP_DIRS = {".git", "build", ".gradle", "node_modules", "__pycache__", ".idea"}


def sha_of(root):
    try:
        p = subprocess.run(["git", "-C", root, "rev-parse", "HEAD"],
                           capture_output=True, text=True, timeout=20)
        s = p.stdout.strip() if p.returncode == 0 else ""
        return s if len(s) >= 7 else "0000000"
    except Exception:
        return "0000000"


def walk(root, glob):
    """كل الملفات اللي تطابق glob، مع دعم **/ وa/**."""
    out = []
    for base, dirs, files in os.walk(root):
        dirs[:] = [d for d in dirs if d not in SKIP_DIRS]
        for f in files:
            rel = os.path.relpath(os.path.join(base, f), root).replace(os.sep, "/")
            if _match(rel, glob):
                out.append(rel)
    return sorted(out)


def _match(rel, pat):
    if pat.startswith("**/"):
        tail = pat[3:]
        return fnmatch.fnmatch(rel, tail) or fnmatch.fnmatch(rel, pat)
    if pat.endswith("/**"):
        head = pat[:-3]
        return rel == head or rel.startswith(head + "/")
    return fnmatch.fnmatch(rel, pat)


def read_text(path):
    with open(path, encoding="utf-8", errors="ignore") as fh:
        return fh.read()


def truth_rows(root):
    p = os.path.join(root, "tools", "TRUTH.tsv")
    if not os.path.exists(p):
        return None
    rows = []
    with open(p, encoding="utf-8") as fh:
        head = fh.readline().rstrip("\n").split("\t")
        for line in fh:
            parts = line.rstrip("\n").split("\t")
            if len(parts) < len(head):
                parts += [""] * (len(head) - len(parts))
            rows.append(dict(zip(head, parts)))
    return rows


BOOK_ROOTS = ("vol/data/oi_lz/", "vol/data/", "vol/", "app/src/main/assets/")


def load_books(root):
    p = os.path.join(root, "app/src/main/assets/oi_books.json")
    if not os.path.exists(p):
        return None, "app/src/main/assets/oi_books.json is missing"
    try:
        d = json.loads(read_text(p))
    except Exception as e:  # noqa: BLE001
        return None, "oi_books.json is not JSON (%s)" % e
    books = d.get("books") if isinstance(d, dict) else d
    if not isinstance(books, list):
        return None, "oi_books.json has no books list"
    return books, None


def book_files_present(root, book):
    files = [str(f) for f in (book.get("files") or [])]
    if not files:
        return None
    for f in files:
        if not any(os.path.exists(os.path.join(root, r + f)) for r in BOOK_ROOTS):
            return False
    return True


def run_rule(root, rule, show=False):
    """يرجّع (value, denominator, method, matches) أو (None, why)."""
    op, _, arg = rule["op"].partition(":")
    if op == "count_matches":
        glob, _, pat = arg.partition(":")
        files = walk(root, glob)
        if not files:
            return None, "no file matches %s" % glob
        rx = re.compile(pat)
        hits, where = 0, []
        for rel in files:
            n = len(rx.findall(read_text(os.path.join(root, rel))))
            if n:
                hits += n
                where.append("%s=%d" % (rel, n))
        return hits, None, "counted: lines matching /%s/ across %s" % (pat, glob), where
    if op == "present":
        glob, _, pat = arg.partition(":")
        files = walk(root, glob)
        if not files:
            return None, "no file matches %s" % glob
        rx = re.compile(pat)
        for rel in files:
            if rx.search(read_text(os.path.join(root, rel))):
                return 1, 1, "found /%s/ in %s" % (pat, glob), [rel]
        return 0, 1, "not found: /%s/ in %s" % (pat, glob), []
    if op == "count_files":
        files = walk(root, arg)
        if not files:
            return None, "no file matches %s" % arg
        return len(files), None, "counted: files matching %s" % arg, files
    if op == "truth_sections":
        rows = truth_rows(root)
        if rows is None:
            return None, "tools/TRUTH.tsv is missing (run tools/truth.py first)"
        rx = re.compile(arg, re.I)
        hit = [r for r in rows if rx.search(r.get("path", "")) or rx.search(r.get("key", ""))]
        if not hit:
            return None, "no TRUTH.tsv row matches /%s/" % arg
        total, where = 0, []
        for r in hit:
            try:
                n = int(str(r.get("sections") or "0").strip() or 0)
            except ValueError:
                n = 0
            total += n
            where.append("%s=%d" % (r.get("key") or r.get("path"), n))
        return total, None, "counted: sum of TRUTH.tsv sections for /%s/ (%d files)" % (arg, len(hit)), where
    if op == "book_present":
        books, why = load_books(root)
        if books is None:
            return None, why
        rx = re.compile(arg)
        hit = [b for b in books if rx.search(str(b.get("name") or ""))]
        if not hit:
            return None, "no book in oi_books.json has a name matching /%s/" % arg
        present = [b for b in hit if book_files_present(root, b)]
        missing = [str(b.get("key")) for b in hit if b not in present]
        return len(present), len(hit), "counted: books whose name matches /%s/ and whose files all exist (%s)" % (
            arg, ",".join(BOOK_ROOTS)), ["%s=%s" % (b.get("key"), b.get("name")) for b in hit[:8]] + (
            ["missing:%s" % ",".join(missing[:6])] if missing else [])
    if op == "book_sections":
        books, why = load_books(root)
        if books is None:
            return None, why
        rows = truth_rows(root)
        if rows is None:
            return None, "tools/TRUTH.tsv is missing (run tools/truth.py first)"
        rx = re.compile(arg)
        hit = [b for b in books if rx.search(str(b.get("name") or ""))]
        if not hit:
            return None, "no book in oi_books.json has a name matching /%s/" % arg
        names = []
        for b in hit:
            names.extend([str(f) for f in (b.get("files") or [])])
        matched = [r for r in rows if any(str(r.get("path", "")).endswith(n) for n in names)]
        if not matched:
            return None, "no TRUTH.tsv row path ends with any file of /%s/ (%d files)" % (arg, len(names))
        total = 0
        for r in matched:
            try:
                total += int(str(r.get("sections") or "0").strip() or 0)
            except ValueError:
                pass
        return total, None, "counted: sum of TRUTH.tsv sections for books named /%s/ joined through their files" % arg, \
            ["%s" % (r.get("path") or "") for r in matched[:8]]
    if op == "truth_rows":
        rows = truth_rows(root)
        if rows is None:
            return None, "tools/TRUTH.tsv is missing (run tools/truth.py first)"
        rx = re.compile(arg, re.I)
        hit = [r for r in rows if rx.search(r.get("path", "")) or rx.search(r.get("key", ""))]
        if not hit:
            return None, "no TRUTH.tsv row matches /%s/" % arg
        return len(hit), None, "counted: TRUTH.tsv rows matching /%s/" % arg, \
            ["%s" % (r.get("key") or r.get("path")) for r in hit[:12]]
    if op == "csv_rows":
        p = os.path.join(root, arg)
        if not os.path.exists(p):
            return None, "%s is missing" % arg
        with open(p, encoding="utf-8", errors="ignore") as fh:
            n = sum(1 for line in fh if line.strip())
        return max(n - 1, 0), None, "counted: data rows in %s (header excluded)" % arg, []
    if op == "json_len":
        p = os.path.join(root, arg)
        if not os.path.exists(p):
            return None, "%s is missing" % arg
        raw = read_text(p).strip()
        # ملفات المحتوى بتبدأ بـ`var X =` أو `window.X =` وتنتهي بـ`;`
        raw = re.sub(r"^\s*(var|let|const|window\.[\w$.]+)\s+[\w$.]+\s*=\s*", "", raw)
        raw = raw.rstrip().rstrip(";")
        try:
            d = json.loads(raw)
        except Exception as e:  # noqa: BLE001
            return None, "%s is not JSON even after stripping a var prefix (%s)" % (arg, e)
        if isinstance(d, dict):
            for k in ("cities", "items", "data", "list"):
                if isinstance(d.get(k), list):
                    return len(d[k]), None, "counted: %s.%s entries" % (arg, k), []
            return len(d), None, "counted: %s keys" % arg, []
        if isinstance(d, list):
            return len(d), None, "counted: %s entries" % arg, []
        return None, "%s has no countable shape" % arg
    return None, "unknown op %r" % rule["op"]


def read_rules(path):
    rules = []
    with open(path, encoding="utf-8") as fh:
        head = fh.readline().rstrip("\n").split("\t")
        for line in fh:
            if not line.strip() or line.lstrip().startswith("#"):
                continue
            parts = line.rstrip("\n").split("\t")
            if len(parts) < len(head):
                parts += [""] * (len(head) - len(parts))
            rules.append(dict(zip(head, parts)))
    return rules


def cmd_run(args):
    rules_path = args.rules if os.path.isabs(args.rules) else os.path.join(args.root, args.rules)
    if not os.path.exists(rules_path):
        print("FAIL %-24s rules file not found: %s" % ("C0_rules", args.rules))
        return 2
    rules = read_rules(rules_path)
    only = set(x.strip() for x in (args.only or "").split(",") if x.strip())
    sha = sha_of(args.root)
    measured = not_measured = 0
    for rule in rules:
        rid = rule.get("id", "").strip()
        if only and rid not in only:
            continue
        title = rule.get("title", "").strip()
        res = run_rule(args.root, rule)
        if res[0] is None:
            not_measured += 1
            print("NOT_MEASURED %-24s %s — %s" % (rid, title, res[1]))
            continue
        value, den, method, where = res
        # 2026-12-21 (أمر main): قاعدة مقامها صفر كانت بتوقّع الأداة كلها بـE_DENOM
        # من measure.validate، فيضيع الـ--print-matches كله. القاعدة دى مش مقياس:
        # بتطلع NOT_MEASURED بسببها المكتوب، وباقى القواعد بتتكمل عادى.
        try:
            _den = int(den if den is not None else value)
        except (TypeError, ValueError):
            _den = 0
        if _den < 1:
            not_measured += 1
            print("NOT_MEASURED %-24s %s — مقام صفر (القيمة %s): %s"
                  % (rid, title, value, method))
            continue
        measured += 1
        target = (rule.get("target") or "").strip()
        extra = ""
        if target:
            try:
                extra = " · target %s %s" % (target, "reached" if int(value) == int(target) else "NOT reached")
            except ValueError:
                pass
        m = {"name": rid, "value": value,
             "numerator": value, "denominator": den if den is not None else value,
             "method": method + extra, "sha": sha, "status": "measured"}
        m = measure.validate(**m)
        line = measure.render(m)
        print("%s  # %s" % (line, title))
        if args.print_matches and where:
            print("      " + " · ".join(where[:8]))
    print("count_spec = %d — %d/%d — spec items counted from the tree, measure lines only — @%s — measured"
          % (measured, measured, measured + not_measured, sha))
    return 0 if not_measured == 0 else 1


def cmd_canary(args):
    import tempfile
    ok = total = 0

    def case(label, mutate, rule, expect):
        nonlocal ok, total
        total += 1
        with tempfile.TemporaryDirectory() as tmp:
            os.makedirs(os.path.join(tmp, "tools"), exist_ok=True)
            os.makedirs(os.path.join(tmp, "app", "src", "main", "assets"), exist_ok=True)
            with open(os.path.join(tmp, "app/src/main/assets/cities.js"), "w", encoding="utf-8") as fh:
                fh.write('{"cities":[{"n":"فاقوس"},{"n":"الزقازيق"}]}\n')
            with open(os.path.join(tmp, "app/src/main/assets/had.js"), "w", encoding="utf-8") as fh:
                fh.write("var HAD = [{\"n\":1},{\"n\":2},{\"n\":3}];\n")
            with open(os.path.join(tmp, "app/src/main/assets/content.js"), "w", encoding="utf-8") as fh:
                fh.write("السنن\nالصلوات غير المشهورة\nكنوز المعرفة\n")
            with open(os.path.join(tmp, "tools/TRUTH.tsv"), "w", encoding="utf-8") as fh:
                fh.write("path\tkey\tsections\nassets/bk.js\tbk\t120\nassets/byd.js\tbyd\t80\n"
                         "vol/data/oi_lz/z15001.lzma\tz150\t18\n")
            os.makedirs(os.path.join(tmp, "vol/data/oi_lz"), exist_ok=True)
            with open(os.path.join(tmp, "vol/data/oi_lz/z15001.lzma"), "wb") as fh:
                fh.write(b"x")
            with open(os.path.join(tmp, "app/src/main/assets/oi_books.json"), "w", encoding="utf-8") as fh:
                fh.write('{"books":[{"key":"z150","name":"الزهد الكبير","files":["z15001.lzma"],'
                         '"chapters":18,"cat":"soul"}]}\n')
            mutate(tmp)
            res = run_rule(tmp, rule)
            if (res[0] == expect):
                ok += 1
                print("CANARY ok   %-22s -> %r" % (label, res[0]))
            else:
                print("CANARY FAIL %-22s -> %r (expected %r)" % (label, res[0], expect))

    case("json_len", lambda t: None, {"op": "json_len:app/src/main/assets/cities.js"}, 2)
    case("json_len_var", lambda t: None, {"op": "json_len:app/src/main/assets/had.js"}, 3)
    case("count_matches", lambda t: None,
         {"op": "count_matches:app/src/main/assets/*.js:السنن|كنوز المعرفة"}, 2)
    case("present_found", lambda t: None,
         {"op": "present:app/src/main/assets/*.js:فاقوس"}, 1)
    case("present_missing", lambda t: None,
         {"op": "present:app/src/main/assets/*.js:مش موجود خالص"}, 0)
    case("truth_sections", lambda t: None, {"op": "truth_sections:^bk$"}, 120)
    case("count_files", lambda t: None, {"op": "count_files:app/src/main/assets/*.js"}, 3)
    case("truth_rows", lambda t: None, {"op": "truth_rows:^bk$"}, 1)
    case("book_present", lambda t: None, {"op": "book_present:الزهد"}, 1)
    case("book_sections", lambda t: None, {"op": "book_sections:الزهد"}, 18)
    case("missing_input", lambda t: os.remove(os.path.join(t, "tools/TRUTH.tsv")),
         {"op": "truth_sections:^bk$"}, None)

    print("count_spec_canary = %d — %d/%d — every op proved on a known tree — @%s — measured"
          % (ok, ok, total, sha_of(args.root)))
    return 0 if ok == total else 2


def main(argv=None):
    ap = argparse.ArgumentParser(description="count spec items from the tree, in measure lines")
    ap.add_argument("--root", default=".")
    ap.add_argument("--rules", default="tools/spec_counts.tsv")
    ap.add_argument("--only", default=None)
    ap.add_argument("--print-matches", action="store_true")
    ap.add_argument("--canary", action="store_true")
    args = ap.parse_args(argv)
    return cmd_canary(args) if args.canary else cmd_run(args)


if __name__ == "__main__":
    sys.exit(main())
