package com.oneironautiks.material.sports;

import com.oneironautiks.material.BaseScreenActivity;

import com.oneironautiks.material.R;

import android.app.Activity;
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
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * oneironautiks "Sports" shell. Framework views only, hardcoded dark palette.
 * Built clean-room from spec; no decompiled/stock sources were read.
 */
public class SportsActivity extends BaseScreenActivity {

    private static final String TAG = "OneironautiksSports";

    // Confirmed from HKMC_Sports.odex.
    private static final String STOCK_PKG = "com.hkmc.telematics.Sports";
    private static final String STOCK_MAIN = "com.hkmc.telematics.Sports.ui.SportsMainActivity";

    private final SimpleDateFormat clockFmt = new SimpleDateFormat("HH:mm", Locale.US);
    private TextView clock;
    private TextView status;

    // Clock ticks on the minute via the framework's ACTION_TIME_TICK broadcast.
    private final BroadcastReceiver timeTick = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { updateClock(); }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.sports_activity_sports);

        clock = (TextView) findViewById(R.id.sports_clock);
        status = (TextView) findViewById(R.id.sports_status);
        updateClock();

        findViewById(R.id.sports_open_button).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openStockApp(); }
        });

        discoverStockComponents();
    }

    @Override
    protected void onResume() {
        super.onResume();
        registerReceiver(timeTick, new IntentFilter(Intent.ACTION_TIME_TICK));
        updateClock();
    }

    @Override
    protected void onPause() {
        super.onPause();
        try {
            unregisterReceiver(timeTick);
        } catch (IllegalArgumentException ignored) {
            // Not registered; harmless.
        }
    }

    private void updateClock() {
        clock.setText(clockFmt.format(new Date()));
    }

    /**
     * Best-effort discovery: enumerate the stock app's services/receivers/providers and log them,
     * so the real binder/broadcast can be identified later. Never hardcodes a service/transact.
     */
    private void discoverStockComponents() {
        PackageManager pm = getPackageManager();
        try {
            PackageInfo pi = pm.getPackageInfo(STOCK_PKG,
                    PackageManager.GET_SERVICES
                            | PackageManager.GET_RECEIVERS
                            | PackageManager.GET_PROVIDERS);
            Log.i(TAG, "Stock package found: " + STOCK_PKG + " versionName=" + pi.versionName);

            if (pi.services != null) {
                for (ServiceInfo s : pi.services) {
                    Log.i(TAG, "service: " + s.name
                            + " exported=" + s.exported
                            + " permission=" + s.permission);
                }
            }
            if (pi.receivers != null) {
                for (ActivityInfo r : pi.receivers) {
                    Log.i(TAG, "receiver: " + r.name + " exported=" + r.exported);
                }
            }
            if (pi.providers != null) {
                for (ProviderInfo p : pi.providers) {
                    Log.i(TAG, "provider: " + p.name
                            + " authority=" + p.authority
                            + " exported=" + p.exported);
                }
            }
            // TODO: confirm sports stock API on device — this feature is HKMC-proprietary with no
            //       readable API offline. Inspect the logged components/actions above, then wire the
            //       real binder/broadcast here. Do NOT hardcode a service/transact before that.
        } catch (PackageManager.NameNotFoundException e) {
            Log.w(TAG, "Stock sports package not installed: " + STOCK_PKG);
        } catch (Exception e) {
            Log.w(TAG, "Stock component discovery failed", e);
        }
    }

    /**
     * Working fallback: launch the stock app. Primary path is getLaunchIntentForPackage; if that is
     * null, resolve a MAIN/LAUNCHER activity limited to the stock package.
     */
    private void openStockApp() {
        PackageManager pm = getPackageManager();
        Intent launch = new Intent(Intent.ACTION_MAIN);
        launch.setClassName(STOCK_PKG, STOCK_MAIN);
        if (pm.resolveActivity(launch, 0) == null) launch = pm.getLaunchIntentForPackage(STOCK_PKG);

        if (launch == null) {
            Intent main = new Intent(Intent.ACTION_MAIN);
            main.addCategory(Intent.CATEGORY_LAUNCHER);
            main.setPackage(STOCK_PKG);
            List<ResolveInfo> hits = pm.queryIntentActivities(main, 0);
            if (hits != null && !hits.isEmpty()) {
                ActivityInfo ai = hits.get(0).activityInfo;
                launch = new Intent(Intent.ACTION_MAIN);
                launch.addCategory(Intent.CATEGORY_LAUNCHER);
                launch.setClassName(ai.packageName, ai.name);
            }
        }

        if (launch != null) {
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            try {
                startActivity(launch);
                return;
            } catch (Exception e) {
                Log.w(TAG, "Failed to start stock sports app", e);
            }
        }

        status.setText(R.string.sports_stock_unavailable);
        Log.w(TAG, "No launchable component for " + STOCK_PKG);
    }
}
