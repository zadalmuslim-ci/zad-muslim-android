#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""tools/scan_english_ui.py — كل نص إنجليزي ظاهر للمستخدم، صف لكل واحد.

القاعدة: الواجهة عربية بالكامل. أي نص لاتيني بيوصل للمستخدم = عيب، ولازم يتعدّ،
مش يتقال «مفيش». الملف ده بيمشي على مصادر الواجهة ويطلّع CSV:

  file,line,text

ولو مفيش ولا نص: ملف بعمود واحد وفيه سطر `none` — عشان الفاحص يفرّق بين
«صفر نص إنجليزي» و«مفيش ملف».

  python3 tools/scan_english_ui.py --root . --out docs/english-in-ui.csv
  python3 tools/scan_english_ui.py --root . --canary

الاستثناءات المقصودة (مش نصوص واجهة): import/package، وسوم اللوج، مفاتيح R.string،
أسماء MIME، روابط، وأسماء ملفات.
"""
import argparse, os, re, subprocess, sys

SRC_GLOBS = ("app/src/main/java", "app/src/main/res/values")
EXTS = (".kt", ".java", ".xml")
ARABIC = re.compile(r"[\u0600-\u06ff]")
LATIN = re.compile(r"[A-Za-z]{2,}")
SKIP_LINE = re.compile(r"^\s*(import|package)\s|Log\.[dviwe]\(|TAG\s*=|R\.string\.|"
                       r"BuildConfig\.|const val|private const|@|//|/\*|\*/")

KT_LITERAL = re.compile(r'"([^"\\]{2,})"')
XML_TEXT = re.compile(r">([^<>{}]{2,})<")


def sha_of(root):
    try:
        p = subprocess.run(["git", "-C", root, "rev-parse", "HEAD"],
                           capture_output=True, text=True, timeout=20)
        s = p.stdout.strip() if p.returncode == 0 else ""
        return s if len(s) >= 7 else "0000000"
    except Exception:
        return "0000000"


def scan_file(path, rel, out):
    with open(path, encoding="utf-8", errors="ignore") as fh:
        for n, line in enumerate(fh, 1):
            if SKIP_LINE.search(line):
                continue
            pats = [KT_LITERAL] if path.endswith((".kt", ".java")) else [XML_TEXT]
            for pat in pats:
                for m in pat.finditer(line):
                    text = m.group(1).strip()
                    if not text or not LATIN.search(text) or ARABIC.search(text):
                        continue
                    if text.startswith(("http", "android.", "com.", "content://")):
                        continue
                    if re.fullmatch(r"[\w./-]+\.(png|webp|jpg|json|js|ttf|xml|kt)", text):
                        continue
                    if re.fullmatch(r"[A-Za-z0-9_]+", text) and len(text) <= 3:
                        continue
                    out.append((rel, n, text))


def scan(root):
    out = []
    for g in SRC_GLOBS:
        base = os.path.join(root, g)
        for dirpath, _dirs, files in os.walk(base):
            for f in files:
                if not f.endswith(EXTS):
                    continue
                full = os.path.join(dirpath, f)
                rel = os.path.relpath(full, root).replace(os.sep, "/")
                scan_file(full, rel, out)
    return out


def write_csv(path, rows):
    d = os.path.dirname(path)
    if d:
        os.makedirs(d, exist_ok=True)
    with open(path, "w", encoding="utf-8", newline="") as fh:
        fh.write("file,line,text\n")
        if not rows:
            fh.write("none\n")
            return 0
        for rel, n, text in rows:
            fh.write('%s,%d,"%s"\n' % (rel, n, text.replace('"', "'")))
    return len(rows)


def cmd_run(args):
    rows = scan(args.root)
    n = write_csv(args.out if os.path.isabs(args.out) else os.path.join(args.root, args.out), rows)
    print("english_in_ui = %d — %d/%d — counted: visible Latin-only UI strings in %s — @%s — measured"
          % (n, n, n, ", ".join(SRC_GLOBS), sha_of(args.root)))
    if not n:
        print("note: the file was still written with the single line `none`, so the gate can tell "
              "zero from missing")
    return 0


def cmd_canary(args):
    import tempfile
    ok = total = 0
    with tempfile.TemporaryDirectory() as tmp:
        os.makedirs(os.path.join(tmp, "app/src/main/java/x"), exist_ok=True)
        os.makedirs(os.path.join(tmp, "app/src/main/res/values"), exist_ok=True)
        with open(os.path.join(tmp, "app/src/main/java/x/A.kt"), "w", encoding="utf-8") as fh:
            fh.write('package x\nimport y\nval a = "Settings"\nval b = "الإعدادات"\n'
                     'val c = "http://x"\nLog.d("TAG","boom")\n')
        with open(os.path.join(tmp, "app/src/main/res/values/strings.xml"), "w", encoding="utf-8") as fh:
            fh.write('<resources><string name="s">Share file</string>'
                     '<string name="t">مشاركة</string></resources>\n')
        rows = scan(tmp)
        total += 1
        if len(rows) == 2:
            ok += 1
            print("CANARY ok   %-18s found exactly the 2 English strings: %s" % ("scan", rows))
        else:
            print("CANARY FAIL %-18s expected 2, got %d: %s" % ("scan", len(rows), rows))
        total += 1
        out = os.path.join(tmp, "out.csv")
        write_csv(out, rows)
        body = open(out, encoding="utf-8").read()
        if body.startswith("file,line,text") and "Settings" in body and "الإعدادات" not in body:
            ok += 1
            print("CANARY ok   %-18s csv has header and only English rows" % "csv_shape")
        else:
            print("CANARY FAIL %-18s csv shape wrong: %r" % ("csv_shape", body[:120]))
        total += 1
        out2 = os.path.join(tmp, "empty.csv")
        write_csv(out2, [])
        body2 = open(out2, encoding="utf-8").read()
        if body2.strip() == "file,line,text\nnone":
            ok += 1
            print("CANARY ok   %-18s empty result writes `none`, not an empty file" % "empty_none")
        else:
            print("CANARY FAIL %-18s empty result wrote %r" % ("empty_none", body2))
    print("scan_english_ui_canary = %d — %d/%d — known tree, known strings — @%s — measured"
          % (ok, ok, total, sha_of(args.root)))
    return 0 if ok == total else 2


def main(argv=None):
    ap = argparse.ArgumentParser(description="list every visible English UI string")
    ap.add_argument("--root", default=".")
    ap.add_argument("--out", default="docs/english-in-ui.csv")
    ap.add_argument("--canary", action="store_true")
    args = ap.parse_args(argv)
    return cmd_canary(args) if args.canary else cmd_run(args)


if __name__ == "__main__":
    sys.exit(main())
