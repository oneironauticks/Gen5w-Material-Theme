package com.oneironautiks.material.music;

import com.oneironautiks.material.BaseScreenActivity;

import com.oneironautiks.material.R;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Bundle;
import android.os.Handler;
import android.text.TextUtils;
import android.util.Log;
import android.view.View;
import android.widget.ImageButton;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.Set;

/**
 * USB/BT Music screen for a Gen5W (KitKat) head unit.
 * Transport via {@link MediaRemote}; now-playing via the audio-system broadcasts.
 */
public class MusicActivity extends BaseScreenActivity {

    private static final String TAG = "OneiroMusic";

    // Now-playing broadcasts (music-interface-spec.md).
    private static final String ACTION_USB = "com.hkmc.audio.usb.widgetupdate";
    private static final String ACTION_BT  = "com.hkmc.audio.btaudio.widgetupdate";

    // Candidate extra keys — CONFIRM on device via the logged key dump.
    private static final String KEY_TITLE  = "title";
    private static final String KEY_ARTIST = "artist";
    private static final String KEY_ALBUM  = "album";
    // TODO: confirm album-art source on device.
    // TODO: confirm on device — exact extra key names (logged on first broadcast below).

    private MediaRemote remote;
    private boolean playing; // optimistic transport state
    private boolean loggedKeysOnce;

    private TextView clock;
    private TextView titleView;
    private TextView artistView;
    private TextView albumView;
    private TextView sourcePill;
    private ImageButton playPauseBtn;

    private final Handler handler = new Handler();

    private final Runnable clockTick = new Runnable() {
        @Override
        public void run() {
            updateClock();
            // Re-align to the next minute boundary.
            handler.postDelayed(this, 60000 - (System.currentTimeMillis() % 60000));
        }
    };

    private final BroadcastReceiver nowPlaying = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            handleNowPlaying(intent);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.music_activity_music);

        clock = (TextView) findViewById(R.id.music_clock);
        titleView = (TextView) findViewById(R.id.music_title);
        artistView = (TextView) findViewById(R.id.music_artist);
        albumView = (TextView) findViewById(R.id.music_album);
        sourcePill = (TextView) findViewById(R.id.music_source_pill);
        playPauseBtn = (ImageButton) findViewById(R.id.music_btn_play_pause);

        remote = new MediaRemote(this);

        findViewById(R.id.music_btn_prev).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { remote.previous(); }
        });
        findViewById(R.id.music_btn_next).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { remote.next(); }
        });
        playPauseBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                // Optimistic flip; the broadcast corrects us if a state extra exists.
                playing = !playing;
                if (playing) remote.play(); else remote.pause();
                renderPlayPause();
            }
        });

        renderPlayPause();
        updateClock();
    }

    @Override
    protected void onStart() {
        super.onStart();
        remote.bind();

        IntentFilter filter = new IntentFilter();
        filter.addAction(ACTION_USB);
        filter.addAction(ACTION_BT);
        filter.addAction("com.hkmc.audio.ipod.widgetupdate");
        filter.addAction("com.hkmc.audio.mp3cd.widgetupdate");
        filter.addAction("com.hkmc.audio.mymusic.widgetupdate");
        filter.addAction("com.hkmc.default.widgetupdate");
        registerReceiver(nowPlaying, filter);

        handler.post(clockTick);
    }

    @Override
    protected void onStop() {
        super.onStop();
        handler.removeCallbacks(clockTick);
        try {
            unregisterReceiver(nowPlaying);
        } catch (IllegalArgumentException ignored) {
            // Not registered — fine.
        }
        remote.unbind();
    }

    private void updateClock() {
        clock.setText(new SimpleDateFormat("HH:mm", Locale.US).format(new Date()));
    }

    private void renderPlayPause() {
        playPauseBtn.setImageResource(playing ? R.drawable.music_ic_pause : R.drawable.music_ic_play);
        playPauseBtn.setContentDescription(
                getString(playing ? R.string.music_cd_pause : R.string.music_cd_play));
    }

    private void handleNowPlaying(Intent intent) {
        Bundle extras = intent.getExtras();

        // First receipt: dump every extra so real key names can be read from logcat.
        if (!loggedKeysOnce && extras != null) {
            loggedKeysOnce = true;
            Set<String> keys = extras.keySet();
            Log.i(TAG, "now-playing broadcast action=" + intent.getAction()
                    + " extras count=" + keys.size());
            for (String key : keys) {
                Object val = extras.get(key);
                Log.i(TAG, "  extra[" + key + "] = " + val
                        + " (" + (val == null ? "null" : val.getClass().getName()) + ")");
            }
        }

        // Source pill from which broadcast fired.
        boolean bt = ACTION_BT.equals(intent.getAction());
        sourcePill.setText(bt ? R.string.music_source_bt : R.string.music_source_usb);

        if (extras == null) return;

        // Real keys reversed from the stock launcher (live-interfaces-spec.md).
        setOrHide(titleView, firstString(extras, "title", "title_name", "titleId"), R.string.music_unknown_title);
        setOrHide(artistView, firstString(extras, "artist_name", "artist"), 0);
        setOrHide(albumView, firstString(extras, "album", "albumName"), 0);

        // Play-state (keys seen in BTAudio.odex: playing/status/state/play_status). Correct the
        // optimistic flip when a recognizable value is present; otherwise leave it.
        Boolean state = parsePlayState(firstString(extras, "playing", "play_status", "playState", "status", "state"));
        if (state != null && state != playing) { playing = state; renderPlayPause(); }
    }

    /** true=playing, false=paused/stopped, null=unrecognized. */
    private static Boolean parsePlayState(String v) {
        if (v == null) return null;
        String s = v.trim().toLowerCase(Locale.US);
        if (s.equals("1") || s.equals("true") || s.contains("play")) return Boolean.TRUE;
        if (s.equals("0") || s.equals("false") || s.contains("paus") || s.contains("stop")) return Boolean.FALSE;
        return null;
    }

    private static String firstString(Bundle ex, String... keys) {
        for (String k : keys) if (ex.containsKey(k) && ex.get(k) != null) return String.valueOf(ex.get(k));
        return null;
    }

    /** Shows {@code value}; if blank, falls back to {@code fallbackRes} (or hides when 0). */
    private void setOrHide(TextView view, String value, int fallbackRes) {
        if (!TextUtils.isEmpty(value)) {
            view.setText(value);
            view.setVisibility(View.VISIBLE);
        } else if (fallbackRes != 0) {
            view.setText(fallbackRes);
            view.setVisibility(View.VISIBLE);
        } else {
            view.setVisibility(View.GONE);
        }
    }
}
