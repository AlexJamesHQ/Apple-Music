#!/usr/bin/env bash
# Apple-Music rebrand helper — dry-run by default.
#
#   NEW_APP_NAME="MyTune" NEW_APP_ID="com.me.mytune" ./tools/rebrand.sh
#   APPLY=1 NEW_APP_NAME="MyTune" NEW_APP_ID="com.me.mytune" ./tools/rebrand.sh
#
# Changes: launcher name, debug name, namespace + applicationId, package path
# (dev.citali.lunartune -> ${NEW_APP_ID}) across .kt/.java/.xml/.kts, and moves
# kotlin/java source dirs to the new path. Does not touch submodules, keystores,
# icons or README — those need manual (or AI) editing.
set -euo pipefail

OLD_ID="dev.citali.lunartune"
NEW_APP_NAME="${NEW_APP_NAME:-}"
NEW_APP_ID="${NEW_APP_ID:-}"
APPLY="${APPLY:-0}"

cd "$(dirname "$0")/.."

if [[ -z "$NEW_APP_NAME" && -z "$NEW_APP_ID" ]]; then
  echo "Usage: NEW_APP_NAME=\"MyTune\" NEW_APP_ID=\"com.me.mytune\" $0   (add APPLY=1 to write)"
  exit 1
fi
if [[ -n "$NEW_APP_ID" && ! "$NEW_APP_ID" =~ ^[a-z][a-z0-9_]*(\.[a-z][a-z0-9_]*)+$ ]]; then
  echo "ERROR: NEW_APP_ID must be a valid lowercase package id, e.g. com.me.mytune"; exit 1
fi

run() { if [[ "$APPLY" == "1" ]]; then "$@"; else echo "  [dry-run] $*"; fi; }

echo "== 1. launcher / debug app name =="
if [[ -n "$NEW_APP_NAME" ]]; then
  echo "  values/app_name.xml      : Apple-Music -> $NEW_APP_NAME"
  echo "  values-debug/app_name.xml: Apple-Music Debug -> $NEW_APP_NAME Debug"
  run sed -i "s|\"Apple-Music Debug\"|\"$NEW_APP_NAME Debug\"|g" app/src/debug/res/values/app_name.xml
  run sed -i "s|\"Apple-Music\"|\"$NEW_APP_NAME\"|g" app/src/main/res/values/app_name.xml
fi

if [[ -n "$NEW_APP_ID" ]]; then
  echo "== 2. package id: $OLD_ID -> $NEW_APP_ID =="
  mapfile -t hits < <(grep -rIl --exclude-dir=.git --exclude-dir=core --exclude-dir=lyrics \
      --exclude-dir=morideobfuscator --exclude-dir=IconPack \
      --include='*.kt' --include='*.java' --include='*.xml' --include='*.kts' \
      --include='*.pro' --include='*.yml' "$OLD_ID" . || true)
  # docs are left alone on purpose (NOTES-BN.md keeps the old id for reference)
  printf '  files touched: %s\n' "${#hits[@]}"
  if [[ "$APPLY" == "1" ]]; then
    for f in "${hits[@]}"; do sed -i "s|$OLD_ID|$NEW_APP_ID|g" "$f"; done
    echo "  rewrote all of them"
  else
    echo "  [dry-run] would rewrite ${#hits[@]} files"
  fi

  echo "== 3. move source dirs =="
  old_path="${OLD_ID//.//}"
  new_path="${NEW_APP_ID//.//}"
  while IFS= read -r -d '' d; do
    target="${d/$old_path/$new_path}"
    echo "  ${d#./} -> ${target#./}"
    run mkdir -p "$(dirname "$target")"
    run git mv "$d" "$target" 2>/dev/null || run mv "$d" "$target"
    # drop now-empty old parents
    if [[ "$APPLY" == "1" ]]; then
      p="$(dirname "$d")"
      while [[ "$p" != "." && "$p" != *"src"* ]] && [[ -d "$p" && -z "$(ls -A "$p")" ]]; do rmdir "$p"; p="$(dirname "$p")"; done
    fi
  done < <(find app benchmark -type d -path "*${old_path}" -print0 2>/dev/null)
fi

echo
if [[ "$APPLY" == "1" ]]; then
  echo "Done. Review with: git diff --stat && git status --short"
  echo "Then also update by hand: icons (mipmap-*), README badges, fastlane title, gatekeeper strings."
else
  echo "Dry run only. Re-run with APPLY=1 to apply."
fi
