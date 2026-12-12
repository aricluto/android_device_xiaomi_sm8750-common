# Patches for the upstream audio trees

These trees are upstream repositories. They are not forked or committed here; the
local changes are kept as patches and applied on top of the checkout.

| patch | target tree | upstream |
|---|---|---|
| `audio_agm.patch` | `hardware/qcom-caf/sm8750/audio/agm` | LineageOS/android_vendor_qcom_opensource_agm |
| `audio_pal.patch` | `hardware/qcom-caf/sm8750/audio/pal` | LineageOS/android_vendor_qcom_opensource_arpal-lx |
| `audio_graphservices.patch` | `hardware/qcom-caf/sm8750/audio/graphservices` | LineageOS/android_vendor_qcom_opensource_audioreach-graphservices |
| `audio_primary_hal.patch` | `hardware/qcom-caf/sm8750/audio/primary-hal` | xiaomi-8750/android_hardware_qcom_audio @ beryl-8750 |
| `files/primary-hal_hal_effects_Android.mk` | same tree, replaces `hal/effects/Android.mk` | the upstream file uses CRLF, so it cannot be expressed as a patch |

## Usage

```bash
./apply.sh            # apply, skipping patches that are already applied
./apply.sh --check    # report the state of each patch only
```

Each patch is generated with `diff -ruN --exclude=.git <upstream> <tree>` and stored
with `a/` `b/` prefixes, so `patch -p1` runs from inside the target tree.

## Validation

Applying the patches to a pristine upstream checkout reproduces the trees in this
repository byte for byte (verified 2026-12-12):

| patch | result |
|---|---|
| `audio_agm.patch` | full restore |
| `audio_pal.patch` | full restore |
| `audio_graphservices.patch` | full restore |
| `audio_primary_hal.patch` | full restore, except `hal/effects/Android.mk` which comes from `files/` |

The content is limited to what is needed for the caf helper libraries to build on the
Neoteric base and to keep them from colliding with the vendor blob modules.
