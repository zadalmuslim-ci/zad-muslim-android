#!/usr/bin/env python3
# © زاد المسلم · 2026
"""ci_spell_report.py — يطبع أرقام الفحص الإملائي من spell_summary.json، ويسمّي كل ملف مش مقروء.

    python3 tools/ci_spell_report.py /tmp/spell/spell_summary.json
    python3 tools/ci_spell_report.py /tmp/spell/spell_summary.json --require-clean   # يخرج ١ لو فيه أخطاء

مفيش رقم بيتكتب هنا: كل رقم بيتقرا من ملخّص الفحص اللي عمله `spell_audit.py audit`.
"""
import json
import sys


def main(argv):
    if len(argv) < 2:
        print('usage: ci_spell_report.py <spell_summary.json> [--require-clean]')
        return 2
    path = argv[1]
    require_clean = '--require-clean' in argv[2:]
    with open(path, encoding='utf-8') as f:
        s = json.load(f)
    fix = s['fix_total']
    review = s['review_total']
    print('AUDIT units_total=%d units_audited=%d sections=%d words=%d fix_total=%d review_total=%d'
          % (s['units_total'], s['units_audited'], s['sections'], s['words'], fix, review))
    print('AUDIT fix_in_titles=%d fix_applied=%d' % (s.get('fix_in_titles', 0), s.get('fix_applied', 0)))
    skipped = s.get('skipped') or []
    print('SKIPPED count=%d' % len(skipped))
    for x in skipped[:50]:
        print('SKIPPED %s :: %s' % (x.get('file'), x.get('why')))
    un = s.get('unavailable') or []
    print('UNREADABLE count=%d' % len(un))
    for x in un[:200]:
        print('UNREADABLE %s :: %s' % (x.get('file'), x.get('why')))
    by_rule = s.get('by_rule') or {}
    for rule in sorted(by_rule):
        print('RULE %s=%d' % (rule, by_rule[rule]))
    bad = fix + review
    print('PIN_DECISION bad=%d' % bad)
    if require_clean and bad:
        print('REFUSED: الحالة فيها %d خطأ — مفيش تثبيت (pin) لحالة فيها خطأ' % bad)
        return 1
    return 0


if __name__ == '__main__':
    sys.exit(main(sys.argv))
