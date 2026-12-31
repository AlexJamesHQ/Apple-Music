#!/usr/bin/env bash
# Re-creates the gitlink entries for the four submodules.
#
# The project was restored from a source zip, which keeps directory contents but
# drops git's mode-160000 index entries. Without them `git submodule update` (and
# GitHub's "submodules: recursive" checkout) fetches nothing and Gradle fails on
# "Configuring project ':lyrics:betterlyrics' without an existing directory".
#
# Also: never run `git commit -a` while these directories are unpopulated - git
# sees the empty path as a deletion and silently drops the pins again.
set -euo pipefail
cd "$(dirname "$0")/.."

pins=(
  "IconPack:bc4821621547d02b26a1f0ee4da7e4a693d86eb4:https://github.com/cognitiveshadows03/IconPack.git"
  "core:a0837f3311395981d3f4d9e68d089713da435802:https://github.com/rukamori/core.git"
  "lyrics:aa6fcd688ae464a56b044989f3bd7632afb8cadf:https://github.com/rukamori/lyrics.git"
  "morideobfuscator:4e1fa9317e8063d1664b42fc82d008ef9c35d5d1:https://github.com/rukamori/morideobfuscator.git"
)

for pin in "${pins[@]}"; do
  path="${pin%%:*}"; rest="${pin#*:}"; sha="${rest%%:*}"; url="${rest#*:}"
  git update-index --add --cacheinfo 160000,"$sha","$path"
  git config "submodule.$path.url" "$url" || true
  printf '  %-16s %s\n' "$path" "${sha:0:8}"
done

echo "pinned. verify with: git ls-tree HEAD | grep 160000"
echo "then: git add -A .gitmodules tools/pin-submodules.sh && git commit -m 'Pin submodules'"
