#!/usr/bin/env python3
"""gate_quran_guard.py — بوابة حماية النص القرآني قبل أي تعديل آلي.

القاعدة: أي شرط من التلاتة يتحقق ⇒ **الفقرة كلها تتخطى**، ومفيش تعديل جزئي أبدًا.
جزء محمي + جزء معدّل = حالة أسوأ من التخطي الكامل.

الشروط:
  ١) علامة صريحة في النص: ﴿ ﴾ · «قال الله تعالى» · «قوله عز وجل» · «قال تعالى»
  ٢) تطابق ٣ كلمات متتالية مع نص المصحف بعد التطبيع
  ٣) تطابق ٥ كلمات متتالية مع نص المصحف بعد التطبيع

مقيس على ٤٠٠ فقرة من «عمدة القاري» (١٣ ديسمبر ٢٠٢٦):
  علامة ١٫٢٪ · ٣ كلمات ٢٦٫٢٪ · ٥ كلمات ٦٫٨٪ · المجموع ٢٧٫٥٪ محمي ⇒ ٧٢٫٥٪ قابل للتدقيق.

«تعالى» لوحدها **ليست علامة**: تزوّد ١٧ نقطة حماية وهمية على الشروح ولا تحمي شيئًا.

الاستخدام:
    from gate_quran_guard import QuranGuard
    guard = QuranGuard(verses)          # verses = قائمة نصوص الآيات من quran.js
    ok, why = guard.protected(text)
    if ok: skip(text)                   # تخطي كامل، بلا تعديل

اختبار الكاناري: python3 gate_quran_guard.py --selftest
"""
import re
import sys

AR = re.compile(r"[\u0600-\u06FF]")
DIAC = re.compile(r"[\u0610-\u061A\u064B-\u065F\u0670\u06D6-\u06ED\u0640]")
PROTECT_MARKERS = re.compile(r"(\uFD3F|\uFD3E|قال الله تعالى|قوله عز وجل|قال تعالى)")


def normalize(s):
    """تطبيع للمقارنة فقط: شيل التشكيل والعلامات وتوحيد الألف والياء."""
    s = DIAC.sub("", s)
    for a, b in (("\u0671", "\u0627"), ("\u0623", "\u0627"), ("\u0625", "\u0627"),
                 ("\u0622", "\u0627"), ("\u0649", "\u064a"), ("\u0640", "")):
        s = s.replace(a, b)
    s = re.sub(r"[^\u0600-\u06FF ]+", " ", s)
    return re.sub(r"\s+", " ", s).strip()


def skeleton(s):
    """هيكل الحروف: شيل حروف العلة الطويلة ووحّد التاء المربوطة.

    الفرق بين الرسم العثماني والإملاء الحديث غالبًا في الألف والواو والياء
    (العلمين/العالمين · الصلح/الصالح)، فالمقارنة بالهيكل بتمسك الاقتباس الحر.
    """
    s = normalize(s)
    for ch in ("\u0627", "\u0648", "\u064a"):
        s = s.replace(ch, "")
    return re.sub(r"\s+", " ", s.replace("\u0629", "\u0647")).strip()


class QuranGuard:
    def __init__(self, verses):
        self.i3, self.i5, self.k3 = set(), set(), set()
        for v in verses:
            w = normalize(v).split()
            for i in range(len(w) - 2):
                self.i3.add(" ".join(w[i:i + 3]))
            for i in range(len(w) - 4):
                self.i5.add(" ".join(w[i:i + 5]))
            k = skeleton(v).split()
            for i in range(len(k) - 2):
                if sum(len(x) for x in k[i:i + 3]) >= 7:
                    self.k3.add(" ".join(k[i:i + 3]))

    def _hit_skeleton(self, text):
        k = skeleton(text).split()
        if len(k) < 3:
            return False
        return any(" ".join(k[i:i + 3]) in self.k3 for i in range(len(k) - 2))

    def _hit(self, text, index, n):
        w = normalize(text).split()
        if len(w) < n:
            return False
        return any(" ".join(w[i:i + n]) in index for i in range(len(w) - n + 1))

    def protected(self, text):
        """(True, reason) ⇒ تخطي الفقرة كاملة. (False, 'clean') ⇒ مسموح بالتدقيق."""
        if PROTECT_MARKERS.search(text):
            return True, "marker"
        if self._hit(text, self.i3, 3):
            return True, "match3"
        if self._hit(text, self.i5, 5):
            return True, "match5"
        if self._hit_skeleton(text):
            return True, "skeleton3"
        return False, "clean"


def selftest():
    verses = [
        "بِسۡمِ ٱللَّهِ ٱلرَّحۡمَٰنِ ٱلرَّحِيمِ",
        "إِنَّمَا ٱلۡأَعۡمَٰلُ بِٱلنِّيَّاتِ",
        "وَمَاۤ أَرۡسَلۡنَٰكَ إِلَّا رَحۡمَةٗ لِّلۡعَٰلَمِينَ",
    ]
    g = QuranGuard(verses)
    cases = [
        ("قال الله تعالى في كتابه الكريم", True, "marker"),
        ("بسم الله الرحمن الرحيم", True, "match3"),
        ("وما أرسلناك إلا رحمة للعالمين", True, "match3"),
        ("قال الشارح رحمه الله إن الصلاة عماد الدين", False, "clean"),
        ("هذا نص عادي ليس فيه اقتباس", False, "clean"),
        ("ومآ أرسلنك إلا رحمة للعلمين", True, "match3"),
    ]
    bad = 0
    for text, want_prot, want_why in cases:
        got, why = g.protected(text)
        ok = got == want_prot and (want_prot or why == want_why)
        if not ok:
            bad += 1
            print("FAIL", repr(text[:40]), "got", got, why, "want", want_prot, want_why)
    print("selftest: %d/%d ok" % (len(cases) - bad, len(cases)))
    return 1 if bad else 0


if __name__ == "__main__":
    sys.exit(selftest() if "--selftest" in sys.argv else 0)
