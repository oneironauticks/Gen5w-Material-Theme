package com.oneironautiks.material.naturesound;

import com.oneironautiks.material.BaseScreenActivity;

import com.oneironautiks.material.R;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.media.AudioManager;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

/**
 * Full-screen landscape "Nature sounds" picker for a Gen5W head unit.
 *
 * A 6x2 grid of 12 category cards; tapping one plays that category through the
 * stock Nature Sound service (bind once, transact 0x13 with the card's index).
 * Selection/playing state is reflected optimistically from the last tap.
 * A bottom bar shows the current sound, a play/pause toggle, and a volume
 * slider wired to AudioManager's music stream.
 */
public class NatureSoundActivity extends BaseScreenActivity {

    // ---- Category table (single source of truth; index-aligned) -------------
    // Order follows the design spec. Icons and labels line up with CARD_INDEX.

    // Editable card -> service index map. Default is the identity 0..11.
    // NOTE: the index -> actual sound mapping is NOT part of the service
    // interface and must be confirmed on the target unit; correct values here.
    // TODO: confirm on device — verify each index plays the expected sound.
    private static final int[] CARD_INDEX = {
            0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11
    };

    private static final int[] ICON_RES = {
            R.drawable.naturesound_ic_forest, R.drawable.naturesound_ic_rain, R.drawable.naturesound_ic_sea_wave,
            R.drawable.naturesound_ic_fireplace, R.drawable.naturesound_ic_cafe, R.drawable.naturesound_ic_snow,
            R.drawable.naturesound_ic_autumn, R.drawable.naturesound_ic_spring, R.drawable.naturesound_ic_summer,
            R.drawable.naturesound_ic_winter, R.drawable.naturesound_ic_city, R.drawable.naturesound_ic_space
    };

    private static final int[] LABEL_RES = {
            R.string.naturesound_cat_forest, R.string.naturesound_cat_rain, R.string.naturesound_cat_sea_wave,
            R.string.naturesound_cat_fireplace, R.string.naturesound_cat_cafe, R.string.naturesound_cat_snow,
            R.string.naturesound_cat_autumn, R.string.naturesound_cat_spring, R.string.naturesound_cat_summer,
            R.string.naturesound_cat_winter, R.string.naturesound_cat_city, R.string.naturesound_cat_space
    };

    private static final int COLUMNS = 6;

    // -------------------------------------------------------------------------

    private NatureSoundClient client;      // play-by-index channel (0x13)
    private NatureRemoteClient remote;     // media-remote transport (pause/stop/resume)
    private AudioManager audio;

    private final View[] cards = new View[CARD_INDEX.length];
    private int selected = -1;      // currently selected/playing card, or -1
    private boolean playing = false;

