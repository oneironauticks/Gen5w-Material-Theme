package com.oneironautiks.material.iot;

import com.oneironautiks.material.BaseScreenActivity;

import com.oneironautiks.material.R;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ProviderInfo;
import android.content.pm.ResolveInfo;
import android.content.pm.ServiceInfo;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.text.TextUtils;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Connected (IoT / Car-to-Home) screen. Wired to the real stock interface reversed from
 * HKMC_CarToHomeIoT.odex: broadcast actions com.hkmc.telematics.iot.action.request_device_{update,
 * control,pending} / .updated / .action.response_device_control, extras DEVICE_ID / DEVICE_NAME /
 * DEVICE_ON_OFF / DEVICE_STATUS / PENDING_COUNT. Device list + status are read from the broadcasts;
 * a tile toggle echoes the device's own on/off format back via request_device_control.
 */
public class ConnectedActivity extends BaseScreenActivity {

    private static final String TAG = "oneironautiks.iot";
    private static final String STOCK_PKG = "com.hkmc.telematics.apps.iot";
    private static final String STOCK_MAIN = "com.hkmc.telematics.apps.iot.ui.IotMainActivity";

    private static final String A_UPDATED = "com.hkmc.telematics.iot.updated";
    private static final String A_RESP_CONTROL = "com.hkmc.telematics.iot.action.response_device_control";
    private static final String A_REQ_UPDATE = "com.hkmc.telematics.iot.action.request_device_update";
    private static final String A_REQ_CONTROL = "com.hkmc.telematics.iot.action.request_device_control";
    private static final String A_REQ_PENDING = "com.hkmc.telematics.iot.action.request_device_pending";

    private static final String EX = "com.hkmc.telematics.iot.extra.";

    private final Handler clockHandler = new Handler();
    private final SimpleDateFormat clockFmt = new SimpleDateFormat("HH:mm", Locale.US);
    private TextView clockView;
    private LinearLayout tiles;

    private final Map<String, Device> devices = new LinkedHashMap<String, Device>();
    private boolean loggedOnce;

    private final Runnable clockTick = new Runnable() {
        @Override public void run() {
            if (clockView != null) clockView.setText(clockFmt.format(new Date()));
            clockHandler.postDelayed(this, 60000L - (System.currentTimeMillis() % 60000L));
        }
    };

