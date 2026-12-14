# Common Device Configuration for Xiaomi SM8750 Devices (`lineage-24.0`)

Common device tree for building **LineageOS 24.0 (Android 17)** for Qualcomm SM8750 (`sun`) Xiaomi flagship devices.

> **Branch layout**: this branch (`lineage-24.0`) is the LineageOS 24.0 variant. The Neoteric CLO bring-up lives on `neoteric-cnb`, which carries its own README and manifest.

## Supported Devices

- **Xiaomi 15 Pro (`haotian`)** — HyperOS 4 (`OS4.0.4.0.XOBCNXM`) baseline

## Key LineageOS 24.0 / Android 17 Adaptations

- **Proprietary Blobs (`OS4.0.4.0.XOBCNXM`)**:
  - Updated `proprietary-files.txt` & `extract-files.py` for OS4.0.4.0 (`videoservice-V11-ndk`, `framemaster-V1-ndk`, `libframemasterintf`, `libdynamicelvss`, `libSurfaceUtil_jni`).
  - Isolated stock `android.media.audio.common.types-V6-ndk_xiaomi.so` to avoid AOSP Android 17 unfrozen V6 build restrictions across audio/BT prebuilts.
  - Isolated stock Codec2 HAL ABI closure (`libcodec2_{aidl,hal_common,vndk,hidl_plugin}_qti.so`) for QTI/Xiaomi/Dolby Codec2 services.
  - Wired cross-partition `-vendor` suffix fixups (`vendor.qti.{ImsRtpService-V1-ndk,diaghal-V1-ndk,diaghal@1.0}`) and `hardware/xiaomi` source `vendor.xiaomi.hardware.misys.common-V3-ndk.vendor`.
- **Telephony & 5G NR**:
  - Added calibrated `5g_nr_ssrsrp_thresholds_int_array` (`[-120, -113, -105, -97]`) in `CarrierConfigOverlayCommon`.
  - Included `QtiNrConfig` for explicit 5G SA+NSA modem configuration.
- **Device Customization (`XiaomiParts`)**:
  - Ported LineageOS `XiaomiParts` (DC Dimming, Per-app Thermal Profiles, Touch tuning, Per-app Refresh Rate, FPS overlay, Saturation, Clear Speaker) with 12-language localization (`en`, `zh-CN`, `zh-TW`, `zh-HK`, `ja`, `ko`, `de`, `fr`, `es`, `ru`, `pt-BR`, `it`) and full SEPolicy.
- **SEPolicy & Security**:
  - Resolved Android 17 / `sepolicy_vndr` conflicts (`genfs_contexts`, `platform_app.te` neverallow).
  - Updated vendor SPL to `2026-10-01`.
- **Sensors**:
  - Fused front/back ambient light sensor (`org.lineageos.sensor.fused_light`) for auto-brightness.
- **Secure Element**:
  - Thales StrongBox KeyMint HAL on the ST54L eSE; Weaver is not shipped.

## Proprietary Vendor Tree

- `vendor/xiaomi/sm8750-common` — [aricluto01/proprietary_vendor_xiaomi_sm8750-common](https://gitlab.com/aricluto01/proprietary_vendor_xiaomi_sm8750-common) (`lineage-24.0`)

## Credits & Upstream

- Upstream `lineage-23.2` base: [xiaomi-haotian-devs/android_device_xiaomi_sm8750-common](https://github.com/xiaomi-haotian-devs/android_device_xiaomi_sm8750-common)
- `XiaomiParts` & `QtiNrConfig`: [LineageOS](https://github.com/LineageOS) SM8750 common trees
