/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.xiaomi.sm8750.parts.coloradjust;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;

import androidx.preference.Preference;
import androidx.preference.SeekBarPreference;

import com.android.settingslib.widget.SettingsBasePreferenceFragment;

import com.xiaomi.sm8750.parts.R;

import java.util.Arrays;
import java.util.List;

public class ColorAdjustSettingsFragment extends SettingsBasePreferenceFragment
        implements SharedPreferences.OnSharedPreferenceChangeListener {

    private static final List<String> KEYS = Arrays.asList(
            ColorAdjustUtils.KEY_RED,
            ColorAdjustUtils.KEY_GREEN,
            ColorAdjustUtils.KEY_BLUE,
            ColorAdjustUtils.KEY_SATURATION,
            ColorAdjustUtils.KEY_CONTRAST,
            ColorAdjustUtils.KEY_TEMPERATURE);

    private boolean mResetting;

    @Override
    public void onCreatePreferences(Bundle savedInstanceState, String rootKey) {
        setPreferencesFromResource(R.xml.color_adjust_settings, rootKey);
        final Preference resetPref = findPreference(ColorAdjustUtils.KEY_RESET);
        if (resetPref != null) {
            resetPref.setOnPreferenceClickListener(preference -> {
                resetToDefaults();
                return true;
            });
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        getPreferenceManager().getSharedPreferences()
                .registerOnSharedPreferenceChangeListener(this);
    }

    @Override
    public void onPause() {
        getPreferenceManager().getSharedPreferences()
                .unregisterOnSharedPreferenceChangeListener(this);
        super.onPause();
    }

    @Override
    public void onSharedPreferenceChanged(SharedPreferences prefs, String key) {
        if (!mResetting && KEYS.contains(key)) {
            final Context context = getContext();
            if (context != null) {
                ColorAdjustUtils.apply(context);
            }
        }
    }

    private void resetToDefaults() {
        mResetting = true;
        try {
            resetSeekBar(ColorAdjustUtils.KEY_RED, ColorAdjustUtils.DEFAULT_GAIN);
            resetSeekBar(ColorAdjustUtils.KEY_GREEN, ColorAdjustUtils.DEFAULT_GAIN);
            resetSeekBar(ColorAdjustUtils.KEY_BLUE, ColorAdjustUtils.DEFAULT_GAIN);
            resetSeekBar(ColorAdjustUtils.KEY_TEMPERATURE, ColorAdjustUtils.DEFAULT_TEMPERATURE);
            resetSeekBar(ColorAdjustUtils.KEY_SATURATION, ColorAdjustUtils.DEFAULT_SATURATION);
            resetSeekBar(ColorAdjustUtils.KEY_CONTRAST, ColorAdjustUtils.DEFAULT_CONTRAST);
        } finally {
            mResetting = false;
        }
        ColorAdjustUtils.reset();
    }

    private void resetSeekBar(String key, int defaultValue) {
        final SeekBarPreference pref = findPreference(key);
        if (pref != null) {
            pref.setValue(defaultValue);
        }
    }
}
