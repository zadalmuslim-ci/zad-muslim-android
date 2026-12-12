#!/usr/bin/env python3
"""تست لأدوات القياس: كل أداة بتتأكد على مدخل معروف، والنتيجة المتوقعة محسوبة يدويًا.

بيشتغل بأمر واحد:  python3 tools/test_perf_tools.py
بيطبع سطر لكل حالة + ملخص. أي فشل = exit 1.

القاعدة اللي بيتأكد منها: رقم غلط أو صفر وهمي أسوأ من رسالة فشل. فكل حالة هنا
بتختبر إن الأداة **بتفشل** على المدخل التالف، مش بس بتنجح على السليم.
"""
import json
import os
import subprocess
import sys
import tempfile

HERE = os.path.dirname(os.path.abspath(__file__))
PY = sys.executable
CASES = []
FAILS = []


class Skip(Exception):
    """حالة مش قابلة للتشغيل هنا (نقص ملف مثلًا) — تتطبع SKIP بسببها، مش PASS ومش FAIL."""


def case(name):
    def deco(fn):
        CASES.append((name, fn))
        return fn
    return deco


def run(args, cwd=None):
    p = subprocess.run([PY] + args, capture_output=True, text=True, cwd=cwd)
    return p.returncode, p.stdout, p.stderr


FRAMESTATS = """Graphics info for pid 1 [com.zadmuslim.app2]:
---PROFILEDATA---
Flags,IntendedVsync,Vsync,OldestInputEvent,NewestInputEvent,HandleInputStart,AnimationStart,PerformTraversalsStart,DrawStart,SyncQueued,IssueDrawCommandsStart,SwapBuffers,FrameCompleted,DequeueBufferDuration,QueueBufferDuration,GpuCompleted
0,1000000000,1000000000,0,0,1000000000,1000000000,1000000000,1000000000,1000000000,1000000000,1010000000,1016000000,1000,1000,0
0,1016666666,1016666666,0,0,1016666666,1016666666,1016666666,1016666666,1016666666,1016666666,1017666666,1018333333,1000,1000,0
1,1033333333,1033333333,0,0,1033333333,1033333333,1033333333,1033333333,1033333333,1033333333,1034333333,1038000000,1000,1000,0
0,1050000000,1050000000,0,0,1050000000,1050000000,1050000000,1050000000,1050000000,1050000000,1051000000,1051500000,1000,1000,0
0,1066666666,1066666666,0,0,1066666666,1066666666,1066666666,1066666666,1066666666,1066666666,1067666666,0,1000,1000,0
---PROFILEDATA---
"""


@case("perf_frames: ٥ إطارات، واحد لسه ما خلصش ⇒ ٤ محسوبة والأرقام معروفة")
def _(tmp):
    p = os.path.join(tmp, "fs.txt")
    open(p, "w").write(FRAMESTATS)
    code, out, _ = run([os.path.join(HERE, "perf_frames.py"), p, "--json"])
    assert code == 0, code
    d = json.loads(out)
    assert d["frames"] == 4, d["frames"]
    assert d["max_ms"] == 16.0, d["max_ms"]
    assert d["janky"] == 0 and d["over_32ms"] == 0, d
    assert d["missed_vsync"] == 1, d["missed_vsync"]


@case("perf_frames: ملف من غير أعمدة ⇒ FAIL و exit 1، مش صفر")
def _(tmp):
    p = os.path.join(tmp, "bad.txt")
    open(p, "w").write("Graphics info\nTotal frames rendered: 0\n")
    code, out, _ = run([os.path.join(HERE, "perf_frames.py"), p])
    assert code == 1, code
    assert "FAIL" in out


@case("perf_frames: لحظة بعد آخر إطار ⇒ open_ms = null مش صفر")
def _(tmp):
    p = os.path.join(tmp, "fs.txt")
    open(p, "w").write(FRAMESTATS)
    code, out, _ = run([os.path.join(HERE, "perf_frames.py"), p, "--after-ns", "9999000000", "--json"])
    assert code == 0, code
    assert json.loads(out)["open_ms"] is None


