/*
 * SPDX-FileCopyrightText: Apache-2.0
 */

package com.xiaomi.sm8750.parts.dolby;

import android.media.audiofx.AudioEffect;
import android.util.Log;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.UUID;

/**
 * Low-level client for Xiaomi 15 Pro's stock HW DAP AudioEffect (libhwdapaidl.so ->
 * vendor.dolby.dms.service). Uses AOSP kEffectTypeUuidExtension so Android 17's AIDL
 * AidlConversionVendorExtension passes effect_param_t payloads directly to DapEffectContext.
 */
final class DolbyEffectClient {

    private static final String TAG = "DolbyEffectClient";

    static final UUID EFFECT_TYPE_EXTENSION =
            UUID.fromString("fa81dbde-588b-11ed-9b6a-0242ac120002");
    static final UUID EFFECT_UUID_DAP_HW =
            UUID.fromString("9d4921da-8225-4f29-aefa-39537a04bcaa");

    static final int EFFECT_PARAM_CPDP_VALUES = 5;

    static final int OP_DS_ON = 0;
    static final int OP_PROFILE_PARAM = 1;
    static final int OP_PROFILE_PORT_PARAM = 2;
    static final int OP_NUM_PROFILES = 3;
    static final int OP_NUM_IEQ_PRESETS = 4;
    static final int OP_SELECTED_PROFILE = 10;
    static final int OP_IS_PROFILE_MODIFIED = 11;
    static final int OP_RESET_PROFILE = 12;
    static final int OP_IS_MONO_SPEAKER = 13;

    static final int PROFILE_DYNAMIC = 0;
    static final int PROFILE_MOVIE = 1;
    static final int PROFILE_MUSIC = 2;
    static final int PROFILE_CUSTOM = 3;
    static final int PROFILE_COUNT = 4;

    static final int PARAM_HEADPHONE_VIRTUALIZER = 101;
    static final int PARAM_SPEAKER_VIRTUALIZER = 102;
    static final int PARAM_VOLUME_LEVELER = 103;
    static final int PARAM_IEQ_PRESET = 104;
    static final int PARAM_DIALOG_ENHANCER_ENABLE = 105;
    static final int PARAM_GEQ_ENABLE = 106;
    static final int PARAM_IEQ_AMOUNT = 107;
    static final int PARAM_DIALOG_ENHANCER_AMOUNT = 108;
    static final int PARAM_DIALOG_ENHANCER_DUCKING = 109;
    static final int PARAM_GEQ_GAIN = 110;
    static final int PARAM_BASS_ENHANCER = 111;
    static final int PARAM_VIRTUAL_BASS = 112;
    // Param 113 (advanced_headphone_virtualizer_rendering_config) overwrites user input with
    // hardcoded values when hp_virt_mode != 1 (all profiles in dax-default.xml use 0 or 2),
    // so stereo widening is omitted.
    static final int PARAM_REVERB_SUPPRESSION_ENABLE = 114;
    static final int PARAM_REVERB_SUPPRESSION_AMOUNT = 115;
    static final int PARAM_VOLUME_LEVELER_AMOUNT = 116;

    static final int GEQ_HW_BANDS = 20;

    private final Object mLock = new Object();
    private AudioEffect mEffect;
    private boolean mSyncedEnabled;

    static boolean isEffectPresent() {
        try {
            final AudioEffect.Descriptor[] descriptors = AudioEffect.queryEffects();
            if (descriptors == null) {
                return false;
            }
            for (AudioEffect.Descriptor desc : descriptors) {
                if (desc != null && EFFECT_UUID_DAP_HW.equals(desc.uuid)) {
                    return true;
                }
            }
        } catch (RuntimeException e) {
            Log.w(TAG, "Failed to query audio effects", e);
        }
        return false;
    }

