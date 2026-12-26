#!/vendor/bin/sh
#
# SPDX-License-Identifier: Apache-2.0
#

# Wait for memory-post-boot so our VM and read_ahead_kb overrides are not overwritten.
i=0
while [ "$i" -lt 50 ]; do
    [ "$(getprop init.svc.memory-post-boot)" != "running" ] && break
    sleep 0.2
    i=$((i + 1))
done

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

# WALT scheduler & Oryon 6+2 burst responsiveness
if [ -d /proc/sys/walt ]; then
    echo 85 > /proc/sys/walt/sched_upmigrate
    echo 75 > /proc/sys/walt/sched_downmigrate
    echo 1204 > /proc/sys/walt/sched_early_upmigrate
    echo 1365 > /proc/sys/walt/sched_early_downmigrate
    echo "1344000 0 0 0 0 0 0 0" > /proc/sys/walt/input_boost/input_boost_freq
    echo 150 > /proc/sys/walt/input_boost/input_boost_ms
fi

if [ -w /sys/devices/system/cpu/cpu6/core_ctl/min_cpus ]; then
    echo 1 > /sys/devices/system/cpu/cpu6/core_ctl/min_cpus
fi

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
