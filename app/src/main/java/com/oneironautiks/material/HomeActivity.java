package com.oneironautiks.material;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.text.format.DateFormat;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Date;

/**
 * Material home dashboard (stock Launcher3 widget-home reimagined). Live cards fed by the stock
 * HKMC broadcasts (reversed in _build/spec/live-interfaces-spec.md): media/weather/EV/climate.
 * Keys marked (confirm) are read best-effort; every extra is logged on receipt for on-device tuning.
 */
public class HomeActivity extends Activity {

    private static final String TAG = "MaterialHome";
    private static final int BG = 0xFF0E1416, CARD = 0xFF1B262B, BORDER = 0xFF263238,
            TEXT = 0xFFE6EDEF, TEXT2 = 0xFF8A979B, ACCENT = 0xFF4DD9C4;

    // media source broadcasts the home listens to (subset; default covers the rest)
    private static final String[] MEDIA_ACTIONS = {
            "com.hkmc.audio.usb.widgetupdate", "com.hkmc.audio.btaudio.widgetupdate",
            "com.hkmc.audio.ipod.widgetupdate", "com.hkmc.audio.mp3cd.widgetupdate",
            "com.hkmc.audio.mymusic.widgetupdate", "com.hkmc.audio.audiocd.widgetupdate",
            "com.hkmc.audio.genie_music.widgetupdate", "com.hkmc.default.widgetupdate" };

    private final Handler handler = new Handler();
    private TextView clock;
    private TextView mediaP, mediaS, climP, climS, wxP, wxS, evP, evS;

    private final Runnable tick = new Runnable() {
        public void run() {
            clock.setText(DateFormat.format("HH:mm", new Date()));
            handler.postDelayed(this, 1000);
        }
    };

