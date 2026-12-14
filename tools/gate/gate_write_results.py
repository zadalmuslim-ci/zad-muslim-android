#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""G212 — نتيجة الكتابة: مفيش حفظ فاشل بيتبلع.

العطل اللي بتمنعه (جرد 2026-12-13، أخطر عيب في الشجرة):
`CryptoStore.writeWait/writeNow/write` بترجّع `Boolean` — `false` = البايتات مش على القرص. و`UserData.put`
كانت بتناديها جوه `Guard.safe("ud-write:$id", false) { … }` و**ترمي** النتيجة، ونوعها `Unit`؛ وبالتالي
`add`/`removeAt`/`setFlag`/`setInput` كلهم `Unit`. النتيجة: صفر مكان في التطبيق يقدر يعرف إن الحفظ فشل.
المستخدم بيضيف ورد أو ذكر أو ملاحظة، الشاشة بتعرضه، وبعد إعادة التشغيل بيروح — بلا رسالة وبلا سجل.

البوابة بتقيس تلات قواعد (كلها صفر تسامح، بلا ملف استثناءات):

  W1  أي `Guard.safe`/`Guard.attempt` هدّافها (fallback) مش `Unit` ⇒ نتيجتها لازم تستهلك.
      الهدّاف `Unit` مسموح: مفيش قيمة فشل تتوه. النتيجة المرمية جوه جسم دالة `Unit` = FAIL بالاسم.

  W2  أي دالة بترجّع `Boolean` وبتحفظ (جسمها بينادي `CryptoStore.write*` أو `AtomicIo.write*`)
      ⇒ كل نداء ليها في `app/src/main` لازم يستهلك النتيجة. `if (!X(...))` استهلاك.

  W3  نقطة الاختناق موجودة: `CryptoStore.commit` بتبلّغ `WriteFaults.fail` عند الفشل، والعدّاد
      ظاهر للمستخدم (`WriteFaults.line` في تقرير الفحص، و`WriteFaults.lineOrNull` في شاشة الفحص).
      من غير W3 المسارات اللي بتكتب على خيط في الخلفية (`writeAsync`) تفضل بلا مستدعي يقرا نتيجتها.

الاستخدام:
  python3 tools/gate/gate_write_results.py --tree .
  python3 tools/gate/gate_write_results.py --tree . --selftest
"""
import argparse
import pathlib
import re
import shutil
import sys
import tempfile

MAIN = "app/src/main/java/com/zadmuslim/app2"
WRITE_APIS = ("CryptoStore.writeWait(", "CryptoStore.writeNow(", "CryptoStore.write(",
              "AtomicIo.writeText(", "AtomicIo.write(")
CALL = re.compile(r"\bGuard\s*\.\s*(safe|attempt)\s*\(")
FUN_HEAD = re.compile(r"\bfun\s+(?:<[^>]*>\s*)?([A-Za-z_]\w*)\s*\(")


def mask_code(text):
    """بايت لكل حرف: 1 = كود، 0 = تعليق أو نص. النداء اللي جوه تعليق أو نص مش نداء."""
    n = len(text)
    m = bytearray(b"\x01") * n
    i = 0
    while i < n:
        if text.startswith("//", i):
            j = text.find("\n", i)
            j = n if j < 0 else j
            m[i:j] = b"\x00" * (j - i)
            i = j
        elif text.startswith("/*", i):
            depth, j = 0, i
            while j < n:
                if text.startswith("/*", j):
                    depth += 1
                    j += 2
                    continue
                if text.startswith("*/", j):
                    depth -= 1
                    j += 2
                    if depth == 0:
                        break
                    continue
                j += 1
            m[i:min(j, n)] = b"\x00" * (min(j, n) - i)
            i = j
        elif text.startswith('"""', i):
            j = text.find('"""', i + 3)
            j = n if j < 0 else j + 3
            m[i:j] = b"\x00" * (j - i)
            i = j
        elif text[i] == '"':
            j = i + 1
            while j < n:
                if text[j] == "\\":
                    j += 2
                    continue
                if text[j] == '"' or text[j] == "\n":
                    break
                j += 1
            m[i:min(j + 1, n)] = b"\x00" * (min(j + 1, n) - i)
            i = j + 1
        elif text[i] == "'":
            j = i + 1
            while j < n:
                if text[j] == "\\":
                    j += 2
                    continue
                if text[j] == "'":
                    break
                j += 1
            m[i:min(j + 1, n)] = b"\x00" * (min(j + 1, n) - i)
            i = j + 1
        else:
            i += 1
    return m


