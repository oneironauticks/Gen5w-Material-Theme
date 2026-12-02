package com.oneironautiks.material.settings;

import com.oneironautiks.material.BaseScreenActivity;

import com.oneironautiks.material.R;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioManager;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CompoundButton;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Standalone Settings screen. Standard Android APIs only (targetSdk 19).
 * Left category list + right detail panel. See settings-interface-spec.md.
 */
public class SettingsActivity extends BaseScreenActivity {

    private static final String TAG = "OneiroSettings";

    private static final String PREFS = "oneiro_settings";
    private static final String KEY_ACCENT = "accent";
    private static final String KEY_NIGHT = "night";

    private static final int DEFAULT_ACCENT = 0xFF4DD9C4;
    // App-theme accent swatches (this app's look only).
    private static final int[] SWATCHES = {0xFF4DD9C4, 0xFF4D9BD9, 0xFFA64DD9, 0xFFD9A24D};

    private static final int MAX_BRIGHTNESS = 255; // Settings.System.SCREEN_BRIGHTNESS range on API 19.

    private final int[] CAT_ICONS = {
            R.drawable.settings_ic_display, R.drawable.settings_ic_sound, R.drawable.settings_ic_general, R.drawable.settings_ic_about
    };

    private SharedPreferences prefs;
    private float density;

    private View root;
    private TextView clock;
    private LinearLayout nav;
    private FrameLayout detail;
    private final TextView[] navItems = new TextView[4];
    private int selected = 0;

    // Palette (read once from resources).
    private int cText, cTextSec, cCard, cBorder, cSelFill, cInactive;

    private final SimpleDateFormat clockFmt = new SimpleDateFormat("HH:mm", Locale.getDefault());
    private final BroadcastReceiver timeTick = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { updateClock(); }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        density = getResources().getDisplayMetrics().density;

        cText = getResources().getColor(R.color.text);
        cTextSec = getResources().getColor(R.color.text_secondary);
        cCard = getResources().getColor(R.color.card);
        cBorder = getResources().getColor(R.color.card_border);
        cSelFill = getResources().getColor(R.color.selected_fill);
        cInactive = getResources().getColor(R.color.inactive_track);

        setContentView(R.layout.settings_activity_settings);
        root = findViewById(R.id.settings_root);
        clock = (TextView) findViewById(R.id.settings_clock);
        nav = (LinearLayout) findViewById(R.id.settings_nav);
        detail = (FrameLayout) findViewById(R.id.settings_detail);