@case("perf_frames: زمن الفتح = من لحظة اللمس لأول إطار بعدها")
def _(tmp):
    p = os.path.join(tmp, "fs.txt")
    open(p, "w").write(FRAMESTATS)
    code, out, _ = run([os.path.join(HERE, "perf_frames.py"), p, "--after-ns", "1034000000", "--json"])
    assert code == 0, code
    # أول إطار بعد 1034000000 يبدأ عند 1033333333? لا: التالي هو 1050000000 وينتهي 1051500000
    d = json.loads(out)
    assert d["open_ms"] == 17.5, d["open_ms"]


UI = ('<?xml version="1.0" encoding="UTF-8"?><hierarchy rotation="0"><node bounds="[0,0][1080,2400]">'
      '<node text="المصحف بالصفحات" bounds="[100,1000][980,1100]" clickable="true"/>'
      '<node text="المكتبة" bounds="[100,1200][980,1300]" clickable="true"/></node></hierarchy>')


@case("perf_ui: بيلاقي النص العربي ويرجّع مركزه")
def _(tmp):
    p = os.path.join(tmp, "ui.xml")
    open(p, "w").write(UI)
    code, out, _ = run([os.path.join(HERE, "perf_ui.py"), "tap", p, "المصحف بالصفحات"])
    assert code == 0 and out.strip() == "540 1050", (code, out)


@case("perf_ui: نص مش موجود ⇒ exit 1، مش إحداثيات مخترعة")
def _(tmp):
    p = os.path.join(tmp, "ui.xml")
    open(p, "w").write(UI)
    code, out, _ = run([os.path.join(HERE, "perf_ui.py"), "tap", p, "بحث شامل"])
    assert code == 1 and out.strip() == "", (code, out)


def write_results(d, rows, startup=None, info=None):
    os.makedirs(d, exist_ok=True)
    hdr = "scenario\titer\tcommit\tframes\tjank_pct\tover_32ms\tover_32ms_pct\tmissed_vsync\tp50_ms\tp90_ms\tp99_ms\tmax_ms\n"
    open(os.path.join(d, "results.tsv"), "w").write(hdr + "".join(rows))
    if startup:
        open(os.path.join(d, "startup.tsv"), "w").write(
            "scenario\titer\tcommit\ttotal_time_ms\twait_time_ms\n" + "".join(startup))
    if info:
        open(os.path.join(d, "BUILD_INFO.txt"), "w").write(info)


@case("perf_report: الوسيط مش المتوسط، والحكم من الهدف")
def _(tmp):
    a, b = os.path.join(tmp, "a"), os.path.join(tmp, "b")
    write_results(a, [
        "cold_start\t1\tA\t100\t0\t0\t0\t0\t1\t1\t1\t1\n",
        "cold_start\t2\tA\t100\t0\t0\t0\t0\t1\t1\t1\t1\n",
        "cold_start\t3\tA\t100\t0\t0\t0\t0\t1\t1\t1\t1\n",
        "cold_start\t4\tA\t100\t0\t0\t0\t0\t1\t1\t1\t1\n",
        "cold_start\t5\tA\t100\t0\t0\t0\t0\t1\t1\t1\t1\n",
    ], startup=["cold_start\t1\tA\t2000\t2000\n", "cold_start\t2\tA\t2000\t2000\n",
                "cold_start\t3\tA\t2000\t2000\n", "cold_start\t4\tA\t2000\t2000\n",
                "cold_start\t5\tA\t9999\t9999\n"],
        info="commit=AAA\npatches=none\ndevice=Pixel\n")
    code, out, _ = run([os.path.join(HERE, "perf_report.py"), a, "--md"])
    assert code == 0, code
    assert "2000" in out, out            # الوسيط، مش 3599.8
    assert "PASS" in out, out


