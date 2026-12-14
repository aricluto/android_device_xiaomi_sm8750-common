/*
 * SPDX-FileCopyrightText: Apache-2.0
 */

package com.xiaomi.sm8750.parts.dolby;

import android.content.Intent;
import android.os.Bundle;
import android.widget.Toast;

import androidx.preference.ListPreference;
import androidx.preference.Preference;
import androidx.preference.SeekBarPreference;
import androidx.preference.SwitchPreferenceCompat;

import com.android.settingslib.widget.MainSwitchPreference;
import com.android.settingslib.widget.SettingsBasePreferenceFragment;

import com.xiaomi.sm8750.parts.R;

public class DolbySettingsFragment extends SettingsBasePreferenceFragment {

    private static final String KEY_UNAVAILABLE = "dolby_unavailable";
    private static final String KEY_ENABLED = "dolby_enabled";
    private static final String KEY_PROFILE = "dolby_profile";
    private static final String KEY_IEQ = "dolby_ieq";
    private static final String KEY_IEQ_AMOUNT = "dolby_ieq_amount";
    private static final String KEY_GEQ = "dolby_geq";
    private static final String KEY_BASS = "dolby_bass_enhancer";
    private static final String KEY_VIRTUAL_BASS = "dolby_virtual_bass";
    private static final String KEY_VOL_LEVELER = "dolby_volume_leveler";
    private static final String KEY_VOL_LEVELER_AMOUNT = "dolby_volume_leveler_amount";
    private static final String KEY_DIALOG = "dolby_dialogue_enhancer";
    private static final String KEY_DIALOG_AMOUNT = "dolby_dialogue_enhancer_amount";
    private static final String KEY_HP_VIRT = "dolby_headphone_virtualizer";
    private static final String KEY_SPK_VIRT = "dolby_speaker_virtualizer";
    private static final String KEY_REVERB = "dolby_reverb_suppression";
    private static final String KEY_REVERB_AMOUNT = "dolby_reverb_suppression_amount";
    private static final String KEY_RESET = "dolby_reset";

    private DolbyController mController;
    private Preference mUnavailableNotice;
    private MainSwitchPreference mEnabledPref;
    private ListPreference mProfilePref;
    private ListPreference mIeqPref;
    private SeekBarPreference mIeqAmountPref;
    private Preference mGeqPref;
    private SwitchPreferenceCompat mBassPref;
    private SwitchPreferenceCompat mVirtualBassPref;
    private SwitchPreferenceCompat mVolLevelerPref;
    private SeekBarPreference mVolLevelerAmountPref;
    private SwitchPreferenceCompat mDialogPref;
    private SeekBarPreference mDialogAmountPref;
    private SwitchPreferenceCompat mHpVirtPref;
    private SwitchPreferenceCompat mSpkVirtPref;
    private SwitchPreferenceCompat mReverbPref;
    private SeekBarPreference mReverbAmountPref;
    private Preference mResetPref;
    private Toast mActiveToast;