def close_paren(text, mask, i):
    d = 0
    n = len(text)
    while i < n:
        if mask[i]:
            if text[i] == "(":
                d += 1
            elif text[i] == ")":
                d -= 1
                if d == 0:
                    return i + 1
        i += 1
    return n


def close_brace(text, mask, i):
    d = 0
    n = len(text)
    while i < n:
        if mask[i]:
            if text[i] == "{":
                d += 1
            elif text[i] == "}":
                d -= 1
                if d == 0:
                    return i + 1
        i += 1
    return n


def skip_ws(text, mask, i):
    n = len(text)
    while i < n and (text[i].isspace() or not mask[i]):
        i += 1
    return i


def prev_sig(text, mask, i):
    j = i - 1
    while j >= 0 and (text[j].isspace() or not mask[j]):
        j -= 1
    return text[j] if j >= 0 else ""


def prev_word(text, mask, i):
    j = i - 1
    while j >= 0 and (text[j].isspace() or not mask[j]):
        j -= 1
    end = j + 1
    while j >= 0 and mask[j] and (text[j].isalnum() or text[j] == "_"):
        j -= 1
    return text[j + 1:end]


def block_head(text, mask, brace_at):
    """نص رأس البلوك اللي بيبدأ عند `{` — من آخر `{`/`}`/`;`/سطر جديد قبله."""
    j = brace_at - 1
    while j >= 0:
        if mask[j] and text[j] in "{};":
            break
        if text[j] == "\n" and mask[j]:
            # سطر جديد بيقطع الرأس بس لو اللي قبله مش استمرار لسيجنتشر (سطر بينتهي بـ, أو = أو ()
            k = j - 1
            while k >= 0 and text[k].isspace():
                k -= 1
            if k < 0 or text[k] not in ",(=->+&|:":
                break
        j -= 1
    return text[j + 1:brace_at]


def unit_body(head):
    """جسم دالة نوعها `Unit` (أو بلا نوع مُعلن)؟ الرأس فيه `fun` وما فيهوش نوع رجوع."""
    if not FUN_HEAD.search(head):
        return False, None
    name = FUN_HEAD.search(head).group(1)
    # نوع الرجوع = اللي بعد آخر `)` قبل `{`
    close = head.rfind(")")
    tail = head[close + 1:] if close >= 0 else ""
    tail = tail.strip()
    if tail.startswith(":"):
        declared = tail[1:].strip()
        return (declared == "Unit" or declared == ""), name
    return True, name


def when_is_expression(text, mask, pos):
    """الـ`when` اللي بيحتوي [pos] — تعبير (قيم فروعه مستهلكة) ولا بيان (مترمية)؟"""
    k = text.rfind("when", 0, pos)
    if k < 0:
        return False
    j = k - 1
    while j >= 0 and (text[j].isspace() or not mask[j]):
        j -= 1
    if j < 0:
        return False
    if text[j] in "=(,:":
        return True
    if text[j] == ">" and text[max(0, j - 1):j + 1].endswith("->"):
        return True
    return text[max(0, j - 5):j + 1] == "return"


