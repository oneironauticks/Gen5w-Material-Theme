package com.oneironautiks.material.radio;

import com.oneironautiks.material.BaseScreenActivity;

import com.oneironautiks.material.R;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.Handler;
import android.text.TextUtils;
import android.util.Log;
import android.view.View;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.Set;

/**
 * Radio screen. Seek goes through the confirmed media-remote channel (RadioRemote).
 * Band + presets are kept locally in SharedPreferences (tune-to-frequency is NOT a
 * confirmed transact). Current frequency/band come best-effort from the radio's
 * widgetupdate broadcast.
 */
public class RadioActivity extends BaseScreenActivity {

    private static final String TAG = "RadioActivity";

    private static final String PREFS = "radio_prefs";
    private static final String KEY_BAND = "band";          // "FM" | "AM"
    private static final String PRESET_PREFIX = "preset_";  // + band + "_" + index

    // Radio state broadcast. Keys are best-effort until confirmed on device.
    private static final String ACTION_WIDGET = "com.hkmc.radio.widgetupdate";

    private static final String BAND_FM = "FM";
    private static final String BAND_AM = "AM";
    private static final int PRESET_COUNT = 6;

    private SharedPreferences prefs;
    private RadioRemote remote;
    private String band = BAND_FM;

    private TextView clockView;
    private TextView freqView;
    private TextView bandView;
    private TextView fmToggle;
    private TextView amToggle;
    private final TextView[] presetViews = new TextView[PRESET_COUNT];

