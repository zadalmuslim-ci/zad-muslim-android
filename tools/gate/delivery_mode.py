# © زاد المسلم · 2026
"""حالات بوابة التقييس التلاتة — القاعدة اللي حددها main في 2026-12-13.

    ١) مفيش موديل في المسار خالص            ⇒ **N/A** بسطر مكتوب. لا SKIP ولا FAIL.
    ٢) موديل في المسار وإعداداته موجودة      ⇒ **يقيس فعلًا**: PASS أو FAIL.
    ٣) موديل في المسار وإعداداته ناقصة       ⇒ **FAIL في التسليم · SKIP في العادي**.

السبب: بوابة بتحمر على حاجة مش موجودة بتعلّم الناس إن الأحمر عادي، وأول ما يبقى فيه عيب حقيقي
محدش بيبص. البوابة اللي بتحمر دايمًا أسوأ من مفيش بوابة.
"""
import os
import re

PROVIDER = re.compile(
    r'(generativelanguage\.googleapis\.com|openai\.com|api\.openai|anthropic\.com|'
    r'DIALECT_ENDPOINT|OPENROUTER|mistral\.ai|huggingface\.co|groq\.com)')
UI_TEXT = re.compile(r'(res/values|res/raw|strings\.xml|ui_text|AppShareTexts|ApkShareTexts)')


def is_delivery(tree='.'):
    """الشجرة اللي فيها `.ship/release` بتبني نسخة التسليم."""
    return os.path.exists(os.path.join(tree, '.ship', 'release'))


def model_touches_ui_text(tree='.'):
    """هل فيه سكربت في الشجرة بينادي مزوّد على نص واجهة؟ (شرط الحالة ٢ و٣)"""
    roots = [os.path.join(tree, 'tools'), os.path.join(tree, 'scripts')]
    # 2026-12-13 (مقاس): أول نسخة من الدالة طابقت **نفسها** — الملف ده فيه أنماط المزوّد وأنماط نص
    # الواجهة كنصوص، فالفحص لقى نفسه وقال «فيه موديل في المسار». البوابات نفسها مش خط إنتاج، فبتتشال.
    _gate_dir = os.path.join(tree, 'tools', 'gate')
    for root in roots:
        for dirpath, _dirs, files in os.walk(root):
            if '__pycache__' in dirpath or os.path.abspath(dirpath).startswith(os.path.abspath(_gate_dir)):
                continue
            for fn in files:
                if not fn.endswith(('.py', '.sh', '.kt')):
                    continue
                p = os.path.join(dirpath, fn)
                try:
                    txt = open(p, encoding='utf-8', errors='ignore').read()
                except OSError:
                    continue
                if PROVIDER.search(txt) and UI_TEXT.search(txt):
                    return p
    return None


def na_or_fail(reason, tree='.', gate=''):
    """الحالة ١: البوابة مش منطبقة. تطبع N/A بسطر مكتوب وترجّع 0 — الأحمر هنا كذب."""
    print('N/A — %s: %s — البوابة مش منطبقة (صفر موديل في المسار)' % (gate or 'gate', reason))
    return 0


def skip_or_fail(reason, tree='.', gate=''):
    """الحالة ٣: موديل في المسار وإعداداته ناقصة. FAIL في التسليم، SKIP في العادي."""
    if is_delivery(tree):
        print('FAIL — %s: %s (وضع التسليم: بوابة ما قاستش حاجة = مجهول، والمجهول مرفوض)' % (gate or 'gate', reason))
        return 1
    print('SKIP — %s (رن عادي): %s' % (gate or 'gate', reason))
    return 0
