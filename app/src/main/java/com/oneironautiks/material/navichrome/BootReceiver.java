package com.oneironautiks.material.navichrome;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Starts the overlay service on boot (only if the user enabled it). */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (!Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())) return;
        if (!Prefs.get(context).getBoolean(Prefs.KEY_ENABLED, false)) return;
        context.startService(new Intent(context, NaviChromeService.class));
    }
}
