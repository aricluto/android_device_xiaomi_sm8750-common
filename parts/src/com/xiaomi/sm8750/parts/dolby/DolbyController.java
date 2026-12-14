/*
 * SPDX-License-Identifier: Apache-2.0
 */

package com.xiaomi.sm8750.parts.dolby;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import java.util.Arrays;

/**
 * High-level state manager and SharedPreferences persistence for Xiaomi 15 Pro Dolby Atmos.
 */
public final class DolbyController {

    private static final String TAG = "DolbyController";
    private static final String PREFS_NAME = "dolby_prefs";

    private static final String KEY_CONFIGURED = "dolby_configured";
    private static final String KEY_ENABLED = "dolby_enabled";
    private static final String KEY_PROFILE = "dolby_profile";

    private static final String SUFFIX_IEQ = "ieq";
    private static final String SUFFIX_IEQ_AMOUNT = "ieq_amount";
    private static final String SUFFIX_BASS = "bass";
    private static final String SUFFIX_VIRTUAL_BASS = "virtual_bass";
    private static final String SUFFIX_VOL_LEVELER = "vol_leveler";
    private static final String SUFFIX_VOL_LEVELER_AMOUNT = "vol_leveler_amount";
    private static final String SUFFIX_DIALOG = "dialog";
    private static final String SUFFIX_DIALOG_AMOUNT = "dialog_amount";
    private static final String SUFFIX_REVERB = "reverb";
    private static final String SUFFIX_REVERB_AMOUNT = "reverb_amount";
    private static final String SUFFIX_HP_VIRT = "hp_virt";
    private static final String SUFFIX_SPK_VIRT = "spk_virt";
    private static final String SUFFIX_GEQ_ENABLED = "geq_enabled";
    private static final String SUFFIX_GEQ_GAINS = "geq_gains";

    static final int GEQ_BANDS = 10;
    static final int GEQ_MIN_DB = -12;
    static final int GEQ_MAX_DB = 12;
    private static final int GEQ_HW_MIN = -576;
    private static final int GEQ_HW_MAX = 576;
    static final int IEQ_AMOUNT_MAX = 16;
    static final int DIALOG_AMOUNT_MAX = 12;
    static final int VOL_LEVELER_AMOUNT_MAX = 10;
    static final int REVERB_AMOUNT_MAX = 9;

    private static final int ASYNC_POLL_STEP_MS = 10;
    private static final int ASYNC_POLL_TIMEOUT_MS = 150;

    // 10 UI octave-spaced bands vs. 20 hardware Bark-scale bands from dax-default.xml.
    private static final int[] UI_GEQ_FREQS_HZ = {
        32, 64, 125, 250, 500, 1000, 2000, 4000, 8000, 16000,
    };
    private static final int[] HW_GEQ_FREQS_HZ = {
        47, 141, 234, 328, 469, 656, 844, 1031, 1313, 1688,
        2250, 3000, 3750, 4688, 5813, 7125, 9000, 11250, 13875, 19688,
    };

    static final int GEQ_PRESET_FLAT = 0;
    static final int GEQ_PRESET_BASS = 1;
    static final int GEQ_PRESET_VOCAL = 2;
    static final int GEQ_PRESET_POP = 3;
    static final int GEQ_PRESET_ROCK = 4;
    static final int GEQ_PRESET_JAZZ = 5;
    static final int GEQ_PRESET_CLASSICAL = 6;
    static final int GEQ_PRESET_CUSTOM = 7;

    private static final int[][] GEQ_PRESETS = {
        { 0,  0,  0,  0,  0,  0,  0,  0,  0,  0}, // Flat
        { 6,  5,  3,  1,  0,  0,  0,  1,  2,  2}, // Bass boost
        {-2, -1,  0,  2,  4,  4,  3,  2,  1,  0}, // Vocal
        {-1,  1,  3,  4,  2,  0, -1,  1,  2,  3}, // Pop
        { 4,  3,  1, -1, -2,  0,  2,  4,  5,  5}, // Rock
        { 3,  2,  1,  2, -1, -1,  0,  2,  3,  4}, // Jazz
        { 4,  3,  2,  0, -1, -1,  0,  2,  3,  4}, // Classical
    };

    private static DolbyController sInstance;

