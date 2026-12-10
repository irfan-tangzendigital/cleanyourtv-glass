package com.gathin.tvhome;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * {@code adb shell am broadcast -a com.gathin.tvhome.SET_PROFILE --es glass_profile alfie}
 * Writes the per-TV profile (survives {@code install -r}) and brings Glass forward.
 */
public class ProfileReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        try {
            if (intent == null || context == null) return;
            if (!GlassProfile.ACTION.equals(intent.getAction())
                    && intent.getStringExtra(GlassProfile.EXTRA) == null
                    && intent.getStringExtra("profile") == null) {
                return;
            }
            GlassProfile.applyIntent(context, intent);
            Intent home = new Intent(context, MainActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                            | Intent.FLAG_ACTIVITY_CLEAR_TOP
                            | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
                    .putExtra(GlassProfile.EXTRA, GlassProfile.get(context));
            context.startActivity(home);
        } catch (RuntimeException ignored) {
        }
    }
}
