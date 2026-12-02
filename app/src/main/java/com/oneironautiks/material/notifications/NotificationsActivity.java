package com.oneironautiks.material.notifications;

import com.oneironautiks.material.BaseScreenActivity;

import com.oneironautiks.material.R;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ProviderInfo;
import android.content.pm.ResolveInfo;
import android.content.pm.ServiceInfo;
import android.content.pm.ActivityInfo;
import android.os.Bundle;
import android.os.Handler;
import android.text.TextUtils;
import android.util.Log;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Notifications screen (oneironautiks shell).
 *
 * This is an HKMC-proprietary feature with no readable offline API, so this app:
 *   1) shows a dark oneironautiks-style shell (empty state at the shell stage),
 *   2) best-effort DISCOVERS the stock app's exposed pieces and logs them (no hardcoded binder),
 *   3) always provides a working "Open" fallback that launches the stock app.
 */
public class NotificationsActivity extends BaseScreenActivity {

    private static final String TAG = "OneirNotifications";

    /** Stock vehicle-notifications package (per spec). */
    private static final String STOCK_PKG = "com.hkmc.telematics.apps.Notification";

    // Confirmed notification broadcasts (HKMC_TAppNotification.odex). Contents are bytecode-resolved,
    // so every extra is logged and the best text extra is surfaced into the list.
    private static final String[] NOTI_ACTIONS = {
            "NEW_NOTI_DIALOG",
            "com.hkmc.telematics.service.Vrm.NEW_RECALL_NOTI_DOWNLOADED"
    };

    private TextView clock;
    private ListView list;
    private View empty;
    private final ArrayList<String> items = new ArrayList<String>();
    private ArrayAdapter<String> adapter;
    private final Handler handler = new Handler();
    private final SimpleDateFormat clockFmt = new SimpleDateFormat("HH:mm", Locale.US);
    private final SimpleDateFormat stampFmt = new SimpleDateFormat("MM-dd HH:mm", Locale.US);

    private final BroadcastReceiver notiReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent it) {
            if (it == null) return;
            Bundle ex = it.getExtras();
            if (ex != null) for (String k : ex.keySet()) Log.i(TAG, it.getAction() + " | " + k + "=" + ex.get(k));
            String text = bestText(ex);
            items.add(0, stampFmt.format(new Date()) + "   " + (text != null ? text : it.getAction()));
            adapter.notifyDataSetChanged();
            list.setVisibility(View.VISIBLE);
            empty.setVisibility(View.GONE);
        }
    };

    private final Runnable clockTick = new Runnable() {
        @Override public void run() {
            if (clock != null) {
                clock.setText(clockFmt.format(new Date()));
            }
            // Re-align to the next minute boundary.
            long now = System.currentTimeMillis();
            handler.postDelayed(this, 60000L - (now % 60000L));
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.notifications_activity_notifications);

        clock = (TextView) findViewById(R.id.notifications_clock);
        list = (ListView) findViewById(R.id.notifications_list);
        empty = findViewById(R.id.notifications_empty);
        final int textColor = getResources().getColor(R.color.text);
        adapter = new ArrayAdapter<String>(this, android.R.layout.simple_list_item_1, items) {
            @Override public View getView(int pos, View convert, android.view.ViewGroup parent) {
                TextView tv = (TextView) super.getView(pos, convert, parent);
                tv.setTextColor(textColor);
                tv.setTextSize(17);
                return tv;
            }
        };
        list.setAdapter(adapter);

        Button open = (Button) findViewById(R.id.notifications_btn_open);
        open.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                openStock();
            }
        });

        // Discovery is read-only logging; safe to run every launch.
        discoverStockApp();
    }

    @Override
    protected void onResume() {
        super.onResume();
        handler.post(clockTick);
        IntentFilter f = new IntentFilter();
        for (String a : NOTI_ACTIONS) f.addAction(a);
        try { registerReceiver(notiReceiver, f); } catch (Exception e) { Log.w(TAG, "register", e); }
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(clockTick);
        try { unregisterReceiver(notiReceiver); } catch (IllegalArgumentException ignored) { }
    }

    /** Pick the most message-like string extra (longest non-trivial string). */
    private static String bestText(Bundle ex) {
        if (ex == null) return null;
        String best = null;
        for (String k : ex.keySet()) {
            Object v = ex.get(k);
            if (v instanceof String && !TextUtils.isEmpty((String) v)) {
                String s = (String) v;
                if (best == null || s.length() > best.length()) best = s;
            }
        }
        return best;
    }

    /**
     * Best-effort discovery: enumerate the stock package's services/receivers/providers and
     * log them so the real binder/broadcast can be identified later. Nothing is hardcoded.
     * TODO: confirm notifications stock API on device (bind target + transact/action).
     */
    private void discoverStockApp() {
        PackageManager pm = getPackageManager();
        try {
            PackageInfo info = pm.getPackageInfo(STOCK_PKG,
                    PackageManager.GET_SERVICES
                            | PackageManager.GET_RECEIVERS
                            | PackageManager.GET_PROVIDERS);

            Log.i(TAG, "Stock package found: " + STOCK_PKG
                    + " versionName=" + info.versionName + " versionCode=" + info.versionCode);

            if (info.services != null) {
                for (ServiceInfo s : info.services) {
                    Log.i(TAG, "  service: " + s.packageName + "/" + s.name
                            + " exported=" + s.exported + " permission=" + s.permission);
                }
            }
            if (info.receivers != null) {
                for (ActivityInfo r : info.receivers) {
                    Log.i(TAG, "  receiver: " + r.packageName + "/" + r.name
                            + " exported=" + r.exported);
                }
            }
            if (info.providers != null) {
                for (ProviderInfo p : info.providers) {
                    Log.i(TAG, "  provider: " + p.packageName + "/" + p.name
                            + " authority=" + p.authority + " exported=" + p.exported);
                }
            }
        } catch (PackageManager.NameNotFoundException e) {
            Log.w(TAG, "Stock package not installed: " + STOCK_PKG, e);
        } catch (Exception e) {
            Log.w(TAG, "Discovery failed for " + STOCK_PKG, e);
        }
    }

    /**
     * Fallback that must work: launch the stock app. Primary path is a launch intent;
     * if that is null (no LAUNCHER entry), resolve a MAIN activity scoped to the package.
     */
    private void openStock() {
        PackageManager pm = getPackageManager();

        Intent launch = pm.getLaunchIntentForPackage(STOCK_PKG);
        if (launch == null) {
            Intent main = new Intent(Intent.ACTION_MAIN);
            main.setPackage(STOCK_PKG);
            List<ResolveInfo> matches = pm.queryIntentActivities(main, 0);
            if (matches != null && !matches.isEmpty()) {
                ActivityInfo ai = matches.get(0).activityInfo;
                launch = new Intent(Intent.ACTION_MAIN);
                launch.setClassName(ai.packageName, ai.name);
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            }
        }

        if (launch != null) {
            try {
                startActivity(launch);
                return;
            } catch (Exception e) {
                Log.w(TAG, "Failed to launch " + STOCK_PKG, e);
            }
        }

        Log.w(TAG, "No launchable entry for " + STOCK_PKG);
        Toast.makeText(this, R.string.notifications_unavailable, Toast.LENGTH_SHORT).show();
    }
}
