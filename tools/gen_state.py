#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""gen_state.py — يكتب STATE.md من الأرقام المتولّدة، مش من إيد حد.

ليه: `G4_state_fresh` كان بيقيس **عمر الملف** (mtime أحدث من آخر كوميت + أقل من ٢٤ ساعة)،
وده طقس يدوي: حد يفتح الملف ويلمسه كل يوم، والأرقام اللي جواه ممكن تبقى قديمة وهو «طازج».
القرار (main، ٢١ ديسمبر ٢٠٢٦): STATE.md يتولّد، والبوابة تقارن **أرقامه** بأرقام
`tools/TRUTH.json` — نفس المصدر اللي بيولّده `tools/truth.py` في الـCI.

    python3 tools/truth.py --no-sections      # يكتب tools/TRUTH.json
    python3 tools/gen_state.py                # يكتب STATE.md من TRUTH.json

البلوك اللي البوابة بتقراه:
    <!-- STATE-NUMBERS: gates=208 gates_effective=142 gates_without_canary=66 -->
"""
import json
import os
import re
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
KEYS = ('gates', 'gates_effective', 'gates_without_canary', 'gates_connected', 'gates_unwired')


def block(summary):
    parts = []
    for k in KEYS:
        if k in summary and summary[k] is not None:
            parts.append('%s=%s' % (k, summary[k]))
    return '<!-- STATE-NUMBERS: %s -->' % ' '.join(parts)


def render(summary):
    lines = ['# حالة المشروع', '',
             'الملف ده **متولّد** بـ`tools/gen_state.py` من `tools/TRUTH.json`.',
             'ما تعدّلوش بالإيد: أي رقم مكتوب هنا جاي من قياس على الشجرة.', '',
             block(summary), '',
             '| المقياس | القيمة |', '|---|---|']
    for k in KEYS:
        if k in summary and summary[k] is not None:
            lines.append('| %s | %s |' % (k, summary[k]))
    lines += ['', 'المصدر: `tools/truth.py` · الشجرة: %s · النوع: %s'
              % (summary.get('tree_sha', '?'), summary.get('generated_by', '?')), '']
    return '\n'.join(lines)


def main(argv):
    root = argv[1] if len(argv) > 1 else os.path.dirname(HERE)
    tp = os.path.join(root, 'tools', 'TRUTH.json')
    if not os.path.isfile(tp):
        sys.exit('FAIL: مفيش %s — شغّل tools/truth.py الأول' % tp)
    summary = json.load(open(tp, encoding='utf-8'))['summary']
    out = os.path.join(root, 'STATE.md')
    blk = block(summary)
    if os.path.isfile(out):
        # الملف موجود وفيه كلام بني آدم: بنبدّل البلوك بس، ومش بنلمس أي سطر تاني.
        text = open(out, encoding='utf-8').read()
        old = re.search(r'<!--\s*STATE-NUMBERS:.*?-->', text, re.S)
        if old:
            text = text[:old.start()] + blk + text[old.end():]
        else:
            lines = text.split('\n')
            lines.insert(1, blk)
            text = '\n'.join(lines)
        open(out, 'w', encoding='utf-8').write(text)
    else:
        open(out, 'w', encoding='utf-8').write(render(summary))
    print('STATE.md: %s' % blk)
    return 0


if __name__ == '__main__':
    sys.exit(main(sys.argv[1:]))
