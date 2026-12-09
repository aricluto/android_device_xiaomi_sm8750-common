/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.xiaomi.sm8750.parts.refreshrate;

import android.content.ContentResolver;
import android.os.UserHandle;
import android.provider.Settings;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

import com.xiaomi.sm8750.parts.R;

public class RefreshRateTileService extends TileService {

    private static final int MODE_DYNAMIC = 0;
    private static final int MODE_120 = 1;
    private static final int MODE_90 = 2;
    private static final int MODE_60 = 3;
    private static final int MODE_COUNT = 4;

    @Override
    public void onStartListening() {
        super.onStartListening();
        updateTile(readCurrentMode());
    }

    @Override
    public void onClick() {
        super.onClick();
        final int nextMode = (readCurrentMode() + 1) % MODE_COUNT;
        applyMode(nextMode);
        updateTile(nextMode);
    }

    private int readCurrentMode() {
        final ContentResolver resolver = getContentResolver();
        final float peak = Settings.System.getFloatForUser(
                resolver, Settings.System.PEAK_REFRESH_RATE, 120f, UserHandle.USER_CURRENT);
        final float min = Settings.System.getFloatForUser(
                resolver, Settings.System.MIN_REFRESH_RATE, 0f, UserHandle.USER_CURRENT);
        final int peakInt = Math.round(peak);
        final int minInt = Math.round(min);

        if (peakInt <= 60) {
            return MODE_60;
        }
        if (peakInt <= 90) {
            return MODE_90;
        }
        if (minInt >= 120) {
            return MODE_120;
        }
        return MODE_DYNAMIC;
    }

    private void applyMode(int mode) {
        final ContentResolver resolver = getContentResolver();
        final float minRate;
        final float peakRate;
        switch (mode) {
            case MODE_120:
                minRate = 120f;
                peakRate = 120f;
                break;
            case MODE_90:
                minRate = 90f;
                peakRate = 90f;
                break;
            case MODE_60:
                minRate = 60f;
                peakRate = 60f;
                break;
            case MODE_DYNAMIC:
            default:
                minRate = 0f;
                peakRate = 120f;
                break;
        }
        Settings.System.putFloatForUser(
                resolver, Settings.System.MIN_REFRESH_RATE, minRate, UserHandle.USER_CURRENT);
        Settings.System.putFloatForUser(
                resolver, Settings.System.PEAK_REFRESH_RATE, peakRate, UserHandle.USER_CURRENT);
    }

    private void updateTile(int mode) {
        final Tile tile = getQsTile();
        if (tile == null) {
            return;
        }
        tile.setLabel(getString(R.string.refresh_rate_tile_title));
        switch (mode) {
            case MODE_120:
                tile.setSubtitle(getString(R.string.refresh_rate_hz, 120));
                tile.setState(Tile.STATE_ACTIVE);
                break;
            case MODE_90:
                tile.setSubtitle(getString(R.string.refresh_rate_hz, 90));
                tile.setState(Tile.STATE_ACTIVE);
                break;
            case MODE_60:
                tile.setSubtitle(getString(R.string.refresh_rate_hz, 60));
                tile.setState(Tile.STATE_INACTIVE);
                break;
            case MODE_DYNAMIC:
            default:
                tile.setSubtitle(getString(R.string.refresh_rate_tile_dynamic));
                tile.setState(Tile.STATE_ACTIVE);
                break;
        }
        tile.updateTile();
    }
}
