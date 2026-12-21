#!/usr/bin/env python3
"""G-DRAWABLE-REFS: كل ملف فى res/drawable* لازم يكون له مرجع (R.drawable.<name> أو @drawable/<name>).
ملف مشحون ومحدش بيقراه = حجم ضايع وواجهة ناقصة. استثناء وحيد: أيقونة التطبيق (adaptive/launcher) اللى بيتقرا من المانيفست.
"""
import datetime, glob, os, re, sys

def strip_comments(text):
    """شيل // و /* */ و <!-- --> من Kotlin/XML **مع احترام النصوص**: `//` جوّه string مش تعليق.
    لو التعليقات اتشالت بلا وعى بالنصوص، علامة تنصيص مقطوعة بتقلب باقى الملف لنص واحد وبتخفى مراجع حقيقية."""
    out, i, n, state = [], 0, len(text), None
    while i < n:
        c = text[i]
        nxt = text[i + 1] if i + 1 < n else ''
        if state is None:
            if c == '/' and nxt == '/':
                j = text.find('\n', i); i = n if j == -1 else j; continue
            if c == '/' and nxt == '*':
                j = text.find('*/', i + 2); i = n if j == -1 else j + 2; continue
            if text.startswith('<!--', i):
                j = text.find('-->', i + 4); i = n if j == -1 else j + 3; continue
            if c == '"':
                state = 'str'; out.append(c); i += 1; continue
            if c == "'":
                state = 'char'; out.append(c); i += 1; continue
            out.append(c); i += 1; continue
        if state in ('str', 'char'):
            out.append(c)
            if c == '\\' and i + 1 < n:
                out.append(text[i + 1]); i += 2; continue
            if (state == 'str' and c == '"') or (state == 'char' and c == "'"):
                state = None
            i += 1; continue
    return ''.join(out)


def strip_kotlin_strings(text):
    """شيل محتوى النصوص بين علامتى تنصيص: `"@drawable/x"` فى string مش استخدام."""
    out, i, n, in_str = [], 0, len(text), False
    while i < n:
        c = text[i]
        if in_str:
            if c == '\\':
                i += 2; continue
            if c == '"':
                in_str = False; out.append(c)
            i += 1; continue
        if c == '"':
            in_str = True; out.append(c); i += 1; continue
        out.append(c); i += 1
    return ''.join(out)


def audit(root):
    res = os.path.join(root, "app", "src", "main", "res")
    files = sorted(glob.glob(os.path.join(res, "drawable*", "*")))
    if not files:
        return {"files": 0, "reserved": [], "orphans": [], "invalid": []}
    src = []
    for d, _, fs in os.walk(os.path.join(root, "app", "src", "main")):
        for f in fs:
            if f.endswith((".kt", ".xml")):
                src.append(strip_comments(open(os.path.join(d, f), encoding="utf-8", errors="ignore").read()))
    blob = "\n".join(src)
    # مرجع حقيقى = R.drawable.x فى كود. الـXML بيتحسب بـ@drawable/x، لكن أى ذكر داخل نص Kotlin (بين علامتى تنصيص) مش مرجع.
    code_only = strip_kotlin_strings(blob)
    launcher = set()
    for m in re.finditer(r'android:icon="@(?:mipmap|drawable)/([A-Za-z0-9_]+)"', blob):
        launcher.add(m.group(1))
    reserved = {}
    today = datetime.date.today()
    rp = os.path.join(root, "tools", "DRAWABLE_RESERVED.txt")
    bad_rows = []
    if os.path.exists(rp):
        for line in open(rp, encoding="utf-8"):
            line = line.strip()
            if not line or line.startswith("#"):
                continue
            parts = line.split("\t")
            if len(parts) < 4 or not parts[1].strip() or not parts[3].strip():
                bad_rows.append(line[:60]); continue
            try:
                until = datetime.date.fromisoformat(parts[2].strip())
            except Exception:
                bad_rows.append(line[:60]); continue
            if until < today:
                bad_rows.append("منتهى: " + parts[0]); continue
            reserved[parts[0].strip()] = parts[1].strip()
    unused = []; orphans = []
    for p in files:
        name = os.path.splitext(os.path.basename(p))[0]
        if name in launcher: continue
        if re.search(r"R\.drawable\." + re.escape(name) + r"\b", code_only): continue
        if re.search(r"@drawable/" + re.escape(name) + r"\b", blob): continue
        if name in reserved: unused.append(name)
        else: orphans.append(name)
    return {"files": len(files), "reserved": unused, "orphans": orphans, "invalid": bad_rows}


def main(root):
    # 2026-12-21 (main): كاناري في الاتجاهين — شجرة نضيفة تعدّي، وعيب مزروع يحمر.
    if '--canary' in sys.argv:
        import canary_planted
        return canary_planted.run('gate_drawable_refs')
    data = audit(root)
    if not data["files"]:
        print("G-DRAWABLE-REFS FAIL مفيش_ملفات")
        return 1
    nr, no, ni = (len(data[k]) for k in ("reserved", "orphans", "invalid"))
    print("G-DRAWABLE-REFS %s ملفات=%d بلا_مرجع=%d محجوز_بشاشة_وتاريخ=%d يتيم=%d سطور_باطلة=%d %s %s" % (
        "PASS" if not (no or ni) else "FAIL", data["files"], nr + no, nr, no, ni,
        data["orphans"][:30], data["invalid"][:5]))
    return 1 if (no or ni) else 0

if __name__ == "__main__":
    sys.exit(main(sys.argv[1] if len(sys.argv) > 1 else "."))