    @Override
    public void onCreatePreferences(Bundle savedInstanceState, String rootKey) {
        setPreferencesFromResource(R.xml.dolby_settings, rootKey);
        mController = DolbyController.getInstance(requireContext());

        mUnavailableNotice = findPreference(KEY_UNAVAILABLE);
        mEnabledPref = findPreference(KEY_ENABLED);
        mProfilePref = findPreference(KEY_PROFILE);
        mIeqPref = findPreference(KEY_IEQ);
        mIeqAmountPref = findPreference(KEY_IEQ_AMOUNT);
        mGeqPref = findPreference(KEY_GEQ);
        mBassPref = findPreference(KEY_BASS);
        mVirtualBassPref = findPreference(KEY_VIRTUAL_BASS);
        mVolLevelerPref = findPreference(KEY_VOL_LEVELER);
        mVolLevelerAmountPref = findPreference(KEY_VOL_LEVELER_AMOUNT);
        mDialogPref = findPreference(KEY_DIALOG);
        mDialogAmountPref = findPreference(KEY_DIALOG_AMOUNT);
        mHpVirtPref = findPreference(KEY_HP_VIRT);
        mSpkVirtPref = findPreference(KEY_SPK_VIRT);
        mReverbPref = findPreference(KEY_REVERB);
        mReverbAmountPref = findPreference(KEY_REVERB_AMOUNT);
        mResetPref = findPreference(KEY_RESET);

        mProfilePref.setSummaryProvider(ListPreference.SimpleSummaryProvider.getInstance());
        mIeqPref.setSummaryProvider(ListPreference.SimpleSummaryProvider.getInstance());

        mEnabledPref.setOnPreferenceChangeListener((pref, newValue) -> {
            final boolean on = Boolean.TRUE.equals(newValue);
            if (!mController.setEnabled(on)) {
                showToast(R.string.dolby_apply_failed);
                return false;
            }
            updateControlStates(on);
            return true;
        });

        mProfilePref.setOnPreferenceChangeListener((pref, newValue) -> {
            final int profile = Integer.parseInt(String.valueOf(newValue));
            if (!mController.setProfile(profile)) {
                showToast(R.string.dolby_apply_failed);
                return false;
            }
            refreshPreferences();
            return true;
        });

        mIeqPref.setOnPreferenceChangeListener((pref, newValue) -> {
            final int preset = Integer.parseInt(String.valueOf(newValue));
            if (!mController.setIeqPreset(preset)) {
                showToast(R.string.dolby_apply_failed);
                return false;
            }
            mIeqAmountPref.setEnabled(mController.isEnabled() && preset != 0);
            return true;
        });

        mIeqAmountPref.setOnPreferenceChangeListener((pref, newValue) -> {
            final int val = ((Number) newValue).intValue();
            if (!mController.setIeqAmount(val)) {
                showToast(R.string.dolby_apply_failed);
                return false;
            }
            setLevelSummary(mIeqAmountPref, val, DolbyController.IEQ_AMOUNT_MAX);
            return true;
        });

        mGeqPref.setOnPreferenceClickListener(pref -> {
            startActivity(new Intent(requireContext(), DolbyEqualizerActivity.class));
            return true;
        });

        mBassPref.setOnPreferenceChangeListener((pref, newValue) ->
                applyBoolean(mController.setBassEnhancerEnabled(Boolean.TRUE.equals(newValue))));

        mVirtualBassPref.setOnPreferenceChangeListener((pref, newValue) ->
                applyBoolean(mController.setVirtualBassEnabled(Boolean.TRUE.equals(newValue))));

        mVolLevelerPref.setOnPreferenceChangeListener((pref, newValue) -> {
            final boolean on = Boolean.TRUE.equals(newValue);
            if (!mController.setVolumeLevelerEnabled(on)) {
                showToast(R.string.dolby_apply_failed);
                return false;
            }
            mVolLevelerAmountPref.setEnabled(mController.isEnabled() && on);
            return true;
        });

        mVolLevelerAmountPref.setOnPreferenceChangeListener((pref, newValue) -> {
            final int val = ((Number) newValue).intValue();
            if (!mController.setVolumeLevelerAmount(val)) {
                showToast(R.string.dolby_apply_failed);
                return false;
            }
            mVolLevelerAmountPref.setSummary(getString(R.string.dolby_level_summary,
                    val, DolbyController.VOL_LEVELER_AMOUNT_MAX));
            return true;
        });

        mDialogPref.setOnPreferenceChangeListener((pref, newValue) -> {
            final boolean on = Boolean.TRUE.equals(newValue);
            if (!mController.setDialogueEnhancerEnabled(on)) {
                showToast(R.string.dolby_apply_failed);
                return false;
            }
            mDialogAmountPref.setEnabled(mController.isEnabled() && on);
            return true;
        });

        mDialogAmountPref.setOnPreferenceChangeListener((pref, newValue) -> {
            final int val = ((Number) newValue).intValue();
            if (!mController.setDialogueEnhancerAmount(val)) {
                showToast(R.string.dolby_apply_failed);
                return false;
            }
            mDialogAmountPref.setSummary(getString(R.string.dolby_level_summary,
                    val, DolbyController.DIALOG_AMOUNT_MAX));
            return true;
        });

        mHpVirtPref.setOnPreferenceChangeListener((pref, newValue) ->
                applyBoolean(mController.setHeadphoneVirtualizerEnabled(Boolean.TRUE.equals(newValue))));

        mSpkVirtPref.setOnPreferenceChangeListener((pref, newValue) ->
                applyBoolean(mController.setSpeakerVirtualizerEnabled(Boolean.TRUE.equals(newValue))));

        mReverbPref.setOnPreferenceChangeListener((pref, newValue) -> {
            final boolean on = Boolean.TRUE.equals(newValue);
            if (!mController.setReverbSuppressionEnabled(on)) {
                showToast(R.string.dolby_apply_failed);
                return false;
            }
            mReverbAmountPref.setEnabled(mController.isEnabled() && on);
            return true;
        });

        mReverbAmountPref.setOnPreferenceChangeListener((pref, newValue) -> {
            final int val = ((Number) newValue).intValue();
            if (!mController.setReverbSuppressionAmount(val)) {
                showToast(R.string.dolby_apply_failed);
                return false;
            }
            setLevelSummary(mReverbAmountPref, val, DolbyController.REVERB_AMOUNT_MAX);
            return true;
        });

        mResetPref.setOnPreferenceClickListener(pref -> {
            if (!mController.resetCurrentProfile()) {
                showToast(R.string.dolby_apply_failed);
                return true;
            }
            refreshPreferences();
            showToast(R.string.dolby_reset_done);
            return true;
        });
    }

