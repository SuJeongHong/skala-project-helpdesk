#!/usr/bin/env bash
set -euo pipefail

base_url="${HELPDESK_BASE_URL:-http://localhost:8080}"
requests="${HELPDESK_LOAD_REQUESTS:-100}"
result_file="$(mktemp)"
trap 'rm -f "$result_file"' EXIT

for ((i=1; i<=requests; i++)); do
  curl -sS -o /dev/null -w '%{time_total}\n' -X POST "$base_url/api/chat" \
    -H 'Content-Type: application/json' -H 'X-User-Id: load-user' \
    -d "{\"question\":\"반품 규정을 알려줘\",\"sessionId\":\"load-$i\"}" >> "$result_file"
done

sort -n "$result_file" | awk -v count="$requests" '
  { values[NR]=$1 }
  END {
    idx=int(count*0.95+0.999999); p95=values[idx];
    printf "requests=%d p95=%.3fs threshold=5.000s\n", count, p95;
    exit(p95 <= 5.0 ? 0 : 1)
  }'