@case("perf_report: مفيش BUILD_INFO ⇒ SHA_NOT_REPORTED، مش تخمين")
def _(tmp):
    a = os.path.join(tmp, "a")
    write_results(a, ["cold_start\t1\t?\t100\t0\t0\t0\t0\t1\t1\t1\t1\n"])
    code, out, _ = run([os.path.join(HERE, "perf_report.py"), a, "--md"])
    assert code == 0, code
    assert "SHA_NOT_REPORTED" in out, out


@case("perf_report: سيناريو مش مقيس ⇒ «مش مقيس» مش PASS")
def _(tmp):
    a = os.path.join(tmp, "a")
    write_results(a, ["cold_start\t1\tA\t100\t0\t0\t0\t0\t1\t1\t1\t1\n"])
    code, out, _ = run([os.path.join(HERE, "perf_report.py"), a])
    assert code == 0, code
    assert "مش مقيس" in out, out


@case("patch: النص المرجعي اتغيّر ⇒ MISSING و exit 1، مش تطبيق في مكان تاني")
def _(tmp):
    patch = os.path.join(HERE, "..", "patch", "patch_perf.py")
    if not os.path.isfile(patch):
        patch = os.path.join(HERE, "patch_perf.py")
    if not os.path.isfile(patch):
        # في الريبو مفيش مجلد patch/ — الپاتشات بتتطبق قبل ما الملفات دي توصل.
        raise Skip("patch_perf.py مش موجود (الپاتشات اتطبّقت خلاص) — الحالة دي للتطوير بس")
    root = os.path.join(tmp, "tree")
    os.makedirs(os.path.join(root, "app/src/main/java/com/zadmuslim/app2"))
    os.makedirs(os.path.join(root, "tools"))
    open(os.path.join(root, "app/src/main/java/com/zadmuslim/app2/Guard.kt"), "w").write(
        "object Perf {\n    // تعليق اتغيّر\n}\n")
    open(os.path.join(root, "app/build.gradle.kts"), "w").write("// no anchor\n")
    open(os.path.join(root, "tools/perf_limits.json"), "w").write("{}\n")
    code, out, _ = run([patch, root])
    assert code == 1, code
    assert "MISSING" in out or "مش موجود" in out, out


@case("patch: الشجرة السليمة ⇒ تطبيق، والمرة التانية SKIP")
def _(tmp):
    patch = os.path.join(HERE, "..", "patch", "patch_perf.py")
    if not os.path.isfile(patch):
        patch = os.path.join(HERE, "patch_perf.py")
    if not os.path.isfile(patch):
        # في الريبو مفيش مجلد patch/ — الپاتشات بتتطبق قبل ما الملفات دي توصل.
        raise Skip("patch_perf.py مش موجود (الپاتشات اتطبّقت خلاص) — الحالة دي للتطوير بس")
    root = os.path.join(tmp, "tree")
    os.makedirs(os.path.join(root, "app/src/main/java/com/zadmuslim/app2"))
    os.makedirs(os.path.join(root, "tools"))
    open(os.path.join(root, "app/src/main/java/com/zadmuslim/app2/Guard.kt"), "w").write(
        'object Perf {\n    const val SLOW_MS = 300L\n    val last = LinkedHashMap<String, Long>()\n'
        '    fun record(name: String, ms: Long) { last[name] = ms; if (ms > SLOW_MS) ErrLog.log("SLOW", "$name ${ms}ms") }\n}\n')
    open(os.path.join(root, "app/src/main/java/com/zadmuslim/app2/MainActivity.kt"), "w").write(
        '        SelfHeal.install(this)\nLaunchedEffect(Unit) { withFrameNanos { }; NavPerf.firstFrame() }\n'
        'Perf.record("open:" + target.id, (System.nanoTime() - t0) / 1_000_000)\n')
    open(os.path.join(root, "app/build.gradle.kts"), "w").write(
        'val corpusEnv = System.getenv("ZAD_CORPUS")\ndependencies {\n  implementation("x:y:1")\n}\n'
        'android {\n  defaultConfig {\n    buildConfigField("Boolean", "ALLOW_DEBUG_CERT", "false")\n  }\n}\n')
    open(os.path.join(root, "tools/perf_limits.json"), "w").write('{\n  "_unit": "ml",\n  "notes": {}\n}\n')
    code, out, _ = run([patch, root])
    assert code == 0, (code, out)
    assert "OK" in out
    code2, out2, _ = run([patch, root])
    assert code2 == 0, (code2, out2)
    assert "SKIP" in out2 and "OK" not in out2, out2