        applyNightBackground();
        buildNav();
        selectCategory(selected);
        updateClock();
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
        try { unregisterReceiver(timeTick); } catch (IllegalArgumentException ignored) { }
    }

    // ---- helpers ------------------------------------------------------------

    private int accent() {
        return prefs.getInt(KEY_ACCENT, DEFAULT_ACCENT);
    }

    private boolean night() {
        return prefs.getBoolean(KEY_NIGHT, true);
    }

    private int dp(float v) {
        return Math.round(density * v);
    }

    private void applyNightBackground() {
        int bg = night() ? getResources().getColor(R.color.bg)
                         : getResources().getColor(R.color.bg_day);
        root.setBackgroundColor(bg);
    }

    private void updateClock() {
        clock.setText(clockFmt.format(new Date()));
    }

    private TextView label(String text, float sizeSp, int color, boolean bold) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(sizeSp);
        tv.setTextColor(color);
        if (bold) tv.setTypeface(tv.getTypeface(), android.graphics.Typeface.BOLD);
        return tv;
    }

    // Rounded card container (matches shared layout language).
    private LinearLayout card() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(24), dp(24), dp(24), dp(24));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(cCard);
        bg.setCornerRadius(dp(16));
        bg.setStroke(dp(1), cBorder);
        c.setBackground(bg);
        return c;
    }

    // ---- navigation ---------------------------------------------------------

    private void buildNav() {
        String[] titles = {
                getString(R.string.settings_cat_display), getString(R.string.settings_cat_sound),
                getString(R.string.settings_cat_general), getString(R.string.settings_cat_about)
        };
        nav.removeAllViews();
        for (int i = 0; i < titles.length; i++) {
            final int idx = i;
            TextView item = new TextView(this);
            item.setText(titles[i]);
            item.setTextSize(20f);
            item.setGravity(Gravity.CENTER_VERTICAL);
            item.setPadding(dp(18), dp(18), dp(18), dp(18));
            item.setCompoundDrawablesWithIntrinsicBounds(CAT_ICONS[i], 0, 0, 0);
            item.setCompoundDrawablePadding(dp(16));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = dp(12);
            item.setLayoutParams(lp);
            item.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { selectCategory(idx); }
            });
            navItems[i] = item;
            nav.addView(item);
        }
        styleNav();
    }

    private void styleNav() {
        int accent = accent();
        for (int i = 0; i < navItems.length; i++) {
            TextView item = navItems[i];
            if (i == selected) {
                GradientDrawable bg = new GradientDrawable();
                bg.setColor(cSelFill);
                bg.setCornerRadius(dp(14));
                bg.setStroke(dp(2), accent);
                item.setBackground(bg);
                item.setTextColor(accent);
            } else {
                item.setBackground(null);
                item.setTextColor(cTextSec);
            }
        }
    }

    private void selectCategory(int idx) {
        selected = idx;
        styleNav();
        detail.removeAllViews();
        ScrollView sv = new ScrollView(this);
        sv.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        LinearLayout content;
        switch (idx) {
            case 1: content = buildSound(); break;
            case 2: content = buildGeneral(); break;
            case 3: content = buildAbout(); break;
            default: content = buildDisplay(); break;
        }
        sv.addView(content);
        detail.addView(sv);
    }

    // ---- Display: brightness + auto-brightness + accent swatches ------------

    private LinearLayout buildDisplay() {
        LinearLayout c = card();
        final ContentResolver cr = getContentResolver();

        c.addView(label(getString(R.string.settings_brightness), 22f, cText, true));
        final TextView value = label("", 18f, cTextSec, false);
        value.setPadding(0, dp(4), 0, dp(12));
        c.addView(value);

        int cur = clamp(readBrightness(cr), 0, MAX_BRIGHTNESS);
        final SeekBar bar = new SeekBar(this);
        bar.setMax(MAX_BRIGHTNESS);
        bar.setProgress(cur);
        value.setText(percent(cur, MAX_BRIGHTNESS));
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean fromUser) {
                int v = clamp(p, 0, MAX_BRIGHTNESS);
                value.setText(percent(v, MAX_BRIGHTNESS));
                if (fromUser) {
                    // Manual slide implies manual mode.
                    writeInt(cr, Settings.System.SCREEN_BRIGHTNESS_MODE,
                            Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL);
                    writeInt(cr, Settings.System.SCREEN_BRIGHTNESS, v);
                }
            }
            @Override public void onStartTrackingTouch(SeekBar s) { }
            @Override public void onStopTrackingTouch(SeekBar s) { }
        });
        c.addView(bar);

        // Auto-brightness toggle.
        LinearLayout autoRow = new LinearLayout(this);
        autoRow.setOrientation(LinearLayout.HORIZONTAL);
        autoRow.setGravity(Gravity.CENTER_VERTICAL);
        autoRow.setPadding(0, dp(24), 0, 0);
        TextView autoLbl = label(getString(R.string.settings_auto_brightness), 20f, cText, false);
        LinearLayout.LayoutParams lblLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        autoRow.addView(autoLbl, lblLp);
        final Switch autoSw = new Switch(this);
        int mode = readInt(cr, Settings.System.SCREEN_BRIGHTNESS_MODE,
                Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL);
        autoSw.setChecked(mode == Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC);
        autoSw.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(CompoundButton b, boolean on) {
                writeInt(cr, Settings.System.SCREEN_BRIGHTNESS_MODE,
                        on ? Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC
                           : Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL);
            }
        });
        autoRow.addView(autoSw);
        c.addView(autoRow);

        // App accent swatches.
        TextView accentLbl = label(getString(R.string.settings_app_accent), 20f, cText, false);
        accentLbl.setPadding(0, dp(28), 0, dp(12));
        c.addView(accentLbl);
        c.addView(buildSwatches());

        return c;
    }

    private View buildSwatches() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        int current = accent();
        for (int i = 0; i < SWATCHES.length; i++) {
            final int color = SWATCHES[i];
            View swatch = new View(this);
            GradientDrawable d = new GradientDrawable();
            d.setShape(GradientDrawable.OVAL);
            d.setColor(color);
            if (color == current) d.setStroke(dp(3), cText);
            swatch.setBackground(d);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(56), dp(56));
            lp.rightMargin = dp(20);
            swatch.setLayoutParams(lp);
            swatch.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    prefs.edit().putInt(KEY_ACCENT, color).apply();
                    styleNav();
                    selectCategory(selected); // rebuild to show new ring + accents
                }
            });
            row.addView(swatch);
        }
        return row;
    }

    // ---- Sound: media volume ------------------------------------------------

    private LinearLayout buildSound() {
        LinearLayout c = card();
        final AudioManager am = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
        c.addView(volumeRow(am, AudioManager.STREAM_MUSIC, getString(R.string.settings_volume), true));
        c.addView(volumeRow(am, AudioManager.STREAM_SYSTEM, getString(R.string.settings_volume_system), false));
        c.addView(volumeRow(am, AudioManager.STREAM_ALARM, getString(R.string.settings_volume_alarm), false));
        return c;
    }

    // One labelled slider bound to an AudioManager stream (standard API, head-unit streams).
    private View volumeRow(final AudioManager am, final int stream, String title, boolean first) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(0, first ? 0 : dp(24), 0, 0);
        box.addView(label(title, 22f, cText, true));
        final TextView value = label("", 18f, cTextSec, false);
        value.setPadding(0, dp(4), 0, dp(12));
        box.addView(value);

        final int max = am.getStreamMaxVolume(stream);
        int cur = clamp(am.getStreamVolume(stream), 0, max);
        final SeekBar bar = new SeekBar(this);
        bar.setMax(max);
        bar.setProgress(cur);
        value.setText(cur + " / " + max);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean fromUser) {
                int v = clamp(p, 0, max);
                value.setText(v + " / " + max);
                if (fromUser) {
                    try { am.setStreamVolume(stream, v, 0); }
                    catch (SecurityException e) { Log.w(TAG, "setStreamVolume denied", e); }
                }
            }
            @Override public void onStartTrackingTouch(SeekBar s) { }
            @Override public void onStopTrackingTouch(SeekBar s) { }
        });
        box.addView(bar);
        return box;
    }

    // ---- General: app night-mode -------------------------------------------

    private LinearLayout buildGeneral() {
        LinearLayout c = card();

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView lbl = label(getString(R.string.settings_night_mode), 22f, cText, true);
        row.addView(lbl, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        final Switch sw = new Switch(this);
        sw.setChecked(night());
        sw.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(CompoundButton b, boolean on) {
                prefs.edit().putBoolean(KEY_NIGHT, on).apply();
                applyNightBackground();
            }
        });
        row.addView(sw);
        c.addView(row);

        TextView hint = label(getString(R.string.settings_night_mode_hint), 16f, cTextSec, false);
        hint.setPadding(0, dp(8), 0, 0);
        c.addView(hint);

        // TODO: HKMC feature hooks — confirm on device
        return c;
    }

    // ---- About: read-only device info --------------------------------------

    private LinearLayout buildAbout() {
        LinearLayout c = card();
        c.addView(aboutRow(getString(R.string.settings_about_model), safe(Build.MODEL)));
        c.addView(aboutRow(getString(R.string.settings_about_android), safe(Build.VERSION.RELEASE)));
        c.addView(aboutRow(getString(R.string.settings_about_build), safe(Build.DISPLAY)));
        android.util.DisplayMetrics m = getResources().getDisplayMetrics();
        c.addView(aboutRow(getString(R.string.settings_about_resolution), m.widthPixels + " × " + m.heightPixels));
        return c;
    }

    private View aboutRow(String key, String val) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, dp(12), 0, dp(12));
        TextView k = label(key, 20f, cTextSec, false);
        row.addView(k, new LinearLayout.LayoutParams(dp(220), ViewGroup.LayoutParams.WRAP_CONTENT));
        TextView v = label(val, 20f, cText, false);
        row.addView(v, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        return row;
    }

    private static String safe(String s) {
        return (s == null || s.length() == 0) ? "—" : s;
    }

    // ---- Settings.System read/write (brightness) ----------------------------

    private int readBrightness(ContentResolver cr) {
        return readInt(cr, Settings.System.SCREEN_BRIGHTNESS, MAX_BRIGHTNESS / 2);
    }

    private int readInt(ContentResolver cr, String key, int fallback) {
        try {
            return Settings.System.getInt(cr, key);
        } catch (Settings.SettingNotFoundException e) {
            return fallback;
        }
    }

    private void writeInt(ContentResolver cr, String key, int value) {
        // API 19: WRITE_SETTINGS is install-time; still guard against denial.
        try {
            Settings.System.putInt(cr, key, value);
        } catch (SecurityException e) {
            Log.w(TAG, "WRITE_SETTINGS denied for " + key, e);
        }
    }

    // ---- validation / formatting -------------------------------------------

    private static int clamp(int v, int lo, int hi) {
        return v < lo ? lo : (v > hi ? hi : v);
    }

    private static String percent(int v, int max) {
        return Math.round(v * 100f / max) + "%";
    }
}
