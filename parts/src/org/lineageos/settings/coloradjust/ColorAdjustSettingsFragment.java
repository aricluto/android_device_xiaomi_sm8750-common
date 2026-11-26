/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.settings.coloradjust;

import android.os.Bundle;

import android.content.SharedPreferences;

import com.android.settingslib.widget.SettingsBasePreferenceFragment;

import org.lineageos.settings.R;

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

    @Override
    public void onCreatePreferences(Bundle savedInstanceState, String rootKey) {
        setPreferencesFromResource(R.xml.color_adjust_settings, rootKey);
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
        if (KEYS.contains(key)) {
            ColorAdjustUtils.apply(getContext());
        }
    }
}