    @Override
    public void onResume() {
        super.onResume();
        refreshPreferences();
    }

    @Override
    public void onPause() {
        if (mActiveToast != null) {
            mActiveToast.cancel();
            mActiveToast = null;
        }
        super.onPause();
    }

    private void refreshPreferences() {
        final boolean available = mController.isAvailable();
        mUnavailableNotice.setVisible(!available);
        mEnabledPref.setEnabled(available);

        final boolean enabled = available && mController.isEnabled();
        mEnabledPref.setChecked(enabled);

        mProfilePref.setValue(String.valueOf(mController.getProfile()));
        mIeqPref.setValue(String.valueOf(mController.getIeqPreset()));
        final int ieqAmt = mController.getIeqAmount();
        mIeqAmountPref.setValue(ieqAmt);
        setLevelSummary(mIeqAmountPref, ieqAmt, DolbyController.IEQ_AMOUNT_MAX);

        if (!mController.isGeqEnabled()) {
            mGeqPref.setSummary(R.string.dolby_geq_off_summary);
        } else {
            final String[] presetNames =
                    getResources().getStringArray(R.array.dolby_geq_preset_entries);
            final int idx = mController.getMatchingGeqPresetIndex();
            mGeqPref.setSummary(idx >= 0 && idx < presetNames.length
                    ? presetNames[idx]
                    : getString(R.string.dolby_geq_preset_custom));
        }

        mBassPref.setChecked(mController.isBassEnhancerEnabled());
        mVirtualBassPref.setChecked(mController.isVirtualBassEnabled());

        final boolean volOn = mController.isVolumeLevelerEnabled();
        mVolLevelerPref.setChecked(volOn);
        final int volAmt = mController.getVolumeLevelerAmount();
        mVolLevelerAmountPref.setValue(volAmt);
        mVolLevelerAmountPref.setSummary(getString(R.string.dolby_level_summary,
                volAmt, DolbyController.VOL_LEVELER_AMOUNT_MAX));

        final boolean dlgOn = mController.isDialogueEnhancerEnabled();
        mDialogPref.setChecked(dlgOn);
        final int dlgAmt = mController.getDialogueEnhancerAmount();
        mDialogAmountPref.setValue(dlgAmt);
        mDialogAmountPref.setSummary(getString(R.string.dolby_level_summary,
                dlgAmt, DolbyController.DIALOG_AMOUNT_MAX));

        mHpVirtPref.setChecked(mController.isHeadphoneVirtualizerEnabled());
        mSpkVirtPref.setChecked(mController.isSpeakerVirtualizerEnabled());
        mReverbPref.setChecked(mController.isReverbSuppressionEnabled());
        final int reverbAmt = mController.getReverbSuppressionAmount();
        mReverbAmountPref.setValue(reverbAmt);
        setLevelSummary(mReverbAmountPref, reverbAmt, DolbyController.REVERB_AMOUNT_MAX);

        updateControlStates(enabled);
    }

    private void updateControlStates(boolean enabled) {
        final boolean available = mController.isAvailable();
        final boolean active = available && enabled;
        mProfilePref.setEnabled(active);
        mIeqPref.setEnabled(active);
        mIeqAmountPref.setEnabled(active && !"0".equals(mIeqPref.getValue()));
        mGeqPref.setEnabled(active);
        mBassPref.setEnabled(active);
        mVirtualBassPref.setEnabled(active);
        mVolLevelerPref.setEnabled(active);
        mVolLevelerAmountPref.setEnabled(active && mVolLevelerPref.isChecked());
        mDialogPref.setEnabled(active);
        mDialogAmountPref.setEnabled(active && mDialogPref.isChecked());
        mHpVirtPref.setEnabled(active);
        mSpkVirtPref.setEnabled(active);
        mReverbPref.setEnabled(active);
        mReverbAmountPref.setEnabled(active && mReverbPref.isChecked());
        mResetPref.setEnabled(active);
    }

    private void setLevelSummary(SeekBarPreference pref, int value, int max) {
        pref.setSummary(getString(R.string.dolby_level_summary, value, max));
    }

    private boolean applyBoolean(boolean ok) {
        if (!ok) {
            showToast(R.string.dolby_apply_failed);
        }
        return ok;
    }

    private void showToast(int resId) {
        if (mActiveToast != null) {
            mActiveToast.cancel();
        }
        mActiveToast = Toast.makeText(requireContext(), resId, Toast.LENGTH_SHORT);
        mActiveToast.show();
    }
}
