/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.xiaomi.sm8750.parts.clearspeaker;

import android.os.Bundle;

import com.android.settingslib.collapsingtoolbar.CollapsingToolbarBaseActivity;

public class ClearSpeakerActivity extends CollapsingToolbarBaseActivity {

    private static final String TAG_CLEAR_SPEAKER = "clear_speaker";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (savedInstanceState == null) {
            getSupportFragmentManager().beginTransaction().replace(
                    com.android.settingslib.collapsingtoolbar.R.id.content_frame,
                    new ClearSpeakerFragment(), TAG_CLEAR_SPEAKER).commit();
        }
    }
}
