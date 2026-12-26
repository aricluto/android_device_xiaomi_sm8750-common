/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.xiaomi.sm8750.parts.fpsinfo;

import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.BatteryManager;

import com.xiaomi.sm8750.parts.utils.FileUtils;

/**
 * Reads the values shown by the overlay. The readers return -1 on failure,
 * except the battery temperature, which returns Integer.MIN_VALUE.
 */
final class StatsReader {

    private static final String FPS_PREFIX = "fps:";
    private static final IntentFilter BATTERY_FILTER =
            new IntentFilter(Intent.ACTION_BATTERY_CHANGED);

    private long mLastCpuTotal;
    private long mLastCpuIdle;

    float readFps() {
        final String line = FileUtils.readOneLine(FpsInfoUtils.FPS_NODE);
        if (line == null) {
            return -1;
        }
        // e.g. "fps: 120.0 duration:1000000 frame_count:120"
        final int prefixIdx = line.indexOf(FPS_PREFIX);
        if (prefixIdx < 0) {
            return -1;
        }
        final int len = line.length();
        int start = prefixIdx + FPS_PREFIX.length();
        while (start < len && line.charAt(start) <= ' ') {
            start++;
        }
        int end = start;
        boolean seenDot = false;
        while (end < len) {
            final char c = line.charAt(end);
            if (c >= '0' && c <= '9') {
                end++;
            } else if (c == '.' && !seenDot && end > start) {
                seenDot = true;
                end++;
            } else {
                break;
            }
        }
        if (end == start || line.charAt(end - 1) == '.') {
            return -1;
        }
        try {
            return Float.parseFloat(line.substring(start, end));
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    /** CPU usage in percent since the previous call. */
    int readCpuUsage() {
        // cpu user nice system idle iowait irq softirq steal ...
        final String line = FileUtils.readOneLine(FpsInfoUtils.CPU_STAT_NODE);
        if (line == null || !line.startsWith("cpu ")) {
            return -1;
        }
        final int len = line.length();
        int idx = 4;
        long total = 0;
        long idle = 0;
        int fieldCount = 0;
        while (fieldCount < 8 && idx < len) {
            while (idx < len && line.charAt(idx) <= ' ') {
                idx++;
            }
            if (idx >= len) {
                break;
            }
            long value = 0;
            final int start = idx;
            while (idx < len) {
                final char c = line.charAt(idx);
                if (c < '0' || c > '9') {
                    break;
                }
                value = value * 10 + (c - '0');
                idx++;
            }
            if (idx == start || (idx < len && line.charAt(idx) > ' ')) {
                return -1;
            }
            fieldCount++;
            total += value;
            if (fieldCount == 4 || fieldCount == 5) {
                idle += value;
            }
        }
        if (fieldCount < 8) {
            return -1;
        }

        final long totalDelta = total - mLastCpuTotal;
        final long idleDelta = idle - mLastCpuIdle;
        final boolean firstSample = mLastCpuTotal == 0;
        mLastCpuTotal = total;
        mLastCpuIdle = idle;
        if (firstSample || totalDelta <= 0) {
            return -1;
        }
        return (int) (100 * (totalDelta - idleDelta) / totalDelta);
    }

    int readGpuBusy() {
        // e.g. "12 %"
        return readLeadingNumber(FpsInfoUtils.GPU_BUSY_NODE);
    }

    int readGpuClockMhz() {
        final int clockHz = readLeadingNumber(FpsInfoUtils.GPU_CLOCK_NODE);
        return clockHz < 0 ? -1 : clockHz / 1000000;
    }

    /** Battery temperature in tenths of a degree Celsius. */
    int readBatteryTemp(Context context) {
        final Intent intent = context.registerReceiver(null, BATTERY_FILTER);
        return intent != null
                ? intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Integer.MIN_VALUE)
                : Integer.MIN_VALUE;
    }

    private static int readLeadingNumber(String fileName) {
        final String line = FileUtils.readOneLine(fileName);
        if (line == null) {
            return -1;
        }
        final int len = line.length();
        int idx = 0;
        while (idx < len && line.charAt(idx) <= ' ') {
            idx++;
        }
        if (idx >= len) {
            return -1;
        }
        long value = 0;
        final int start = idx;
        while (idx < len) {
            final char c = line.charAt(idx);
            if (c < '0' || c > '9') {
                break;
            }
            value = value * 10 + (c - '0');
            if (value > Integer.MAX_VALUE) {
                return -1;
            }
            idx++;
        }
        return idx > start ? (int) value : -1;
    }
}