    private final BroadcastReceiver iotReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent it) {
            if (it == null) return;
            Bundle ex = it.getExtras();
            if (!loggedOnce && ex != null) {
                loggedOnce = true;
                for (String k : ex.keySet()) Log.i(TAG, it.getAction() + " | " + k + "=" + ex.get(k));
            }
            if (ex == null) return;
            String id = get(ex, "DEVICE_ID");
            if (id == null) return;
            Device d = devices.get(id);
            if (d == null) { d = new Device(); d.id = id; devices.put(id, d); }
            String name = get(ex, "DEVICE_NAME");
            if (name != null) d.name = name;
            String onOff = get(ex, "DEVICE_ON_OFF");
            if (onOff != null) d.rawOnOff = onOff;
            String status = get(ex, "DEVICE_STATUS");
            if (status != null) d.status = status;
            renderTiles();
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.iot_activity_connected);

        clockView = (TextView) findViewById(R.id.iot_clock);
        tiles = (LinearLayout) findViewById(R.id.iot_tiles);

        findViewById(R.id.iot_btn_open).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openStockApp(); }
        });

        renderTiles();
        discoverStockApp();
    }

    @Override protected void onResume() {
        super.onResume();
        clockTick.run();
        IntentFilter f = new IntentFilter();
        f.addAction(A_UPDATED);
        f.addAction(A_RESP_CONTROL);
        try { registerReceiver(iotReceiver, f); } catch (Exception e) { Log.w(TAG, "register", e); }
        // Ask the stock service to publish the current device list + any pending commands.
        sendBroadcastSafe(A_REQ_UPDATE);
        sendBroadcastSafe(A_REQ_PENDING);
    }

    @Override protected void onPause() {
        super.onPause();
        clockHandler.removeCallbacks(clockTick);
        try { unregisterReceiver(iotReceiver); } catch (IllegalArgumentException ignored) { }
    }

    // --- device tiles --------------------------------------------------------

    private void renderTiles() {
        if (tiles == null) return;
        tiles.removeAllViews();
        if (devices.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText(R.string.iot_no_devices);
            empty.setTextColor(getResources().getColor(R.color.text_secondary));
            empty.setTextSize(18);
            empty.setGravity(Gravity.CENTER);
            tiles.addView(empty, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            return;
        }
        for (Device d : devices.values()) tiles.addView(tile(d));
    }

    private View tile(final Device d) {
        boolean on = d.isOn();
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER);
        int pad = dp(16);
        card.setPadding(pad, pad, pad, pad);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(getResources().getColor(R.color.card));
        bg.setCornerRadius(dp(16));
        bg.setStroke(dp(2), on ? getResources().getColor(R.color.accent)
                                : getResources().getColor(R.color.card_border));
        card.setBackground(bg);

        TextView name = new TextView(this);
        name.setText(TextUtils.isEmpty(d.name) ? d.id : d.name);
        name.setTextColor(getResources().getColor(R.color.text));
        name.setTextSize(20);
        name.setGravity(Gravity.CENTER);
        card.addView(name);

        TextView state = new TextView(this);
        String s = on ? getString(R.string.iot_on) : getString(R.string.iot_off);
        if (!TextUtils.isEmpty(d.status)) s = s + " · " + d.status;
        state.setText(s);
        state.setTextColor(getResources().getColor(on ? R.color.accent : R.color.text_secondary));
        state.setTextSize(15);
        state.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = dp(10);
        card.addView(state, slp);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        lp.leftMargin = dp(12);
        lp.rightMargin = dp(12);
        card.setLayoutParams(lp);
        card.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { toggle(d); }
        });
        return card;
    }

    // Send a control command echoing the device's own on/off string format (flipped).
    private void toggle(Device d) {
        if (d.rawOnOff == null) { sendBroadcastSafe(A_REQ_UPDATE); return; }
        Intent i = new Intent(A_REQ_CONTROL);
        i.putExtra(EX + "DEVICE_ID", d.id);
        i.putExtra(EX + "DEVICE_ON_OFF", flip(d.rawOnOff));
        try { sendBroadcast(i); } catch (Exception e) { Log.w(TAG, "control", e); }
        // The stock service confirms via A_RESP_CONTROL / A_UPDATED, which refreshes the tile.
    }

    private static String flip(String raw) {
        String s = raw.trim().toLowerCase(Locale.US);
        if (s.equals("1") || s.equals("on") || s.equals("true")) {
            if (raw.equals("1")) return "0";
            if (s.equals("on")) return raw.equals("ON") ? "OFF" : "off";
            return "false";
        }
        if (raw.equals("0")) return "1";
        if (s.equals("off")) return raw.equals("OFF") ? "ON" : "on";
        if (s.equals("false")) return "true";
        return raw; // unknown format: leave unchanged (safer than guessing)
    }

    private String get(Bundle ex, String shortKey) {
        Object v = ex.get(EX + shortKey);
        if (v == null) v = ex.get(shortKey);
        return v == null ? null : String.valueOf(v);
    }

    private void sendBroadcastSafe(String action) {
        try { sendBroadcast(new Intent(action)); } catch (Exception e) { Log.w(TAG, "send " + action, e); }
    }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    /** Best-effort discovery of the stock app's exposed pieces (read-only logging). */
    private void discoverStockApp() {
        PackageManager pm = getPackageManager();
        try {
            PackageInfo info = pm.getPackageInfo(STOCK_PKG,
                    PackageManager.GET_SERVICES | PackageManager.GET_RECEIVERS | PackageManager.GET_PROVIDERS);
            Log.i(TAG, "stock IoT app found: " + STOCK_PKG + " v" + info.versionName);
            if (info.services != null)
                for (ServiceInfo s : info.services) Log.i(TAG, "  service:  " + s.name);
            if (info.receivers != null)
                for (ActivityInfo r : info.receivers) Log.i(TAG, "  receiver: " + r.name);
            if (info.providers != null)
                for (ProviderInfo p : info.providers) Log.i(TAG, "  provider: " + p.name + " auth=" + p.authority);
        } catch (PackageManager.NameNotFoundException e) {
            Log.w(TAG, "stock IoT app not installed: " + STOCK_PKG);
        }
    }

    /** Working fallback: open the stock IoT app (confirmed main activity, then launch intent). */
    private void openStockApp() {
        PackageManager pm = getPackageManager();
        Intent launch = new Intent(Intent.ACTION_MAIN);
        launch.setClassName(STOCK_PKG, STOCK_MAIN);
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (pm.resolveActivity(launch, 0) == null) {
            launch = pm.getLaunchIntentForPackage(STOCK_PKG);
            if (launch == null) {
                Intent main = new Intent(Intent.ACTION_MAIN);
                main.setPackage(STOCK_PKG);
                List<ResolveInfo> hits = pm.queryIntentActivities(main, 0);
                if (hits != null && !hits.isEmpty()) {
                    ActivityInfo ai = hits.get(0).activityInfo;
                    launch = new Intent(Intent.ACTION_MAIN);
                    launch.setClassName(ai.packageName, ai.name);
                    launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                }
            }
        }
        if (launch != null) {
            try { startActivity(launch); return; } catch (Exception e) { Log.w(TAG, "start stock IoT", e); }
        }
        Toast.makeText(this, R.string.iot_stock_not_found, Toast.LENGTH_LONG).show();
    }

    private static final class Device {
        String id = "";
        String name = "";
        String status = "";
        String rawOnOff;   // exact on/off string as reported, used to echo-flip on toggle
        boolean isOn() {
            if (rawOnOff == null) return false;
            String s = rawOnOff.trim().toLowerCase(Locale.US);
            return s.equals("1") || s.equals("on") || s.equals("true");
        }
    }
}