    private TextView clock;
    private ImageView npIcon;
    private TextView npName;
    private Button playPause;
    private SeekBar volume;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.naturesound_activity_nature_sound);

        client = new NatureSoundClient(this);
        remote = new NatureRemoteClient(this);
        // Bind the media-remote channel eagerly so its availability is known
        // before the first pause tap (falls back to AudioManager mute if absent).
        remote.connect();
        audio = (AudioManager) getSystemService(Context.AUDIO_SERVICE);

        clock = (TextView) findViewById(R.id.naturesound_clock);
        npIcon = (ImageView) findViewById(R.id.naturesound_np_icon);
        npName = (TextView) findViewById(R.id.naturesound_np_name);
        playPause = (Button) findViewById(R.id.naturesound_np_playpause);
        volume = (SeekBar) findViewById(R.id.naturesound_volume);

        buildGrid();
        setupVolume();
        setupPlayPause();
        updateClock();
    }

    // ---- Grid ---------------------------------------------------------------

    private void buildGrid() {
        LinearLayout grid = (LinearLayout) findViewById(R.id.naturesound_grid);
        LayoutInflater inflater = LayoutInflater.from(this);
        int rows = (CARD_INDEX.length + COLUMNS - 1) / COLUMNS;

        for (int r = 0; r < rows; r++) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f); // each row = equal height
            row.setLayoutParams(rp);
            grid.addView(row);

            for (int c = 0; c < COLUMNS; c++) {
                final int pos = r * COLUMNS + c;
                if (pos >= CARD_INDEX.length) {
                    // Pad the row so trailing cards keep their column width.
                    View spacer = new View(this);
                    row.addView(spacer, new LinearLayout.LayoutParams(0,
                            ViewGroup.LayoutParams.MATCH_PARENT, 1f));
                    continue;
                }

                View card = inflater.inflate(R.layout.naturesound_card_nature_sound, row, false);
                LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.MATCH_PARENT, 1f); // each card = equal width
                int m = dp(6);
                cp.setMargins(m, m, m, m);
                card.setLayoutParams(cp);

                ((ImageView) card.findViewById(R.id.naturesound_card_icon))
                        .setImageResource(ICON_RES[pos]);
                ((TextView) card.findViewById(R.id.naturesound_card_label))
                        .setText(LABEL_RES[pos]);

                card.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) { onCardTapped(pos); }
                });

                cards[pos] = card;
                row.addView(card);
            }
        }
    }

    private void onCardTapped(int pos) {
        // Fire the play request; the service rejects out-of-range indices.
        client.play(CARD_INDEX[pos]);
        // Clear any leftover fallback mute from a previous pause so the new
        // selection is audible (no-op when the media-remote channel is used).
        setStreamMuted(false);

        // Reflect selection/playing optimistically (no confirmed state callback).
        setSelected(pos);
        setPlaying(true);
        npIcon.setImageResource(ICON_RES[pos]);
        npIcon.setVisibility(View.VISIBLE);
        npName.setText(LABEL_RES[pos]);
    }

    private void setSelected(int pos) {
        if (selected == pos) return;
        if (selected >= 0 && cards[selected] != null) {
            cards[selected].setSelected(false);
            cards[selected].findViewById(R.id.naturesound_card_bars).setVisibility(View.GONE);
        }
        selected = pos;
        if (selected >= 0 && cards[selected] != null) {
            cards[selected].setSelected(true);
        }
    }

    // ---- Play / pause -------------------------------------------------------

    private void setupPlayPause() {
        playPause.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (selected < 0) return; // nothing chosen yet
                if (playing) {
                    // Pause via the confirmed media-remote channel (keyCode PAUSE).
                    // If that interface is absent on this firmware, send() returns
                    // false and we fall back to muting the music stream.
                    if (!remote.send(NatureRemoteClient.KEY_PAUSE)) {
                        setStreamMuted(true);
                    }
                    setPlaying(false);
                } else {
                    // Resume via the media-remote channel (keyCode PLAY); fall back
                    // to un-muting the stream if the interface is absent.
                    if (!remote.send(NatureRemoteClient.KEY_PLAY)) {
                        setStreamMuted(false);
                    }
                    setPlaying(true);
                }
            }
        });
    }

    private void setPlaying(boolean p) {
        playing = p;
        playPause.setText(p ? R.string.naturesound_pause : R.string.naturesound_play);
        if (selected >= 0 && cards[selected] != null) {
            cards[selected].findViewById(R.id.naturesound_card_bars)
                    .setVisibility(p ? View.VISIBLE : View.GONE);
        }
    }

    @SuppressWarnings("deprecation")
    private void setStreamMuted(boolean mute) {
        if (audio == null) return;
        // setStreamMute is deprecated on newer APIs but is the correct call on 19.
        audio.setStreamMute(AudioManager.STREAM_MUSIC, mute);
    }

    // ---- Volume slider (AudioManager STREAM_MUSIC) --------------------------

    private void setupVolume() {
        if (audio == null) return;
        int max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
        volume.setMax(max);
        volume.setProgress(audio.getStreamVolume(AudioManager.STREAM_MUSIC));
        volume.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                if (fromUser) {
                    audio.setStreamVolume(AudioManager.STREAM_MUSIC, progress, 0);
                }
            }
            @Override public void onStartTrackingTouch(SeekBar bar) { }
            @Override public void onStopTrackingTouch(SeekBar bar) { }
        });
    }

    // ---- Live clock (updated on the system minute tick) ---------------------

    private final BroadcastReceiver timeTick = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            updateClock();
        }
    };

    private void updateClock() {
        // 24-hour HH:mm from the current time.
        clock.setText(android.text.format.DateFormat.format("HH:mm",
                System.currentTimeMillis()).toString());
    }

    @Override
    protected void onResume() {
        super.onResume();
        // ACTION_TIME_TICK fires once a minute; cheaper than a Handler loop.
        registerReceiver(timeTick, new IntentFilter(Intent.ACTION_TIME_TICK));
        updateClock();
        if (audio != null) {
            volume.setProgress(audio.getStreamVolume(AudioManager.STREAM_MUSIC));
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        try {
            unregisterReceiver(timeTick);
        } catch (IllegalArgumentException ignored) {
            // not registered (e.g. onResume never completed)
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        client.release();
        remote.release();
    }

    // ---- utils --------------------------------------------------------------

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
