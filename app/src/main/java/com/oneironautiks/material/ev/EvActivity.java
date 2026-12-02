package com.oneironautiks.material.ev;

import com.oneironautiks.material.BaseScreenActivity;
import com.oneironautiks.material.R;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

/**
 * EV read-only dashboard, fed by the stock broadcasts (reversed: _build/spec/live-interfaces-spec.md):
 * com.hkmc.daudio.app.ev.VCMS_STATUS_CHANGED and com.hkmc.intent.action.hev_update, keys
 * batteryLevel / batteryLevelText / range / rangeUnit. Every extra is logged (tag "EvHev") so
 * remaining keys can be confirmed on device.
 */
public class EvActivity extends BaseScreenActivity {

    private static final String TAG = "EvHev";
    private static final String STOCK_PKG = "com.hkmc.daudio.app.ev3";

    private BatteryRingView ring;
    private TextView rangeValue, chargingValue, flowValue;

    private final BroadcastReceiver receiver = new BroadcastReceiver() {
        public void onReceive(Context c, Intent it) {
            if (it == null) return;
            Bundle ex = it.getExtras();
            if (ex != null) for (String k : ex.keySet()) Log.d(TAG, it.getAction() + " | " + k + "=" + ex.get(k));

            Integer soc = asInt(get(it, "batteryLevel", "batteryLevelText", "display_soc", "DISPLAY_SOC", "soc"));
            if (soc != null) ring.setPercent(soc);
            String r = get(it, "range", "DTE_CUR", "dte_cur");
            if (r != null) {
                String ru = get(it, "rangeUnit", "DTE_UNIT");
                rangeValue.setText(r + " " + (ru != null ? ru : "km"));
            }
            String charging = get(it, "charging", "chargingStatus", "plugged");
            String remain = get(it, "chargingTime", "CHARGING_INTEGRATED_REM_TIME", "remTime");
            if (charging != null) {
                boolean on = "1".equals(charging) || "true".equalsIgnoreCase(charging);
                String s = on ? getString(R.string.ev_charging_on) : getString(R.string.ev_charging_off);
                if (on && remain != null) s = s + " · " + getString(R.string.ev_charge_remain, remain);
                chargingValue.setText(s);
            }
            // energy-flow tile doubles as drive-mode readout (both are display-only EV state)
            String flow = get(it, "energyFlow", "powerFlow");
            String mode = get(it, "driveMode", "drivingMode");
            if (flow != null || mode != null) flowValue.setText(flow != null ? flow : mode);
        }
    };

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.ev_activity_ev);

        ring = findViewById(R.id.ev_ring);
        rangeValue = findViewById(R.id.ev_range_value);
        chargingValue = findViewById(R.id.ev_charging_value);
        flowValue = findViewById(R.id.ev_flow_value);

        Button openStock = findViewById(R.id.ev_open_stock);
        openStock.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { openStock(); }
        });
    }

    @Override protected void onResume() {
        super.onResume();
        IntentFilter f = new IntentFilter();
        f.addAction("com.hkmc.daudio.app.ev.VCMS_STATUS_CHANGED");
        f.addAction("com.hkmc.intent.action.hev_update");
        try { registerReceiver(receiver, f); } catch (Exception e) { Log.w(TAG, "register", e); }
        try { sendBroadcast(new Intent("com.hkmc.intent.action.request_hev_update")); } catch (Exception e) { Log.w(TAG, "prime", e); }
    }

    @Override protected void onPause() {
        super.onPause();
        try { unregisterReceiver(receiver); } catch (Exception e) { /* not registered */ }
    }

    private String get(Intent it, String... keys) {
        Bundle ex = it.getExtras();
        if (ex == null) return null;
        for (String k : keys) if (ex.containsKey(k) && ex.get(k) != null) return String.valueOf(ex.get(k));
        return null;
    }

    private static Integer asInt(String s) {
        if (s == null) return null;
        StringBuilder d = new StringBuilder();
        for (int i = 0; i < s.length(); i++) if (Character.isDigit(s.charAt(i))) d.append(s.charAt(i));
        try { return d.length() == 0 ? null : Integer.valueOf(d.toString()); } catch (NumberFormatException e) { return null; }
    }

    private void openStock() {
        Intent i = getPackageManager().getLaunchIntentForPackage(STOCK_PKG);
        if (i != null) startActivity(i);
        else Toast.makeText(this, R.string.ev_stock_not_found, Toast.LENGTH_SHORT).show();
    }
}