    private final SharedPreferences mPrefs;
    private final DolbyEffectClient mClient;
    private boolean mAvailable;

    private DolbyController(Context context) {
        final Context appContext = context.getApplicationContext();
        mPrefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        mClient = new DolbyEffectClient();
        mAvailable = DolbyEffectClient.isEffectPresent();
    }

    public static synchronized DolbyController getInstance(Context context) {
        if (sInstance == null) {
            sInstance = new DolbyController(context);
        }
        return sInstance;
    }

    public static void onBootCompleted(Context context) {
        final DolbyController controller = getInstance(context);
        if (!controller.isAvailable()) {
            Log.i(TAG, "HW DAP effect not present, skipping boot restore");
            return;
        }
        if (controller.mPrefs.getBoolean(KEY_CONFIGURED, false)) {
            controller.applySavedState();
        } else {
            // First boot: sync AudioEffect enable state with DMS default (OP_DS_ON)
            // so HW DAP (QdspDriver::setEnabled) is actually activated.
            final Boolean live = controller.mClient.getDsOn();
            if (Boolean.TRUE.equals(live)) {
                controller.mClient.setDsOn(true);
            }
        }
    }

    public synchronized boolean isAvailable() {
        if (!mAvailable) {
            mAvailable = DolbyEffectClient.isEffectPresent();
        }
        return mAvailable;
    }

    public synchronized boolean isEnabled() {
        if (mPrefs.contains(KEY_ENABLED)) {
            final boolean enabled = mPrefs.getBoolean(KEY_ENABLED, true);
            if (isAvailable()) {
                mClient.syncEffectEnabledIfNeeded(enabled);
            }
            return enabled;
        }
        final Boolean live = isAvailable() ? mClient.getDsOn() : null;
        return live != null ? live : true;
    }

    public synchronized boolean setEnabled(boolean enabled) {
        if (!isAvailable()) {
            return false;
        }
        final boolean ok = mClient.setDsOn(enabled);
        if (ok) {
            mPrefs.edit()
                    .putBoolean(KEY_CONFIGURED, true)
                    .putBoolean(KEY_ENABLED, enabled)
                    .apply();
        }
        return ok;
    }

    public synchronized int getProfile() {
        if (mPrefs.contains(KEY_PROFILE)) {
            return clamp(mPrefs.getInt(KEY_PROFILE, DolbyEffectClient.PROFILE_DYNAMIC),
                    0, DolbyEffectClient.PROFILE_COUNT - 1);
        }
        final Integer live = isAvailable() ? mClient.getSelectedProfile() : null;
        return live != null ? live : DolbyEffectClient.PROFILE_DYNAMIC;
    }

    public synchronized boolean setProfile(int profile) {
        if (!isAvailable() || profile < 0 || profile >= DolbyEffectClient.PROFILE_COUNT) {
            return false;
        }
        final boolean ok = mClient.setSelectedProfile(profile);
        if (ok) {
            waitForSelectedProfile(profile);
            mPrefs.edit()
                    .putBoolean(KEY_CONFIGURED, true)
                    .putInt(KEY_PROFILE, profile)
                    .apply();
            applyProfileOverrides(profile);
        }
        return ok;
    }

    public synchronized int getIeqPreset() {
        return readProfileInt(getProfile(), SUFFIX_IEQ, DolbyEffectClient.PARAM_IEQ_PRESET, 0, 3, 0);
    }

    public synchronized boolean setIeqPreset(int preset) {
        return writeProfileInt(getProfile(), SUFFIX_IEQ,
                DolbyEffectClient.PARAM_IEQ_PRESET, clamp(preset, 0, 3));
    }

    public synchronized int getIeqAmount() {
        return readProfileInt(getProfile(), SUFFIX_IEQ_AMOUNT,
                DolbyEffectClient.PARAM_IEQ_AMOUNT, 0, IEQ_AMOUNT_MAX, 6);
    }

    public synchronized boolean setIeqAmount(int amount) {
        return writeProfileInt(getProfile(), SUFFIX_IEQ_AMOUNT,
                DolbyEffectClient.PARAM_IEQ_AMOUNT, clamp(amount, 0, IEQ_AMOUNT_MAX));
    }

