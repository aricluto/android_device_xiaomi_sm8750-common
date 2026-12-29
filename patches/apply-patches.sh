#!/usr/bin/env bash
# Apply or check the public Neoteric device patches on top of a synced tree.
#
# Usage:
#   ./apply-patches.sh          # apply pending patches
#   ./apply-patches.sh --check  # only report whether patches are needed
#
# The tree root is detected from this script's location
# (device/xiaomi/sm8750-common/patches/).
set -euo pipefail

here=$(cd "$(dirname "$0")" && pwd)
root=$(cd "$here/../../../.." && pwd)
mode=apply
case "${1:-}" in
  --check) mode=check ;;
  --apply|"") ;;
  *) echo "usage: $0 [--check]" >&2; exit 2 ;;
esac

fail=0
need=0
applied=0
already=0

while IFS=$'\t' read -r repo base; do
  [ -n "${repo:-}" ] || continue
  dir=""
  for proj in "$here"/*/.project; do
    [ -f "$proj" ] || continue
    if [ "$(cat "$proj")" = "$repo" ]; then
      dir=$(dirname "$proj")
      break
    fi
  done
  if [ -z "$dir" ]; then
    echo "MISSING PATCH DIR: $repo"
    fail=$((fail + 1))
    continue
  fi
  wd="$root/$repo"
  if [ ! -e "$wd/.git" ]; then
    echo "MISSING REPO: $repo"
    fail=$((fail + 1))
    continue
  fi

  for patch in "$dir"/*.patch; do
    [ -e "$patch" ] || continue
    if git -C "$wd" apply --reverse --check --binary "$patch" >/dev/null 2>&1; then
      echo "already applied: $repo/$(basename "$patch")"
      already=$((already + 1))
      continue
    fi
    if [ "$mode" = check ]; then
      echo "NEEDS APPLY: $repo/$(basename "$patch")"
      need=$((need + 1))
      continue
    fi
    head=$(git -C "$wd" rev-parse HEAD)
    if [ "$head" != "$base" ]; then
      echo "HEAD MISMATCH: $repo expected=$base got=$head"
      fail=$((fail + 1))
      continue
    fi
    if ! git -C "$wd" apply --check --binary "$patch"; then
      echo "APPLY CHECK FAILED: $repo/$(basename "$patch")"
      fail=$((fail + 1))
      continue
    fi
    git -C "$wd" apply --binary --whitespace=nowarn "$patch"
    echo "applied: $repo/$(basename "$patch")"
    applied=$((applied + 1))
  done
done < "$here/bases.tsv"

echo "summary: applied=$applied already_applied=$already needs_apply=$need failed=$fail"
if [ "$fail" -ne 0 ]; then exit 1; fi
if [ "$mode" = check ] && [ "$need" -ne 0 ]; then exit 1; fi
