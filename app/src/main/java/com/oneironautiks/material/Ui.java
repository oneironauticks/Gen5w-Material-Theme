package com.oneironautiks.material;

import android.content.Context;
import android.widget.Toast;

/**
 * Toast wrapper gated by build type (BuildConfig.DEV).
 * Dev builds (assembleDebug) stay silent; release builds show toasts to end users.
 */
public final class Ui {

    private Ui() {}

    public static void toast(Context c, int resId) {
        if (!BuildConfig.DEV) Toast.makeText(c, resId, Toast.LENGTH_SHORT).show();
    }

    public static void toastLong(Context c, int resId) {
        if (!BuildConfig.DEV) Toast.makeText(c, resId, Toast.LENGTH_LONG).show();
    }

    public static void toast(Context c, CharSequence text) {
        if (!BuildConfig.DEV) Toast.makeText(c, text, Toast.LENGTH_SHORT).show();
    }
}
