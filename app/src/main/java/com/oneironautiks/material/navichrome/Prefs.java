package com.oneironautiks.material.navichrome;

import android.content.Context;
import android.content.SharedPreferences;

/** Shared config between the config Activity and the Service. */
final class Prefs {
    static final String NAME = "navichrome";
    static final String KEY_ENABLED = "enabled";
    static final String KEY_ALWAYS_SHOW = "always_show";

    private Prefs() {}

    static SharedPreferences get(Context c) {
        return c.getSharedPreferences(NAME, Context.MODE_PRIVATE);
    }
}
