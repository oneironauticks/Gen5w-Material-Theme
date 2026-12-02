package com.oneironautiks.material.music;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.IBinder;
import android.util.Log;
import android.view.KeyEvent;

import java.lang.reflect.Method;

/**
 * Transport control for the stock Music domain via the head unit's per-domain
 * media-remote AIDL. Everything is reflected and wrapped in try/catch, so if the
 * service or interface is absent on a given unit every command is a logged no-op.
 *
 * Shared media-remote facts (shared-design-build.md):
 *   bind Intent("android.intent.action.REMOTE_<DOMAIN>_SERVICE") with the domain component,
 *   interface com.hkmc.remote.media.IRemote<Domain>Service, inner $Stub.asInterface(IBinder),
 *   method sendCommand(int keyCode, int zero=0), keyCode = KeyEvent media keys.
 */
final class MediaRemote {

    private static final String TAG = "OneiroMusicRemote";

    // Music-domain specifics (music-interface-spec.md).
    private static final String BIND_ACTION = "android.intent.action.REMOTE_MUSIC_SERVICE";
    private static final String SERVICE_PKG = "com.daudio.av.app.usbmusic";
    private static final String SERVICE_CLS = "com.daudio.av.app.usbmusic.service.MusicService";
    // TODO: confirm on device — service component package/class casing above.
    private static final String REMOTE_IFACE = "com.hkmc.remote.media.IRemoteMusicService";
    // TODO: confirm on device — reflected interface class name and $Stub casing above.

    private final Context appContext;
    private Object remote; // IRemoteMusicService proxy
    private Method sendCommand;
    private boolean bound;

    MediaRemote(Context context) {
        this.appContext = context.getApplicationContext();
    }

    private final ServiceConnection connection = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName name, IBinder binder) {
            try {
                Class<?> stub = Class.forName(REMOTE_IFACE + "$Stub");
                Method asInterface = stub.getMethod("asInterface", IBinder.class);
                remote = asInterface.invoke(null, binder);
                sendCommand = remote.getClass().getMethod("sendCommand", int.class, int.class);
                Log.i(TAG, "Bound media-remote: " + remote);
            } catch (Throwable t) {
                Log.w(TAG, "Failed to reflect media-remote interface", t);
                remote = null;
                sendCommand = null;
            }
        }

        @Override
        public void onServiceDisconnected(ComponentName name) {
            remote = null;
            sendCommand = null;
        }
    };

    /** Bind the remote service. Safe to call from Activity.onStart/onResume. */
    void bind() {
        if (bound) return;
        try {
            Intent intent = new Intent(BIND_ACTION);
            intent.setComponent(new ComponentName(SERVICE_PKG, SERVICE_CLS));
            bound = appContext.bindService(intent, connection, Context.BIND_AUTO_CREATE);
            if (!bound) {
                Log.w(TAG, "bindService returned false (service absent?)");
            }
        } catch (Throwable t) {
            Log.w(TAG, "bindService threw", t);
            bound = false;
        }
    }

    /** Unbind. Safe to call from Activity.onStop/onDestroy. */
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

    private void send(int keyCode) {
        if (remote == null || sendCommand == null) {
            Log.i(TAG, "no-op transport (not bound): keyCode=" + keyCode);
            return;
        }
        try {
            sendCommand.invoke(remote, keyCode, 0);
        } catch (Throwable t) {
            Log.w(TAG, "sendCommand failed: keyCode=" + keyCode, t);
        }
    }

    void play()      { send(KeyEvent.KEYCODE_MEDIA_PLAY); }       // 126
    void pause()     { send(KeyEvent.KEYCODE_MEDIA_PAUSE); }      // 127
    void playPause() { send(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE); } // 85
    void next()      { send(KeyEvent.KEYCODE_MEDIA_NEXT); }       // 87
    void previous()  { send(KeyEvent.KEYCODE_MEDIA_PREVIOUS); }   // 88
}
