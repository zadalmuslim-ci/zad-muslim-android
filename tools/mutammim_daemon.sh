#!/usr/bin/env bash
# المتمم دايمون: دورة كل 15 دقيقة، ويرجع لوحده لو وقع.
# 33: لو ما رجعش في دورتين، الدورة نفسها بتطلع DAEMON_STALE وتصعّد لمحمد.
set -u
TREE="${1:-.}"
cd "$TREE" || exit 1
while true; do
  python3 tools/mutammim.py --tree . heartbeat >/dev/null 2>&1
  until python3 tools/mutammim.py --tree . cycle; do
    echo "MUTAMMIM_RESTART $(date -Is)" >&2
    sleep 30
  done
  if ! python3 tools/mutammim.py --tree . gate; then
    echo "GATE_FAILED $(date -Is)" >&2
    exit 1
  fi
  if ! python3 tools/mutammim.py --tree . deliver; then
    echo "DELIVERY_BLOCKED $(date -Is)" >&2
    exit 1
  fi
  sleep 900
done