@case("apk_size_delta: فرق البايتات بالاسم، ومكتبة جديدة في فلتر")
def _(tmp):
    import zipfile
    before = os.path.join(tmp, "a.apk")
    after = os.path.join(tmp, "b.apk")
    with zipfile.ZipFile(before, "w") as z:
        z.writestr("classes.dex", "x" * 1000)
    with zipfile.ZipFile(after, "w") as z:
        z.writestr("classes.dex", "x" * 1000)
        z.writestr("metrics/Perf.class", "y" * 500)
    code, out, _ = run([os.path.join(HERE, "apk_size_delta.py"), before, after])
    assert code == 0, code
    assert "APK_DELTA" in out, out
    assert "+500" in out or "500" in out, out


@case("apk_size_delta: ملف مش موجود ⇒ FAIL مش صفر")
def _(tmp):
    code, out, _ = run([os.path.join(HERE, "apk_size_delta.py"),
                        os.path.join(tmp, "nope.apk"), os.path.join(tmp, "nope2.apk")])
    assert code == 1, code
    assert "FAIL" in out, out


@case("G176: تبعية مش مسجّلة ⇒ FAIL بالاسم؛ ومسجّلة ⇒ PASS بعدد")
def _(tmp):
    import importlib.util
    spec = importlib.util.spec_from_file_location("gl", os.path.join(HERE, "gate_lib_licenses.py"))
    m = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(m)

    bad = os.path.join(tmp, "bad")
    os.makedirs(os.path.join(bad, "tools"))
    os.makedirs(os.path.join(bad, "app"))
    open(os.path.join(bad, "tools/LIB_LICENSES.tsv"), "w").write(
        "# c\nandroidx.compose.ui:ui\tBOM\tApache-2.0\tGoogle Maven\tnone\ty\tpom\n")
    open(os.path.join(bad, "app/build.gradle.kts"), "w").write(
        'dependencies {\n  implementation("com.example:unregistered:1.0")\n}\n')
    open(os.path.join(bad, "tools/deps_tree.txt"), "w").write("")
    v, rep = m.check(bad)
    assert v == "FAIL", (v, rep)
    assert any("com.example:unregistered" in l for l in rep), rep

    good = os.path.join(tmp, "good")
    os.makedirs(os.path.join(good, "tools"))
    os.makedirs(os.path.join(good, "app"))
    open(os.path.join(good, "tools/LIB_LICENSES.tsv"), "w").write(
        "# c\ncom.example:ok\t1.0\tApache-2.0\tMaven Central\tnone\ty\tpom\n")
    open(os.path.join(good, "app/build.gradle.kts"), "w").write(
        'dependencies {\n  implementation("com.example:ok:1.0")\n}\n')
    open(os.path.join(good, "tools/deps_tree.txt"), "w").write("")
    v, rep = m.check(good)
    assert v == "PASS", (v, rep)
    assert any("مفحوصة = 1" in l for l in rep), rep


