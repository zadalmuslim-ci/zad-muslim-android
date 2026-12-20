#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""مسابر المتمم — كل مسبار بيطبع INPUTS= أولًا.

قاعدة ١٢: أي مسبار على صفر مدخلات = FAIL، مش PASS ومش N/A.
فلو المسار مش موجود أو الملف فاضي، الأرقام بتطلع INPUTS=0 والمتمم بيرفض.
"""
import argparse
import glob
import hashlib
import json
import lzma
import os
import re
import subprocess
import sys


def cfg(tree):
    p = os.path.join(tree, "tools/mutammim.json")
    if os.path.exists(p):
        with open(p, encoding="utf-8") as f:
            return json.load(f)
    return {}


def emit(**kw):
    order = ["INPUTS"] + sorted(k for k in kw if k != "INPUTS")
    print(" ".join("%s=%s" % (k, kw[k]) for k in order))


def globs(tree, patterns):
    out = []
    for pat in patterns:
        out.extend(sorted(glob.glob(os.path.join(tree, pat), recursive=True)))
    return [p for p in out if os.path.isfile(p)]


def sha(path):
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for b in iter(lambda: f.read(1 << 20), b""):
            h.update(b)
    return h.hexdigest()


# ---------------------------------------------------------------- build
def p_build(tree, c):
    # CI measurement is not approval to produce an APK. Leave the condition
    # red, with an explicit reason, when running GitHub's measurement workflow.
    if os.environ.get("GITHUB_ACTIONS") == "true":
        emit(INPUTS=0, BUILD_EXIT=-1, APK_BYTES=0, WHY="APK_BUILD_NOT_AUTHORIZED")
        return 0
    spec = c.get("probes", {}).get("build", {})
    gradlew = os.path.join(tree, spec.get("gradlew", "gradlew"))
    if not os.path.exists(gradlew):
        emit(INPUTS=0, BUILD_EXIT=-1, APK_BYTES=0, WHY="NO_GRADLEW")
        return 0
    task = spec.get("task", "assembleDebug")
    env = dict(os.environ, ANDROID_HOME=os.environ.get("ANDROID_HOME", os.environ.get("ANDROID_SDK_ROOT", "")))
    try:
        p = subprocess.run(["bash", gradlew, "--offline", task], cwd=tree, capture_output=True,
                           text=True, timeout=int(spec.get("timeout", 2400)), env=env)
        rc = p.returncode
    except subprocess.TimeoutExpired:
        emit(INPUTS=1, BUILD_EXIT=124, APK_BYTES=0, WHY="TIMEOUT")
        return 0
    apks = globs(tree, [spec.get("apk_glob", "app/build/outputs/apk/**/*.apk")])
    if not apks:
        emit(INPUTS=1, BUILD_EXIT=rc, APK_BYTES=0, WHY="NO_APK")
        return 0
    newest = max(apks, key=os.path.getmtime)
    emit(INPUTS=1, BUILD_EXIT=rc, APK_BYTES=os.path.getsize(newest), APK_SHA=sha(newest)[:16])
    return 0


# ---------------------------------------------------------------- screens
def p_screens(tree, c):
    reg = os.path.join(tree, c.get("screens", "tools/screens.tsv"))
    if not os.path.exists(reg):
        emit(INPUTS=0, SCREENS_REGISTERED=0, SCREENS_OPENED=0,
             SCREENS_NO_CONTENT=0, SCREENS_EMPTY=0, WHY="NO_REGISTRY")
        return 0
    rows = []
    with open(reg, encoding="utf-8") as f:
        for line in f.read().splitlines()[1:]:
            if line.strip():
                rows.append(line.split("\t"))
    reg_n = opened = no_content = empty = 0
    for r in rows:
        r += [""] * (4 - len(r))
        name, src, cglob, minc = r[0], r[1], r[2], r[3] or "200"
        reg_n += 1
        src_path = os.path.join(tree, src) if src else ""
        if src and os.path.exists(src_path):
            opened += 1
        chars = 0
        for p in globs(tree, [cglob]) if cglob else []:
            try:
                chars += len(open(p, encoding="utf-8", errors="ignore").read())
            except OSError:
                pass
        if chars == 0:
            empty += 1
            no_content += 1
        elif chars < int(minc):
            no_content += 1
    emit(INPUTS=reg_n, SCREENS_REGISTERED=reg_n, SCREENS_OPENED=opened,
         SCREENS_NO_CONTENT=no_content, SCREENS_EMPTY=empty)
    return 0


# ---------------------------------------------------------------- dupes
XML_NAME = re.compile(r'(?:android:)?name="([^"]+)"')
JS_KEY = re.compile(r"DB\.([A-Za-z_][A-Za-z0-9_]*)\s*\[")


def p_dupes(tree, c):
    spec = c.get("probes", {}).get("dupes", {})
    pats = spec.get("globs", ["app/src/main/res/values/*.xml",
                              "app/src/main/res/drawable*/*", "assets/data/*.js"])
    files = globs(tree, pats)
    seen, dupes = {}, []
    for p in files:
        base = os.path.basename(p)
        if base.endswith(".xml"):
            try:
                txt = open(p, encoding="utf-8", errors="ignore").read()
            except OSError:
                continue
            for name in XML_NAME.findall(txt):
                seen.setdefault("xml:" + name, []).append(base)
        elif base.endswith(".js"):
            try:
                txt = open(p, encoding="utf-8", errors="ignore").read()
            except OSError:
                continue
            for key in JS_KEY.findall(txt):
                seen.setdefault("js:" + key, []).append(base)
        else:
            seen.setdefault("res:" + os.path.splitext(base)[0], []).append(os.path.dirname(p))
    for k, v in seen.items():
        if len(v) > 1:
            dupes.append(k)
    emit(INPUTS=len(seen), DUPES=len(dupes), DUPES_LIST=",".join(dupes[:20]) or "-")
    return 0


# ---------------------------------------------------------------- tests
FAIL_PATTERNS = [
    re.compile(r"(\d+)\s+failed", re.I),
    re.compile(r"FAILED=(\d+)"),
    re.compile(r"فشل\s*=?\s*(\d+)"),
]


def p_tests(tree, c):
    spec = c.get("probes", {}).get("tests", {})
    cmds = spec.get("commands", ["python3 tools/gates.py ."])
    total_failed, ran, inputs = 0, 0, 0
    for cmd in cmds:
        first = cmd.split()[0]
        if first.startswith("python") and not os.path.exists(os.path.join(tree, cmd.split()[1])):
            continue
        if first in ("bash", "./gradlew") and not os.path.exists(os.path.join(tree, first.lstrip("./"))):
            continue
        inputs += 1
        try:
            p = subprocess.run(cmd, shell=True, cwd=tree, capture_output=True, text=True,
                               timeout=int(spec.get("timeout", 1800)))
            out = (p.stdout or "") + (p.stderr or "")
        except subprocess.TimeoutExpired:
            total_failed += 1
            ran += 1
            continue
        ran += 1
        if p.returncode != 0:
            total_failed += 1
        for pat in FAIL_PATTERNS:
            for m in pat.findall(out):
                try:
                    if int(m):
                        total_failed += int(m)
                except ValueError:
                    pass
    emit(INPUTS=inputs, TESTS_RAN=ran, TESTS_FAILED=total_failed)
    return 0


# ---------------------------------------------------------------- gates
def p_gates(tree, c):
    script = os.path.join(tree, c.get("probes", {}).get("gates", {}).get("script", "tools/gates.py"))
    if not os.path.exists(script):
        emit(INPUTS=0, GATES_FAILED=0, WHY="NO_GATES")
        return 0
    try:
        p = subprocess.run([sys.executable, script, "."], cwd=tree, capture_output=True,
                           text=True, timeout=1800)
        out = (p.stdout or "") + (p.stderr or "")
        rc = p.returncode
    except subprocess.TimeoutExpired:
        emit(INPUTS=1, GATES_FAILED=1, WHY="TIMEOUT")
        return 0
    passed = len(re.findall(r"\bPASS\b", out))
    failed = len(re.findall(r"\bFAIL\b", out))
    emit(INPUTS=max(passed + failed, 1), GATES_PASS=passed, GATES_FAILED=failed, GATES_EXIT=rc)
    return 0


# ---------------------------------------------------------------- bid split
BID_SECTION = re.compile(r'\[\s*"((?:[^"\\]|\\.)*)"\s*,\s*"((?:[^"\\]|\\.)*)"\s*\]', re.S)


def load_packed_assignment(path, family, key):
    text = lzma.decompress(open(path, "rb").read()).decode("utf-8")
    pattern = r'DB\.' + family + r'\["' + re.escape(key) + r'"\]\s*=\s*'
    hits = list(re.finditer(pattern, text))
    if len(hits) != 1:
        raise ValueError("expected exactly one DB assignment")
    rest = text[hits[0].end():]
    value, end = json.JSONDecoder().raw_decode(rest)
    if rest[end:].strip() not in ("", ";"):
        raise ValueError("trailing content after DB assignment")
    return value


def p_bid_packed(tree, spec):
    directory = os.path.join(tree, spec["packed_dir"])
    key = spec["book_key"]
    index_path = os.path.join(directory, key + "_idx.lzma")
    if not os.path.isfile(index_path):
        emit(INPUTS=0, WHY="NO_BID_INDEX")
        return 1
    section_count = empty = heading_only = chars = 0
    try:
        index = load_packed_assignment(index_path, "oiIdx", key)
        if not isinstance(index, list) or not index:
            raise ValueError("empty volume index")
        ids = [r["id"] for r in index]
        if any(type(i) is not int or i < 1 for i in ids) or len(set(ids)) != len(ids):
            raise ValueError("invalid or duplicate volume id")
        filenames = {os.path.basename(p) for p in globs(directory, [key + "[0-9]*.lzma"])}
        if filenames != {"%s%02d.lzma" % (key, i) for i in ids}:
            raise ValueError("volume index and files disagree")
        for volume in index:
            i, titles = volume["id"], volume["secs"]
            if not isinstance(titles, list) or not all(isinstance(t, str) for t in titles):
                raise ValueError("invalid volume index entries")
            rows = load_packed_assignment(os.path.join(directory, "%s%02d.lzma" % (key, i)),
                                          "oi", "%s%d" % (key, i))
            if not isinstance(rows, list) or not rows or len(rows) != len(titles):
                raise ValueError("volume record count disagrees with index")
            for row in rows:
                if not isinstance(row, list) or len(row) != 2 or not all(isinstance(x, str) for x in row):
                    raise ValueError("invalid section record")
                title, body = row
                section_count += 1
                chars += len(body)
                if not body.strip():
                    empty += 1
                    heading_only += bool(title.strip())
    except (OSError, ValueError, TypeError, KeyError, lzma.LZMAError):
        emit(INPUTS=0, WHY="INVALID_BID_PACK_OR_INDEX")
        return 1
    emit(INPUTS=section_count, BID_PARTS=len(ids), BID_SECTIONS=section_count,
         BID_EMPTY_SECTIONS=empty, BID_HEADING_ONLY=heading_only, BID_CHARS=chars)
    return 0


def p_bid(tree, c):
    spec = c.get("probes", {}).get("bid", {})
    if spec.get("packed_dir") and spec.get("book_key"):
        return p_bid_packed(tree, spec)
    parts = globs(tree, [spec.get("parts_glob", "assets/data/bid/bid*.js")])
    if not parts:
        emit(INPUTS=0, BID_PARTS=0, BID_SECTIONS=0, BID_EMPTY_SECTIONS=0, BID_CHARS=0)
        return 0
    sections = empty = chars = 0
    for p in parts:
        txt = open(p, encoding="utf-8", errors="ignore").read()
        for title, body in BID_SECTION.findall(txt):
            sections += 1
            chars += len(body)
            if not body.strip():
                empty += 1
    emit(INPUTS=len(parts), BID_PARTS=len(parts), BID_SECTIONS=sections,
         BID_EMPTY_SECTIONS=empty, BID_CHARS=chars)
    return 0


# ---------------------------------------------------------------- perf (النعومة)
def p_perf(tree, c):
    spec = c.get("probes", {}).get("perf", {})
    path = os.path.join(tree, spec.get("report", "tools/perf_report.json"))
    if not os.path.exists(path):
        emit(INPUTS=0, JANK_FRAMES=0, JANK_FREEZE_MS=0, WHY="NO_PERF_REPORT")
        return 0
    try:
        d = json.load(open(path, encoding="utf-8"))
    except Exception:
        emit(INPUTS=0, JANK_FRAMES=0, JANK_FREEZE_MS=0, WHY="BAD_PERF_REPORT")
        return 0
    frames = int(d.get("frames_total") or 0)
    jank = int(d.get("janky_frames") or 0)
    freeze = int(d.get("worst_freeze_ms") or 0)
    emit(INPUTS=frames, JANK_FRAMES=jank, JANK_FREEZE_MS=freeze,
         JANK_PCT=round(100.0 * jank / frames, 2) if frames else 0)
    return 0


# ---------------------------------------------------------------- errors (رسالة بلا خطوة)
ERR_RE = re.compile(r"(خطأ|فشل|تعذر|مقدرتش|مش قادر|error|failed|unable)", re.I)
NEXT_RE = re.compile(r"(حاول|أعد|إعادة|جرّب|جرب|اتصل|تحديث|رجوع|رجّع|retry|try again|refresh|back|check)", re.I)
STR_RE = re.compile(r'<string[^>]*name="([^"]+)"[^>]*>(.*?)</string>', re.S)


def p_errors(tree, c):
    spec = c.get("probes", {}).get("errors", {})
    files = globs(tree, spec.get("globs", ["app/src/main/res/values/strings*.xml"]))
    pairs = []
    for p in files:
        try:
            txt = open(p, encoding="utf-8", errors="ignore").read()
        except OSError:
            continue
        pairs.extend(STR_RE.findall(txt))
    errs = [(n, t) for n, t in pairs if ERR_RE.search(t)]
    nexts = {n for n, t in pairs if NEXT_RE.search(t)}
    bad = []
    for n, t in errs:
        prefix = n.rsplit("_", 1)[0]
        if NEXT_RE.search(t):
            continue
        if any(x.startswith(prefix) for x in nexts):
            continue
        bad.append(n)
    emit(INPUTS=len(errs), ERRORS_TOTAL=len(errs), ERRORS_NO_NEXT_STEP=len(bad),
         ERRORS_LIST=",".join(bad[:20]) or "-")
    return 0


# ---------------------------------------------------------------- ٢٣: كل نص بمصدره
def read_tsv(tree, rel):
    path = os.path.join(tree, rel)
    if not os.path.exists(path):
        return None
    lines = [l for l in open(path, encoding="utf-8").read().splitlines() if l.strip()]
    if not lines:
        return []
    head = lines[0].split("\t")
    return [dict(zip(head, l.split("\t"))) for l in lines[1:]]


def p_provenance(tree, c):
    spec = c.get("probes", {}).get("provenance", {})
    files = globs(tree, spec.get("globs", ["assets/data/*.js"]))
    reg = read_tsv(tree, spec.get("registry", "tools/provenance.tsv")) or []
    sourced = {r.get("path") for r in reg if (r.get("source_ref") or "").strip()}
    missing = [os.path.relpath(f, tree) for f in files if os.path.relpath(f, tree) not in sourced]
    emit(INPUTS=len(files), TEXTS_TOTAL=len(files), TEXTS_NO_SOURCE=len(missing),
         TEXTS_LIST=",".join(missing[:10]) or "-")
    return 0


# ---------------------------------------------------------------- ٢٥: تدقيق إملائي للمحتوى
WORD_RE = re.compile(r"[\u0621-\u064A]{3,}|[A-Za-z]{3,}")


def p_spelling(tree, c):
    spec = c.get("probes", {}).get("spelling", {})
    files = globs(tree, spec.get("globs", ["assets/data/*.js"]))
    dictp = os.path.join(tree, spec.get("dict", "tools/spelling_dict.txt"))
    allowp = os.path.join(tree, spec.get("allow", "tools/spelling_allow.txt"))
    words = set()
    for dp in (dictp, allowp):
        if os.path.exists(dp):
            words |= {w.strip() for w in open(dp, encoding="utf-8").read().split() if w.strip()}
    if not os.path.exists(dictp) or not words:
        emit(INPUTS=0, SPELLING_WORDS=0, SPELLING_ERRORS=0, WHY="NO_DICT")
        return 0
    total, bad = 0, {}
    for f in files:
        txt = open(f, encoding="utf-8", errors="ignore").read()
        for w in WORD_RE.findall(txt):
            total += 1
            if w not in words:
                bad[w] = bad.get(w, 0) + 1
    emit(INPUTS=total, SPELLING_WORDS=total, SPELLING_ERRORS=len(bad),
         SPELLING_LIST=",".join(sorted(bad)[:10]) or "-")
    return 0


# ---------------------------------------------------------------- ٢٦: صفر ملف يتيم وصفر شاشة بلا مدخل
def p_orphans(tree, c):
    from gate_drawable_refs import audit as drawable_audit
    from gate_work_paths import gate_work_paths

    drawables = drawable_audit(tree)
    volumes_ok, message = gate_work_paths(tree)
    volume_orphans = re.match(r"^(\d+) ملف مجلد مشحون بلا صف", message)
    assets_cmd = os.path.join(os.path.dirname(__file__), "gate_assets_dead.py")
    assets = subprocess.run([sys.executable, assets_cmd, "--tree", tree],
                            text=True, capture_output=True, timeout=20)
    match = re.search(r"(?m)^ASSETS=(\d+) .* dead=(\d+)$", assets.stdout)
    assets_total, dead_assets = map(int, match.groups()) if match else (0, 0)
    screens = read_tsv(tree, c.get("screens", "tools/screens.tsv")) or []
    no_route = [s.get("screen", "?") for s in screens if not (s.get("route") or "").strip()]
    bad = drawables["orphans"]
    why = []
    if not drawables["files"]:
        why.append("NO_DRAWABLE_INPUTS")
    if drawables["invalid"]:
        why.append("INVALID_DRAWABLE_RESERVATIONS")
    if not volumes_ok:
        why.append("VOLUME_PATH_AUDIT_FAILED")
    if assets.returncode or not assets_total:
        why.append("ASSET_REFERENCES_FAILED")
    if not screens:
        why.append("NO_SCREEN_ROUTE_REGISTRY")
    if why:
        print(message)
    emit(INPUTS=drawables["files"] + len(screens) + assets_total, FILES=drawables["files"] + assets_total,
         ORPHAN_FILES=len(bad) + dead_assets, RESERVED_DRAWABLES=len(drawables["reserved"]),
         SCREENS=len(screens), SCREENS_NO_ROUTE=len(no_route), VOLUME_PATHS_OK=int(volumes_ok),
         UNDECLARED_VOLUMES=int(volume_orphans[1]) if volume_orphans else (0 if volumes_ok else "UNMEASURED"),
         ORPHAN_LIST=",".join(bad[:10]) or "-", WHY=",".join(why) or "-")
    return 1 if why else 0


# ---------------------------------------------------------------- ٣٠: كل قرار مكتوب بسببه وبديله
def p_decisions(tree, c):
    rows = read_tsv(tree, c.get("decisions", "tools/DECISIONS.tsv"))
    if not rows:
        emit(INPUTS=0, DECISIONS=0, DECISIONS_INCOMPLETE=0, WHY="NO_DECISIONS")
        return 0
    bad = [r.get("id", "?") for r in rows
           if not (r.get("reason") or "").strip() or not (r.get("rejected") or "").strip()
           or not (r.get("evidence") or "").strip()]
    emit(INPUTS=len(rows), DECISIONS=len(rows), DECISIONS_INCOMPLETE=len(bad),
         DECISIONS_LIST=",".join(bad[:10]) or "-")
    return 0


CMDS = {"build": p_build, "screens": p_screens, "dupes": p_dupes,
        "tests": p_tests, "gates": p_gates, "bid": p_bid,
        "perf": p_perf, "errors": p_errors, "provenance": p_provenance,
        "spelling": p_spelling, "orphans": p_orphans, "decisions": p_decisions}


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("probe", choices=sorted(CMDS))
    ap.add_argument("--tree", default=".")
    a = ap.parse_args()
    tree = os.path.abspath(a.tree)
    return CMDS[a.probe](tree, cfg(tree))


if __name__ == "__main__":
    sys.exit(main())
