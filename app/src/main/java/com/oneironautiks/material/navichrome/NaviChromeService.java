package com.oneironautiks.material.navichrome;

import com.oneironautiks.material.R;

import android.app.ActivityManager;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.database.ContentObserver;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.provider.Settings;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.List;

/**
 * Display-only system overlay: a bottom media-info bar and a transient centered volume OSD,
 * floated over the stock navigation with TYPE_SYSTEM_OVERLAY (no touch, no focus).
 * Clean-room implementation from navichrome-interface-spec.md.
 */
public class NaviChromeService extends Service {

    private static final String TAG = "NaviChrome";

    // --- Oneironautiks dark palette (shared-design-build.md) ---
    private static final int BG            = 0xFF0E1416;
    private static final int CARD          = 0xFF1B262B;
    private static final int CARD_BORDER   = 0xFF263238;
    private static final int TEXT          = 0xFFE6EDEF;
    private static final int TEXT_SECONDARY= 0xFF8A979B;
    private static final int ACCENT        = 0xFF4DD9C4;
    private static final int SELECTED_FILL = 0xFF12302C;
    private static final int INACTIVE_TRACK= 0xFF2B3A38;

    // Foreground app that should receive the chrome. Editable.
    // Confirmed from stock launcher recon (live-interfaces-spec.md): content://com.mnsoft.navi/State_Table.
    private static final String NAVI_PKG = "com.mnsoft.navi";

    // Now-playing broadcasts (names supplied by spec; extras discovered by logging).
    private static final String ACTION_USB_WIDGET = "com.hkmc.audio.usb.widgetupdate";
    private static final String ACTION_BT_WIDGET  = "com.hkmc.audio.btaudio.widgetupdate";
    // Hidden framework action; registered by literal string.
    private static final String ACTION_VOLUME_CHANGED = "android.media.VOLUME_CHANGED_ACTION";

    private static final int FOREGROUND_POLL_MS = 1000;
    private static final int OSD_VISIBLE_MS = 1500;

    private WindowManager windowManager;
    private AudioManager audioManager;
    private final Handler handler = new Handler();

    private View mediaBar;
    private TextView titleView;
    private TextView artistView;
    private TextView sourcePill;

    private View volumeOsd;
    private TextView volumeLabel;
    private View volumeFill;
    private View volumeRest;

    private boolean mediaBarAdded;
    private boolean osdAdded;
    private boolean overlaysBlocked;

    private BroadcastReceiver mediaReceiver;
    private BroadcastReceiver volumeReceiver;
    private ContentObserver volumeObserver;

    // Top chrome bar over the map: clock + weather + EV (display only).
    private View topBar;
    private TextView topClock, topWeather, topEv;
    private boolean topBarAdded;
    private BroadcastReceiver vehicleReceiver;

    @Override
    public void onCreate() {
        super.onCreate();
        windowManager = (WindowManager) getSystemService(WINDOW_SERVICE);
        audioManager = (AudioManager) getSystemService(AUDIO_SERVICE);

        buildMediaBar();
        buildVolumeOsd();

        addMediaBar();
        if (overlaysBlocked) {
            // addView threw (OEM blocked overlays for a self-signed app): stop cleanly, no crash loop.
            // TODO: confirm on device — if blocked, run the service as uid=system via the NEMESIS wrapper.
            stopSelf();
            return;
        }
        addVolumeOsd();
        buildTopBar();
        addTopBar();

        registerMediaReceivers();
        registerVolumeWatchers();
        registerVehicleReceivers();

        handler.post(foregroundPoll);
        handler.post(clockTick);
    }

    private final Runnable clockTick = new Runnable() {
        @Override public void run() {
            if (topClock != null) topClock.setText(android.text.format.DateFormat.format("HH:mm", new java.util.Date()));
            handler.postDelayed(this, 10000);
        }
    };

    private void buildTopBar() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackgroundColor(withAlpha(BG, 0xCC));
        bar.setPadding(px(18), px(8), px(18), px(8));

