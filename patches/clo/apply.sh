#!/usr/bin/env bash
# Apply patches/clo/*.patch to the upstream audio source trees (idempotent).
#   ./apply.sh            apply, skipping patches that are already applied
#   ./apply.sh --check    report the state of every patch, do not modify anything
set -u
TREE=${TREE:-/home/aric/h17/neoteric}
HERE=$(cd "$(dirname "$0")" && pwd)
CLO=$TREE/hardware/qcom-caf/sm8750/audio
MODE=${1:-}

apply_one() {
    local name=$1 dir=$2 patch=$HERE/$1
    [ -f "$patch" ] || { echo "  ✗ 缺 $name"; return; }
    [ -d "$dir" ]   || { echo "  ✗ 缺目录 $dir"; return; }
    if ( cd "$dir" && patch -p1 -R --dry-run -f < "$patch" >/dev/null 2>&1 ); then
        echo "  ✅ $name already applied, skipping"; return
    fi
    if ( cd "$dir" && patch -p1 --dry-run -f < "$patch" >/dev/null 2>&1 ); then
        if [ "$MODE" = "--check" ]; then echo "  ○ $name pending (applies cleanly)"; return; fi
        ( cd "$dir" && patch -p1 -N -f < "$patch" >/dev/null 2>&1 ) \
            && echo "  ✅ $name applied" || echo "  ⚠️ $name failed to apply"
        return
    fi
    echo "  ⚠️ $name neither applies nor reverses (baseline mismatch, see README)"
}

apply_one audio_agm.patch           "$CLO/agm"
apply_one audio_pal.patch           "$CLO/pal"
apply_one audio_graphservices.patch "$CLO/graphservices"
apply_one audio_primary_hal.patch   "$CLO/primary-hal"