def discarded(text, mask, start, end, after):
    """هل قيمة التعبير اللي بيبدأ عند start وبيخلص عند end بتترمي؟"""
    nxt = text[after] if after < len(text) else ""
    pv = prev_sig(text, mask, start)
    pw = prev_word(text, mask, start)
    # سطر جديد + الرمز اللي قبله مش عامل بيوصّل التعبير ⇒ بيان جديد، مش تكملة.
    # (من غير القاعدة دي `val v = …()` في سطر وبعده `Guard.safe(…)` كان بيتقري «تكملة» — قياس غلط.)
    if pv not in "=([,+*/%<>&|?:-.":
        j = start - 1
        while j >= 0 and not mask[j]:
            j -= 1
        k = start - 1
        if k >= 0 and mask[k] and not text[k].isspace():
            pass
        else:
            while k >= 0 and (text[k].isspace() or not mask[k]):
                k -= 1
            if k >= 0 and "\n" in text[k + 1:start]:
                pv = "{"
    # 2026-12-14: ذيل فرع `when` (`1 -> write()`). الحرف اللي قبله `>` من `->`، وكان بيتقرا
    # «معامل» فيعدّي. القيمة مستهلكة لو الـ`when` نفسه تعبير (متسنّد/مرجَّع)، ومترمية لو بيان.
    if pv == ">" and re.search(r"->\s*$", text[max(0, start - 12):start]):
        return (not when_is_expression(text, mask, start)), "when-branch-tail"
    if pv in "=(,[!+-*/%<>&|?:" or pw in ("return", "else", "in", "by", "and", "or",
                                         "if", "while", "when", "require", "check"):
        return False, "operand"
    if nxt == ".":
        return False, "member"
    # 2026-12-14: `UserData.add(...) -> { ... }` شرط فرع في `when` — القيمة هي الاختبار، مستهلكة.
    # (الإنذار الكاذب كان بيقول «statement-then-more» والشرط بعده `->` مباشرة.)
    if text.startswith("->", after):
        return False, "when-condition"
    if nxt in "),?:+" or text.startswith("&&", after) or text.startswith("||", after) \
            or text.startswith("==", after) or text.startswith("!=", after):
        return False, "operand-after"
    if pv not in "{};>" and pv != "":
        return False, "operand-before:" + pv
    # بيان مستقل، وبعده بيان تاني ⇒ القيمة اتوهت أكيد (حتى جوّه لامبدا).
    if nxt != "}":
        return True, "statement-then-more"
    # آخر تعبير في بلوك: لو البلوك جسم دالة Unit ⇒ القيمة اتوهت.
    if nxt == "}":
        brace = text.rfind("{", 0, start)
        # البلوك المباشر اللي بيقفل عند nxt
        depth = 0
        j = after
        while j >= 0:
            if mask[j]:
                if text[j] == "}":
                    depth += 1
                elif text[j] == "{":
                    depth -= 1
                    if depth == 0:
                        brace = j
                        break
            j -= 1
        head = block_head(text, mask, brace) if brace >= 0 else ""
        # 2026-12-14: لامبدا نتيجتها **بترجع** لدالة بترجّع قيمة (`Guard.safe(...) { write() }`)
        # مش كتابة صامتة — القيمة بتوصل للمستدعي. القاعدة دي اتزادت بعد ما التوسيع طلّع
        # إنذارين كاذبين (`AdhanPrefs.kt:43` · `PaperTone.kt:73`) والكود فيهم سليم.
        if any(h in head for h in VALUE_LAMBDAS):
            return False, "value-lambda"
        # نفس القاعدة بلا قايمة أسماء: لو البلوك لامبدا (اللي قبله نداء) والمستقبِل بيرجّع قيمة
        # (زي `Guard.safe` بهدف مش `Unit`) ⇒ اللامبدا بتبعت نتيجتها بره، مش بتترمي.
        if "Guard.safe(" in head and "Unit" not in head.split("Guard.safe(", 1)[1]:
            return False, "value-lambda"
        is_unit, _ = unit_body(head)
        return is_unit, "statement-in-" + ("unit-fun" if is_unit else "lambda")
    return True, "statement"



def fallback_of(text, mask, start, end):
    """الوسيط التاني في `Guard.safe(tag, fallback) { … }`."""
    inner_start = start + text[start:end].find("(") + 1
    d = 0
    for k in range(inner_start, end):
        if not mask[k]:
            continue
        ch = text[k]
        if ch in "([{":
            d += 1
        elif ch in ")]}":
            if d == 0:
                return ""
            d -= 1
        elif ch == "," and d == 0:
            return text[k + 1:end].split("\n")[0].strip()
    return ""