    private final Handler handler = new Handler();
    private boolean loggedExtras;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.radio_activity_radio);

        prefs = getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        band = prefs.getString(KEY_BAND, BAND_FM);
        remote = new RadioRemote(this);

        clockView = (TextView) findViewById(R.id.radio_clock);
        freqView = (TextView) findViewById(R.id.radio_frequency);
        bandView = (TextView) findViewById(R.id.radio_band_label);
        fmToggle = (TextView) findViewById(R.id.radio_toggle_fm);
        amToggle = (TextView) findViewById(R.id.radio_toggle_am);

        fmToggle.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { setBand(BAND_FM); }
        });
        amToggle.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { setBand(BAND_AM); }
        });

        findViewById(R.id.radio_seek_down).setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { remote.seekDown(); }
        });
        findViewById(R.id.radio_seek_up).setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { remote.seekUp(); }
        });

        int[] presetIds = {
                R.id.radio_preset_1, R.id.radio_preset_2, R.id.radio_preset_3,
                R.id.radio_preset_4, R.id.radio_preset_5, R.id.radio_preset_6
        };
        for (int i = 0; i < PRESET_COUNT; i++) {
            final int index = i;
            presetViews[i] = (TextView) findViewById(presetIds[i]);
            presetViews[i].setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { onPresetClick(index); }
            });
            presetViews[i].setOnLongClickListener(new View.OnLongClickListener() {
                public boolean onLongClick(View v) { onPresetLongClick(index); return true; }
            });
        }

        updateBandUi();
        updatePresetUi();
    }

    @Override
    protected void onResume() {
        super.onResume();
        remote.bind();
        IntentFilter f = new IntentFilter(ACTION_WIDGET);
        f.addAction("com.hkmc.radio.dab.widgetupdate");
        f.addAction("com.hkmc.sxmradio.widgetupdate");
        registerReceiver(widgetReceiver, f);
        clockTick.run();
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(clockTick);
        try {
            unregisterReceiver(widgetReceiver);
        } catch (IllegalArgumentException ignored) {
            // not registered
        }
        remote.unbind();
    }

    // ---- Band / presets (local only) ----

    private void setBand(String newBand) {
        if (band.equals(newBand)) return;
        band = newBand;
        prefs.edit().putString(KEY_BAND, band).apply();
        updateBandUi();
        updatePresetUi();
        // TODO: confirm band/tune mechanism on device — switching FM/AM is not
        // confirmed via sendCommand, so this only updates local state for now.
    }

    private void updateBandUi() {
        boolean fm = BAND_FM.equals(band);
        fmToggle.setSelected(fm);
        amToggle.setSelected(!fm);
        bandView.setText(band);
    }

    private String presetKey(int index) {
        return PRESET_PREFIX + band + "_" + index;
    }

    private void updatePresetUi() {
        for (int i = 0; i < PRESET_COUNT; i++) {
            String stored = prefs.getString(presetKey(i), null);
            if (TextUtils.isEmpty(stored)) {
                presetViews[i].setText(getString(R.string.radio_preset_empty, i + 1));
            } else {
                presetViews[i].setText(stored);
            }
        }
    }

    private void onPresetClick(int index) {
        String stored = prefs.getString(presetKey(index), null);
        if (TextUtils.isEmpty(stored)) {
            // Empty slot: save whatever we currently display.
            String current = freqView.getText().toString();
            prefs.edit().putString(presetKey(index), current).apply();
            updatePresetUi();
        }
        // TODO: confirm band/tune mechanism on device — recalling a preset should
        // tune directly to its frequency, but no tune transact is confirmed, so a
        // populated preset recall is a no-op beyond showing the stored label.
    }

    private void onPresetLongClick(int index) {
        // Long-press stores the current frequency into the slot.
        prefs.edit().putString(presetKey(index), freqView.getText().toString()).apply();
        updatePresetUi();
    }

    // ---- Clock ----

    private final Runnable clockTick = new Runnable() {
        private final SimpleDateFormat fmt = new SimpleDateFormat("HH:mm", Locale.US);
        @Override
        public void run() {
            clockView.setText(fmt.format(new Date()));
            // Re-run at the top of the next minute.
            long now = System.currentTimeMillis();
            handler.postDelayed(this, 60000 - (now % 60000));
        }
    };

    // ---- Station info broadcast ----

    private final BroadcastReceiver widgetReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (intent == null || intent.getExtras() == null) return;

            if (!loggedExtras) {
                // First receipt: dump every extra so real key names can be discovered.
                loggedExtras = true;
                Bundle extras = intent.getExtras();
                Set<String> keys = extras.keySet();
                Log.i(TAG, "widgetupdate extras (" + keys.size() + "):");
                for (String key : keys) {
                    Object val = extras.get(key);
                    Log.i(TAG, "  " + key + " = " + val
                            + " (" + (val == null ? "null" : val.getClass().getSimpleName()) + ")");
                }
            }

            applyWidgetState(intent.getExtras());
        }
    };

    // Real keys reversed from Launcher_WP3.odex: freq, ps (RDS station name), pty_name.
    private void applyWidgetState(Bundle extras) {
        String freq = firstString(extras, "freq", "frequency", "station", "channel");
        if (!TextUtils.isEmpty(freq)) {
            freqView.setText(freq);
        }

        String b = firstString(extras, "band", "fm", "am", "mode");
        if (!TextUtils.isEmpty(b)) {
            String upper = b.toUpperCase(Locale.US);
            if (upper.contains(BAND_AM)) {
                setBand(BAND_AM);
            } else if (upper.contains(BAND_FM)) {
                setBand(BAND_FM);
            }
        }

        // RDS station name / program type into the band label (no extra view needed).
        String ps = firstString(extras, "ps", "ps_name", "psName");
        if (TextUtils.isEmpty(ps)) ps = firstString(extras, "pty_name", "pty");
        bandView.setText(TextUtils.isEmpty(ps) ? band : band + " · " + ps.trim());
    }

    private static String firstString(Bundle extras, String... candidateKeys) {
        for (String key : candidateKeys) {
            if (extras.containsKey(key)) {
                Object v = extras.get(key);
                if (v != null && !TextUtils.isEmpty(String.valueOf(v))) {
                    return String.valueOf(v);
                }
            }
        }
        return null;
    }
}
