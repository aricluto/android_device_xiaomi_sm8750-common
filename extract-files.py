#!/usr/bin/env -S PYTHONPATH=../../../tools/extract-utils python3
#
# SPDX-FileCopyrightText: 2024 The LineageOS Project
# SPDX-License-Identifier: Apache-2.0
#

import extract_utils.tools
from pathlib import Path
from extract_utils.elf import file_needs_lib
from extract_utils.utils import run_cmd
from extract_utils.fixups_blob import (
    blob_fixup,
    blob_fixups_user_type,
)
from extract_utils.fixups_lib import (
    lib_fixup_remove,
    lib_fixups,
    lib_fixups_user_type,
)
from extract_utils.main import (
    ExtractUtils,
    ExtractUtilsModule,
)

namespace_imports = [
    'device/xiaomi/sm8750-common',
    'hardware/qcom/wlan/qcwcn',
    'hardware/qcom-caf/sm8750',
    'hardware/xiaomi',
    'vendor/qcom/opensource/commonsys/display',
    'vendor/qcom/opensource/commonsys-intf/display',
    'vendor/qcom/opensource/dataservices',
]

def lib_fixup_vendor_suffix(lib: str, partition: str, *args, **kwargs):
    return f'{lib}-{partition}' if partition == 'vendor' else None

lib_fixups: lib_fixups_user_type = {
    **lib_fixups,
    (
        'vendor.qti.ImsRtpService-V1-ndk',
        'vendor.qti.diaghal-V1-ndk',
        'vendor.qti.diaghal@1.0',
    ): lib_fixup_vendor_suffix,
    (
        'libmialgo',
        'libaudioserviceexampleimpl',
    ): lib_fixup_remove,
}