def scan_w1(tree):
    """كل نداء Guard.safe/attempt نتيجته مرمية جوه جسم دالة Unit وهدّافها مش Unit."""
    bad, calls = [], 0
    for p in sorted((tree / MAIN).glob("*.kt")):
        text = p.read_text(encoding="utf-8", errors="replace")
        mask = mask_code(text)
        for m in CALL.finditer(text):
            st = m.start()
            if not mask[st]:
                continue
            calls += 1
            end = close_paren(text, mask, m.end() - 1)
            j = skip_ws(text, mask, end)
            if j < len(text) and mask[j] and text[j] == "{":
                end = close_brace(text, mask, j)
            after = skip_ws(text, mask, end)
            fb = fallback_of(text, mask, st, end)
            if fb.startswith("Unit"):
                continue
            gone, why = discarded(text, mask, st, end, after)
            if gone:
                line = text.count("\n", 0, st) + 1
                bad.append("%s:%d Guard.%s(fallback=%s) نتيجته مرمية (%s)"
                           % (p.name, line, m.group(1), fb[:24], why))
    return bad, calls


HOST = re.compile(r"^(?:object|class|interface)\s+(\w+)", re.M)


def host_of(text, at):
    """اسم الـobject/class اللي بيحتوي الدالة عند الموضع `at` — النداء بيتطابق بالمستقبِل،
    مش بالاسم لوحده: `o.write(buf, 0, n)` على OutputStream مش `CryptoStore.write`."""
    name = None
    for m in HOST.finditer(text, 0, at):
        name = m.group(1)
    return name


# قنوات نتيجة الكتابة. الاتنين بيتحفظوا: `Boolean` (نجح/فشل) و`String?` (null = اتكتب ·
# نص = سبب الرفض اللي المستخدم بيقراه). بوابة بتشوف نوع واحد بس = ٢٩ كتابة صامتة عاشت في الشجرة
# (مقاس ٢٠٢٦-١٢-١٤: `Store.setResume` بترجّع `String?` و٣ نداءات ليها كانت بترمي النتيجة،
# وG212 ما شافتهاش لأنها كانت بتدور على `Boolean` بس).
RESULT_TYPES = ("Boolean", "String?")
# دوال بتبعت نتيجة اللامبدا بره (نتيجة اللامبدا بتوصل للمستدعي، مش بتترمي).
# **`Guard.safe` مش في القايمة عن قصد**: هدفه ممكن يكون `Unit` والنتيجة بتترمي فعلًا.
# القاعدة بتاعته في [discarded] بتفحص الهدف نفسه (Unit ولا لأ) — القايمة العامة بتعميه.
VALUE_LAMBDAS = ("runCatching", ".let(", ".also(", ".apply(", ".use(", ".map(", ".fold(", "mapNotNull(")


def write_functions(tree, types=RESULT_TYPES):
    """دوال بتحفظ وبترجّع نتيجة (Boolean · String?) — من الشجرة نفسها، مش قايمة بالإيد.
    (المستقبِل، الاسم، نوع النتيجة).

    **التدفّق مش قايمة:** دالة بتكتب مباشرة (`CryptoStore.write*`) أو بتنادي دالة كاتبة
    (`Store.persistNow`) هي كاتبة برضه. من غير التدفّق ده، `Store.setResume` (بترجّع `String?`
    وبتحفظ عبر `persistNow`) ما كانتش هتتشاف — و٣ نداءات ليها كانوا بيرموا نتيجتها.
    """
    funcs = []          # (host, name, kind, body)
    for p in sorted((tree / MAIN).glob("*.kt")):
        text = p.read_text(encoding="utf-8", errors="replace")
        mask = mask_code(text)
        for m in FUN_HEAD.finditer(text):
            if not mask[m.start()]:
                continue
            stop = len(text)
            for ch in "{=":
                k = text.find(ch, m.end())
                if k >= 0:
                    stop = min(stop, k)
            head = text[m.start():stop]
            if ")" not in head:
                continue
            tail = head[head.rfind(")") + 1:].strip()
            if not tail.startswith(":"):
                continue
            kind = next((t for t in types if tail.replace(" ", "").startswith(":" + t.replace(" ", ""))), None)
            if kind is None:
                continue
            if stop < len(text) and text[stop] == "{":
                body = text[stop:close_brace(text, mask, stop)]
            else:
                eol = text.find("\n", stop)
                body = text[stop:(len(text) if eol < 0 else eol)]
            host = host_of(text, m.start())
            if host:
                funcs.append((host, m.group(1), kind, body))

    writers = set(n for (_h, n, _k, b) in funcs if any(w in b for w in WRITE_APIS))
    for _ in range(6):                     # تثبيت: دالة بتنادي كاتب بتبقى كاتبة
        grew = False
        for (_h, n, _k, b) in funcs:
            if n in writers:
                continue
            if any(re.search(r"\b" + re.escape(w) + r"\s*\(", b) for w in writers):
                writers.add(n); grew = True
        if not grew:
            break
    return set((h, n, k) for (h, n, k, _b) in funcs if n in writers)