    public synchronized boolean isBassEnhancerEnabled() {
        return readProfileBool(getProfile(), SUFFIX_BASS,
                DolbyEffectClient.PARAM_BASS_ENHANCER, false);
    }

    public synchronized boolean setBassEnhancerEnabled(boolean enabled) {
        final int profile = getProfile();
        // DsManager::setParameter(111) in libdlbdsservice.so also overwrites Virtual Bass (112)
        // with the same value, so capture the intended Virtual Bass state and restore it after.
        final boolean virtualBass = readProfileBool(profile, SUFFIX_VIRTUAL_BASS,
                DolbyEffectClient.PARAM_VIRTUAL_BASS, false);
        final boolean ok = writeProfileInt(profile, SUFFIX_BASS,
                DolbyEffectClient.PARAM_BASS_ENHANCER, enabled ? 1 : 0);
        if (ok) {
            mClient.setProfileParameter(profile, DolbyEffectClient.PARAM_VIRTUAL_BASS,
                    virtualBass ? 1 : 0);
        }
        return ok;
    }

    public synchronized boolean isVirtualBassEnabled() {
        return readProfileBool(getProfile(), SUFFIX_VIRTUAL_BASS,
                DolbyEffectClient.PARAM_VIRTUAL_BASS, false);
    }

    public synchronized boolean setVirtualBassEnabled(boolean enabled) {
        return writeProfileInt(getProfile(), SUFFIX_VIRTUAL_BASS,
                DolbyEffectClient.PARAM_VIRTUAL_BASS, enabled ? 1 : 0);
    }

    public synchronized boolean isVolumeLevelerEnabled() {
        return readProfileBool(getProfile(), SUFFIX_VOL_LEVELER,
                DolbyEffectClient.PARAM_VOLUME_LEVELER, false);
    }

    public synchronized boolean setVolumeLevelerEnabled(boolean enabled) {
        return writeProfileInt(getProfile(), SUFFIX_VOL_LEVELER,
                DolbyEffectClient.PARAM_VOLUME_LEVELER, enabled ? 1 : 0);
    }

    public synchronized int getVolumeLevelerAmount() {
        return readProfileInt(getProfile(), SUFFIX_VOL_LEVELER_AMOUNT,
                DolbyEffectClient.PARAM_VOLUME_LEVELER_AMOUNT, 0, VOL_LEVELER_AMOUNT_MAX, 4);
    }

    public synchronized boolean setVolumeLevelerAmount(int amount) {
        return writeProfileInt(getProfile(), SUFFIX_VOL_LEVELER_AMOUNT,
                DolbyEffectClient.PARAM_VOLUME_LEVELER_AMOUNT, clamp(amount, 0, VOL_LEVELER_AMOUNT_MAX));
    }

    public synchronized boolean isDialogueEnhancerEnabled() {
        return readProfileBool(getProfile(), SUFFIX_DIALOG,
                DolbyEffectClient.PARAM_DIALOG_ENHANCER_ENABLE, false);
    }

    public synchronized boolean setDialogueEnhancerEnabled(boolean enabled) {
        return writeProfileInt(getProfile(), SUFFIX_DIALOG,
                DolbyEffectClient.PARAM_DIALOG_ENHANCER_ENABLE, enabled ? 1 : 0);
    }

    public synchronized int getDialogueEnhancerAmount() {
        return readProfileInt(getProfile(), SUFFIX_DIALOG_AMOUNT,
                DolbyEffectClient.PARAM_DIALOG_ENHANCER_AMOUNT, 0, DIALOG_AMOUNT_MAX, 6);
    }

    public synchronized boolean setDialogueEnhancerAmount(int amount) {
        return writeProfileInt(getProfile(), SUFFIX_DIALOG_AMOUNT,
                DolbyEffectClient.PARAM_DIALOG_ENHANCER_AMOUNT, clamp(amount, 0, DIALOG_AMOUNT_MAX));
    }

    public synchronized boolean isHeadphoneVirtualizerEnabled() {
        return readProfileBool(getProfile(), SUFFIX_HP_VIRT,
                DolbyEffectClient.PARAM_HEADPHONE_VIRTUALIZER, true);
    }

