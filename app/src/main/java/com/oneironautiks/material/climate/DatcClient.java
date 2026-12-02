package com.oneironautiks.material.climate;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.IBinder;
import android.util.Log;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;

/**
 * VIEW-ONLY bridge to the HKMC DATC climate service.
 *
 * Everything here is reflective and best-effort: the real AIDL interface and its getter/field names
 * are not known off-device, so we bind the service, resolve {@code asInterface(IBinder)}, LOG every
 * method on the interface (candidate getters) and attempt to register a logging listener so the real
 * callback signatures can be discovered on device. No control commands are ever sent (display only).
 *
 * All class names, the bind action and the register-method name are // TODO: confirm on device.
 */
class DatcClient {

    private static final String TAG = "ClimateDATC";

    // // TODO: confirm on device — names/action taken from spec, not verified.
    private static final String SERVICE_PKG = "com.hkmc.telematics.service.apps.climate";
    private static final String IFACE_CLASS = "com.hkmc.datc.IDATCService";
    private static final String LISTENER_CLASS = "com.hkmc.datc.IDATCListener";
    private static final String BIND_ACTION = "com.hkmc.datc.IDATCService";

    interface Callback {
        void onAvailable();
        void onUnavailable();
    }

    private final Context context;
    private final Callback callback;
    private boolean bound;

    private final ServiceConnection conn = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName name, IBinder binder) {
            Log.i(TAG, "DATC connected: " + name);
            try {
                Object service = asInterface(binder);
                logInterfaceMethods(service);
                registerLoggingListener(service);
                callback.onAvailable();
            } catch (Throwable t) {
                // Reflection failed — treat as unavailable so the fallback button shows.
                Log.e(TAG, "DATC reflection failed", t);
                callback.onUnavailable();
            }
        }

        @Override
        public void onServiceDisconnected(ComponentName name) {
            Log.w(TAG, "DATC disconnected: " + name);
            callback.onUnavailable();
        }
    };

    DatcClient(Context context, Callback callback) {
        this.context = context.getApplicationContext();
        this.callback = callback;
    }

    /** Attempts to bind the DATC service; reports unavailable if it cannot be bound. */
    void start() {
        Intent intent = new Intent(BIND_ACTION);
        intent.setPackage(SERVICE_PKG);
        // // TODO: confirm on device — may need an explicit ComponentName instead of action+package.
        if (context.getPackageManager().resolveService(intent, 0) == null) {
            Log.w(TAG, "DATC service did not resolve: " + intent);
            callback.onUnavailable();
            return;
        }
        try {
            bound = context.bindService(intent, conn, Context.BIND_AUTO_CREATE);
        } catch (SecurityException e) {
            Log.e(TAG, "bindService denied", e);
            bound = false;
        }
        if (!bound) {
            Log.w(TAG, "bindService returned false for " + intent);
            callback.onUnavailable();
        }
    }

    void stop() {
        if (bound) {
            try {
                context.unbindService(conn);
            } catch (IllegalArgumentException ignored) {
                // Not registered / already unbound.
            }
            bound = false;
        }
    }

    /** {@code IDATCService.Stub.asInterface(binder)} by reflection. */
    private Object asInterface(IBinder binder) throws Exception {
        Class<?> stub = Class.forName(IFACE_CLASS + "$Stub");
        Method asInterface = stub.getMethod("asInterface", IBinder.class);
        return asInterface.invoke(null, binder);
    }

    /** Logs every declared method of the service interface so real getters can be identified. */
    private void logInterfaceMethods(Object service) {
        if (service == null) {
            Log.w(TAG, "asInterface returned null");
            return;
        }
        Class<?> iface = service.getClass();
        for (Method m : iface.getMethods()) {
            Log.i(TAG, "DATC method: " + m);
        }
    }

    /**
     * Builds a dynamic-proxy IDATCListener that logs every callback and tries to register it.
     * NOTE: a java.lang.reflect.Proxy is not a Binder, so cross-process registration may be rejected;
     * on device the generated IDATCListener.Stub is likely required. // TODO: confirm on device.
     */
    private void registerLoggingListener(Object service) {
        try {
            Class<?> listenerIface = Class.forName(LISTENER_CLASS);
            Object listener = Proxy.newProxyInstance(
                    listenerIface.getClassLoader(),
                    new Class<?>[]{listenerIface},
                    new InvocationHandler() {
                        @Override
                        public Object invoke(Object proxy, Method method, Object[] args) {
                            // LOG every callback/field on first receipt (spec).
                            StringBuilder sb = new StringBuilder("DATC callback: ").append(method.getName());
                            if (args != null) {
                                for (Object a : args) {
                                    sb.append(' ').append(a);
                                }
                            }
                            Log.i(TAG, sb.toString());
                            return null;
                        }
                    });

            Method register = findRegisterMethod(service.getClass(), listenerIface);
            if (register != null) {
                Log.i(TAG, "Registering listener via: " + register);
                register.invoke(service, listener);
            } else {
                Log.w(TAG, "No register-listener method found on DATC interface");
            }
        } catch (Throwable t) {
            // Non-fatal: we stay connected and keep view-only defaults.
            Log.e(TAG, "listener registration failed", t);
        }
    }

    /** Finds a single-arg method that accepts the listener interface (register/set listener). */
    private Method findRegisterMethod(Class<?> iface, Class<?> listenerIface) {
        for (Method m : iface.getMethods()) {
            Class<?>[] params = m.getParameterTypes();
            if (params.length == 1 && params[0].isAssignableFrom(listenerIface)) {
                return m;
            }
        }
        return null;
    }
}
