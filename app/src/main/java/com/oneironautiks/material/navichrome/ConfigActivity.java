package com.oneironautiks.material.navichrome;

import com.oneironautiks.material.BaseScreenActivity;

import com.oneironautiks.material.R;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.Handler;
import android.widget.CompoundButton;
import android.widget.Switch;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Tiny exported config screen (MAIN/DEFAULT, launched by component from NEMESIS Manager).
 * On/off plus the "always show" testing toggle; turning it on starts the service.
 */
public class ConfigActivity extends BaseScreenActivity {

    private final Handler handler = new Handler();
    private TextView clock;
    private final SimpleDateFormat clockFmt = new SimpleDateFormat("HH:mm", Locale.US);

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            clock.setText(clockFmt.format(new Date()));
            handler.postDelayed(this, 10000);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.navichrome_activity_config);

        clock = (TextView) findViewById(R.id.navichrome_clock);

        final SharedPreferences prefs = Prefs.get(this);

        Switch enabled = (Switch) findViewById(R.id.navichrome_switch_enabled);
        enabled.setChecked(prefs.getBoolean(Prefs.KEY_ENABLED, false));
        enabled.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(CompoundButton v, boolean checked) {
                prefs.edit().putBoolean(Prefs.KEY_ENABLED, checked).apply();
                Intent svc = new Intent(ConfigActivity.this, NaviChromeService.class);
                if (checked) {
                    startService(svc);
                } else {
                    stopService(svc);
                }
            }
        });

        Switch always = (Switch) findViewById(R.id.navichrome_switch_always);
        always.setChecked(prefs.getBoolean(Prefs.KEY_ALWAYS_SHOW, false));
        always.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(CompoundButton v, boolean checked) {
                prefs.edit().putBoolean(Prefs.KEY_ALWAYS_SHOW, checked).apply();
                // Nudge the service so gating updates immediately if it is running.
                if (prefs.getBoolean(Prefs.KEY_ENABLED, false)) {
                    startService(new Intent(ConfigActivity.this, NaviChromeService.class));
                }
            }
        });
    }

    @Override protected void onResume() {
        super.onResume();
        handler.post(tick);
    }

    @Override protected void onPause() {
        super.onPause();
        handler.removeCallbacks(tick);
    }
}
