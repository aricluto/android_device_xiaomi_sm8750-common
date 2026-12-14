/*
 * SPDX-FileCopyrightText: Apache-2.0
 */

package com.xiaomi.sm8750.parts.dolby;

import android.os.Bundle;
import android.widget.Toast;

import androidx.preference.ListPreference;
import androidx.preference.Preference;
import androidx.preference.SeekBarPreference;

import com.android.settingslib.widget.MainSwitchPreference;
import com.android.settingslib.widget.SettingsBasePreferenceFragment;

import com.xiaomi.sm8750.parts.R;

public class DolbyEqualizerFragment extends SettingsBasePreferenceFragment {

    private static final String KEY_GEQ_ENABLED = "dolby_geq_enabled";
    private static final String KEY_GEQ_PRESET = "dolby_geq_preset";
    private static final String KEY_GEQ_RESET = "dolby_geq_reset";
    private static final String KEY_BAND_PREFIX = "dolby_geq_band_";

    private DolbyController mController;
    private MainSwitchPreference mEnabledPref;
    private ListPreference mPresetPref;
    private final SeekBarPreference[] mBandPrefs = new SeekBarPreference[DolbyController.GEQ_BANDS];
    private Preference mResetPref;
    private final int[] mGains = new int[DolbyController.GEQ_BANDS];
    private Toast mActiveToast;

    @Override
    public void onCreatePreferences(Bundle savedInstanceState, String rootKey) {
        setPreferencesFromResource(R.xml.dolby_equalizer_settings, rootKey);
        mController = DolbyController.getInstance(requireContext());

        mEnabledPref = findPreference(KEY_GEQ_ENABLED);
        mPresetPref = findPreference(KEY_GEQ_PRESET);
        mResetPref = findPreference(KEY_GEQ_RESET);
        mPresetPref.setSummaryProvider(ListPreference.SimpleSummaryProvider.getInstance());

        mEnabledPref.setOnPreferenceChangeListener((pref, newValue) -> {
            final boolean on = Boolean.TRUE.equals(newValue);
            if (!mController.setGeqEnabled(on)) {
                showToast(R.string.dolby_apply_failed);
                return false;
            }
            updateBandStates(on);
            return true;
        });

        mPresetPref.setOnPreferenceChangeListener((pref, newValue) -> {
            final int preset = Integer.parseInt(String.valueOf(newValue));
            if (preset == DolbyController.GEQ_PRESET_CUSTOM) {
                return true;
            }
            final int[] presetGains = DolbyController.getPresetGains(preset);
            if (!mController.setGeqGains(presetGains)) {
                showToast(R.string.dolby_apply_failed);
                return false;
            }
            System.arraycopy(presetGains, 0, mGains, 0, DolbyController.GEQ_BANDS);
            updateBandViews();
            return true;
        });

        for (int i = 0; i < DolbyController.GEQ_BANDS; i++) {
            final int bandIndex = i;
            final SeekBarPreference bandPref = findPreference(KEY_BAND_PREFIX + i);
            mBandPrefs[i] = bandPref;
            bandPref.setOnPreferenceChangeListener((pref, newValue) -> {
                final int sliderVal = ((Number) newValue).intValue();
                final int db = sliderVal + DolbyController.GEQ_MIN_DB;
                final int prevDb = mGains[bandIndex];
                mGains[bandIndex] = db;
                if (!mController.setGeqGains(mGains)) {
                    mGains[bandIndex] = prevDb;
                    showToast(R.string.dolby_apply_failed);
                    return false;
                }
                bandPref.setSummary(formatDb(db));
                mPresetPref.setValue(String.valueOf(mController.getMatchingGeqPresetIndex()));
                return true;
            });
        }

        mResetPref.setOnPreferenceClickListener(pref -> {
            final int[] flat = new int[DolbyController.GEQ_BANDS];
            if (!mController.setGeqGains(flat)) {
                showToast(R.string.dolby_apply_failed);
                return true;
            }
            System.arraycopy(flat, 0, mGains, 0, DolbyController.GEQ_BANDS);
            updateBandViews();
            mPresetPref.setValue(String.valueOf(DolbyController.GEQ_PRESET_FLAT));
            showToast(R.string.dolby_geq_reset_done);
            return true;
        });
    }

    @Override
    public void onResume() {
        super.onResume();
        refresh();
    }

    @Override
    public void onPause() {
        if (mActiveToast != null) {
            mActiveToast.cancel();
            mActiveToast = null;
        }
        super.onPause();
    }

    private void refresh() {
        final boolean available = mController.isAvailable() && mController.isEnabled();
        final boolean geqEnabled = mController.isGeqEnabled();
        final int[] current = mController.getGeqGains();
        System.arraycopy(current, 0, mGains, 0, DolbyController.GEQ_BANDS);

        mEnabledPref.setEnabled(available);
        mEnabledPref.setChecked(geqEnabled);
        mPresetPref.setValue(String.valueOf(mController.getMatchingGeqPresetIndex()));
        updateBandViews();
        updateBandStates(geqEnabled);
    }

    private void updateBandViews() {
        for (int i = 0; i < DolbyController.GEQ_BANDS; i++) {
            final int db = mGains[i];
            mBandPrefs[i].setValue(db - DolbyController.GEQ_MIN_DB);
            mBandPrefs[i].setSummary(formatDb(db));
        }
    }

    private void updateBandStates(boolean geqEnabled) {
        final boolean active = mController.isAvailable() && mController.isEnabled() && geqEnabled;
        mPresetPref.setEnabled(active);
        mResetPref.setEnabled(active);
        for (SeekBarPreference pref : mBandPrefs) {
            pref.setEnabled(active);
        }
    }

    private String formatDb(int db) {
        if (db > 0) {
            return "+" + db + " dB";
        }
        return db + " dB";
    }

    private void showToast(int resId) {
        if (mActiveToast != null) {
            mActiveToast.cancel();
        }
        mActiveToast = Toast.makeText(requireContext(), resId, Toast.LENGTH_SHORT);
        mActiveToast.show();
    }
}