    private final BroadcastReceiver receiver = new BroadcastReceiver() {
        public void onReceive(Context c, Intent it) {
            if (it == null || it.getAction() == null) return;
            String a = it.getAction();
            logExtras(a, it);
            if ("com.hkmc.intent.action.weather_update".equals(a) || "com.hkmc.intent.action.update_weather_hd".equals(a)) {
                String t = get(it, "com.hkmc.extras.weather.current_temperature");
                String city = get(it, "com.hkmc.extras.weather.city_name");
                String cond = get(it, "com.hkmc.extras.weather.weather_condition_string", "com.hkmc.extras.weather.weather_condition");
                if (t != null) wxP.setText(t + "°");
                wxS.setText(join(city, cond));
            } else if ("com.hkmc.intent.action.weather_update_error".equals(a)) {
                wxP.setText("--°"); wxS.setText("정보 없음");
            } else if ("com.hkmc.daudio.app.ev.VCMS_STATUS_CHANGED".equals(a) || "com.hkmc.intent.action.hev_update".equals(a)) {
                String b = get(it, "batteryLevelText", "batteryLevel");
                String r = get(it, "range");
                String ru = get(it, "rangeUnit");
                if (b != null) evP.setText(b.indexOf('%') >= 0 ? b : b + " %");
                if (r != null) evS.setText("주행가능 " + r + (ru != null ? " " + ru : " km"));
            } else if ("com.hkmc.intent.action.CLIMATE_CHANGE".equals(a)) {
                String dr = get(it, "driver", "driverTemp", "temperature", "temp");
                String pa = get(it, "passenger", "passengerTemp");
                if (dr != null) climP.setText(dr + "°" + (pa != null ? " / " + pa + "°" : ""));
                String bl = get(it, "blower");
                if (bl != null) climS.setText("송풍 " + bl);
            } else { // media widgetupdate
                String title = get(it, "title", "title_name", "titleId");
                String artist = get(it, "artist_name", "artist");
                if (title != null) mediaP.setText(title);
                mediaS.setText(artist != null ? artist : srcName(a));
            }
        }
    };

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        armCrashRecovery(); // set first: even a failure below then recovers to the launcher picker
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(24), dp(14), dp(24), dp(14));
        TextView logo = new TextView(this);
        logo.setText(DateFormat.format("M월 d일 (EEE)", new Date()));
        logo.setTextColor(TEXT);
        logo.setTextSize(22);
        bar.addView(logo, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView pickHome = new TextView(this);
        pickHome.setText("홈 선택");
        pickHome.setTextColor(TEXT2);
        pickHome.setTextSize(15);
        pickHome.setPadding(dp(16), dp(6), dp(20), dp(6));
        pickHome.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { pickHome(); } });
        bar.addView(pickHome);
        clock = new TextView(this);
        clock.setTextColor(ACCENT);
        clock.setTextSize(24);
        bar.addView(clock);
        root.addView(bar, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        View line = new View(this);
        line.setBackgroundColor(BORDER);
        root.addView(line, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 1));

        setContentView(root); // show bar + '홈 선택' recovery button before building the live cards

        mediaP = big(); mediaS = small(); climP = big(); climS = small();
        wxP = big(); wxS = small(); evP = big(); evS = small();
        mediaP.setText("재생 중 없음"); mediaS.setText("탭하여 열기");
        climP.setText("--° / --°"); climS.setText("운전석 / 동승석");
        wxP.setText("--°"); wxS.setText("정보 없음");
        evP.setText("-- %"); evS.setText("주행가능 -- km");

        try {
            HorizontalScrollView hs = new HorizontalScrollView(this);
            hs.setHorizontalScrollBarEnabled(false);
            LinearLayout rowc = new LinearLayout(this);
            rowc.setOrientation(LinearLayout.HORIZONTAL);
            rowc.setPadding(dp(24), dp(20), dp(24), dp(20));

            rowc.addView(card("미디어", R.drawable.music_ic_launcher, mediaP, mediaS, open("com.oneironautiks.material.music.MusicActivity")));
            rowc.addView(card("공조", R.drawable.climate_ic_launcher, climP, climS, open("com.oneironautiks.material.climate.MainActivity")));
            rowc.addView(card("날씨", R.drawable.weather_ic_launcher, wxP, wxS, open("com.oneironautiks.material.weather.WeatherActivity")));
            rowc.addView(card("EV", R.drawable.ev_ic_launcher, evP, evS, open("com.oneironautiks.material.ev.EvActivity")));
            rowc.addView(card("내비", R.drawable.navichrome_ic_launcher, staticText("지도"), staticText("오버레이 설정"), open("com.oneironautiks.material.navichrome.ConfigActivity")));
            rowc.addView(card("모든 앱", R.drawable.settings_ic_launcher, staticText("메뉴"), staticText("전체 메뉴"), new Runnable() {
                public void run() { startActivity(new Intent(HomeActivity.this, AppsMenuActivity.class)); }
            }));

            hs.addView(rowc);
            root.addView(hs, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        } catch (Exception e) {
            // Home still shows with the recovery button; cards just stay absent.
            Log.w(TAG, "home cards failed", e);
        }
    }

    private View card(String header, int iconRes, TextView primary, TextView sub, final Runnable onClick) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(CARD);
        bg.setCornerRadius(dp(18));
        bg.setStroke(dp(1), BORDER);
        c.setBackground(bg);
        c.setPadding(dp(22), dp(20), dp(22), dp(20));

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        ImageView icon = new ImageView(this);
        icon.setImageResource(iconRes);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(dp(28), dp(28));
        ilp.rightMargin = dp(10);
        head.addView(icon, ilp);
        TextView h = new TextView(this);
        h.setText(header);
        h.setTextColor(ACCENT);
        h.setTextSize(16);
        head.addView(h);
        c.addView(head);

        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, 0, 1f);
        plp.topMargin = dp(16);
        primary.setGravity(Gravity.CENTER_VERTICAL);
        c.addView(primary, plp);
        c.addView(sub);

        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(dp(300), LinearLayout.LayoutParams.MATCH_PARENT);
        clp.rightMargin = dp(18);
        c.setLayoutParams(clp);
        c.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { onClick.run(); } });
        return c;
    }

    private TextView big() { TextView t = new TextView(this); t.setTextColor(TEXT); t.setTextSize(40); t.setSingleLine(true); return t; }
    private TextView small() { TextView t = new TextView(this); t.setTextColor(TEXT2); t.setTextSize(15); t.setSingleLine(true); return t; }
    private TextView staticText(String s) { TextView t = big(); t.setText(s); return t; }

    private Runnable open(final String component) {
        return new Runnable() {
            public void run() {
                try {
                    Intent it = new Intent();
                    it.setClassName(HomeActivity.this, component);
                    startActivity(it);
                } catch (Exception e) { Log.w(TAG, "open " + component, e); }
            }
        };
    }

    private String get(Intent it, String... keys) {
        Bundle ex = it.getExtras();
        if (ex == null) return null;
        for (String k : keys) {
            if (ex.containsKey(k)) {
                Object v = ex.get(k);
                if (v != null) return String.valueOf(v);
            }
        }
        return null;
    }

    private String join(String a, String b) {
        if (a == null && b == null) return "";
        if (a == null) return b;
        if (b == null) return a;
        return a + " · " + b;
    }

    private String srcName(String action) {
        int s = action.indexOf("audio.") + 6, e = action.indexOf(".widgetupdate");
        return (s > 5 && e > s) ? action.substring(s, e).toUpperCase() : "";
    }

    private void logExtras(String action, Intent it) {
        Bundle ex = it.getExtras();
        if (ex == null) { Log.d(TAG, action + " (no extras)"); return; }
        for (String k : ex.keySet()) Log.d(TAG, action + " | " + k + "=" + ex.get(k));
    }

    private void primeRequest(String action) {
        try { sendBroadcast(new Intent(action)); } catch (Exception e) { Log.w(TAG, "prime " + action, e); }
    }

    /**
     * Drop our own default-home mapping, then fire HOME so Android shows the native launcher
     * resolver ("항상 / 한 번만") — the user picks stock or this theme as default.
     * clearPackagePreferredActivities needs SET_PREFERRED_APPLICATIONS, granted as a system app.
     */
    private void pickHome() {
        try { getPackageManager().clearPackagePreferredActivities(getPackageName()); }
        catch (Exception e) { Log.w(TAG, "clear home default", e); }
        Intent home = new Intent(Intent.ACTION_MAIN);
        home.addCategory(Intent.CATEGORY_HOME);
        home.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try { startActivity(home); } catch (Exception e) { Log.w(TAG, "home", e); }
    }

    /**
     * Safety net for users with no adb/Settings access: on any fatal crash in the launcher process,
     * drop our default-home mapping and fire the launcher resolver before dying, so the unit lands
     * on the "항상 / 한 번만" picker instead of a crash loop with no reachable home.
     */
    private void armCrashRecovery() {
        final Thread.UncaughtExceptionHandler prev = Thread.getDefaultUncaughtExceptionHandler();
        final Context app = getApplicationContext();
        final String pkg = getPackageName();
        Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
            public void uncaughtException(Thread t, Throwable e) {
                try {
                    app.getPackageManager().clearPackagePreferredActivities(pkg);
                    Intent home = new Intent(Intent.ACTION_MAIN);
                    home.addCategory(Intent.CATEGORY_HOME);
                    home.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    app.startActivity(home);
                } catch (Throwable ignored) { /* process is going down; best effort */ }
                if (prev != null) prev.uncaughtException(t, e);
                else android.os.Process.killProcess(android.os.Process.myPid());
            }
        });
    }

    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density + 0.5f); }

    @Override protected void onResume() {
        super.onResume();
        handler.post(tick);
        IntentFilter f = new IntentFilter();
        f.addAction("com.hkmc.intent.action.weather_update");
        f.addAction("com.hkmc.intent.action.weather_update_error");
        f.addAction("com.hkmc.intent.action.update_weather_hd");
        f.addAction("com.hkmc.daudio.app.ev.VCMS_STATUS_CHANGED");
        f.addAction("com.hkmc.intent.action.hev_update");
        f.addAction("com.hkmc.intent.action.CLIMATE_CHANGE");
        for (String a : MEDIA_ACTIONS) f.addAction(a);
        try { registerReceiver(receiver, f); } catch (Exception e) { Log.w(TAG, "register", e); }
        primeRequest("com.hkmc.intent.action.request_weather_update");
        primeRequest("com.hkmc.intent.action.request_hev_update");
    }

    @Override protected void onPause() {
        super.onPause();
        handler.removeCallbacks(tick);
        try { unregisterReceiver(receiver); } catch (Exception e) { /* not registered */ }
    }
}
