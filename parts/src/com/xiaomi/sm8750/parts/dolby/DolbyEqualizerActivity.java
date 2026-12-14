/*
 * SPDX-FileCopyrightText: Apache-2.0
 */

package com.xiaomi.sm8750.parts.dolby;

import android.os.Bundle;

import com.android.settingslib.collapsingtoolbar.CollapsingToolbarBaseActivity;

public class DolbyEqualizerActivity extends CollapsingToolbarBaseActivity {

    private static final String TAG_GEQ = "dolby_geq";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (savedInstanceState == null) {
            getSupportFragmentManager().beginTransaction().replace(
                    com.android.settingslib.collapsingtoolbar.R.id.content_frame,
                    new DolbyEqualizerFragment(), TAG_GEQ).commit();
        }
    }
}