def scan_w2(tree, writers):
    bad = []
    sites = 0
    for p in sorted((tree / MAIN).glob("*.kt")):
        text = p.read_text(encoding="utf-8", errors="replace")
        mask = mask_code(text)
        for host, name, kind in sorted(writers):
            for m in re.finditer(r"\b" + re.escape(host) + r"\s*\.\s*" + re.escape(name) + r"\s*\(", text):
                if not mask[m.start()]:
                    continue
                st = m.start()
                while st > 0 and mask[st - 1] and (text[st - 1].isalnum() or text[st - 1] in "_."):
                    st -= 1
                sites += 1
                end = close_paren(text, mask, m.end() - 1)
                after = skip_ws(text, mask, end)
                gone, why = discarded(text, mask, st, end, after)
                if gone:
                    line = text.count("\n", 0, st) + 1
                    bad.append("%s:%d %s(...) [%s] نتيجتها مرمية (%s)" % (p.name, line, name, kind, why))
    return bad, sites


SYNTHETIC_MARK = "tools/SYNTHETIC_TREE.txt"


def scan_w3(tree):
    """نقطة الاختناق موجودة وظاهرة. الشجرة المصنوعة (selftest) مالهاش مصادر التطبيق —
    W3 مش مقيسة عليها، والكاناري بيقيس W1 على العيب المزروع (وده اللي بيتثبت)."""
    if (tree / SYNTHETIC_MARK).is_file():
        return []
    bad = []
    sec = tree / MAIN / "Security.kt"
    if not sec.is_file():
        bad.append("Security.kt مش موجود — نقطة الاختناق مش مقيسة")
    else:
        text = sec.read_text(encoding="utf-8", errors="replace")
        if "WriteFaults.fail(" not in text:
            bad.append("CryptoStore.commit مش بتبلّغ WriteFaults — المسارات اللي على خيط في الخلفية هتفضل صامتة")
    rep = tree / MAIN / "Guard.kt"
    if not rep.is_file() or "WriteFaults.line(" not in rep.read_text(encoding="utf-8", errors="replace"):
        bad.append("العدّاد مش في تقرير الفحص (Guard.kt: StatusReport.fullReport)")
    scr = tree / MAIN / "SelfCheckScreen.kt"
    if not scr.is_file() or "WriteFaults.lineOrNull(" not in scr.read_text(encoding="utf-8", errors="replace"):
        bad.append("العدّاد مش ظاهر على شاشة الفحص (SelfCheckScreen.kt)")
    return bad


def verdict(tree):
    if not (tree / MAIN).is_dir():
        # الشجرة المصنوعة (selftest) مالهاش مصادر التطبيق — البوابة مش مقيسة، والكاناري بيزرع
        # الملفات اللي بيقيسها فبيتحمر على العيب المزروع، مش على غياب الملفات.
        return [], 0, 0, []
    bad1, calls = scan_w1(tree)
    writers = write_functions(tree)
    bad2, sites = scan_w2(tree, writers)
    bad3 = scan_w3(tree)
    return bad1 + bad2 + bad3, calls, sites, sorted(writers)


