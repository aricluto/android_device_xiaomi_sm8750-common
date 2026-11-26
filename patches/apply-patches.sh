#!/usr/bin/env bash
# Apply the haotian uwuAOSP patches on top of a fresh repo sync.
#
#   bash apply-patches.sh [all|upstream|bulk] [-C <tree>]
#
# Idempotent: a patch whose Subject is already in the project history is skipped,
# and git's own "already applied" detection covers plain diffs.
set -uo pipefail

MODE="${1:-all}"
TREE="${TREE:-$HOME/h17/uwu}"
HERE="$(cd "$(dirname "$0")" && pwd)"

while [ $# -gt 0 ]; do
    case "$1" in
        -C) TREE="$2"; shift 2 ;;
        *)  shift ;;
    esac
done

ok=0; skip=0; fail=0
failed_list=()

subject_of() { grep -m1 '^Subject:' "$1" 2>/dev/null | sed -E 's/^Subject: (\[PATCH[^]]*\] )?//'; }

apply_commit_patch() {   # <project> <patch>
    local proj="$1" p="$2"
    # Already applied? git can tell us: the patch reverses cleanly.
    if git -C "$TREE/$proj" apply --reverse --check "$p" >/dev/null 2>&1; then
        skip=$((skip+1)); return 0
    fi
    if git -C "$TREE/$proj" am -3 --quiet "$p" >/dev/null 2>&1; then
        echo "   OK    $proj <- $(basename "$p")"
        ok=$((ok+1))
    else
        git -C "$TREE/$proj" am --abort >/dev/null 2>&1
        echo "   FAIL  $proj <- $(basename "$p")"
        failed_list+=("$proj/$(basename "$p")")
        fail=$((fail+1))
    fi
}

apply_plain_patch() {    # <project> <patch>   (git diff, not a commit)
    local proj="$1" p="$2"
    if git -C "$TREE/$proj" apply --check "$p" >/dev/null 2>&1; then
        git -C "$TREE/$proj" apply "$p" && { echo "   OK    $proj <- $(basename "$p")"; ok=$((ok+1)); return 0; }
    elif git -C "$TREE/$proj" apply --reverse --check "$p" >/dev/null 2>&1; then
        skip=$((skip+1)); return 0
    fi
    echo "   FAIL  $proj <- $(basename "$p")"
    failed_list+=("$proj/$(basename "$p")")
    fail=$((fail+1))
}

echo "== tree: $TREE   mode: $MODE"

if [ "$MODE" = "all" ] || [ "$MODE" = "upstream" ]; then
    echo "== upstream/ (our own changes in third-party projects)"
    for d in "$HERE"/upstream/*/; do
        [ -d "$d" ] || continue
        name="$(basename "$d")"
        # directory name encodes the project path: '_' -> '/', except sm8750_audio_pal
        case "$name" in
            hardware_qcom-caf_sm8750_audio_pal) proj="hardware/qcom-caf/sm8750/audio/pal" ;;
            hardware_qcom-caf_sm8750_display_hal) proj="hardware/qcom-caf/sm8750/display/hal" ;;
            hardware_qcom-caf_sm8750_display_intf) proj="hardware/qcom-caf/sm8750/display/intf" ;;
            hardware_qcom-caf_sm8750_audio_graphservices) proj="hardware/qcom-caf/sm8750/audio/graphservices" ;;
            hardware_qcom-caf_sm8750_audio_agm) proj="hardware/qcom-caf/sm8750/audio/agm" ;;
            hardware_qcom-caf_sm8750_audio_primary-hal) proj="hardware/qcom-caf/sm8750/audio/primary-hal" ;;
            hardware_qcom-caf_sm8750_dataipa) proj="hardware/qcom-caf/sm8750/dataipa" ;;
            hardware_qcom-caf_sm8750_data-ipa-cfg-mgr) proj="hardware/qcom-caf/sm8750/data-ipa-cfg-mgr" ;;
            vendor_pixel_gms) proj="vendor/pixel/gms" ;;
            vendor_uwu) proj="vendor/uwu" ;;
            *) proj="$(printf '%s' "$name" | sed 's|_|/|')" ;;
        esac
        [ -d "$TREE/$proj/.git" ] || { echo "   SKIP  $proj (no repo)"; skip=$((skip+1)); continue; }
        for p in "$d"*.patch; do
            [ -e "$p" ] || continue
            if grep -q '^From [0-9a-f]\{40\} ' "$p"; then
                apply_commit_patch "$proj" "$p"
            else
                apply_plain_patch "$proj" "$p"
            fi
        done
    done
fi

if [ "$MODE" = "all" ] || [ "$MODE" = "bulk" ]; then
    echo "== a17-build-fixes/ (bulk Android 17 fixes)"
    while IFS=$'\t' read -r proj hash subj; do
        [ -n "${proj:-}" ] || continue
        case "$proj" in
            device/xiaomi/*|vendor/xiaomi/*|kernel/xiaomi/*|hardware/xiaomi)
                skip=$((skip+1)); continue ;;   # our own repos, versioned separately
        esac
        p="$HERE/a17-build-fixes/$(printf '%s' "$proj" | tr / _).patch"
        [ -s "$p" ] || { echo "   MISS  $proj"; skip=$((skip+1)); continue; }
        [ -d "$TREE/$proj/.git" ] || { skip=$((skip+1)); continue; }
        # already applied (subject in history or the diff reverses cleanly)?
        if git -C "$TREE/$proj" log --format=%s 2>/dev/null | grep -qxF -- "$subj" || \
           git -C "$TREE/$proj" apply --reverse --check "$p" >/dev/null 2>&1; then
            skip=$((skip+1)); continue
        fi
        if git -C "$TREE/$proj" apply --3way "$p" >/dev/null 2>&1 || \
           git -C "$TREE/$proj" apply "$p" >/dev/null 2>&1; then
            echo "   OK    $proj"
            ok=$((ok+1))
        else
            echo "   FAIL  $proj"
            failed_list+=("$proj")
            fail=$((fail+1))
        fi
    done < "$HERE/a17-build-fixes/commits.tsv"
fi

echo "== done: ok=$ok skip=$skip fail=$fail"
if [ "$fail" -gt 0 ]; then
    printf '   failed: %s\n' "${failed_list[@]}"
    exit 1
fi
