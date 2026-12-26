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
import android.os.IBinder;
import android.os.PowerManager;
import android.util.Log;

import com.xiaomi.sm8750.parts.utils.ForegroundAppTracker;

public class ThermalService extends Service implements ForegroundAppTracker.Listener {

    private static final String TAG = "ThermalService";
    private static final boolean DEBUG = false;

    private ThermalUtils mThermalUtils;
    private PowerManager mPowerManager;
    private boolean mScreenOn = true;
    private boolean mTracking;

    private final BroadcastReceiver mIntentReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (Intent.ACTION_SCREEN_OFF.equals(intent.getAction())) {
                mScreenOn = false;
                updateTracking();
                return;
            }
            mScreenOn = true;
            if (mThermalUtils.hasConfiguredProfiles()) {
                mThermalUtils.resetLastAppliedState();
                updateTracking();
                if (ForegroundAppTracker.getInstance().getForegroundApp() == null) {
                    mThermalUtils.setDefaultThermalProfile();
                }
            } else {
                updateTracking();
            }
        }
    };

    @Override
    public void onCreate() {
        if (DEBUG) Log.d(TAG, "Creating service");
        super.onCreate();
        mThermalUtils = new ThermalUtils(this, this::updateTracking);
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
        final boolean wasTracking = mTracking;
        setTracking(shouldTrack);
        if (!shouldTrack) {
            mThermalUtils.setDefaultThermalProfile();
        } else if (wasTracking) {
            final String foregroundApp = ForegroundAppTracker.getInstance().getForegroundApp();
            if (foregroundApp != null) {
                mThermalUtils.setThermalProfile(foregroundApp);
            }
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
