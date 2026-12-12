#!/usr/bin/env python3
# © زاد المسلم · 2026
"""كتابة ذرّية: ملف مؤقت في نفس المجلد + fsync + os.replace.

سبب الوجود: ١٢ ديسمبر — تشغيل اتقطع في نص الكتابة فخلّى `qurt20.lzma` صفر بايت.
الكتابة المباشرة على ملف في الشجرة ممنوعة من دلوقتي.
"""
import os
import tempfile


def write_bytes(path, data):
    d = os.path.dirname(os.path.abspath(path)) or '.'
    fd, tmp = tempfile.mkstemp(dir=d, prefix='.tmp-', suffix='.part')
    try:
        with os.fdopen(fd, 'wb') as f:
            f.write(data)
            f.flush()
            os.fsync(f.fileno())
        os.replace(tmp, path)
    except BaseException:
        try:
            os.unlink(tmp)
        except OSError:
            pass
        raise


def write_text(path, text, encoding='utf-8'):
    write_bytes(path, text.encode(encoding))