blob_fixups: blob_fixups_user_type = {
    'vendor/lib64/libclstc_algorithm_adapter.so': blob_fixup()
        # FP16 UCSC receives the decoded JPEG_R gain-map content as a PQ working input while the
        # display blend space remains linear. Qualcomm's adapter rejects that valid combination
        # before generating the UCSC matrix. Limit the relaxation to this FP16-UCSC-only check.
        .binary_regex_replace(b'\x88\x01\x00\x37', b'\x0c\x00\x00\x14'),
    # OS4.0.4.0 libsdmextension.so has different offsets than OS3.0.302.0; skip OS3 FP16 UCSC cave patch.
    'odm/bin/hw/mfp-daemon': blob_fixup()
        .replace_needed(
            'android.hardware.biometrics.fingerprint-V5-ndk.so',
            'android.hardware.biometrics.fingerprint-V5-ndk_xiaomi.so'
        )
        .replace_needed(
            'android.hardware.sensors-V2-ndk.so',
            'android.hardware.sensors-V2-ndk_xiaomi.so'
        ),
    'odm/etc/init/init.mfp-daemon.aidl.rc': blob_fixup()
        .regex_replace(
            r'\n    seclabel u:r:vendor_mfp-daemon:s0',
            ''
        ),
    (
       'vendor/lib64/libwfdmmsrc_proprietary.so',
    ): blob_fixup()
        .replace_needed(
            'android.media.audio.common.types-V2-ndk.so', 
            'android.media.audio.common.types-V3-ndk.so'
        ),
    'vendor/lib64/hw/libaudiocorehal.qti.so': blob_fixup()
        .replace_needed('android.hardware.audio.core.sounddose-V1-ndk.so', 'android.hardware.audio.core.sounddose-V2-ndk_xiaomi.so'),
    'vendor/lib64/libaudioserviceexampleimpl.so': blob_fixup()
        .add_needed('libaudioutils_shim.so')
        .replace_needed('android.hardware.audio.core.sounddose-V2-ndk.so', 'android.hardware.audio.core.sounddose-V2-ndk_xiaomi.so')
        .replace_needed('android.hardware.bluetooth.audio-impl.so', 'android.hardware.bluetooth.audio-impl_xiaomi.so')
        .replace_needed('libbluetooth_audio_session_aidl.so', 'libbluetooth_audio_session_aidl_xiaomi.so')
        .replace_needed('libaudio_aidl_conversion_common_ndk.so', 'libaudio_aidl_conversion_common_ndk_xiaomi.so')
        .replace_needed('android.media.audio.common.types-V6-ndk.so', 'android.media.audio.common.types-V6-ndk_xiaomi.so'),
    (
        'vendor/lib64/android.hardware.audio.core.sounddose-V2-ndk_xiaomi.so',
        'vendor/lib64/libaudio_aidl_conversion_common_ndk_xiaomi.so',
        'vendor/lib64/hw/android.hardware.bluetooth.audio_sw.so',
        'vendor/lib64/soundfx/libdownmixaidl.so',
        'vendor/lib64/soundfx/libdynamicsprocessingaidl.so',
        'vendor/lib64/soundfx/libloudnessenhanceraidl.so',
        'vendor/lib64/soundfx/libreverbaidl.so',
        'vendor/lib64/soundfx/libvisualizeraidl.so',
    ): blob_fixup()
        .replace_needed('android.media.audio.common.types-V6-ndk.so', 'android.media.audio.common.types-V6-ndk_xiaomi.so'),
    'vendor/lib64/android.hardware.bluetooth.audio-impl_xiaomi.so': blob_fixup()
        .replace_needed('libbluetooth_audio_session_aidl.so', 'libbluetooth_audio_session_aidl_xiaomi.so'),
    (
        'vendor/lib64/soundfx/libbundleaidl.so',
        'vendor/lib64/soundfx/libdlbvolaidl.so',
        'vendor/lib64/soundfx/libhwdapaidl.so',
        'vendor/lib64/soundfx/liblvacfsprocessingaidl.so',
        'vendor/lib64/soundfx/libmiwndnsprocessingaidl.so',
        'vendor/lib64/soundfx/libozoaidl.so',
        'vendor/lib64/soundfx/libspatializeraidl.so',
        'vendor/lib64/soundfx/libswgamedapaidl.so',
        'vendor/lib64/soundfx/libswspatializeraidl.so',
        'vendor/lib64/libswspatializeraidl_ext.so',
    ): blob_fixup()
        .replace_needed(
            'libaudio_aidl_conversion_common_ndk.so', 
            'libaudio_aidl_conversion_common_ndk_xiaomi.so'
        )
        .replace_needed(
            'android.media.audio.common.types-V6-ndk.so',
            'android.media.audio.common.types-V6-ndk_xiaomi.so'
        ),
    (
        'vendor/lib64/libqti-perfd.so',
    ): blob_fixup()
        .replace_needed('vendor.qti.hardware.display.config-V5-ndk.so', 'vendor.qti.hardware.display.config-V12-ndk.so'),
    (
        'vendor/lib64/libapengine.so',
    ): blob_fixup()
        .replace_needed('vendor.qti.hardware.display.config-V5-ndk.so', 'vendor.qti.hardware.display.config-V12-ndk.so')
        .replace_needed(
            'libtinyxml2.so',
            'libtinyxml2-v34.so'
        ),
     (
       'odm/bin/hw/vendor.xiaomi.hw.touchfeature-service',
       'odm/lib64/hw/displayfeature.default.so',
       'odm/lib64/libadaptivehdr.so',
       'odm/lib64/libcolortempmode.so',
       'odm/lib64/libdither.so',
       'odm/lib64/libdynamicelvss.so',
       'odm/lib64/libflatmode.so',
       'odm/lib64/libhistprocess.so',
       'odm/lib64/libmiBrightness.so',
       'odm/lib64/libmiSensorCtrl.so',
       'odm/lib64/libpaperMode.so',
       'odm/lib64/librhytheyecare.so',
       'odm/lib64/libsdr2hdr.so',
       'odm/lib64/libsre.so',
       'odm/lib64/libtruetone.so',
       'odm/lib64/libvideomode.so',
       'vendor/lib64/libgnss.so',
     ): blob_fixup()
        .replace_needed(
            'android.hardware.sensors-V2-ndk.so',
            'android.hardware.sensors-V3-ndk.so'
        ),
     (
       'odm/lib64/hw/displayfeature.default.so',
     ): blob_fixup()
        .replace_needed(
            'android.hardware.sensors-V2-ndk.so',
            'android.hardware.sensors-V3-ndk.so'
        )
        .replace_needed(
            'libtinyxml2.so',
            'libtinyxml2-v34.so'
        ),
    (
       'vendor/bin/hw/vendor.qti.hardware.display.composer-service',
    ): blob_fixup()
        .replace_needed(
            'vendor.qti.hardware.display.composer3-V1-ndk.so',
            'vendor.qti.hardware.display.composer3-V3-ndk.so'
        )
        .replace_needed(
            'libtinyxml2.so',
            'libtinyxml2-v34.so'
        ),
    'vendor/bin/init.qcom.early_boot.sh': blob_fixup()
        .regex_replace(r'setprop vendor\.display\.lcd_density 600', 'setprop vendor.display.lcd_density 560'),
    'vendor/bin/init.qti.display_boot.sh': blob_fixup()
        .regex_replace(
            r'\n        setprop debug\.sf\.enable_vrr_config 1\n        setprop vendor\.display\.enable_hal_self_refresh 1',
            '\n        # Set statically from vendor.prop; this domain cannot set debug_prop.\n        setprop vendor.display.enable_hal_self_refresh 1'
        ),
    (
       'vendor/lib64/libqcodec2_core.so',
    ): blob_fixup()
        .replace_needed(
            'android.hardware.graphics.common-V5-ndk.so',
            'android.hardware.graphics.common-V7-ndk.so'
        )
        .add_needed('libcodec2_shim.so'),
    (
       'vendor/lib64/libar-pal.so',
       'odm/lib64/libaudioroute_ext.so',
    ): blob_fixup()
        .add_needed('libaudioroute-xiaomi.so'),
     (
       'odm/bin/hw/vendor.xiaomi.sensor.citsensorservice.aidl',
     ): blob_fixup()
        .replace_needed(
            'android.hardware.graphics.common-V5-ndk.so',
            'android.hardware.graphics.common-V7-ndk.so'
        )
        .replace_needed(
            'android.hardware.sensors-V2-ndk.so',
            'android.hardware.sensors-V3-ndk.so'
        )
        .replace_needed(
            'libtinyxml2.so',
            'libtinyxml2-v34.so'
        ),
    (
       'odm/lib64/libqc_hal.so',
       'odm/lib64/hw/fingerprint.qcom_us.so',
    ): blob_fixup()
        .replace_needed(
            'android.hardware.biometrics.fingerprint-V5-ndk.so',
            'android.hardware.biometrics.fingerprint-V4-ndk.so'
        )
        .replace_needed(
            'android.hardware.sensors-V2-ndk.so',
            'android.hardware.sensors-V3-ndk.so'
        ),
     (
       'odm/lib64/libmiXmlParser.so',
       'vendor/bin/hw/audiohalservice.qti',
       'vendor/bin/poweropt-service',
       'vendor/lib64/libaodoptfeature.so',
       'vendor/lib64/libaudiocloudctrl.so',
       'vendor/lib64/libcamerapoweroptfeature.so',
       'vendor/lib64/libgamepoweroptfeature.so',
       'vendor/lib64/liblearningmodule.so',
       'vendor/lib64/liboffscreenpoweroptfeature.so',
       'vendor/lib64/libpowercallback.so',
       'vendor/lib64/libpowercore.so',
       'vendor/lib64/libpsmoptfeature.so',
       'vendor/lib64/libsdmclient.so',
       'vendor/lib64/libstandbyfeature.so',
       'vendor/lib64/libvideooptfeature.so',
     ): blob_fixup()
        .replace_needed(
            'libtinyxml2.so',
            'libtinyxml2-v34.so'
        ),
    (
       'vendor/lib64/hw/libaudioeffecthal.qti.so',
    ): blob_fixup()
        .binary_regex_replace(b'libtinyxml2.so\\0', b'libtinyxmlQ.so\\0'),
    (
       'vendor/lib64/libtinyxmlQ.so',
    ): blob_fixup()
        .binary_regex_replace(b'libtinyxml2.so\\0', b'libtinyxmlQ.so\\0'),
    (
       'vendor/lib64/libVoiceSdk.so',
       'vendor/lib64/libcapiv2uvvendor.so',
       'vendor/lib64/liblistensoundmodel2vendor.so',
    ): blob_fixup()
        .replace_needed('libtensorflowlite_c.so', 'libtensorflowlite_c_vendor.so'),
}  # fmt: skip

