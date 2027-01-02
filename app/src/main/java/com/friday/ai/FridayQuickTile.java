package com.friday.ai;

import android.app.PendingIntent;
import android.content.Intent;
import android.os.Build;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

/** Quick Settings shortcut that opens FRIDAY directly in voice-listening mode. */
public final class FridayQuickTile extends TileService {
    @Override
    public void onStartListening() {
        super.onStartListening();
        refreshTile();
    }

    @Override
    public void onClick() {
        super.onClick();
        Intent launch = new Intent(this, MainActivity.class)
                .putExtra("voice", true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                        | Intent.FLAG_ACTIVITY_CLEAR_TOP
                        | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent pending = PendingIntent.getActivity(
                this, 7310, launch,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        try {
            startActivityAndCollapse(pending);
        } catch (RuntimeException error) {
            // A tile must fail safely if Android refuses the activity launch.
            android.util.Log.w("FRIDAY", "Could not open voice screen from Quick Settings", error);
        }
        refreshTile();
    }

    private void refreshTile() {
        Tile tile = getQsTile();
        if (tile == null) return;
        tile.setLabel("FRIDAY Voice");
        tile.setState(FridayVoice.active ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
        if (Build.VERSION.SDK_INT >= 29) {
            tile.setSubtitle(FridayVoice.active ? "Voice service active" : "Tap to speak");
        }
        tile.updateTile();
    }
}
