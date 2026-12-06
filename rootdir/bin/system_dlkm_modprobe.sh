#! /vendor/bin/sh
#
# SPDX-FileCopyrightText: The LineageOS Project
# SPDX-License-Identifier: Apache-2.0
#
# Load GKI modules from /system_dlkm/lib/modules/modules.load (flat layout
# produced by inline kernel 6.6 builds), with a fallback to versioned
# /system_dlkm/lib/modules/<release>/modules.load if present.

MODPROBE="/vendor/bin/modprobe"
SYSTEM_DLKM_DIR="/system_dlkm/lib/modules"
VENDOR_DLKM_DIR="/vendor_dlkm/lib/modules"

load_dir() {
    local mod_dir="$1"
    if [ ! -e "${mod_dir}/modules.load" ]; then
        return 1
    fi

    if [ -e "${VENDOR_DLKM_DIR}/system_dlkm.modules.blocklist" ] && grep -q blocklist "${VENDOR_DLKM_DIR}/system_dlkm.modules.blocklist"; then
        blocklist_expr="$(sed -n -e 's/blocklist \(.*\)/\1/p' "${VENDOR_DLKM_DIR}/system_dlkm.modules.blocklist" | sed -e 's/-/[-_]/g' -e 's/^/-e /')"
    else
        blocklist_expr="-e %"
    fi

    load_modules=$(cat "${mod_dir}/modules.load" | grep -w -v ${blocklist_expr})
    first_module=$(echo ${load_modules} | cut -d " " -f1)
    other_modules=$(echo ${load_modules} | cut -d " " -f2-)
    if [ -n "${first_module}" ] && ! ${MODPROBE} -b -s -d "${mod_dir}" -a ${first_module} > /dev/null; then
        return 1
    fi
    for module in ${other_modules}; do
        ( ${MODPROBE} -b -s -d "${mod_dir}" -a ${module} > /dev/null ) &
    done
    wait
    return 0
}

if load_dir "${SYSTEM_DLKM_DIR}"; then
    exit 0
fi

for kernel_ver_dir in "${SYSTEM_DLKM_DIR}"/*; do
    if [ -d "${kernel_ver_dir}" ] && load_dir "${kernel_ver_dir}"; then
        exit 0
    fi
done

exit 1
