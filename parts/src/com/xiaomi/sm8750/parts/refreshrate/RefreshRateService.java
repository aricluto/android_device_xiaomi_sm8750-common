/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.xiaomi.sm8750.parts.refreshrate;

import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.IBinder;

import com.xiaomi.sm8750.parts.utils.ForegroundAppTracker;

public class RefreshRateService extends Service implements ForegroundAppTracker.Listener {

    private SharedPreferences mPrefs;
    private boolean mTracking;
    private int mLastAppliedRate;

    private final SharedPreferences.OnSharedPreferenceChangeListener mPrefsListener =
            (prefs, key) -> updateTracking();

    @Override
    public void onCreate() {
        super.onCreate();
        // Recover the user's settings if we were killed while forcing a refresh rate
        RefreshRateUtils.restoreUserRefreshRate(this);
        mPrefs = getSharedPreferences(RefreshRateUtils.PREFS_NAME, Context.MODE_PRIVATE);
        mPrefs.registerOnSharedPreferenceChangeListener(mPrefsListener);
        updateTracking();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        mPrefs.unregisterOnSharedPreferenceChangeListener(mPrefsListener);
        setTracking(false);
        RefreshRateUtils.restoreUserRefreshRate(this);
        mLastAppliedRate = 0;
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onForegroundAppChanged(String packageName) {
        final int refreshRate = RefreshRateUtils.getRefreshRateForPackage(this, packageName);
        if (refreshRate == mLastAppliedRate) {
            return;
        }
        if (refreshRate > 0) {
            RefreshRateUtils.applyRefreshRate(this, refreshRate);
        } else {
            RefreshRateUtils.restoreUserRefreshRate(this);
        }
        mLastAppliedRate = refreshRate;
    }

    private void updateTracking() {
        final boolean shouldTrack = RefreshRateUtils.hasConfiguredPackages(this);
        setTracking(shouldTrack);
        if (!shouldTrack && mLastAppliedRate != 0) {
            RefreshRateUtils.restoreUserRefreshRate(this);
            mLastAppliedRate = 0;
        }
    }

    private void setTracking(boolean tracking) {
        if (tracking == mTracking) {
            return;
        }
        mTracking = tracking;
        if (tracking) {
            ForegroundAppTracker.getInstance().addListener(this);
        } else {
            ForegroundAppTracker.getInstance().removeListener(this);
        }
    }
}
