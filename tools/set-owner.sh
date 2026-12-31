#!/usr/bin/env bash
# Sets the "Lead Developer" name everywhere it is shown.
#
#   ./tools/set-owner.sh "Your Name"
#   ./tools/set-owner.sh "Your Name" "https://github.com/yourhandle"   # optional profile link
#
# Touches exactly two places:
#   - app/src/main/kotlin/dev/citali/lunartune/viewmodels/AboutViewModel.kt  (in-app About screen)
#   - README.md                                                             (Credits table)
set -euo pipefail

NAME="${1:-}"
PROFILE="${2:-}"

if [[ -z "$NAME" ]]; then
  echo "Usage: $0 \"Your Name\" [\"https://github.com/yourhandle\"]"
  exit 1
fi

cd "$(dirname "$0")/.."
VM="app/src/main/kotlin/dev/citali/lunartune/viewmodels/AboutViewModel.kt"

esc() { printf '%s' "$1" | sed -e 's/[&|\\]/\\&/g'; }

sed -i "s|const val OwnerDisplayName = \"[^\"]*\"|const val OwnerDisplayName = \"$(esc "$NAME")\"|" "$VM"

if [[ -n "$PROFILE" ]]; then
  sed -i "s|const val OwnerProfileUrl: String? = .*|const val OwnerProfileUrl: String? = \"$(esc "$PROFILE")\"|" "$VM"
fi

# README credits table row
python3 - "$NAME" "$PROFILE" <<'PY'
import re, sys
name, profile = sys.argv[1], sys.argv[2]
p = 'README.md'
s = open(p, encoding='utf-8').read()
row = f"| **Lead Developer** | {name} |"
s = re.sub(r"\| \*\*Lead Developer\*\* \|.*?\|", row, s, count=1)
open(p, 'w', encoding='utf-8').write(s)
PY

echo "Lead Developer = $NAME${PROFILE:+ ($PROFILE)}"
grep -n "OwnerDisplayName\|OwnerProfileUrl" "$VM"
grep -n "Lead Developer" README.md
echo "Now run: git diff && git commit -am \"Set lead developer name\""
