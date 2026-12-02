package com.oneironautiks.material.naturesound;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.IBinder;
import android.os.Parcel;
import android.os.RemoteException;
import android.util.Log;

/**
 * Thin client for the head unit's stock "Nature Sound" remote service.
 *
 * Binds once (lazily, on first play), then calls transaction 0x13
 * ("play nature sound by index") on the returned binder exactly as the
 * interoperability spec documents. Binding is asynchronous, so a tap made
 * before the binder is connected is remembered and replayed in
 * {@link ServiceConnection#onServiceConnected}.
 *
 * All of the service's identifiers are facts from the interface spec:
 *   - action, package/class of the service
 *   - the AIDL interface descriptor (written as the Parcel interface token)
 *   - transaction code 0x13, int index 0..20, boolean reply
 */
public final class NatureSoundClient {

    private static final String TAG = "NatureSoundClient";

    // Bind target (interface spec).
    private static final String ACTION =
            "android.intent.action.NATURE_SOUND_REMOTE_SERVICE";
    private static final String PKG = "com.hkmc.av.app.naturesound";
    private static final String CLS =
            "com.hkmc.av.app.naturesound.service.NatureSoundService";

    // AIDL interface descriptor, written as the Parcel interface token.
    private static final String DESCRIPTOR =
            "com.hkmc.av.app.naturesound.remoteservice.aidl.INatureSoundServiceListener";

    // Transaction code for "play nature sound by index".
    private static final int TX_PLAY_BY_INDEX = 0x13;

    // Valid index range the service accepts.
    static final int MIN_INDEX = 0;
    static final int MAX_INDEX = 20;

    private final Context appContext;

    private IBinder binder;
    private boolean bound;      // bindService() has been called (not yet necessarily connected)
    private boolean connected;  // onServiceConnected has fired and binder is live
    private int pendingIndex = -1; // index to send once connected (-1 = none)

    public NatureSoundClient(Context context) {
        // Hold the application context so binding outlives config changes.
        this.appContext = context.getApplicationContext();
    }

    private final ServiceConnection connection = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName name, IBinder service) {
            binder = service;
            connected = true;
            Log.i(TAG, "connected to NatureSoundService");
            if (pendingIndex >= 0) {
                int idx = pendingIndex;
                pendingIndex = -1;
                sendPlay(idx);
            }
        }

        @Override
        public void onServiceDisconnected(ComponentName name) {
            binder = null;
            connected = false;
            Log.w(TAG, "disconnected from NatureSoundService");
        }
    };

    /**
     * Request that the given sound index be played. Binds the service on first
     * use. If the binder is not connected yet, the index is remembered and sent
     * from {@link ServiceConnection#onServiceConnected}.
     *
     * @return false only if the index is out of the service's 0..20 range.
     */
    public boolean play(int index) {
        if (index < MIN_INDEX || index > MAX_INDEX) {
            Log.w(TAG, "play(): index out of range: " + index);
            return false;
        }
        if (connected && binder != null) {
            sendPlay(index);
        } else {
            pendingIndex = index; // replayed once connected
            ensureBound();
        }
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
                // bindService returned false: the service could not be found/bound.
                appContext.unbindService(connection); // clean up the registration
                Log.e(TAG, "bindService returned false for " + PKG + "/" + CLS);
            }
        } catch (SecurityException e) {
            bound = false;
            Log.e(TAG, "bindService SecurityException", e);
        } catch (IllegalArgumentException e) {
            bound = false;
            Log.e(TAG, "bindService failed (service not cleaned up)", e);
        }
    }

    /** Perform the actual transact 0x13 with the index. */
    private boolean sendPlay(int index) {
        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        try {
            data.writeInterfaceToken(DESCRIPTOR);
            data.writeInt(index);
            binder.transact(TX_PLAY_BY_INDEX, data, reply, 0);
            reply.readException();                 // standard AIDL error channel
            boolean ok = (reply.readInt() != 0);   // service returns a boolean
            Log.i(TAG, "play index " + index + " -> " + ok);
            return ok;
        } catch (RemoteException e) {
            Log.e(TAG, "transact 0x13 failed for index " + index, e);
            return false;
        } finally {
            data.recycle();
            reply.recycle();
        }
    }

    // TODO: confirm on device — there is no confirmed "stop" transaction code.
    // For v1, stopping is handled by the Activity via AudioManager (pause/volume);
    // this client does not guess a stop code. Add one here only once confirmed.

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
            binder = null;
            pendingIndex = -1;
        }
    }
}
