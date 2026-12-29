# Common Device Configuration for Xiaomi SM8750 Devices

Common device tree for building **Neoteric OS (CLO QSSI 17, Android 17)** on Qualcomm SM8750 (`sun`) Xiaomi devices.

## Supported Devices

- **Xiaomi 15 Pro (`haotian`)**

## Features

- SM8750 (`sun`) proprietary blob integration and VINTF configuration
- Sm8750Parts: color adjustment, per-app thermal profiles, touch tuning, per-app refresh rate, FPS overlay, saturation, clear speaker, Dolby
- 5G NR SA/NSA telephony configuration
- Xiaomi fused ambient light sensor
- Thales StrongBox KeyMint on the ST54L secure element
- Android 17 / SM8750 SEPolicy

## Credits

- Upstream `lineage-23.2` base: [xiaomi-haotian-devs/android_device_xiaomi_sm8750-common](https://github.com/xiaomi-haotian-devs/android_device_xiaomi_sm8750-common)
- `XiaomiParts` & `QtiNrConfig`: [LineageOS](https://github.com/LineageOS) SM8750 common trees