@case("G177: CAMERA ⇒ FAIL بالاسم؛ نضيف بلا مدموج ⇒ FAIL؛ نضيف بمدموج ⇒ PASS")
def _(tmp):
    import importlib.util
    gs = os.path.join(HERE, "gates.py")
    if not os.path.isfile(gs):
        gs = os.path.join(HERE, "..", "tree", "tools", "gates.py")
    if not os.path.isfile(gs):
        raise Skip("gates.py مش موجود جنب الأدوات — الحالة دي محتاجة الشجرة")
    # gates.py بيستورد موديولات جنبه (gate_common)، فلازم مجلده في sys.path.
    gs_dir = os.path.dirname(os.path.abspath(gs))
    if gs_dir not in sys.path:
        sys.path.insert(0, gs_dir)
    spec = importlib.util.spec_from_file_location("gs", gs)
    g = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(g)
    manifest = ('<manifest xmlns:android="http://schemas.android.com/apk/res/android">{}</manifest>')
    src = "app/src/main/AndroidManifest.xml"

    bad = os.path.join(tmp, "bad")
    os.makedirs(os.path.dirname(os.path.join(bad, src)))
    open(os.path.join(bad, src), "w").write(
        manifest.format('<uses-permission android:name="android.permission.CAMERA"/>'))
    ok, detail = g._g177(bad)
    assert not ok and "CAMERA" in detail, detail

    nomerged = os.path.join(tmp, "nomerged")
    os.makedirs(os.path.dirname(os.path.join(nomerged, src)))
    open(os.path.join(nomerged, src), "w").write(manifest.format(""))
    ok, detail = g._g177(nomerged)
    assert not ok and "MERGED=0" in detail, detail

    good = os.path.join(tmp, "good")
    os.makedirs(os.path.dirname(os.path.join(good, src)))
    open(os.path.join(good, src), "w").write(manifest.format(""))
    merged = os.path.join(good, "app/build/intermediates/merged_manifest/ciTest/AndroidManifest.xml")
    os.makedirs(os.path.dirname(merged))
    open(merged, "w").write(manifest.format('<uses-permission android:name="android.permission.INTERNET"/>'))
    ok, detail = g._g177(good)
    assert ok and "blocked=0" in detail, detail


@case("perf_report: الهدف بيتقرا من perf_limits.json — تغييره بيغيّر الحكم")
def _(tmp):
    a = os.path.join(tmp, "a")
    write_results(a, ["cold_start\t1\tA\t100\t0\t0\t0\t0\t1\t1\t1\t1\n"],
                  startup=["cold_start\t1\tA\t2000\t2000\n"],
                  info="commit=AAA\n")
    lim = os.path.join(tmp, "limits.json")
    open(lim, "w").write('{"targets": {"startup_ms_max": 1500}}')
    code, out, _ = run([os.path.join(HERE, "perf_report.py"), a, "--md", "--limits", lim])
    assert code == 0, code
    assert "FAIL" in out, out          # 2000 > 1500 ⇒ FAIL
    open(lim, "w").write('{"targets": {"startup_ms_max": 2500}}')
    code, out, _ = run([os.path.join(HERE, "perf_report.py"), a, "--md", "--limits", lim])
    assert "PASS" in out, out          # 2000 <= 2500 ⇒ PASS


def main():
    tmp_root = tempfile.mkdtemp(prefix="perftools-")
    skipped = 0
    for i, (name, fn) in enumerate(CASES, 1):
        d = os.path.join(tmp_root, str(i))
        os.makedirs(d, exist_ok=True)
        try:
            fn(d)
            print(f"PASS {name}")
        except Skip as e:
            skipped += 1
            print(f"SKIP {name} — {e}")
        except AssertionError as e:
            FAILS.append((name, str(e)))
            print(f"FAIL {name} — {e}")
        except Exception as e:
            FAILS.append((name, f"{e.__class__.__name__}: {e}"))
            print(f"ERROR {name} — {e.__class__.__name__}: {e}")
    passed = len(CASES) - len(FAILS) - skipped
    print(f"\nPERF_TOOLS ناجح {passed}/{len(CASES)} · متخطّى {skipped} · فشل {len(FAILS)}")
    return 1 if FAILS else 0


if __name__ == "__main__":
    sys.exit(main())
