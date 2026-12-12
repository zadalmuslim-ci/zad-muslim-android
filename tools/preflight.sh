#!/usr/bin/env bash
# فحص ما قبل الدفع — أي BLOCK يوقف الدفع. التفاصيل في tools/preflight.py
set -uo pipefail
cd "$(dirname "$0")/.." || exit 2
python3 tools/preflight.py --selftest || { echo "PREFLIGHT: الكاناري فشل — الفحص نفسه مش موثوق" >&2; exit 1; }
python3 tools/preflight.py --root .