    public synchronized boolean setHeadphoneVirtualizerEnabled(boolean enabled) {
        return writeProfileInt(getProfile(), SUFFIX_HP_VIRT,
                DolbyEffectClient.PARAM_HEADPHONE_VIRTUALIZER, enabled ? 1 : 0);
    }

    public synchronized boolean isSpeakerVirtualizerEnabled() {
        return readProfileBool(getProfile(), SUFFIX_SPK_VIRT,
                DolbyEffectClient.PARAM_SPEAKER_VIRTUALIZER, true);
    }

    public synchronized boolean setSpeakerVirtualizerEnabled(boolean enabled) {
        return writeProfileInt(getProfile(), SUFFIX_SPK_VIRT,
                DolbyEffectClient.PARAM_SPEAKER_VIRTUALIZER, enabled ? 1 : 0);
    }

    public synchronized boolean isReverbSuppressionEnabled() {
        return readProfileBool(getProfile(), SUFFIX_REVERB,
                DolbyEffectClient.PARAM_REVERB_SUPPRESSION_ENABLE, false);
    }

    public synchronized boolean setReverbSuppressionEnabled(boolean enabled) {
        return writeProfileInt(getProfile(), SUFFIX_REVERB,
                DolbyEffectClient.PARAM_REVERB_SUPPRESSION_ENABLE, enabled ? 1 : 0);
    }

    public synchronized int getReverbSuppressionAmount() {
        return readProfileInt(getProfile(), SUFFIX_REVERB_AMOUNT,
                DolbyEffectClient.PARAM_REVERB_SUPPRESSION_AMOUNT, 0, REVERB_AMOUNT_MAX, 9);
    }

    public synchronized boolean setReverbSuppressionAmount(int amount) {
        return writeProfileInt(getProfile(), SUFFIX_REVERB_AMOUNT,
                DolbyEffectClient.PARAM_REVERB_SUPPRESSION_AMOUNT, clamp(amount, 0, REVERB_AMOUNT_MAX));
    }

    public synchronized boolean isGeqEnabled() {
        return readProfileBool(getProfile(), SUFFIX_GEQ_ENABLED,
                DolbyEffectClient.PARAM_GEQ_ENABLE, false);
    }

    public synchronized boolean setGeqEnabled(boolean enabled) {
        return writeProfileInt(getProfile(), SUFFIX_GEQ_ENABLED,
                DolbyEffectClient.PARAM_GEQ_ENABLE, enabled ? 1 : 0);
    }

    public synchronized int[] getGeqGains() {
        final int profile = getProfile();
        final String key = profileKey(profile, SUFFIX_GEQ_GAINS);
        if (mPrefs.contains(key)) {
            final int[] parsed = parseGains(mPrefs.getString(key, null));
            if (parsed != null) {
                return parsed;
            }
        }
        if (isAvailable()) {
            final int[] hw = mClient.getProfileParamIntArray(
                    profile, DolbyEffectClient.PARAM_GEQ_GAIN, DolbyEffectClient.GEQ_HW_BANDS);
            if (hw != null && hw.length == DolbyEffectClient.GEQ_HW_BANDS) {
                return hwToUiGeq(hw);
            }
        }
        return new int[GEQ_BANDS];
    }

    public synchronized boolean setGeqGains(int[] uiDb) {
        if (!isAvailable() || uiDb == null || uiDb.length != GEQ_BANDS) {
            return false;
        }
        final int profile = getProfile();
        final int[] clampedUi = new int[GEQ_BANDS];
        for (int i = 0; i < GEQ_BANDS; i++) {
            clampedUi[i] = clamp(uiDb[i], GEQ_MIN_DB, GEQ_MAX_DB);
        }
        final int[] hw = uiToHwGeq(clampedUi);
        final boolean ok = mClient.setProfileParameter(
                profile, DolbyEffectClient.PARAM_GEQ_GAIN, hw);
        if (ok) {
            mPrefs.edit()
                    .putBoolean(KEY_CONFIGURED, true)
                    .putString(profileKey(profile, SUFFIX_GEQ_GAINS), formatGains(clampedUi))
                    .apply();
        }
        return ok;
    }