    boolean setDsOn(boolean enabled) {
        synchronized (mLock) {
            for (int attempt = 0; attempt < 2; attempt++) {
                final AudioEffect effect = ensureEffectLocked();
                if (effect == null) {
                    return false;
                }
                try {
                    if (enabled) {
                        final int enableStatus = effect.setEnabled(true);
                        if (enableStatus != AudioEffect.SUCCESS
                                && enableStatus != AudioEffect.ALREADY_EXISTS) {
                            Log.w(TAG, "setEnabled(true) returned " + enableStatus);
                        }
                    }
                    final byte[] payload = packInts(OP_DS_ON << 24, 1, enabled ? 1 : 0);
                    final int status = effect.setParameter(EFFECT_PARAM_CPDP_VALUES, payload);
                    if (!enabled) {
                        effect.setEnabled(false);
                    }
                    if (status == AudioEffect.SUCCESS) {
                        mSyncedEnabled = true;
                        return true;
                    }
                    Log.w(TAG, "setDsOn(" + enabled + ") status=" + status);
                    if (status != AudioEffect.ERROR_DEAD_OBJECT
                            && status != AudioEffect.ERROR_INVALID_OPERATION) {
                        return false;
                    }
                } catch (RuntimeException e) {
                    Log.w(TAG, "setDsOn failed, attempt=" + attempt, e);
                }
                releaseEffectLocked();
            }
            return false;
        }
    }

    Boolean getDsOn() {
        final int[] out = getRawInts(OP_DS_ON, 0, 0, 1);
        if (out == null) {
            return null;
        }
        final boolean dsOn = out[0] != 0;
        syncEffectEnabledIfNeeded(dsOn);
        return dsOn;
    }

    void syncEffectEnabledIfNeeded(boolean enabled) {
        synchronized (mLock) {
            if (mSyncedEnabled) {
                return;
            }
            final AudioEffect effect = ensureEffectLocked();
            if (effect == null) {
                return;
            }
            try {
                final int status = effect.setEnabled(enabled);
                if (status == AudioEffect.SUCCESS || status == AudioEffect.ALREADY_EXISTS) {
                    mSyncedEnabled = true;
                } else {
                    Log.w(TAG, "syncEffectEnabled(" + enabled + ") status=" + status);
                }
            } catch (RuntimeException e) {
                Log.w(TAG, "syncEffectEnabled failed", e);
            }
        }
    }

    boolean setSelectedProfile(int profile) {
        if (profile < 0 || profile >= PROFILE_COUNT) {
            return false;
        }
        return setRawInts(OP_SELECTED_PROFILE << 24, 1, profile);
    }

    Integer getSelectedProfile() {
        final int[] out = getRawInts(OP_SELECTED_PROFILE, 0, 0, 1);
        if (out == null) {
            return null;
        }
        final int profile = out[0];
        return (profile >= 0 && profile < PROFILE_COUNT) ? profile : null;
    }

    boolean resetProfile(int profile) {
        if (profile < 0 || profile >= PROFILE_COUNT) {
            return false;
        }
        return setRawInts(OP_RESET_PROFILE << 24, 1, profile);
    }

    Boolean isProfileModified(int profile) {
        if (profile < 0 || profile >= PROFILE_COUNT) {
            return null;
        }
        final int[] out = getRawInts(OP_IS_PROFILE_MODIFIED, profile, 0, 1);
        return out != null ? (out[0] != 0) : null;
    }

    boolean setProfileParameter(int profile, int paramId, int... values) {
        if (profile < 0 || profile >= PROFILE_COUNT || values == null || values.length == 0) {
            return false;
        }
        final int[] packet = new int[4 + values.length];
        packet[0] = OP_PROFILE_PARAM << 24;
        packet[1] = values.length;
        packet[2] = profile;
        packet[3] = paramId;
        System.arraycopy(values, 0, packet, 4, values.length);
        return setRawInts(packet);
    }

    Integer getProfileParamInt(int profile, int paramId) {
        if (profile < 0 || profile >= PROFILE_COUNT) {
            return null;
        }
        final int[] out = getRawInts(OP_PROFILE_PARAM, paramId, profile, 1);
        return out != null ? out[0] : null;
    }