        topClock = new TextView(this);
        topClock.setTextColor(TEXT);
        topClock.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(22));
        bar.addView(topClock, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        topWeather = new TextView(this);
        topWeather.setText("--°");
        topWeather.setTextColor(TEXT);
        topWeather.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(18));
        topWeather.setPadding(px(10), 0, px(10), 0);
        bar.addView(topWeather);

        topEv = new TextView(this);
        topEv.setText("-- %");
        topEv.setTextColor(ACCENT);
        topEv.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(18));
        topEv.setPadding(px(10), 0, px(2), 0);
        bar.addView(topEv);

        topBar = bar;
    }

    private void addTopBar() {
        WindowManager.LayoutParams p = baseParams(
                WindowManager.LayoutParams.MATCH_PARENT, px(52),
                Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        try {
            topBar.setVisibility(View.GONE);
            windowManager.addView(topBar, p);
            topBarAdded = true;
        } catch (Throwable t) {
            Log.w(TAG, "overlay blocked (top bar): " + t);
        }
    }

    private void registerVehicleReceivers() {
        vehicleReceiver = new BroadcastReceiver() {
            @Override public void onReceive(Context context, Intent it) {
                if (it == null || it.getAction() == null) return;
                String a = it.getAction();
                if (a.startsWith("com.hkmc.intent.action.weather")) {
                    String t = firstExtra(it, "com.hkmc.extras.weather.current_temperature");
                    if (t != null) topWeather.setText(t + "°");
                } else {
                    String b = firstExtra(it, "batteryLevelText", "batteryLevel");
                    if (b != null) topEv.setText(b.indexOf('%') >= 0 ? b : b + " %");
                }
            }
        };
        IntentFilter f = new IntentFilter();
        f.addAction("com.hkmc.intent.action.weather_update");
        f.addAction("com.hkmc.intent.action.update_weather_hd");
        f.addAction("com.hkmc.daudio.app.ev.VCMS_STATUS_CHANGED");
        f.addAction("com.hkmc.intent.action.hev_update");
        registerReceiver(vehicleReceiver, f);
        try { sendBroadcast(new Intent("com.hkmc.intent.action.request_weather_update")); } catch (Throwable ignored) {}
        try { sendBroadcast(new Intent("com.hkmc.intent.action.request_hev_update")); } catch (Throwable ignored) {}
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        // Re-evaluate gating immediately on (re)start, e.g. after the "always show" toggle changed.
        updateMediaBarVisibility();
        return START_STICKY;
    }

    // ---------------------------------------------------------------- overlay windows

    private WindowManager.LayoutParams baseParams(int width, int height, int gravity) {
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(
                width, height,
                WindowManager.LayoutParams.TYPE_SYSTEM_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        p.gravity = gravity;
        return p;
    }

    private void addMediaBar() {
        WindowManager.LayoutParams p = baseParams(
                WindowManager.LayoutParams.MATCH_PARENT, px(84),
                Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        try {
            mediaBar.setVisibility(View.GONE);
            windowManager.addView(mediaBar, p);
            mediaBarAdded = true;
        } catch (Throwable t) {
            Log.w(TAG, "overlay blocked (media bar): " + t);
            overlaysBlocked = true;
        }
    }

    private void addVolumeOsd() {
        WindowManager.LayoutParams p = baseParams(
                WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER);
        try {
            volumeOsd.setVisibility(View.GONE);
            windowManager.addView(volumeOsd, p);
            osdAdded = true;
        } catch (Throwable t) {
            Log.w(TAG, "overlay blocked (volume OSD): " + t);
        }
    }

    private void buildMediaBar() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackgroundColor(withAlpha(BG, 0xF2)); // near-opaque dark strip
        int pad = px(10);
        row.setPadding(px(16), pad, px(16), pad);

        // Album-art tile (placeholder).
        View art = new View(this);
        art.setBackground(roundedFill(SELECTED_FILL, CARD_BORDER, px(8)));
        LinearLayout.LayoutParams artLp = new LinearLayout.LayoutParams(px(60), px(60));
        artLp.rightMargin = px(14);
        row.addView(art, artLp);

        // Title + artist (stretch).
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        titleView = new TextView(this);
        titleView.setText(getString(R.string.navichrome_title_default));
        titleView.setTextColor(TEXT);
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(22));
        titleView.setSingleLine(true);
        artistView = new TextView(this);
        artistView.setText(getString(R.string.navichrome_artist_default));
        artistView.setTextColor(TEXT_SECONDARY);
        artistView.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(16));
        artistView.setSingleLine(true);
        texts.addView(titleView);
        texts.addView(artistView);
        LinearLayout.LayoutParams textsLp =
                new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        row.addView(texts, textsLp);

        // Source pill (USB/BT).
        sourcePill = new TextView(this);
        sourcePill.setText(getString(R.string.navichrome_source_usb));
        sourcePill.setTextColor(ACCENT);
        sourcePill.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(15));
        sourcePill.setPadding(px(14), px(5), px(14), px(5));
        sourcePill.setBackground(roundedFill(SELECTED_FILL, ACCENT, px(16)));
        sourcePill.setVisibility(View.GONE); // shown once a source is known
        LinearLayout.LayoutParams pillLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        pillLp.leftMargin = px(14);
        row.addView(sourcePill, pillLp);

        // NOTE: a teal progress line is omitted — widgetupdate gives no track position.
        // TODO: confirm on device whether a position/duration extra exists; if so, add the line.

        mediaBar = row;
    }

    private void buildVolumeOsd() {
        LinearLayout pill = new LinearLayout(this);
        pill.setOrientation(LinearLayout.HORIZONTAL);
        pill.setGravity(Gravity.CENTER_VERTICAL);
        pill.setBackground(roundedFill(withAlpha(CARD, 0xF2), CARD_BORDER, px(22)));
        pill.setPadding(px(22), px(14), px(22), px(14));

        View speaker = new View(this);
        speaker.setBackground(roundedFill(ACCENT, ACCENT, px(9)));
        LinearLayout.LayoutParams spLp = new LinearLayout.LayoutParams(px(18), px(18));
        spLp.rightMargin = px(14);
        pill.addView(speaker, spLp);

        // Level bar: fixed-width track split into accent fill + inactive remainder by weight.
        LinearLayout track = new LinearLayout(this);
        track.setOrientation(LinearLayout.HORIZONTAL);
        track.setBackground(roundedFill(INACTIVE_TRACK, INACTIVE_TRACK, px(4)));
        volumeFill = new View(this);
        volumeFill.setBackgroundColor(ACCENT);
        volumeRest = new View(this);
        volumeRest.setBackgroundColor(INACTIVE_TRACK);
        track.addView(volumeFill, new LinearLayout.LayoutParams(0, px(8), 1f));
        track.addView(volumeRest, new LinearLayout.LayoutParams(0, px(8), 1f));
        LinearLayout.LayoutParams trackLp =
                new LinearLayout.LayoutParams(px(260), LinearLayout.LayoutParams.WRAP_CONTENT);
        trackLp.rightMargin = px(14);
        pill.addView(track, trackLp);

        volumeLabel = new TextView(this);
        volumeLabel.setTextColor(TEXT);
        volumeLabel.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(18));
        pill.addView(volumeLabel);

        volumeOsd = pill;
    }

    // ---------------------------------------------------------------- now-playing

    private void registerMediaReceivers() {
        mediaReceiver = new BroadcastReceiver() {
            @Override public void onReceive(Context context, Intent intent) {
                logAllExtras(intent);
                boolean bt = ACTION_BT_WIDGET.equals(intent.getAction());
                applyNowPlaying(intent, bt);
            }
        };
        IntentFilter f = new IntentFilter();
        f.addAction(ACTION_USB_WIDGET);
        f.addAction(ACTION_BT_WIDGET);
        f.addAction("com.hkmc.audio.ipod.widgetupdate");
        f.addAction("com.hkmc.audio.mp3cd.widgetupdate");
        f.addAction("com.hkmc.audio.mymusic.widgetupdate");
        f.addAction("com.hkmc.default.widgetupdate");
        registerReceiver(mediaReceiver, f);
    }

    private void logAllExtras(Intent intent) {
        Bundle b = intent.getExtras();
        Log.d(TAG, "widgetupdate " + intent.getAction() + " extras:");
        if (b == null) { Log.d(TAG, "  (none)"); return; }
        for (String key : b.keySet()) {
            Object v = b.get(key);
            Log.d(TAG, "  " + key + " = " + v);
        }
    }

    private void applyNowPlaying(Intent intent, boolean bt) {
        // Best-effort key names; real keys confirmed from the logged extras above.
        // TODO: confirm on device the exact extra keys for title/artist/album.
        // Real keys reversed from the stock launcher (live-interfaces-spec.md).
        String title = firstExtra(intent, "title", "title_name", "titleId");
        String artist = firstExtra(intent, "artist_name", "artist");
        String album = firstExtra(intent, "album", "albumName");

        if (title != null) titleView.setText(title);
        if (artist != null) {
            artistView.setText(album != null ? artist + "  -  " + album : artist);
        } else if (album != null) {
            artistView.setText(album);
        }
        sourcePill.setText(getString(bt ? R.string.navichrome_source_bt : R.string.navichrome_source_usb));
        sourcePill.setVisibility(View.VISIBLE);
        updateMediaBarVisibility();
    }

    private String firstExtra(Intent intent, String... keys) {
        for (String k : keys) {
            String v = intent.getStringExtra(k);
            if (v != null && v.length() > 0) return v;
        }
        return null;
    }

    // ---------------------------------------------------------------- volume

    private void registerVolumeWatchers() {
        volumeReceiver = new BroadcastReceiver() {
            @Override public void onReceive(Context context, Intent intent) {
                showVolumeOsd();
            }
        };
        registerReceiver(volumeReceiver, new IntentFilter(ACTION_VOLUME_CHANGED));

        volumeObserver = new ContentObserver(handler) {
            @Override public void onChange(boolean selfChange) {
                showVolumeOsd();
            }
        };
        // TODO: confirm on device which of VOLUME_CHANGED_ACTION / the "volume_music" setting fires.
        getContentResolver().registerContentObserver(
                Settings.System.getUriFor("volume_music"), false, volumeObserver);
    }

    private final Runnable hideOsd = new Runnable() {
        @Override public void run() {
            if (osdAdded) volumeOsd.setVisibility(View.GONE);
        }
    };

    private void showVolumeOsd() {
        if (!osdAdded) return;
        int max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
        int vol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC);
        if (max <= 0) max = 1;

        ((LinearLayout.LayoutParams) volumeFill.getLayoutParams()).weight = vol;
        ((LinearLayout.LayoutParams) volumeRest.getLayoutParams()).weight = max - vol;
        volumeFill.requestLayout();
        volumeLabel.setText(vol + " / " + max);

        volumeOsd.setVisibility(View.VISIBLE);
        handler.removeCallbacks(hideOsd);
        handler.postDelayed(hideOsd, OSD_VISIBLE_MS);
    }

    // ---------------------------------------------------------------- foreground gating

    private final Runnable foregroundPoll = new Runnable() {
        @Override public void run() {
            updateMediaBarVisibility();
            handler.postDelayed(this, FOREGROUND_POLL_MS);
        }
    };

    private void updateMediaBarVisibility() {
        if (!mediaBarAdded) return;
        boolean show = Prefs.get(this).getBoolean(Prefs.KEY_ALWAYS_SHOW, false)
                || NAVI_PKG.equals(topPackage());
        mediaBar.setVisibility(show ? View.VISIBLE : View.GONE);
        if (topBarAdded) topBar.setVisibility(show ? View.VISIBLE : View.GONE);
    }

    private String topPackage() {
        try {
            ActivityManager am = (ActivityManager) getSystemService(ACTIVITY_SERVICE);
            List<ActivityManager.RunningTaskInfo> tasks = am.getRunningTasks(1);
            if (tasks != null && !tasks.isEmpty() && tasks.get(0).topActivity != null) {
                return tasks.get(0).topActivity.getPackageName();
            }
        } catch (Throwable t) {
            Log.w(TAG, "getRunningTasks failed: " + t);
        }
        return null;
    }

    // ---------------------------------------------------------------- helpers

    private GradientDrawable roundedFill(int fill, int stroke, int radiusPx) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(radiusPx);
        g.setStroke(px(1), stroke);
        return g;
    }

    private static int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | (alpha << 24);
    }

    private int px(int dp) {
        // Views are sized for the 1920x720 unit; treat spec px as density-independent px here.
        return (int) TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, dp, getResources().getDisplayMetrics());
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        handler.removeCallbacksAndMessages(null);
        if (mediaReceiver != null) try { unregisterReceiver(mediaReceiver); } catch (Throwable ignored) {}
        if (volumeReceiver != null) try { unregisterReceiver(volumeReceiver); } catch (Throwable ignored) {}
        if (vehicleReceiver != null) try { unregisterReceiver(vehicleReceiver); } catch (Throwable ignored) {}
        if (topBarAdded) try { windowManager.removeView(topBar); } catch (Throwable ignored) {}
        if (volumeObserver != null) try { getContentResolver().unregisterContentObserver(volumeObserver); } catch (Throwable ignored) {}
        if (mediaBarAdded) try { windowManager.removeView(mediaBar); } catch (Throwable ignored) {}
        if (osdAdded) try { windowManager.removeView(volumeOsd); } catch (Throwable ignored) {}
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null; // started service, not bound
    }
}
