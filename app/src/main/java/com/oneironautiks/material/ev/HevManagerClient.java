package com.oneironautiks.material.ev;

import android.content.Context;
import android.util.Log;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

/**
 * Read-only reflection bridge to the stock HKMC EV/hybrid manager.
 *
 * Everything here is clean-room guesswork from the spec: the class name, how an instance is
 * obtained, and which accessors return battery %/range/charging are all unconfirmed. Getters
 * return null when the value can't be found so the UI falls back to placeholders. Call
 * dumpOnce() on first use and read logcat (tag "EvHev") to discover the real API on device.
 */
public class HevManagerClient {

    private static final String TAG = "EvHev";
    // TODO: confirm on device — HEVManager fully-qualified name and casing.
    private static final String CLASS = "com.hkmc.hev.HEVManager";

    private Object manager;
    private boolean dumped;

    public HevManagerClient(Context ctx) {
        manager = obtain(ctx);
        if (manager == null) {
            Log.w(TAG, "HEVManager not available (reflection returned null)");
        }
    }

    public boolean isAvailable() {
        return manager != null;
    }

    private Object obtain(Context ctx) {
        try {
            Class<?> c = Class.forName(CLASS);
            // TODO: confirm on device — real factory. Try the common shapes in order.
            for (String m : new String[] {"getInstance", "getService", "get", "create"}) {
                try {
                    return c.getMethod(m, Context.class).invoke(null, ctx);
                } catch (Throwable ignore) { /* try next */ }
                try {
                    return c.getMethod(m).invoke(null);
                } catch (Throwable ignore) { /* try next */ }
            }
            try {
                return c.newInstance();
            } catch (Throwable ignore) { /* give up below */ }
        } catch (Throwable t) {
            Log.w(TAG, "obtain() failed", t);
        }
        return null;
    }

    /** Log every field value and method name once so the real EV API can be mapped on device. */
    public void dumpOnce() {
        if (dumped || manager == null) {
            return;
        }
        dumped = true;
        Class<?> c = manager.getClass();
        Log.i(TAG, "HEVManager class = " + c.getName());
        for (Field f : c.getFields()) {
            try {
                Log.i(TAG, "field " + f.getName() + " = " + f.get(manager));
            } catch (Throwable ignore) { /* skip */ }
        }
        for (Method m : c.getMethods()) {
            Log.i(TAG, "method " + m.getName() + " : " + m.getReturnType().getSimpleName());
        }
        // TODO: confirm on device — map the fields/methods above to the getters below.
    }

    // TODO: confirm on device — actual accessor names for each reading.

    public Integer getBatteryPercent() {
        return asInt(invokeNoArg("getBatterySoc", "getSoc", "getStateOfCharge", "getBatteryLevel"));
    }

    public Integer getRangeKm() {
        return asInt(invokeNoArg("getRange", "getEvRange", "getDistanceToEmpty", "getDte"));
    }

    public Boolean isCharging() {
        Object v = invokeNoArg("isCharging", "getChargingState", "getChargeStatus");
        if (v instanceof Boolean) {
            return (Boolean) v;
        }
        if (v instanceof Number) {
            return ((Number) v).intValue() != 0;
        }
        return null;
    }

    public String getEnergyFlow() {
        Object v = invokeNoArg("getEnergyFlow", "getPowerFlow", "getEvFlowState");
        return v == null ? null : String.valueOf(v);
    }

    private Object invokeNoArg(String... names) {
        if (manager == null) {
            return null;
        }
        for (String name : names) {
            try {
                Method m = manager.getClass().getMethod(name);
                return m.invoke(manager);
            } catch (Throwable ignore) { /* try next */ }
        }
        return null;
    }

    private static Integer asInt(Object v) {
        return v instanceof Number ? ((Number) v).intValue() : null;
    }
}
