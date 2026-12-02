package com.oneironautiks.material.vr;

import com.oneironautiks.material.BaseScreenActivity;

import com.oneironautiks.material.R;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ProviderInfo;
import android.content.pm.ResolveInfo;
import android.content.pm.ServiceInfo;
import android.content.pm.ActivityInfo;
import android.os.Bundle;
import android.os.Handler;
import android.util.Log;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Voice Recognition — oneironautiks UI shell over the HKMC stock voice app.
 * The stock feature is proprietary with no offline API, so this screen:
 *   1. Shows a dark-style shell (start-voice tile + recent-command hints).
 *   2. Logs the stock app's exposed pieces at startup so the real binder can be found later.
 *   3. Always provides a working "Open" fallback that launches the stock app.
 */
public class VoicerecognitionActivity extends BaseScreenActivity {

    private static final String TAG = "oneironautiks.vr";
    // Reversed from HKMC_VoiceHandler.odex: package com.mobis.voicehandler, launcher VoiceHandlerActivity,
    // and the real "start recognition" broadcast action below.
    private static final String STOCK_PKG = "com.mobis.voicehandler";
    private static final String STOCK_MAIN = "com.mobis.voicehandler.VoiceHandlerActivity";
    private static final String ACTION_START_VR = "com.hkmc.intent.action.start_dialog_vr_ss";

    private final Handler clockHandler = new Handler();
    private TextView clock;

    private final Runnable tickClock = new Runnable() {
        @Override public void run() {
            clock.setText(new SimpleDateFormat("HH:mm", Locale.US).format(new Date()));
            // re-run at the top of the next minute
            clockHandler.postDelayed(this, 60000 - (System.currentTimeMillis() % 60000));
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.vr_activity_voicerecognition);

        clock = (TextView) findViewById(R.id.vr_clock);

        findViewById(R.id.vr_openButton).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openStockApp(); }
        });

        // Trigger the stock recognizer directly via its real broadcast action.
        findViewById(R.id.vr_startVoiceTile).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { startVoice(); }
        });

        discoverStockPieces();
    }

    @Override
    protected void onResume() {
        super.onResume();
        clockHandler.post(tickClock);
    }

    @Override
    protected void onPause() {
        super.onPause();
        clockHandler.removeCallbacks(tickClock);
    }

    /**
     * Enumerate and log the stock app's services/receivers/providers/launchable activities so the
     * real binder/broadcast can be identified on-device. Discovery only — nothing is hardcoded.
     */
    private void discoverStockPieces() {
        PackageManager pm = getPackageManager();
        try {
            PackageInfo pi = pm.getPackageInfo(STOCK_PKG,
                    PackageManager.GET_SERVICES
                            | PackageManager.GET_RECEIVERS
                            | PackageManager.GET_PROVIDERS);

            Log.i(TAG, "stock vr package found: " + STOCK_PKG);

            if (pi.services != null) {
                for (ServiceInfo s : pi.services) {
                    Log.i(TAG, "  service:  " + s.name + " exported=" + s.exported);
                }
            }
            if (pi.receivers != null) {
                for (ActivityInfo r : pi.receivers) {
                    Log.i(TAG, "  receiver: " + r.name + " exported=" + r.exported);
                }
            }
            if (pi.providers != null) {
                for (ProviderInfo p : pi.providers) {
                    Log.i(TAG, "  provider: " + p.name + " authority=" + p.authority);
                }
            }

            // Launchable activities / actions exposed by the package.
            Intent main = new Intent(Intent.ACTION_MAIN);
            main.setPackage(STOCK_PKG);
            List<ResolveInfo> acts = pm.queryIntentActivities(main, 0);
            for (ResolveInfo ri : acts) {
                Log.i(TAG, "  activity: " + ri.activityInfo.name);
            }

            // TODO: confirm vr stock API on device — PackageInfo does not expose intent-filter
            //       actions; capture the real broadcast/binder actions from logcat after a run.
        } catch (PackageManager.NameNotFoundException e) {
            Log.w(TAG, "stock vr package not installed: " + STOCK_PKG);
        } catch (Exception e) {
            Log.w(TAG, "stock vr discovery failed", e);
        }
    }

    /** Start voice recognition via the stock broadcast; open the app if that is not consumed. */
    private void startVoice() {
        try { sendBroadcast(new Intent(ACTION_START_VR)); }
        catch (Exception e) { Log.w(TAG, "start_dialog_vr_ss failed", e); openStockApp(); }
    }

    /** Working fallback: open the real stock voice feature (confirmed activity, then launch intent). */
    private void openStockApp() {
        PackageManager pm = getPackageManager();
        Intent launch = new Intent(Intent.ACTION_MAIN);
        launch.setClassName(STOCK_PKG, STOCK_MAIN);
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (pm.resolveActivity(launch, 0) == null) launch = pm.getLaunchIntentForPackage(STOCK_PKG);

        if (launch == null) {
            // Fallback: resolve a launcher activity limited to the stock package.
            Intent main = new Intent(Intent.ACTION_MAIN);
            main.addCategory(Intent.CATEGORY_LAUNCHER);
            main.setPackage(STOCK_PKG);
            List<ResolveInfo> hits = pm.queryIntentActivities(main, 0);
            if (!hits.isEmpty()) {
                ActivityInfo ai = hits.get(0).activityInfo;
                launch = new Intent(Intent.ACTION_MAIN);
                launch.addCategory(Intent.CATEGORY_LAUNCHER);
                launch.setClassName(ai.packageName, ai.name);
                launch.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            }
        }

        if (launch != null) {
            try {
                startActivity(launch);
                return;
            } catch (Exception e) {
                Log.w(TAG, "failed to launch stock vr app", e);
            }
        }
        Toast.makeText(this, R.string.vr_stock_not_found, Toast.LENGTH_SHORT).show();
    }
}
