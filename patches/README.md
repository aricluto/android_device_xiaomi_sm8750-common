# Patches for the haotian uwuAOSP build

These patches carry every change we need that lives **outside** our own repositories.
We do not push to upstream projects; a fresh `repo sync` is followed by applying this
directory instead.

```
patches/
├── apply-patches.sh        # apply everything (idempotent)
├── upstream/               # our own commits / edits in third-party projects
│   ├── frameworks_av/                                  MiuiCamera IMPLEMENTATION_DEFINED + clientName tag
│   ├── frameworks_base/                                RIL RAT 30 (NR-CA / 5G-A) -> NR
│   ├── hardware_qcom-caf_sm8750_audio_pal/             libPeripheralStateUtils from the blobs namespace
│   ├── vendor_uwu/                                     build/soong guard for empty TARGET_KERNEL_SOURCE
│   └── vendor_pixel_gms/                               drop Maps + PrebuiltGmail from PRODUCT_PACKAGES
└── a17-build-fixes/        # bulk Android 17 build fixes (86 patches, from 2026-11-25)
    ├── commits.tsv         # project <tab> short-hash <tab> subject
    └── *.patch
```

## Usage

```bash
# after repo sync + lunch
bash device/xiaomi/sm8750-common/patches/apply-patches.sh          # apply all
bash device/xiaomi/sm8750-common/patches/apply-patches.sh upstream # only our curated ones
bash device/xiaomi/sm8750-common/patches/apply-patches.sh bulk     # only the A17 bulk set
```

The script is safe to re-run: a patch whose `Subject:` already exists in the project
history is skipped, and every failure is reported with the project name.

## Notes

- `a17-build-fixes/` was produced on 2026-11-25 from the then-current tree; on a newer
  sync some of them may already be upstream — the script will say `already applied`.
- The kernel UAPI header set that the bulk patches expect lives in
  `device/xiaomi/sm8750-common/kernel-headers/` (107 QCOM private headers); it is part of
  this repository, not a patch.
- `upstream/vendor_uwu/` is a plain `diff`, not a `format-patch` commit (that tree is
  never committed to); apply it with `git apply`, which the script handles.