    int[] getProfileParamIntArray(int profile, int paramId, int expectedCount) {
        if (profile < 0 || profile >= PROFILE_COUNT || expectedCount <= 0) {
            return null;
        }
        return getRawInts(OP_PROFILE_PARAM, paramId, profile, expectedCount);
    }

    void release() {
        synchronized (mLock) {
            releaseEffectLocked();
        }
    }

    private boolean setRawInts(int... ints) {
        final byte[] payload = packInts(ints);
        synchronized (mLock) {
            for (int attempt = 0; attempt < 2; attempt++) {
                final AudioEffect effect = ensureEffectLocked();
                if (effect == null) {
                    return false;
                }
                try {
                    final int status = effect.setParameter(EFFECT_PARAM_CPDP_VALUES, payload);
                    if (status == AudioEffect.SUCCESS) {
                        return true;
                    }
                    Log.w(TAG, "setParameter status=" + status);
                    if (status != AudioEffect.ERROR_DEAD_OBJECT
                            && status != AudioEffect.ERROR_INVALID_OPERATION) {
                        return false;
                    }
                } catch (RuntimeException e) {
                    Log.w(TAG, "setParameter failed, attempt=" + attempt, e);
                }
                releaseEffectLocked();
            }
            return false;
        }
    }

    /**
     * DapEffectContext::getDapParameter always writes output[0..2] before querying dms-hal,
     * so we must use AudioEffect.getParameter(int, byte[]) (AudioEffect.getParameter(int, int[])
     * rejects length > 2) and allocate at least 3 ints (12 bytes).
     */
    private int[] getRawInts(int op, int paramId, int profileId, int resultCount) {
        final int queryParam = ((op & 0xFF) << 24)
                | ((paramId & 0xFF) << 16)
                | ((profileId & 0xFF) << 8)
                | (EFFECT_PARAM_CPDP_VALUES & 0xFF);
        final int allocInts = Math.max(3, resultCount);
        final byte[] outBuf = new byte[allocInts * 4];

        synchronized (mLock) {
            for (int attempt = 0; attempt < 2; attempt++) {
                final AudioEffect effect = ensureEffectLocked();
                if (effect == null) {
                    return null;
                }
                try {
                    final int bytesRead = effect.getParameter(queryParam, outBuf);
                    if (bytesRead >= resultCount * 4) {
                        final ByteBuffer bb =
                                ByteBuffer.wrap(outBuf).order(ByteOrder.LITTLE_ENDIAN);
                        final int[] res = new int[resultCount];
                        for (int i = 0; i < resultCount; i++) {
                            res[i] = bb.getInt(i * 4);
                        }
                        return res;
                    }
                    Log.w(TAG, "getParameter op=" + op + " paramId=" + paramId
                            + " status=" + bytesRead);
                    if (bytesRead != AudioEffect.ERROR_DEAD_OBJECT
                            && bytesRead != AudioEffect.ERROR_INVALID_OPERATION) {
                        return null;
                    }
                } catch (RuntimeException e) {
                    Log.w(TAG, "getParameter failed, attempt=" + attempt, e);
                }
                releaseEffectLocked();
            }
            return null;
        }
    }

    private AudioEffect ensureEffectLocked() {
        if (mEffect != null) {
            return mEffect;
        }
        try {
            mEffect = new AudioEffect(EFFECT_TYPE_EXTENSION, EFFECT_UUID_DAP_HW, 0, 0);
            return mEffect;
        } catch (RuntimeException e) {
            Log.e(TAG, "Failed to create HW DAP AudioEffect", e);
            mEffect = null;
            return null;
        }
    }

    private void releaseEffectLocked() {
        mSyncedEnabled = false;
        if (mEffect != null) {
            try {
                mEffect.release();
            } catch (RuntimeException ignored) {
            }
            mEffect = null;
        }
    }

    private static byte[] packInts(int... values) {
        final ByteBuffer bb = ByteBuffer.allocate(values.length * 4).order(ByteOrder.LITTLE_ENDIAN);
        for (int v : values) {
            bb.putInt(v);
        }
        return bb.array();
    }
}
