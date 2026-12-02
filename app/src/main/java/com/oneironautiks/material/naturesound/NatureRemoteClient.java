package com.oneironautiks.material.naturesound;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.IBinder;
import android.util.Log;

import java.lang.reflect.Method;

/**
 * Transport control for the nature engine (pause / stop / resume) via the head
 * unit's generic media-remote AIDL interface.
 *
 * This is a SEPARATE bind from {@link NatureSoundClient}'s play-by-index channel
 * (different action + different AIDL interface) even though it targets the same
 * component. Which sound plays is still chosen on the 0x13 channel; this class
 * only carries media key codes (PLAY/PAUSE/STOP/...).
 *
 * The media-remote interface class is not on our compile classpath, so it is
 * reached by reflection. If that class is absent on a given firmware, the
 * reflection fails and {@link #isUnavailable()} becomes true, so the caller can
 * fall back to muting AudioManager's music stream.
 */
public final class NatureRemoteClient {

    private static final String TAG = "NatureRemoteClient";

    // Second bind target (media-remote channel): different action, same component.
    private static final String ACTION =
            "android.intent.action.REMOTE_NATURE_SOUND_SERVICE";
    private static final String PKG = "com.hkmc.av.app.naturesound";
    private static final String CLS =
            "com.hkmc.av.app.naturesound.service.NatureSoundService";

    // Reflected AIDL interface for the nature-sound media remote.
    // TODO: confirm reflected class casing on device.
    private static final String IFACE = "com.hkmc.remote.media.IRemoteNatureSoundService";

    // Standard android.view.KeyEvent media key codes used by sendCommand(keyCode, 0).
    public static final int KEY_PLAY = 126;
    public static final int KEY_PAUSE = 127;
    public static final int KEY_PLAY_PAUSE = 85;
    public static final int KEY_STOP = 86;

    private final Context appContext;

    private boolean bound;        // bindService() called
    private boolean connected;    // onServiceConnected fired and reflection resolved
    private boolean unavailable;  // the reflected interface is absent on this firmware

    private Object remote;        // reflected IRemoteNatureSoundService proxy
    private Method sendCommand;   // sendCommand(int keyCode, int zero)

    private int pendingKey = -1;  // key to send once connected (-1 = none)

    public NatureRemoteClient(Context context) {
        this.appContext = context.getApplicationContext();
    }

    private final ServiceConnection connection = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName name, IBinder service) {
            try {
                // IRemoteNatureSoundService$Stub.asInterface(binder) -> proxy
                Class<?> iface = Class.forName(IFACE);
                Class<?> stub = Class.forName(IFACE + "$Stub");
                remote = stub.getMethod("asInterface", IBinder.class)
                        .invoke(null, service);
                sendCommand = iface.getMethod("sendCommand", int.class, int.class);
                connected = true;
                Log.i(TAG, "media-remote connected");
                if (pendingKey >= 0) {
                    int k = pendingKey;
                    pendingKey = -1;
                    sendNow(k);
                }
            } catch (Throwable t) {
                // Class/method not present on this firmware (or wrong casing):
                // mark unavailable so the caller falls back to AudioManager mute.
                unavailable = true;
                remote = null;
                sendCommand = null;
                Log.w(TAG, "media-remote interface unavailable; will use fallback", t);
            }
        }

        @Override
        public void onServiceDisconnected(ComponentName name) {
            connected = false;
            remote = null;
            sendCommand = null;
            Log.w(TAG, "media-remote disconnected");
        }
    };

    /** Bind eagerly so availability (and the reflected proxy) is usually known
     *  before the user taps pause. Safe to call more than once. */
    public void connect() {
        ensureBound();
    }

    /** True once we have confirmed the reflected interface is absent here. */
    public boolean isUnavailable() {
        return unavailable;
    }

    /**
     * Send a media key (e.g. {@link #KEY_PAUSE}). Binds on first use.
     *
     * @return true if the command was sent or queued for the (available) remote;
     *         false if the remote interface is known to be absent — the caller
     *         should then fall back to AudioManager muting.
     */
    public boolean send(int keyCode) {
        if (unavailable) return false;
        if (connected && sendCommand != null) {
            return sendNow(keyCode);
        }
        // Not connected yet: remember it and bind. Optimistic — treated as handled
        // unless/until the interface proves absent on connect.
        pendingKey = keyCode;
        ensureBound();
        return true;
    }

    private void ensureBound() {
        if (bound) return;
        Intent intent = new Intent(ACTION);
        intent.setComponent(new ComponentName(PKG, CLS)); // explicit bind target
        try {
            bound = appContext.bindService(
                    intent, connection, Context.BIND_AUTO_CREATE);
            if (!bound) {
                appContext.unbindService(connection); // release the registration
                unavailable = true;                   // can't reach it -> fall back
                Log.e(TAG, "bindService returned false for media-remote");
            }
        } catch (SecurityException e) {
            bound = false;
            unavailable = true;
            Log.e(TAG, "media-remote bindService SecurityException", e);
        } catch (IllegalArgumentException e) {
            bound = false;
            unavailable = true;
            Log.e(TAG, "media-remote bindService failed", e);
        }
    }

    private boolean sendNow(int keyCode) {
        try {
            sendCommand.invoke(remote, keyCode, 0); // second arg is always 0
            Log.i(TAG, "sendCommand keyCode=" + keyCode);
            return true;
        } catch (Throwable t) {
            Log.e(TAG, "sendCommand failed for keyCode=" + keyCode, t);
            return false;
        }
    }

    /** Release the binding. Call from the Activity's teardown. */
    public void release() {
        if (bound) {
            try {
                appContext.unbindService(connection);
            } catch (IllegalArgumentException e) {
                Log.w(TAG, "unbindService: not registered", e);
            }
            bound = false;
            connected = false;
            remote = null;
            sendCommand = null;
            pendingKey = -1;
        }
    }
}