    public synchronized int getMatchingGeqPresetIndex() {
        final int[] current = getGeqGains();
        for (int i = 0; i < GEQ_PRESETS.length; i++) {
            if (Arrays.equals(current, GEQ_PRESETS[i])) {
                return i;
            }
        }
        return GEQ_PRESET_CUSTOM;
    }

    public static int[] getPresetGains(int presetIndex) {
        if (presetIndex >= 0 && presetIndex < GEQ_PRESETS.length) {
            return Arrays.copyOf(GEQ_PRESETS[presetIndex], GEQ_BANDS);
        }
        return new int[GEQ_BANDS];
    }

    public synchronized boolean resetCurrentProfile() {
        if (!isAvailable()) {
            return false;
        }
        final int profile = getProfile();
        final boolean ok = mClient.resetProfile(profile);
        if (ok) {
            waitForProfileReset(profile);
            clearProfilePrefs(profile);
        }
        return ok;
    }

    private synchronized void applySavedState() {
        final boolean enabled = mPrefs.getBoolean(KEY_ENABLED, true);
        final int profile = clamp(mPrefs.getInt(KEY_PROFILE, DolbyEffectClient.PROFILE_DYNAMIC),
                0, DolbyEffectClient.PROFILE_COUNT - 1);
        mClient.setDsOn(enabled);
        if (mClient.setSelectedProfile(profile)) {
            waitForSelectedProfile(profile);
        }
        for (int p = 0; p < DolbyEffectClient.PROFILE_COUNT; p++) {
            applyProfileOverrides(p);
        }
    }

    private void applyProfileOverrides(int profile) {
        applyBoolOverride(profile, SUFFIX_IEQ, DolbyEffectClient.PARAM_IEQ_PRESET, false, 0, 3);
        applyBoolOverride(profile, SUFFIX_IEQ_AMOUNT,
                DolbyEffectClient.PARAM_IEQ_AMOUNT, false, 0, IEQ_AMOUNT_MAX);

        final boolean hasBassPref = mPrefs.contains(profileKey(profile, SUFFIX_BASS));
        final boolean hasVirtualBassPref = mPrefs.contains(profileKey(profile, SUFFIX_VIRTUAL_BASS));
        final Integer savedVirtualBass = (hasBassPref && !hasVirtualBassPref)
                ? mClient.getProfileParamInt(profile, DolbyEffectClient.PARAM_VIRTUAL_BASS)
                : null;
        applyBoolOverride(profile, SUFFIX_BASS, DolbyEffectClient.PARAM_BASS_ENHANCER, true, 0, 1);
        if (hasVirtualBassPref) {
            applyBoolOverride(profile, SUFFIX_VIRTUAL_BASS,
                    DolbyEffectClient.PARAM_VIRTUAL_BASS, true, 0, 1);
        } else if (savedVirtualBass != null) {
            mClient.setProfileParameter(profile, DolbyEffectClient.PARAM_VIRTUAL_BASS,
                    savedVirtualBass != 0 ? 1 : 0);
        }

        applyBoolOverride(profile, SUFFIX_VOL_LEVELER, DolbyEffectClient.PARAM_VOLUME_LEVELER, true, 0, 1);
        applyBoolOverride(profile, SUFFIX_VOL_LEVELER_AMOUNT,
                DolbyEffectClient.PARAM_VOLUME_LEVELER_AMOUNT, false, 0, VOL_LEVELER_AMOUNT_MAX);
        applyBoolOverride(profile, SUFFIX_DIALOG,
                DolbyEffectClient.PARAM_DIALOG_ENHANCER_ENABLE, true, 0, 1);
        applyBoolOverride(profile, SUFFIX_DIALOG_AMOUNT,
                DolbyEffectClient.PARAM_DIALOG_ENHANCER_AMOUNT, false, 0, DIALOG_AMOUNT_MAX);
        applyBoolOverride(profile, SUFFIX_REVERB,
                DolbyEffectClient.PARAM_REVERB_SUPPRESSION_ENABLE, true, 0, 1);
        applyBoolOverride(profile, SUFFIX_REVERB_AMOUNT,
                DolbyEffectClient.PARAM_REVERB_SUPPRESSION_AMOUNT, false, 0, REVERB_AMOUNT_MAX);
        applyBoolOverride(profile, SUFFIX_HP_VIRT,
                DolbyEffectClient.PARAM_HEADPHONE_VIRTUALIZER, true, 0, 1);
        applyBoolOverride(profile, SUFFIX_SPK_VIRT,
                DolbyEffectClient.PARAM_SPEAKER_VIRTUALIZER, true, 0, 1);
        applyBoolOverride(profile, SUFFIX_GEQ_ENABLED,
                DolbyEffectClient.PARAM_GEQ_ENABLE, true, 0, 1);

        final String gainsKey = profileKey(profile, SUFFIX_GEQ_GAINS);
        if (mPrefs.contains(gainsKey)) {
            final int[] ui = parseGains(mPrefs.getString(gainsKey, null));
            if (ui != null) {
                mClient.setProfileParameter(profile, DolbyEffectClient.PARAM_GEQ_GAIN, uiToHwGeq(ui));
            }
        }
    }

