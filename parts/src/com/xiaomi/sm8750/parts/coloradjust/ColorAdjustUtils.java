/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.xiaomi.sm8750.parts.coloradjust;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.IBinder;
import android.os.Parcel;
import android.os.RemoteException;
import android.os.ServiceManager;
import android.util.Log;

import androidx.preference.PreferenceManager;

/**
 * Applies the user's colour adjustments through SurfaceFlinger's colour-matrix backdoor
 * (transaction 1015), which takes a column-major 4x4 matrix and has to keep the identity
 * last row. Red/green/blue gain, saturation, contrast and the colour temperature slider are
 * all folded into that single matrix, so they compose predictably and only one transaction
 * is needed per change.
 */
public final class ColorAdjustUtils {

    private static final String TAG = "ColorAdjustUtils";

    static final String KEY_RED = "color_adjust_red";
    static final String KEY_GREEN = "color_adjust_green";
    static final String KEY_BLUE = "color_adjust_blue";
    static final String KEY_SATURATION = "color_adjust_saturation";
    static final String KEY_CONTRAST = "color_adjust_contrast";
    static final String KEY_TEMPERATURE = "color_adjust_temperature";
    static final String KEY_RESET = "color_adjust_reset";

    static final int DEFAULT_GAIN = 100;
    static final int DEFAULT_SATURATION = 100;
    static final int DEFAULT_CONTRAST = 100;
    static final int DEFAULT_TEMPERATURE = 100;

    private static final String SURFACE_FLINGER_SERVICE = "SurfaceFlinger";
    private static final String SURFACE_COMPOSER_INTERFACE = "android.ui.ISurfaceComposer";
    private static final int TRANSACTION_COLOR_MATRIX = 1015;

    // Rec. 709 luma weights, matching what SurfaceFlinger uses for its saturation matrix.
    private static final float LR = 0.2126f;
    private static final float LG = 0.7152f;
    private static final float LB = 0.0722f;

    // How far the temperature slider pushes the red and blue channels apart.
    private static final float TEMPERATURE_RANGE = 0.25f;

    private static IBinder sSurfaceFlinger;

    private ColorAdjustUtils() {
        // This class is not supposed to be instantiated
    }

    public static void onBootCompleted(Context context) {
        if (!isDefault(context)) {
            apply(context);
        }
    }

    static boolean isDefault(Context context) {
        final SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        return prefs.getInt(KEY_RED, DEFAULT_GAIN) == DEFAULT_GAIN
                && prefs.getInt(KEY_GREEN, DEFAULT_GAIN) == DEFAULT_GAIN
                && prefs.getInt(KEY_BLUE, DEFAULT_GAIN) == DEFAULT_GAIN
                && prefs.getInt(KEY_SATURATION, DEFAULT_SATURATION) == DEFAULT_SATURATION
                && prefs.getInt(KEY_CONTRAST, DEFAULT_CONTRAST) == DEFAULT_CONTRAST
                && prefs.getInt(KEY_TEMPERATURE, DEFAULT_TEMPERATURE) == DEFAULT_TEMPERATURE;
    }

    /** Reads the stored values and pushes them to SurfaceFlinger. */
    public static void apply(Context context) {
        final SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);

        final int red = prefs.getInt(KEY_RED, DEFAULT_GAIN);
        final int green = prefs.getInt(KEY_GREEN, DEFAULT_GAIN);
        final int blue = prefs.getInt(KEY_BLUE, DEFAULT_GAIN);
        final int saturation = prefs.getInt(KEY_SATURATION, DEFAULT_SATURATION);
        final int contrast = prefs.getInt(KEY_CONTRAST, DEFAULT_CONTRAST);
        final int temperature = prefs.getInt(KEY_TEMPERATURE, DEFAULT_TEMPERATURE);

        if (red == DEFAULT_GAIN && green == DEFAULT_GAIN && blue == DEFAULT_GAIN
                && saturation == DEFAULT_SATURATION && contrast == DEFAULT_CONTRAST
                && temperature == DEFAULT_TEMPERATURE) {
            reset();
            return;
        }

        // Warm (< 100) lifts red and drops blue, cool (> 100) does the opposite.
        final float t = (temperature - DEFAULT_TEMPERATURE) / (float) DEFAULT_TEMPERATURE;
        final float tempRed = 1.0f - TEMPERATURE_RANGE * t;
        final float tempBlue = 1.0f + TEMPERATURE_RANGE * t;

        sendMatrix(buildMatrix(
                red / 100f * tempRed,
                green / 100f,
                blue / 100f * tempBlue,
                saturation / 100f,
                contrast / 100f));
    }

    /** Drops back to the display's own colour pipeline. */
    static void reset() {
        sendMatrix(null);
    }

    /**
     * Builds the column-major matrix SurfaceFlinger expects: gain first, then saturation,
     * then contrast (which also needs a 0.5 offset to keep the mid point fixed).
     */
    static float[] buildMatrix(float redGain, float greenGain, float blueGain,
            float saturation, float contrast) {
        final float[] gain = {
                redGain, 0f, 0f, 0f,
                0f, greenGain, 0f, 0f,
                0f, 0f, blueGain, 0f,
                0f, 0f, 0f, 1f,
        };

        // Column-major Rec. 709 saturation matrix: each column scales one input channel.
        final float invSat = 1f - saturation;
        final float[] sat = {
                LR * invSat + saturation, LR * invSat, LR * invSat, 0f,
                LG * invSat, LG * invSat + saturation, LG * invSat, 0f,
                LB * invSat, LB * invSat, LB * invSat + saturation, 0f,
                0f, 0f, 0f, 1f,
        };

        final float offset = 0.5f * (1f - contrast);
        final float[] contrastMatrix = {
                contrast, 0f, 0f, 0f,
                0f, contrast, 0f, 0f,
                0f, 0f, contrast, 0f,
                offset, offset, offset, 1f,
        };

        return multiply(contrastMatrix, multiply(sat, gain));
    }

    /** Column-major 4x4 multiplication: result = a * b. */
    private static float[] multiply(float[] a, float[] b) {
        final float[] out = new float[16];
        for (int col = 0; col < 4; col++) {
            for (int row = 0; row < 4; row++) {
                float sum = 0f;
                for (int k = 0; k < 4; k++) {
                    sum += a[k * 4 + row] * b[col * 4 + k];
                }
                out[col * 4 + row] = sum;
            }
        }
        return out;
    }

    private static synchronized IBinder getSurfaceFlinger() {
        if (sSurfaceFlinger != null && sSurfaceFlinger.isBinderAlive()) {
            return sSurfaceFlinger;
        }
        sSurfaceFlinger = ServiceManager.getService(SURFACE_FLINGER_SERVICE);
        if (sSurfaceFlinger == null) {
            Log.e(TAG, "SurfaceFlinger is not available");
        }
        return sSurfaceFlinger;
    }

    private static void sendMatrix(float[] matrix) {
        final IBinder flinger = getSurfaceFlinger();
        if (flinger == null) {
            return;
        }

        final Parcel data = Parcel.obtain();
        try {
            data.writeInterfaceToken(SURFACE_COMPOSER_INTERFACE);
            if (matrix == null) {
                data.writeInt(0);
            } else {
                data.writeInt(1);
                for (int i = 0; i < 16; i++) {
                    data.writeFloat(matrix[i]);
                }
            }
            flinger.transact(TRANSACTION_COLOR_MATRIX, data, null, 0);
        } catch (RemoteException e) {
            Log.e(TAG, "Failed to set the colour matrix", e);
            sSurfaceFlinger = null;
        } finally {
            data.recycle();
        }
    }
}
