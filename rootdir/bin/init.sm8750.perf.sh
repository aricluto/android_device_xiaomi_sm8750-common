#!/vendor/bin/sh
#
# SPDX-License-Identifier: Apache-2.0
#

# Block I/O & UFS 4.0 random IOPS
for blk in /sys/block/dm-* /sys/block/sd*; do
    [ -e "$blk/removable" ] || continue
    read -r rem < "$blk/removable" 2>/dev/null || continue
    [ "$rem" = "0" ] || continue
    [ -w "$blk/queue/read_ahead_kb" ] && echo 128 > "$blk/queue/read_ahead_kb"
    [ -w "$blk/queue/iostats" ] && echo 0 > "$blk/queue/iostats"
    [ -w "$blk/queue/add_random" ] && echo 0 > "$blk/queue/add_random"
done

# VM & zRAM latency
[ -w /proc/sys/vm/page-cluster ] && echo 0 > /proc/sys/vm/page-cluster
[ -w /proc/sys/vm/kswapd_threads ] && echo 1 > /proc/sys/vm/kswapd_threads
[ -w /proc/sys/vm/dirty_ratio ] && echo 15 > /proc/sys/vm/dirty_ratio
[ -w /proc/sys/vm/dirty_background_ratio ] && echo 5 > /proc/sys/vm/dirty_background_ratio

mem_total_kb=
while read -r key val _; do
    if [ "$key" = "MemTotal:" ]; then
        mem_total_kb="$val"
        break
    fi
done < /proc/meminfo
if [ -n "$mem_total_kb" ] && [ "$mem_total_kb" -ge 10485760 ] && [ -w /proc/sys/vm/swappiness ]; then
    echo 60 > /proc/sys/vm/swappiness
fi

# Preserve stock Qualcomm/Xiaomi SM8750 WALT migration thresholds (95/85),
# input boost (864 MHz / 100 ms), and Prime core_ctl (min_cpus=0) from
# init.kernel.post_boot-sun_default_6_2.sh so idle/light workloads park the
# 4.32 GHz Prime cluster instead of burning power and raising board temps.

# Cpuset isolation
[ -w /dev/cpuset/background/cpus ] && echo 0-1 > /dev/cpuset/background/cpus
[ -w /dev/cpuset/audio-app/cpus ] && echo 1-2 > /dev/cpuset/audio-app/cpus
[ -w /dev/cpuset/system-background/cpus ] && echo 0-3 > /dev/cpuset/system-background/cpus
[ -w /dev/cpuset/restricted/cpus ] && echo 0-3 > /dev/cpuset/restricted/cpus

# GPU & Display IRQ affinity off CPU 0
write_irq_affinity() {
    for p in /proc/irq/*/"$1"; do
        [ -e "$p" ] || continue
        aff="${p%/*}/smp_affinity_list"
        [ -w "$aff" ] && echo "$2" > "$aff"
    done
}

write_irq_affinity kgsl_3d0_irq 1
write_irq_affinity hfi 1
write_irq_affinity msm_drm 2
write_irq_affinity MDSS 2