module = ExtractUtilsModule(
    'sm8750-common',
    'xiaomi',
    blob_fixups=blob_fixups,
    lib_fixups=lib_fixups,
    namespace_imports=namespace_imports,
    check_elf=True,
)

PRIVATE_CODEC2_NEEDED_REWRITES = {
    'libcodec2_aidl.so': 'libcodec2_aidl_qti.so',
    'libcodec2_hal_common.so': 'libcodec2_hal_common_qti.so',
    'libcodec2_vndk.so': 'libcodec2_vndk_qti.so',
    'libcodec2_hidl_plugin.so': 'libcodec2_hidl_plugin_qti.so',
}


def _rewrite_private_codec2_abi(_ctx):
    """Keep QTI/Xiaomi/Dolby Codec2 services & plugins on stock Android 15 Codec2 HAL ABI."""
    proprietary = Path(module.vendor_path) / 'proprietary' / 'vendor'
    if not proprietary.is_dir():
        return
    patchelf = extract_utils.tools.patchelf_version_path_map[
        extract_utils.tools.DEFAULT_PATCHELF_VERSION
    ]
    for file_path in proprietary.rglob('*'):
        if not file_path.is_file() or file_path.is_symlink():
            continue
        with file_path.open('rb') as f:
            if f.read(4) != b'\x7fELF':
                continue
        for old, new in PRIVATE_CODEC2_NEEDED_REWRITES.items():
            if file_needs_lib(str(file_path), old):
                run_cmd([patchelf, '--replace-needed', old, new, str(file_path)])

module.add_postprocess_fn(_rewrite_private_codec2_abi)

if __name__ == '__main__':
    utils = ExtractUtils.device(module)
    utils.run()
