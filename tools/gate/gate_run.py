#!/usr/bin/env python3
"""يشغّل البوابتين على شجرة ويطبع السطور التلاتة.

exit: 0 = مفيش فرق ومفيش هجمة عدّت · 1 = في فرق حقيقي (أو هجمة عدّت) · 2 = مفيش --baseline، يعني مفيش مقارنة أصلاً

ليه ٢ مش ٠: قبل كده كان بيرجع ٠ في الحالتين، وده خلّى حذف ملف محتوى ١.٤ ميجا يطلع verdict=PASS.
السطر بيفرّق بين «مفيش حاجة اتغيّرت» و«مفيش حاجة اتقارنت».
"""
import os, sys, argparse, subprocess, json
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import gate_core as G


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--tree', required=True)
    ap.add_argument('--baseline', default=None)
    a = ap.parse_args()
    rc = 0
    cur = G.scan(a.tree)
    dup_files = sum(len(v) - 1 for v in cur['dups'].values())
    dup_bytes = 0
    for v in cur['dups'].values():
        sizes = sorted((os.path.getsize(os.path.join(a.tree, p)) for p in v), reverse=True)
        dup_bytes += sum(sizes[1:])
    print(f"SPACE:   recovered={dup_bytes/1048576:.2f} MiB · size={cur['size']/1048576:.1f} MiB · dup_files={dup_files} · orphan_files={len(cur['orphans'])}")
    if not a.baseline:
        # السطر ده مقصود: صفر هنا معناه «مفيش حاجة اتقارنت»، مش «مفيش حاجة اتغيّرت»
        print(f"CONTENT: books={len(cur['books'])} · words_total={sum(cur['books'].values())} · no baseline, nothing compared")
        print("CONTENT VERDICT: NOT MEASURED — pass --baseline FILE; dropped=0 here would mean 'nothing was looked at', not 'nothing changed'")
        rc = 2
    else:
        base = json.load(open(a.baseline, encoding='utf-8'))
        fails = G.compare(base, cur)
        dropped = sum(1 for k, d in fails if k in ('words_dropped', 'book_missing'))
        changed = sum(1 for k, d in fails if k in ('md5_changed', 'file_missing'))
        print(f"CONTENT: books={len(cur['books'])} · words_total={sum(cur['books'].values())} · dropped={dropped} · changed_files={changed} · baseline={a.baseline}")
        if dropped or changed:
            print(f"CONTENT VERDICT: FAIL — {dropped + changed} change(s) against {a.baseline}")
            for k, d in fails[:20]:
                print(f"  {k}: {d}")
            if len(fails) > 20:
                print(f"  … و{len(fails) - 20} كمان")
            rc = 1
        else:
            print("CONTENT VERDICT: PASS — no book lost a word, no pinned file changed")
    p = subprocess.run([sys.executable, os.path.join(os.path.dirname(os.path.abspath(__file__)), 'gate_selftest.py')], capture_output=True, text=True)
    print(p.stdout.strip() or 'GATE:    (gate_selftest.py printed nothing)')
    if p.returncode != 0:
        if not p.stdout.strip():
            print(p.stderr.strip()[:2000])
        print("SELFTEST VERDICT: FAIL — the comparison missed a planted defect, so a green CONTENT line means nothing")
        rc = 1
    return rc


if __name__ == '__main__':
    sys.exit(main())
