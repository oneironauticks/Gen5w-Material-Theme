package com.oneironautiks.material.valet;

import com.oneironautiks.material.BaseScreenActivity;

import com.oneironautiks.material.R;

import android.app.Activity;
import android.content.ActivityNotFoundException;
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
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Valet screen shell (oneironautiks dark style).
 * UI + startup discovery of the stock valet package + a working "Open" fallback.
 * No real stock binder/broadcast is wired — see discoverStockApi() and the mode switch.
 */
public class ValetActivity extends BaseScreenActivity {

    private static final String TAG = "ValetScreen";
    // Confirmed from Bluetooth.odex / HKMC_ValetMode.odex.
    private static final String STOCK_PKG = "com.hkmc.software.telematics.valetmode";
    // System-wide valet state broadcasts (consumed by Climate, BT, Settings, …).
    private static final String VALET_ON = "com.hkmc.intent.action.VALET_ON";
    private static final String VALET_OFF = "com.hkmc.intent.action.VALET_OFF";

    private final Handler clockHandler = new Handler(Looper.getMainLooper());
    private final SimpleDateFormat clockFormat = new SimpleDateFormat("HH:mm", Locale.US);

    private TextView clockView;
    private TextView statusView;
    private Switch modeSwitch;
    private boolean valetOn;       // last real state observed from the system broadcast
    private boolean applyingState; // guard: distinguish programmatic sync from a user toggle

    private final BroadcastReceiver valetReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent it) {
            if (it == null || it.getAction() == null) return;
            applyState(VALET_ON.equals(it.getAction()));
        }
    };

    private final Runnable clockTick = new Runnable() {
        @Override
        public void run() {
            clockView.setText(clockFormat.format(new Date()));
            clockHandler.postDelayed(this, 1000L);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.valet_activity_valet);
        enterImmersive();

        clockView = (TextView) findViewById(R.id.valet_clock);
        statusView = (TextView) findViewById(R.id.valet_status);

        modeSwitch = (Switch) findViewById(R.id.valet_mode_switch);
        modeSwitch.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                if (applyingState) return; // programmatic sync from the state broadcast, not a user action
                // Valet is PIN-protected: delegate the secured enable/disable to the stock app and
                // revert the visual until the real VALET_ON/OFF broadcast confirms the new state.
                applyState(valetOn);
                openStockValet();
            }
        });

        Button open = (Button) findViewById(R.id.valet_btn_open);
        open.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openStockValet();
            }
        });

        discoverStockApi();
    }

    @Override
    protected void onResume() {
        super.onResume();
        clockHandler.post(clockTick);
        IntentFilter f = new IntentFilter();
        f.addAction(VALET_ON);
        f.addAction(VALET_OFF);
        try { registerReceiver(valetReceiver, f); } catch (Exception e) { Log.w(TAG, "register", e); }
    }

    @Override
    protected void onPause() {
        super.onPause();
        clockHandler.removeCallbacks(clockTick);
        try { unregisterReceiver(valetReceiver); } catch (IllegalArgumentException ignored) { }
    }

    /** Reflect the real system valet state without re-triggering the user-toggle path. */
    private void applyState(boolean on) {
        valetOn = on;
        applyingState = true;
        modeSwitch.setChecked(on);
        applyingState = false;
        statusView.setText(on ? R.string.valet_status_on : R.string.valet_status_off);
    }

    private void enterImmersive() {
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
    }

    /**
     * Best-effort startup discovery: enumerate the stock app's exposed components and log them
     * so the real binder/broadcast can be identified on device. Hardcodes nothing.
     */
    private void discoverStockApi() {
        PackageManager pm = getPackageManager();
        try {
            PackageInfo info = pm.getPackageInfo(STOCK_PKG,
                    PackageManager.GET_SERVICES
                            | PackageManager.GET_RECEIVERS
                            | PackageManager.GET_PROVIDERS);
            Log.i(TAG, "Stock valet package found: " + STOCK_PKG);

            if (info.services != null) {
                for (ServiceInfo s : info.services) {
                    Log.i(TAG, "  service:  " + s.name);
                }
            }
            if (info.receivers != null) {
                for (ActivityInfo r : info.receivers) {
                    Log.i(TAG, "  receiver: " + r.name);
                }
            }
            if (info.providers != null) {
                for (ProviderInfo p : info.providers) {
                    Log.i(TAG, "  provider: " + p.name + " authority=" + p.authority);
                }
            }
            // TODO: confirm valet stock API on device — intent-filter actions are not exposed via
            // PackageInfo; capture them from the device dump (dumpsys package) once available.
        } catch (PackageManager.NameNotFoundException e) {
            Log.w(TAG, "Stock valet package not installed: " + STOCK_PKG + " (fallback Open still shown)");
        }
    }

    /**
     * Fallback that must work: launch the stock valet app.
     * Primary: getLaunchIntentForPackage. If null, resolve a MAIN/LAUNCHER activity in that package.
     */
    private void openStockValet() {
        PackageManager pm = getPackageManager();
        Intent launch = pm.getLaunchIntentForPackage(STOCK_PKG);

        if (launch == null) {
            Intent main = new Intent(Intent.ACTION_MAIN);
            main.addCategory(Intent.CATEGORY_LAUNCHER);
            main.setPackage(STOCK_PKG);
            List<ResolveInfo> matches = pm.queryIntentActivities(main, 0);
            if (matches != null && !matches.isEmpty()) {
                ActivityInfo ai = matches.get(0).activityInfo;
                launch = new Intent(Intent.ACTION_MAIN);
                launch.addCategory(Intent.CATEGORY_LAUNCHER);
                launch.setClassName(ai.packageName, ai.name);
                launch.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                Log.i(TAG, "Resolved stock valet launcher: " + ai.packageName + "/" + ai.name);
            }
        }

        if (launch == null) {
            Log.w(TAG, "No launchable stock valet activity found");
            Toast.makeText(this, R.string.valet_not_found, Toast.LENGTH_LONG).show();
            return;
        }

        try {
            startActivity(launch);
        } catch (ActivityNotFoundException e) {
            Log.w(TAG, "Failed to start stock valet", e);
            Toast.makeText(this, R.string.valet_not_found, Toast.LENGTH_LONG).show();
        }
    }
}
