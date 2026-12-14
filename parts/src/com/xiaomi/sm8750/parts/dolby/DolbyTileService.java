/*
 * SPDX-FileCopyrightText: Apache-2.0
 */

package com.xiaomi.sm8750.parts.dolby;

import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

public class DolbyTileService extends TileService {

    @Override
    public void onStartListening() {
        super.onStartListening();
        updateTile();
    }

    @Override
    public void onClick() {
        super.onClick();
        final DolbyController controller = DolbyController.getInstance(this);
        if (controller.isAvailable()) {
            controller.setEnabled(!controller.isEnabled());
        }
        updateTile();
    }

    private void updateTile() {
        final Tile tile = getQsTile();
        if (tile == null) {
            return;
        }
        final DolbyController controller = DolbyController.getInstance(this);
        tile.setLabel(getString(com.xiaomi.sm8750.parts.R.string.dolby_title));
        if (!controller.isAvailable()) {
            tile.setState(Tile.STATE_UNAVAILABLE);
            tile.setSubtitle(getString(com.xiaomi.sm8750.parts.R.string.dolby_tile_unavailable));
        } else {
            final boolean enabled = controller.isEnabled();
            tile.setState(enabled ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
            if (enabled) {
                final String[] profiles = getResources().getStringArray(
                        com.xiaomi.sm8750.parts.R.array.dolby_profile_entries);
                final int profile = controller.getProfile();
                tile.setSubtitle(profile >= 0 && profile < profiles.length
                        ? profiles[profile]
                        : getString(com.xiaomi.sm8750.parts.R.string.dolby_tile_on));
            } else {
                tile.setSubtitle(getString(com.xiaomi.sm8750.parts.R.string.dolby_tile_off));
            }
        }
        tile.updateTile();
    }
}
