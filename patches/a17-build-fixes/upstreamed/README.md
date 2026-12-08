# Patches now provided upstream

These two bulk A17 build fixes no longer apply on the 17.0.184 tree because the
changes are already present upstream:

- `frameworks_base.patch` — guarded `mLineageNotificationLights` in
  `updateLightsLocked`. uwuAOSP 17.0.184 removed the Lineage notification-light
  support entirely, so the field (and the null guard) no longer exists.
- `frameworks_av.patch` — MiuiCamera `IMPLEMENTATION_DEFINED` bypass and the
  `clientName` vendor tag. 17.0.184 ships both (`tagXiaomiClientName()` in
  CameraDeviceClient.cpp and the `HAL_PIXEL_FORMAT_IMPLEMENTATION_DEFINED`
  branch in SessionConfigurationUtils.cpp, which also adds Y16).

Kept for reference only; `apply-patches.sh` ignores subdirectories.
