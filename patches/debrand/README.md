# debrand/ — removal of the LineageOS surface

Removes the LineageOS / third-party ROM naming left in the build output: package names,
permissions, services, HAL names, broadcasts, SELinux types and resources.

## Usage

```bash
# apply on a clean repo sync (idempotent; already applied patches are skipped)
bash apply-patches.sh debrand

# revert, e.g. to test locally with the original names
bash apply-patches.sh debrand-revert
```

## Notes

- The `packages_apps_ParanoidSense` patch contains binary data (the constant pool of
  `lib/vendorImplPrebuilt.jar` is rewritten), so it must be exported with
  `git diff --binary`; otherwise applying it fails.
- Make sure `git status` is clean in the affected repositories before applying, and
  revert in reverse patch order.
- Kept separate from `upstream/`, which carries functional changes (MiuiCamera,
  telephony, pixel_gms, ...) and is unrelated to this switch.
