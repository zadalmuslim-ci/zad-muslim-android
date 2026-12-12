#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""بوابة: كل حالة مستخدم مكتوبة على القرص لازم تكون مشفّرة، أو في استثناء معلن بسبب.
تقرا الشجرة وبتفشل لو ظهر مسار كتابة جديد مش مصنَّف.
Usage: python3 zad_store_audit.py <tree>
"""
import os as _os, sys as _sys
_sys.path.insert(0, _os.path.dirname(_os.path.abspath(__file__)))
import ktsrc
import os, re, sys

# (ملف:نوع المسار) -> (التصنيف, السبب)
KNOWN = {
    "DeedsStore.kt":        ("PLAINTEXT-USER", "سجل الأعمال في SharedPreferences — مفتاح واحد نص واحد (DeedsStore.kt:14)"),
    "Guard.kt":             ("PLAINTEXT-DIAG",  "ErrLog errors.log — سجل تشخيص بعد LogRedact"),
    "OpLedger.kt":          ("PLAINTEXT-OPS",   "سجل أسماء عمليات + وقت، مفيش محتوى مستخدم"),
    "SelfHeal.kt":          ("PLAINTEXT-OPS",   "marker/poison — حالة إصلاح ذاتي"),
    "DriftGuard.kt":        ("PLAINTEXT-DIAG",  "تقرير انحراف"),
    "Backup.kt":            ("PLAINTEXT-EXPORT", "ملف النسخة الاحتياطية اللي المستخدم بياخده بنفسه"),
    "Packs.kt":             ("PLAINTEXT-DATA",  "pin لملف الحزمة"),
    "CorpusImport.kt":      ("PLAINTEXT-DATA",  "corpus stamp موقَّع HMAC"),
    "Security.kt":          ("MIXED",           "state.seq/keys.enc/ledger مشفّرة · SafeMode + HmacManifest نص صريح"),
    "ZsiIndex.kt":          ("PLAINTEXT-DATA",  "oi_search.idx: فهرس البحث المشحون في الـAPK مفكوك من gzip إلى filesDir (ZsiIndex.kt: الصلاحية «الملف بيفتح فعلًا» عبر SearchIndex.open — الثابت BYTES اتشال 2026-12-12 لأنه كان 8,929,742 والفهرس الحقيقي 6,407,665) — مشتق من أصل للقراءة فقط، صفر محتوى مستخدم"),
}

def scan(tree):
    app = os.path.join(tree, "app/src/main")
    sinks = {}
    for root, _, files in os.walk(app):
        for f in files:
            if not f.endswith(".kt"): continue
            p = os.path.join(root, f)
            txt = ktsrc.read(p)
            hits = []
            for i, line in enumerate(txt.splitlines(), 1):
                if "getSharedPreferences" in line:
                    # قارئ مش كاتب: prefs بتتحسب مسار كتابة بس لو الملف فيه put*
                    if re.search(r"\.put(String|Int|Long|Boolean|StringSet)\(", txt):
                        hits.append((i, "prefs-write", line.strip()[:90]))
                elif re.search(r"FileOutputStream\(|AtomicIo\.write(Text)?\(|writeText\(|writeBytes\(", line) \
                     and "AtomicIo.kt" not in f:
                    hits.append((i, "file", line.strip()[:90]))
            if hits: sinks[f] = hits
    return sinks

def main():
    tree = sys.argv[1] if len(sys.argv) > 1 else "."
    sinks = scan(tree)
    unknown, plain_user, enc = [], [], 0
    print("== مسارات الكتابة على القرص في app/src/main ==")
    for f in sorted(sinks):
        kind, why = KNOWN.get(f, ("UNKNOWN", "مش مصنَّف"))
        if kind == "UNKNOWN": unknown.append(f)
        if kind == "PLAINTEXT-USER": plain_user.append(f)
        print("  %-22s %-16s %s" % (f, kind, why))
        for ln, t, s in sinks[f][:3]:
            print("      %s:%d  %s" % (f, ln, s))
    app = os.path.join(tree, "app/src/main")
    for root, _, files in os.walk(app):
        for f in files:
            if f.endswith(".kt"):
                enc += len(re.findall(r"CryptoStore\.(write|writeAsync|writeNow)\(",
                          ktsrc.read(os.path.join(root, f))))
    print("== ملخص: %d ملف بيكتب · %d مسار مشفّر (CryptoStore) · %d ملف نص صريح لمستخدم" %
          (len(sinks), enc, len(plain_user)))
    print("== حقل مستخدم بنص صريح: %d (المسموح 0) — %s" % (len(plain_user), ", ".join(plain_user) or "مفيش"))
    if unknown:
        print("FAIL مسارات غير مصنَّفة: " + ", ".join(unknown)); return 1
    if plain_user:
        print("FAIL حالة مستخدم بنص صريح: " + ", ".join(plain_user)); return 1
    print("PASS"); return 0

sys.exit(main())
