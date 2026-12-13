# © زاد المسلم · 2026
"""وضع التسليم: الشجرة اللي فيها `.ship/release` بتبني نسخة التسليم.

قاعدة main (2026-12-13): أي بوابة معتمدة على متغيّرات خارجية ⇒ **SKIP في رن عادي · FAIL في رن التسليم**.
بوابة ما قاستش حاجة في رن التسليم = مش أخضر، ده **مجهول**، والمجهول مرفوض.
"""
import os


def is_delivery(tree='.'):
    return os.path.exists(os.path.join(tree, '.ship', 'release'))


def skip_or_fail(why, tree='.', gate=''):
    """يطبع SKIP في الرن العادي وFAIL في رن التسليم، ويرجّع كود الخروج."""
    if is_delivery(tree):
        print('FAIL — %s: %s (وضع التسليم: بوابة ما قاستش حاجة = مجهول، والمجهول مرفوض)' % (gate or 'gate', why))
        return 1
    print('SKIP — %s (رن عادي): %s' % (gate or 'gate', why))
    return 0
