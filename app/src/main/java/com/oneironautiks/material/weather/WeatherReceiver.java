package com.oneironautiks.material.weather;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.util.Log;

import java.util.Set;

/**
 * Receives com.hkmc.intent.action.weather_update.
 * On every receipt it LOGS all extras (key / value / type) so the real keys can be
 * discovered on device, then forwards the Bundle to the active listener (the Activity).
 */
public class WeatherReceiver extends BroadcastReceiver {

    public static final String TAG = "WeatherOneironautiks";
    public static final String ACTION_WEATHER_UPDATE = "com.hkmc.intent.action.weather_update";

    public interface Listener {
        void onWeatherUpdate(Bundle extras);
    }

    // Set by the Activity while it is in the foreground; single-screen app so one listener is enough.
    private static Listener sListener;

    public static void setListener(Listener l) {
        sListener = l;
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || !ACTION_WEATHER_UPDATE.equals(intent.getAction())) {
            return;
        }
        Bundle extras = intent.getExtras();
        logExtras(extras);
        if (sListener != null) {
            sListener.onWeatherUpdate(extras);
        }
    }

    /** Dump every extra so the actual key names/types can be confirmed on device. */
    static void logExtras(Bundle extras) {
        if (extras == null) {
            Log.i(TAG, "weather_update received with NO extras");
            return;
        }
        Set<String> keys = extras.keySet();
        Log.i(TAG, "weather_update received, " + keys.size() + " extras:");
        for (String key : keys) {
            Object v = extras.get(key);
            String type = (v == null) ? "null" : v.getClass().getName();
            Log.i(TAG, "  key=" + key + " type=" + type + " value=" + v);
        }
    }
}