def selftest():
    tmp = pathlib.Path(tempfile.mkdtemp())
    try:
        d = tmp / MAIN
        d.mkdir(parents=True)
        # أساس سليم: نقطة اختناق + عدّاد ظاهر + دالة بترجّع نتيجتها + نداء بيستهلكها
        (d / "Security.kt").write_text(
            'object CryptoStore { fun commit(n: String): Boolean { if (!ok) WriteFaults.fail(n); return ok } }\n',
            encoding="utf-8")
        (d / "Guard.kt").write_text('object StatusReport { fun f() = WriteFaults.line() }\n', encoding="utf-8")
        (d / "SelfCheckScreen.kt").write_text('fun s() = WriteFaults.lineOrNull()\n', encoding="utf-8")
        (d / "UserData.kt").write_text(
            "object UserData {\n"
            "    fun put(id: String): Boolean {\n"
            "        return Guard.safe(\"ud-write:$id\", false) { CryptoStore.writeWait(id) }\n"
            "    }\n"
            "    fun add(id: String) {\n"
            "        if (!put(id)) println(\"failed\")\n"
            "    }\n"
            "}\n", encoding="utf-8")
        clean, _, _, _ = verdict(tmp)
        ok_clean = not clean

        # (١) الهدّاف مش Unit ونتيجته مرمية جوه دالة Unit ⇒ لازم تحمر
        (d / "Silent.kt").write_text(
            "object Silent {\n"
            "    fun put(id: String) {\n"
            "        Guard.safe(\"ud-write:$id\", false) { CryptoStore.writeWait(id) }\n"
            "    }\n"
            "}\n", encoding="utf-8")
        bad1, _, _, _ = verdict(tmp)
        caught_silent = any("Silent.kt" in b for b in bad1)

        # (٢) نداء دالة بترجّع Boolean نتيجته مرمية ⇒ لازم تحمر
        (d / "Silent.kt").unlink()
        (d / "Screen.kt").write_text(
            "fun screen() {\n"
            "    UserData.put(\"x\")\n"
            "}\n", encoding="utf-8")
        bad2, _, _, _ = verdict(tmp)
        caught_call = any("Screen.kt" in b for b in bad2)

        # (٣) نقطة الاختناق مشيالة ⇒ لازم تحمر
        (d / "Screen.kt").unlink()
        (d / "Security.kt").write_text(
            'object CryptoStore { fun commit(n: String): Boolean { return ok } }\n', encoding="utf-8")
        bad3, _, _, _ = verdict(tmp)
        caught_choke = any("WriteFaults" in b for b in bad3)

        ok = ok_clean and caught_silent and caught_call and caught_choke
        print("selftest: clean=%s silent_write=%s ignored_call=%s choke_point=%s"
              % (ok_clean, caught_silent, caught_call, caught_choke))
        print("verdict=" + ("PASS" if ok else "FAIL"))
        return 0 if ok else 1
    finally:
        shutil.rmtree(tmp, ignore_errors=True)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--tree", default=".")
    ap.add_argument("--selftest", action="store_true")
    a = ap.parse_args()
    if a.selftest:
        return selftest()
    tree = pathlib.Path(a.tree).resolve()
    bad, calls, sites, writers = verdict(tree)
    for b in bad:
        print("FAIL " + b)
    print("scanned_calls=%d bool_write_funs=%d bool_write_sites=%d violations=%d"
          % (calls, len(writers), sites, len(bad)))
    # 2026-12-13 (طلب main، R20): صفر نداء مقيس = القياس مش حاصل. البوابة كانت بتقول PASS
    # على شجرة فاضية، و«بوابة بتعدّي على صفر مدخلات» مش بوابة.
    if calls == 0:
        print("FAIL صفر نداء كتابة مقيس — القياس مش حاصل (شجرة فاضية أو مشروع مش موجود)")
        print("verdict=FAIL")
        return 1
    print("verdict=" + ("PASS" if not bad else "FAIL"))
    return 0 if not bad else 1


if __name__ == "__main__":
    sys.exit(main())
