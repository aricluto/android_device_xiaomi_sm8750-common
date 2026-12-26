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

import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.os.IBinder;
import android.os.PowerManager;
import android.util.Log;

import androidx.preference.PreferenceManager;

import com.xiaomi.sm8750.parts.utils.ForegroundAppTracker;

public class ThermalService extends Service implements ForegroundAppTracker.Listener {

    private static final String TAG = "ThermalService";
    private static final boolean DEBUG = false;

    private ThermalUtils mThermalUtils;
    private SharedPreferences mSharedPrefs;
    private PowerManager mPowerManager;
    private boolean mScreenOn = true;
    private boolean mTracking;

    private final SharedPreferences.OnSharedPreferenceChangeListener mPrefsListener =
            (prefs, key) -> {
                if (ThermalUtils.THERMAL_CONTROL.equals(key)) {
                    updateTracking();
                }
            };

    private final BroadcastReceiver mIntentReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (Intent.ACTION_SCREEN_OFF.equals(intent.getAction())) {
                mScreenOn = false;
                updateTracking();
                mThermalUtils.setDefaultThermalProfile();
                return;
            }
            mScreenOn = true;
            updateTracking();
            final String foregroundApp = ForegroundAppTracker.getInstance().getForegroundApp();
            if (foregroundApp != null) {
                mThermalUtils.setThermalProfile(foregroundApp, true);
            } else {
                mThermalUtils.setDefaultThermalProfile();
            }
        }
    };

    @Override
    public void onCreate() {
        if (DEBUG) Log.d(TAG, "Creating service");
        super.onCreate();
        mThermalUtils = new ThermalUtils(this);
        mSharedPrefs = PreferenceManager.getDefaultSharedPreferences(this);
        mSharedPrefs.registerOnSharedPreferenceChangeListener(mPrefsListener);
        mPowerManager = getSystemService(PowerManager.class);
        mScreenOn = mPowerManager == null || mPowerManager.isInteractive();
        registerReceiver();
        updateTracking();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (DEBUG) Log.d(TAG, "Starting service");
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        mSharedPrefs.unregisterOnSharedPreferenceChangeListener(mPrefsListener);
        setTracking(false);
        unregisterReceiver(mIntentReceiver);
        mThermalUtils.release();
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onForegroundAppChanged(String packageName) {
        mThermalUtils.setThermalProfile(packageName);
    }

    private void updateTracking() {
        final boolean shouldTrack = mScreenOn && mThermalUtils.hasConfiguredProfiles();
        setTracking(shouldTrack);
        if (!shouldTrack) {
            mThermalUtils.setDefaultThermalProfile();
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

    private void registerReceiver() {
        IntentFilter filter = new IntentFilter();
        filter.addAction(Intent.ACTION_SCREEN_OFF);
        filter.addAction(Intent.ACTION_SCREEN_ON);
        registerReceiver(mIntentReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
    }
}
