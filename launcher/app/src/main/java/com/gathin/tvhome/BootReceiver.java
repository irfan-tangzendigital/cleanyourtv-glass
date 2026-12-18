package com.gathin.tvhome;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * After boot, bring Glass to the front while launcherx stays the system home. A failed start is
 * ignored: Home still works through launcherx, and the next short HOME press retries via InputKeyService.
 */
public class BootReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || !Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())) return;
        HomeOverride.startGlass(context);
    }
}
