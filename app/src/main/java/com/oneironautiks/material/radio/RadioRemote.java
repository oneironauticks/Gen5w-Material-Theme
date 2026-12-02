package com.oneironautiks.material.radio;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.IBinder;
import android.util.Log;
import android.view.KeyEvent;

import java.lang.reflect.Method;

/**
 * Transport bridge to the stock radio via the per-domain media-remote AIDL.
 *
 * Binds Intent("android.intent.action.REMOTE_RADIO_SERVICE") against
 * com.hkmc.av.app.radioge/.services.RadioAppService, then reflects
 * com.hkmc.remote.media.IRemoteRadioService$Stub.asInterface(binder) and calls
 * sendCommand(int keyCode, int 0). All reflection is wrapped in try/catch; if the
 * service or class is absent every command is a logged no-op.
 */
final class RadioRemote {

    private static final String TAG = "RadioRemote";

    private static final String ACTION = "android.intent.action.REMOTE_RADIO_SERVICE";
    private static final String PKG = "com.hkmc.av.app.radioge";
    private static final String SVC = "com.hkmc.av.app.radioge.services.RadioAppService";
    // TODO: confirm on device — reflected interface class name and casing.
    private static final String IFACE = "com.hkmc.remote.media.IRemoteRadioService";

    private final Context appContext;
    private Object remote;           // IRemoteRadioService instance
    private Method sendCommand;      // sendCommand(int, int)
    private boolean bound;

    RadioRemote(Context context) {
        this.appContext = context.getApplicationContext();
    }

    private final ServiceConnection connection = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName name, IBinder binder) {
            try {
                Class<?> stub = Class.forName(IFACE + "$Stub");
                Method asInterface = stub.getMethod("asInterface", IBinder.class);
                remote = asInterface.invoke(null, binder);
                sendCommand = remote.getClass().getMethod("sendCommand", int.class, int.class);
                Log.i(TAG, "Radio remote connected");
            } catch (Throwable t) {
                // Class/method shape unknown on this build; stay a no-op.
                // TODO: confirm on device — asInterface/sendCommand signature.
                Log.w(TAG, "Radio remote reflection failed", t);
                remote = null;
                sendCommand = null;
            }
        }

        @Override
        public void onServiceDisconnected(ComponentName name) {
            remote = null;
            sendCommand = null;
            Log.i(TAG, "Radio remote disconnected");
        }
    };

    void bind() {
        if (bound) return;
        try {
            Intent intent = new Intent(ACTION);
            intent.setComponent(new ComponentName(PKG, SVC));
            bound = appContext.bindService(intent, connection, Context.BIND_AUTO_CREATE);
            if (!bound) {
                Log.w(TAG, "bindService returned false for " + PKG + "/" + SVC);
            }
        } catch (Throwable t) {
            Log.w(TAG, "bindService threw", t);
            bound = false;
        }
    }

    void unbind() {
        if (!bound) return;
        try {
            appContext.unbindService(connection);
        } catch (Throwable t) {
            Log.w(TAG, "unbindService threw", t);
        }
        bound = false;
        remote = null;
        sendCommand = null;
    }

    boolean isConnected() {
        return sendCommand != null;
    }

    /** Seek/step up. next=87; CONFIRM on device whether this seeks or steps. */
    void seekUp() {
        send(KeyEvent.KEYCODE_MEDIA_NEXT); // 87
    }

    /** Seek/step down. previous=88; CONFIRM on device whether this seeks or steps. */
    void seekDown() {
        send(KeyEvent.KEYCODE_MEDIA_PREVIOUS); // 88
    }

    // TODO: confirm on device — if NEXT/PREVIOUS step presets rather than seek,
    // switch to FAST_FORWARD=90 / REWIND=89 here.

    private void send(int keyCode) {
        if (sendCommand == null || remote == null) {
            Log.w(TAG, "sendCommand no-op (remote not connected), keyCode=" + keyCode);
            return;
        }
        try {
            sendCommand.invoke(remote, keyCode, 0);
        } catch (Throwable t) {
            Log.w(TAG, "sendCommand failed, keyCode=" + keyCode, t);
        }
    }
}
