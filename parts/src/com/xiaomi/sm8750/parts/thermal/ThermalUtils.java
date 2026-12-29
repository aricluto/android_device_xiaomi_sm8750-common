/*
 * Copyright (C) 2020 The LineageOS Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.xiaomi.sm8750.parts.thermal;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.UserHandle;
import android.util.ArrayMap;

import androidx.preference.PreferenceManager;

import com.xiaomi.sm8750.parts.utils.FileUtils;

public final class ThermalUtils {

    protected static final int STATE_DEFAULT = 0;
    protected static final int STATE_BENCHMARK = 1;
    protected static final int STATE_BROWSER = 2;
    protected static final int STATE_CAMERA = 3;
    protected static final int STATE_DIALER = 4;
    protected static final int STATE_GAMING = 5;
    protected static final int STATE_STREAMING = 6;
    private static final String THERMAL_CONTROL = "thermal_control";
    private static final String THERMAL_STATE_DEFAULT = "0";
    private static final String THERMAL_STATE_BENCHMARK = "6";
    private static final String THERMAL_STATE_BROWSER = "7";
    private static final String THERMAL_STATE_CAMERA = "15";
    private static final String THERMAL_STATE_DIALER = "5";
    private static final String THERMAL_STATE_GAMING = "18";
    private static final String THERMAL_STATE_STREAMING = "11";

    private static final String THERMAL_BENCHMARK = "thermal.benchmark=";
    private static final String THERMAL_BROWSER = "thermal.browser=";
    private static final String THERMAL_CAMERA = "thermal.camera=";
    private static final String THERMAL_DIALER = "thermal.dialer=";
    private static final String THERMAL_GAMING = "thermal.gaming=";
    private static final String THERMAL_STREAMING = "thermal.streaming=";

    private static final String[] MODE_PREFIXES = {
            THERMAL_BENCHMARK,
            THERMAL_BROWSER,
            THERMAL_CAMERA,
            THERMAL_DIALER,
            THERMAL_GAMING,
            THERMAL_STREAMING,
    };

    private static final int[] MODE_STATES = {
            STATE_BENCHMARK,
            STATE_BROWSER,
            STATE_CAMERA,
            STATE_DIALER,
            STATE_GAMING,
            STATE_STREAMING,
    };

    private static final String[] MODE_SCONFIGS = {
            THERMAL_STATE_BENCHMARK,
            THERMAL_STATE_BROWSER,
            THERMAL_STATE_CAMERA,
            THERMAL_STATE_DIALER,
            THERMAL_STATE_GAMING,
            THERMAL_STATE_STREAMING,
    };

    private static final String THERMAL_SCONFIG = "/sys/class/thermal/thermal_message/sconfig";

    private final Context mContext;
    private final SharedPreferences mSharedPrefs;
    private Runnable mOnProfilesChanged;
    private final ArrayMap<String, Integer> mPackageStateMap = new ArrayMap<>();
    private final ArrayMap<String, String> mPackageSconfigMap = new ArrayMap<>();
    private final SharedPreferences.OnSharedPreferenceChangeListener mPrefsListener =
            (prefs, key) -> {
                if (THERMAL_CONTROL.equals(key)) {
                    reloadCache();
                    if (mOnProfilesChanged != null) {
                        mOnProfilesChanged.run();
                    }
                    if (hasConfiguredProfiles()) {
                        startService(mContext);
                    } else {
                        setDefaultThermalProfile();
                        mContext.stopService(new Intent(mContext, ThermalService.class));
                    }
                }
            };

    private String mLastAppliedState;

    protected ThermalUtils(Context context) {
        this(context, null);
    }

    ThermalUtils(Context context, Runnable onProfilesChanged) {
        mContext = context.getApplicationContext();
        mSharedPrefs = PreferenceManager.getDefaultSharedPreferences(context);
        mOnProfilesChanged = onProfilesChanged;
        reloadCache();
        mSharedPrefs.registerOnSharedPreferenceChangeListener(mPrefsListener);
    }

    void resetLastAppliedState() {
        mLastAppliedState = null;
    }

    void release() {
        mSharedPrefs.unregisterOnSharedPreferenceChangeListener(mPrefsListener);
    }

    public static void startService(Context context) {
        if (FileUtils.fileExists(THERMAL_SCONFIG) && hasConfiguredProfiles(context)) {
            context.startServiceAsUser(new Intent(context, ThermalService.class),
                    UserHandle.CURRENT);
        }
    }

    private static boolean hasConfiguredProfiles(Context context) {
        final SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        final String value = prefs.getString(THERMAL_CONTROL, null);
        if (value == null || value.isEmpty()) {
            return false;
        }
        final String[] modes = value.split(":");
        for (int i = 0; i < MODE_PREFIXES.length && i < modes.length; i++) {
            String segment = modes[i];
            if (segment.startsWith(MODE_PREFIXES[i])) {
                segment = segment.substring(MODE_PREFIXES[i].length());
            }
            for (String pkg : segment.split(",")) {
                if (!pkg.isEmpty()) {
                    return true;
                }
            }
        }
        return false;
    }

    private void writeValue(String profiles) {
        mSharedPrefs.edit().putString(THERMAL_CONTROL, profiles).apply();
    }

    private String getValue() {
        String value = mSharedPrefs.getString(THERMAL_CONTROL, null);

        if (value != null) {
             String[] modes = value.split(":");
             if (modes.length < MODE_PREFIXES.length) value = null;
         }

        if (value == null || value.isEmpty()) {
            value = THERMAL_BENCHMARK + ":" + THERMAL_BROWSER + ":" + THERMAL_CAMERA + ":" +
                    THERMAL_DIALER + ":" + THERMAL_GAMING + ":" + THERMAL_STREAMING;
            writeValue(value);
        }
        return value;
    }

    private void reloadCache() {
        mPackageStateMap.clear();
        mPackageSconfigMap.clear();
        final String value = getValue();
        final String[] modes = value.split(":");
        for (int i = 0; i < MODE_PREFIXES.length && i < modes.length; i++) {
            String segment = modes[i];
            if (segment.startsWith(MODE_PREFIXES[i])) {
                segment = segment.substring(MODE_PREFIXES[i].length());
            }
            if (segment.isEmpty()) {
                continue;
            }
            for (String pkg : segment.split(",")) {
                if (!pkg.isEmpty()) {
                    mPackageStateMap.put(pkg, MODE_STATES[i]);
                    mPackageSconfigMap.put(pkg, MODE_SCONFIGS[i]);
                }
            }
        }
    }

    boolean hasConfiguredProfiles() {
        return !mPackageStateMap.isEmpty();
    }

    protected void writePackage(String packageName, int mode) {
        String value = getValue();
        value = value.replace(packageName + ",", "");
        String[] modes = value.split(":");
        String finalString;

        switch (mode) {
            case STATE_BENCHMARK:
                modes[0] = modes[0] + packageName + ",";
                break;
            case STATE_BROWSER:
                modes[1] = modes[1] + packageName + ",";
                break;
            case STATE_CAMERA:
                modes[2] = modes[2] + packageName + ",";
                break;
            case STATE_DIALER:
                modes[3] = modes[3] + packageName + ",";
                break;
            case STATE_GAMING:
                modes[4] = modes[4] + packageName + ",";
                break;
            case STATE_STREAMING:
                modes[5] = modes[5] + packageName + ",";
                break;
        }

        finalString = modes[0] + ":" + modes[1] + ":" + modes[2] + ":" + modes[3] + ":" +
                modes[4] + ":" + modes[5];

        writeValue(finalString);
        if (mode >= STATE_BENCHMARK && mode <= STATE_STREAMING) {
            final int idx = mode - STATE_BENCHMARK;
            mPackageStateMap.put(packageName, MODE_STATES[idx]);
            mPackageSconfigMap.put(packageName, MODE_SCONFIGS[idx]);
        } else {
            mPackageStateMap.remove(packageName);
            mPackageSconfigMap.remove(packageName);
        }
        if (hasConfiguredProfiles()) {
            startService(mContext);
        }
    }

    protected int getStateForPackage(String packageName) {
        return mPackageStateMap.getOrDefault(packageName, STATE_DEFAULT);
    }

    protected void setDefaultThermalProfile() {
        applyState(THERMAL_STATE_DEFAULT);
    }

    protected void setThermalProfile(String packageName) {
        final String state = mPackageSconfigMap.getOrDefault(packageName, THERMAL_STATE_DEFAULT);
        applyState(state);
    }

    private void applyState(String state) {
        if (state.equals(mLastAppliedState)) {
            return;
        }
        if (FileUtils.writeLine(THERMAL_SCONFIG, state)) {
            mLastAppliedState = state;
        }
    }
}