    private void applyBoolOverride(int profile, String suffix, int paramId,
            boolean isBool, int min, int max) {
        final String key = profileKey(profile, suffix);
        if (!mPrefs.contains(key)) {
            return;
        }
        final int value = isBool
                ? (mPrefs.getBoolean(key, false) ? 1 : 0)
                : clamp(mPrefs.getInt(key, min), min, max);
        mClient.setProfileParameter(profile, paramId, value);
    }

    private boolean readProfileBool(int profile, String suffix, int paramId, boolean fallback) {
        final String key = profileKey(profile, suffix);
        if (mPrefs.contains(key)) {
            return mPrefs.getBoolean(key, fallback);
        }
        final Integer live = isAvailable() ? mClient.getProfileParamInt(profile, paramId) : null;
        return live != null ? (live != 0) : fallback;
    }

    private int readProfileInt(int profile, String suffix, int paramId,
            int min, int max, int fallback) {
        final String key = profileKey(profile, suffix);
        if (mPrefs.contains(key)) {
            return clamp(mPrefs.getInt(key, fallback), min, max);
        }
        final Integer live = isAvailable() ? mClient.getProfileParamInt(profile, paramId) : null;
        return live != null ? clamp(live, min, max) : fallback;
    }

    private boolean writeProfileInt(int profile, String suffix, int paramId, int value) {
        if (!isAvailable()) {
            return false;
        }
        final boolean ok = mClient.setProfileParameter(profile, paramId, value);
        if (ok) {
            final SharedPreferences.Editor editor = mPrefs.edit().putBoolean(KEY_CONFIGURED, true);
            if (isBooleanParam(paramId)) {
                editor.putBoolean(profileKey(profile, suffix), value != 0);
            } else {
                editor.putInt(profileKey(profile, suffix), value);
            }
            editor.apply();
        }
        return ok;
    }

    private void clearProfilePrefs(int profile) {
        final String[] suffixes = {
            SUFFIX_IEQ, SUFFIX_IEQ_AMOUNT, SUFFIX_BASS, SUFFIX_VIRTUAL_BASS,
            SUFFIX_VOL_LEVELER, SUFFIX_VOL_LEVELER_AMOUNT, SUFFIX_DIALOG,
            SUFFIX_DIALOG_AMOUNT, SUFFIX_REVERB, SUFFIX_REVERB_AMOUNT,
            SUFFIX_HP_VIRT, SUFFIX_SPK_VIRT, SUFFIX_GEQ_ENABLED, SUFFIX_GEQ_GAINS,
        };
        final SharedPreferences.Editor editor = mPrefs.edit();
        for (String s : suffixes) {
            editor.remove(profileKey(profile, s));
        }
        editor.apply();
    }

    private void waitForSelectedProfile(int targetProfile) {
        final long deadline = System.currentTimeMillis() + ASYNC_POLL_TIMEOUT_MS;
        while (true) {
            final Integer live = mClient.getSelectedProfile();
            if (Integer.valueOf(targetProfile).equals(live)
                    || System.currentTimeMillis() >= deadline) {
                return;
            }
            sleepQuietly(ASYNC_POLL_STEP_MS);
        }
    }

    private void waitForProfileReset(int profile) {
        final long deadline = System.currentTimeMillis() + ASYNC_POLL_TIMEOUT_MS;
        while (true) {
            final Boolean modified = mClient.isProfileModified(profile);
            if (!Boolean.TRUE.equals(modified) || System.currentTimeMillis() >= deadline) {
                return;
            }
            sleepQuietly(ASYNC_POLL_STEP_MS);
        }
    }

