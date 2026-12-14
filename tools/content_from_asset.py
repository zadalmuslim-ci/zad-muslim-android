#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""المرحلة ٢ من هارنس «المحتوى جاي من أصل ولا لأ»: بحث حرفي في الأصول المشحونة.

المدخل: `app/build/content-probe.tsv` اللي بيطلّعه `ContentFromAssetTest` — سطر لكل نص ظهر على شاشة
(`screen<TAB>text`). البحث مش جوّه الـJVM: ٥٤٠ ميجا أصول مضغوطة، وعملية البحث هنا أسرع وأرخص.

القواعد (قرار main 2026-12-14):
  · النص المطبَّع ≥ ٢٠ حرف (التطبيع: شيل الحركات والتطويل، ضغط المسافات).
  · مش عنوان شاشة ولا بلاطة.
  · وما يكونش موجود في أكتر من ٣ ملفات مشحونة («بسم الله الرحمن الرحيم» في كل كتاب ⇒ مش دليل).

الكوربس الحقيقي في `vol/data/oi_lz/*.lzma` مضغوط بصيغة LZMA-alone (الرأس `5d 00 00 80 00`)،
فبيتفك بـ`lzma` المدمجة في پايثون — من غير أي تبعية جديدة على التطبيق. البحث في الملفات المضغوطة
إجباري: من غيره الشاشات اللي نصّها جاي من كتاب بتطلع «ثابتة» غلط.

المخرجات:
  لكل شاشة: `SCREEN=<id> PROBE_TEXT=<40> SOURCE=<file> FILES=<n> FOUND=1|0`
  والتجميع: `CONTENT_FROM_ASSET · CONTENT_STATIC · CONTENT_EMPTY · UNIQUE_TEXT · COMMON_TEXT_ONLY`
  و`FILES_SCANNED · FILES_SKIPPED` بأسماء المتخطّى وأسبابه.

الاستعمال:
    python3 tools/content_from_asset.py app/build/content-probe.tsv \
        [--assets app/src/main/assets] [--max-files N]
"""
import lzma
import os
import re
import sys

MAX_FILES = 3
MIN_LEN = 20
BINARY_EXT = {
    "zp", "zpk", "db", "ttf", "otf", "woff", "woff2", "png", "jpg", "jpeg", "webp",
    "gif", "mp3", "ogg", "wav", "m4a", "opus", "bin", "zip", "gz", "apk",
}
DIA_MAP = {c: None for c in "\u064b\u064c\u064d\u064e\u064f\u0650\u0651\u0652\u0670\u0640\u06d6\u06d7\u06d8\u06d9\u06da\u06db\u06dc\u06dd\u06de\u06df\u06e0\u06e1\u06e2\u06e3\u06e4\u06e5\u06e6\u06e7\u06e8\u06e9\u06ea\u06eb\u06ec\u06ed"}
WS = re.compile(r"\s+")


def normalize(s):
    return WS.sub(" ", s.translate(DIA_MAP)).strip()


def load_probes(path):
    probes = {}
    with open(path, encoding="utf-8") as f:
        for line in f:
            line = line.rstrip("\n")
            if not line or line.startswith("#"):
                continue
            parts = line.split("\t")
            if len(parts) < 2:
                continue
            sid, text = parts[0], normalize("\t".join(parts[1:]))
            if len(text) >= MIN_LEN:
                probes.setdefault(sid, []).append(text)
    return probes


def read_text(path):
    if path.endswith(".lzma"):
        with open(path, "rb") as f:
            return normalize(lzma.decompress(f.read()).decode("utf-8", "ignore"))
    with open(path, encoding="utf-8", errors="ignore") as f:
        return normalize(f.read())


def main(argv):
    if len(argv) < 2:
        print(__doc__)
        return 2
    tsv = argv[1]
    assets = "app/src/main/assets"
    if "--assets" in argv:
        assets = argv[argv.index("--assets") + 1]
    cap = None
    if "--max-files" in argv:
        cap = int(argv[argv.index("--max-files") + 1])

    probes = load_probes(tsv)
    screens = sorted(probes)
    print("PROBE_SCREENS=%d" % len(screens))
    if not screens:
        print("CONTENT_FROM_ASSET=0 CONTENT_STATIC=0 CONTENT_EMPTY=0 UNIQUE_TEXT=0 COMMON_TEXT_ONLY=0 SCREENS=0")
        return 0

    files, skipped = [], []
    for root, _dirs, names in os.walk(assets):
        for n in sorted(names):
            p = os.path.join(root, n)
            ext = os.path.splitext(n)[1].lstrip(".").lower()
            if ext in BINARY_EXT:
                skipped.append((n, "binary:" + ext))
            else:
                files.append(p)
    if cap:
        files = files[:cap]
    print("FILES_TOTAL=%d FILES_SEARCHED=%d FILES_SKIPPED=%d" % (len(files) + len(skipped), len(files), len(skipped)))
    for name, why in skipped:
        print("FILE_SKIPPED name=%s reason=%s" % (name, why))

    first = {sid: probes[sid][0][:40] for sid in screens}
    full = {sid: probes[sid][0] for sid in screens}
    pat = re.compile("|".join(re.escape(full[s]) for s in screens))
    owner = {full[s]: s for s in screens}
    hit_file, hit_count = {}, {}
    for i, p in enumerate(files, 1):
        try:
            body = read_text(p)
        except (OSError, lzma.LZMAError, UnicodeError) as e:
            skipped.append((os.path.basename(p), "unreadable:" + type(e).__name__))
            print("FILE_SKIPPED name=%s reason=unreadable:%s" % (os.path.basename(p), type(e).__name__))
            continue
        for m in set(mm.group(0) for mm in pat.finditer(body)):
            sid = owner[m]
            hit_count[sid] = hit_count.get(sid, 0) + 1
            hit_file.setdefault(sid, os.path.basename(p))
        if i % 100 == 0:
            sys.stderr.write("progress %d/%d hits=%d\n" % (i, len(files), len(hit_file)))

    from_asset = static = empty = unique = common = 0
    static_names, empty_names = [], []
    for sid in screens:
        if not probes[sid]:
            empty += 1
            empty_names.append(sid)
            print("SCREEN=%s PROBE_TEXT=- SOURCE=- FILES=0 FOUND=0 STATE=EMPTY" % sid)
            continue
        if sid in hit_file:
            n = hit_count[sid]
            from_asset += 1
            if n <= MAX_FILES:
                unique += 1
            else:
                common += 1
            print("SCREEN=%s PROBE_TEXT=%s SOURCE=%s FILES=%d FOUND=1" % (sid, first[sid], hit_file[sid], n))
        else:
            static += 1
            static_names.append(sid)
            print("SCREEN=%s PROBE_TEXT=%s SOURCE=- FILES=0 FOUND=0 STATE=STATIC" % (sid, first[sid]))

    print(
        "CONTENT_FROM_ASSET=%d CONTENT_STATIC=%d CONTENT_EMPTY=%d UNIQUE_TEXT=%d COMMON_TEXT_ONLY=%d SCREENS=%d"
        % (from_asset, static, empty, unique, common, len(screens))
    )
    print("STATIC_NAMES=" + ",".join(static_names))
    print("EMPTY_NAMES=" + ",".join(empty_names))
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
