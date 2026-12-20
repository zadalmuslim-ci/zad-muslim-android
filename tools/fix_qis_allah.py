#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""إصلاح بمصدر: إعادة كلمة «الله» التي ضاعت في نسخة ويكي مصدر من «قصص الأنبياء».

الموضع (الجزء الثاني، مرة واحدة):
  «عن أبي ذر أن رسول {{صل}} قام بهذه الآية الكريمة ليلة حتى أصبح»
  ⇒ «عن أبي ذر أن رسول الله {{صل}} قام بهذه الآية الكريمة ليلة حتى أصبح»

الشاهد: سنن النسائي، كتاب التهجد، ١٠١٠ / ١٠ / ٦٠٦ في `data/had_nasai.js`:
  «سمعت أبا ذر يقول: قام النبي ﷺ حتى إذا أصبح بآية، والآية: ﴿إن تعذبهم فإنهم عبادك…﴾».
ونص ويكي مصدر نفسه (revid 304708) يحمل الموضع نفسه بالصيغة الصحيحة «رسول الله {{صل}} قام» في مكان آخر،
فالسقطة في النسخة الرقمية لا في التطبيق.

التشغيل: python3 tools/fix_qis_allah.py            # يطبّق ويتحقق
        python3 tools/fix_qis_allah.py --check      # يفحص فقط، لا يكتب
"""
import hashlib, os, sys

ROOT = os.environ.get("ZAD_ROOT") or os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
P = os.path.join(ROOT, "app/src/main/assets/vol/data/qis.js")
OLD = "أن رسول {{صل}} قام بهذه الآية"
NEW = "أن رسول الله {{صل}} قام بهذه الآية"
SHA_BEFORE = "55578aa71e3256957713ab4e3a437d2b8d06481883a4e7d2132e09df39704785"
SHA_AFTER = "288973a5f9e9a7d9789f88bfbb7bf7cc918e32c4eb6932e0cfbeba711e9cbb6b"

def sha(b):
    return hashlib.sha256(b).hexdigest()

def main():
    check = "--check" in sys.argv
    b = open(P, "rb").read()
    s = b.decode("utf-8")
    have_old, have_new = s.count(OLD), s.count(NEW)
    print(f"الملف: {P}")
    print(f"  الحجم {len(b)} بايت · سطر واحد · sha256 {sha(b)}")
    print(f"  الموضع القديم (بلا «الله»): {have_old} · الموضع الجديد (بـ«الله»): {have_new}")
    if have_new == 1 and have_old == 0:
        print("  الحالة: مطبَّق بالفعل — لا شيء يُعمل.")
        print(f"  المتوقع بعد الإصلاح: {SHA_AFTER} · الموجود: {sha(b)} · مطابق: {sha(b) == SHA_AFTER}")
        return 0
    if have_old != 1:
        print(f"FAIL: الموضع القديم ظهر {have_old} مرة، والمتوقع مرة واحدة — لم يُكتب شيء.")
        return 1
    if check:
        print("  --check: الفحص سليم، والتعديل لم يُطبَّق.")
        return 0
    before_markers = s.count("{{صل}}")
    s2 = s.replace(OLD, NEW)
    assert s2.count("{{صل}}") == before_markers, "عدد الوسوم تغيّر — توقف"
    open(P, "w", encoding="utf-8").write(s2)
    after = open(P, "rb").read()
    print(f"  طُبِّق: ٥ حروف أُضيفت · الوسوم {before_markers} كما هي")
    print(f"  sha256 قبل {SHA_BEFORE} · بعد {sha(after)} · مطابق للمتوقع: {sha(after) == SHA_AFTER}")
    return 0 if sha(after) == SHA_AFTER else 1

if __name__ == "__main__":
    sys.exit(main())