    private static void sleepQuietly(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static boolean isBooleanParam(int paramId) {
        return paramId == DolbyEffectClient.PARAM_HEADPHONE_VIRTUALIZER
                || paramId == DolbyEffectClient.PARAM_SPEAKER_VIRTUALIZER
                || paramId == DolbyEffectClient.PARAM_VOLUME_LEVELER
                || paramId == DolbyEffectClient.PARAM_DIALOG_ENHANCER_ENABLE
                || paramId == DolbyEffectClient.PARAM_GEQ_ENABLE
                || paramId == DolbyEffectClient.PARAM_BASS_ENHANCER
                || paramId == DolbyEffectClient.PARAM_VIRTUAL_BASS
                || paramId == DolbyEffectClient.PARAM_REVERB_SUPPRESSION_ENABLE;
    }

    private static int[] uiToHwGeq(int[] uiDb) {
        final float[] uiScaled = new float[GEQ_BANDS];
        for (int i = 0; i < GEQ_BANDS; i++) {
            uiScaled[i] = clamp(uiDb[i], GEQ_MIN_DB, GEQ_MAX_DB) * 16.0f;
        }
        final int[] hw = new int[DolbyEffectClient.GEQ_HW_BANDS];
        for (int j = 0; j < DolbyEffectClient.GEQ_HW_BANDS; j++) {
            hw[j] = clamp(Math.round(interpolateLogFreq(
                    HW_GEQ_FREQS_HZ[j], UI_GEQ_FREQS_HZ, uiScaled)),
                    GEQ_HW_MIN, GEQ_HW_MAX);
        }
        return hw;
    }

    private static int[] hwToUiGeq(int[] hw) {
        final float[] hwDb = new float[DolbyEffectClient.GEQ_HW_BANDS];
        for (int j = 0; j < DolbyEffectClient.GEQ_HW_BANDS; j++) {
            hwDb[j] = clamp(hw[j], GEQ_HW_MIN, GEQ_HW_MAX) / 16.0f;
        }
        final int[] ui = new int[GEQ_BANDS];
        for (int i = 0; i < GEQ_BANDS; i++) {
            ui[i] = clamp(Math.round(interpolateLogFreq(
                    UI_GEQ_FREQS_HZ[i], HW_GEQ_FREQS_HZ, hwDb)),
                    GEQ_MIN_DB, GEQ_MAX_DB);
        }
        return ui;
    }

    private static float interpolateLogFreq(int targetHz, int[] freqsHz, float[] values) {
        if (targetHz <= freqsHz[0]) {
            return values[0];
        }
        final int last = freqsHz.length - 1;
        if (targetHz >= freqsHz[last]) {
            return values[last];
        }
        for (int i = 0; i < last; i++) {
            final int f0 = freqsHz[i];
            final int f1 = freqsHz[i + 1];
            if (targetHz <= f1) {
                final double logF0 = Math.log(f0);
                final double logF1 = Math.log(f1);
                final double t = (Math.log(targetHz) - logF0) / (logF1 - logF0);
                return (float) (values[i] + t * (values[i + 1] - values[i]));
            }
        }
        return values[last];
    }

    private static String profileKey(int profile, String suffix) {
        return "p" + profile + "_" + suffix;
    }

    private static int clamp(int val, int min, int max) {
        return Math.max(min, Math.min(max, val));
    }

    private static String formatGains(int[] gains) {
        final StringBuilder sb = new StringBuilder();
        for (int i = 0; i < gains.length; i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append(gains[i]);
        }
        return sb.toString();
    }

    private static int[] parseGains(String raw) {
        if (raw == null || raw.isEmpty()) {
            return null;
        }
        final String[] parts = raw.split(",");
        if (parts.length != GEQ_BANDS) {
            return null;
        }
        final int[] gains = new int[GEQ_BANDS];
        try {
            for (int i = 0; i < GEQ_BANDS; i++) {
                gains[i] = clamp(Integer.parseInt(parts[i].trim()), GEQ_MIN_DB, GEQ_MAX_DB);
            }
            return gains;
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
