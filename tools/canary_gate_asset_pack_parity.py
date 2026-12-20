#!/usr/bin/env python3
# © زاد المسلم · 2026
"""كاناري لرسالة gate_asset_pack_parity: الباكات اللي مش بتتفتح لازم تتسمّى، مش «صفر ملف مشترك».

2026-12-13 (تدقيق AI): البوابة كانت بتطبع «صفر ملف مشترك بين assets والباك — مش مقيس» لما كل
الباكات تتخطّى (v3 مقفول بمفتاح). الرسالة كانت بتوحي إن الملفات مش موجودة، والحقيقة إن الباكات
موجودة والقارئ مش بيفتحها — وده بيمنع اللي بيقرا الأحمر إنه يفهم السبب.

الكاناري بيعمل شجرة مؤقتة فيها باك واحد مش مقروء، ويشغّل البوابة، ويتأكد إن الرسالة بتسمّي
السبب الحقيقي («متخطّى») ومش بتقول «صفر ملف مشترك».

  python3 tools/canary_gate_asset_pack_parity.py
"""
import os, subprocess, sys, tempfile

GATE = os.path.join(os.path.dirname(os.path.abspath(__file__)), "gate_asset_pack_parity.py")


def main():
    with tempfile.TemporaryDirectory() as tmp:
        assets = os.path.join(tmp, "app", "src", "main", "assets")
        os.makedirs(assets)
        with open(os.path.join(assets, "broken.pack"), "wb") as f:
            f.write(b"not a zpk pack at all")
        p = subprocess.run([sys.executable, GATE, tmp], capture_output=True, text=True)
        out = p.stdout + p.stderr
        print(out.strip())
        bad = []
        if p.returncode != 1:
            bad.append("البوابة لازم تفضل FAIL (مش قادرة تثبت التطابق) — رجعت %d" % p.returncode)
        if "متخطّى" not in out:
            bad.append("الرسالة مش بتسمّي الباكات المتخطّية")
        if "صفر ملف مشترك" in out:
            bad.append("الرسالة القديمة المضللة رجعت")
        if bad:
            print("CANARY FAIL: " + " · ".join(bad))
            return 1
        print("CANARY PASS: الرسالة بتسمّي السبب الحقيقي والحكم فضل FAIL")
        return 0


if __name__ == "__main__":
    sys.exit(main())
