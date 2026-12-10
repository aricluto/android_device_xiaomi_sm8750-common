/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.xiaomi.sm8750.parts.resolution;

import android.content.Context;
import android.graphics.Point;
import android.os.RemoteException;
import android.os.UserHandle;
import android.util.Log;
import android.view.Display;
import android.view.IWindowManager;
import android.view.WindowManagerGlobal;

import com.xiaomi.sm8750.parts.utils.ComponentUtils;

public final class ResolutionUtils {
    private static final String TAG = "ResolutionUtils";
    private static final int DISPLAY = Display.DEFAULT_DISPLAY;

    private ResolutionUtils() {}

    public static void onBootCompleted(Context context) {
        ComponentUtils.setComponentEnabled(context, ResolutionActivity.class, isSupported());
    }

    static boolean isSupported() {
        try {
            Point size = new Point();
            WindowManagerGlobal.getWindowManagerService().getInitialDisplaySize(DISPLAY, size);
            return size.x == 1440 && size.y == 3200;
        } catch (RemoteException e) {
            Log.e(TAG, "Cannot read native display size", e);
            return false;
        }
    }

    static String getResolution() {
        try {
            Point size = new Point();
            WindowManagerGlobal.getWindowManagerService().getBaseDisplaySize(DISPLAY, size);
            return Integer.toString(size.x);
        } catch (RemoteException e) {
            Log.e(TAG, "Cannot read display size", e);
            return null;
        }
    }

    static boolean setResolution(String value) {
        if (!isSupported() || (!"1080".equals(value) && !"1440".equals(value))) {
            return false;
        }
        IWindowManager wm = WindowManagerGlobal.getWindowManagerService();
        Point previousSize = new Point();
        int previousDensity = 0;
        int userId = UserHandle.myUserId();
        try {
            wm.getBaseDisplaySize(DISPLAY, previousSize);
            previousDensity = wm.getBaseDisplayDensity(DISPLAY);
            int width = Integer.parseInt(value);
            int height = width == 1080 ? 2400 : 3200;
            if (previousSize.x == width && previousSize.y == height) {
                return true;
            }
            // Scale the user's current density with the render size to preserve UI size.
            int density = Math.round(previousDensity * (float) width / previousSize.x);
            if (width == 1440) {
                wm.clearForcedDisplaySize(DISPLAY);
            } else {
                wm.setForcedDisplaySize(DISPLAY, width, height);
            }
            if (density == wm.getInitialDisplayDensity(DISPLAY)) {
                wm.clearForcedDisplayDensityForUser(DISPLAY, userId);
            } else {
                wm.setForcedDisplayDensityForUser(DISPLAY, density, userId);
            }
            return true;
        } catch (RemoteException | SecurityException e) {
            Log.e(TAG, "Cannot change display resolution", e);
            if (previousSize.x > 0 && previousDensity > 0) {
                try {
                    wm.setForcedDisplaySize(DISPLAY, previousSize.x, previousSize.y);
                    wm.setForcedDisplayDensityForUser(DISPLAY, previousDensity, userId);
                } catch (RemoteException | SecurityException rollbackError) {
                    Log.e(TAG, "Cannot restore previous display configuration", rollbackError);
                }
            }
            return false;
        }
    }
}
