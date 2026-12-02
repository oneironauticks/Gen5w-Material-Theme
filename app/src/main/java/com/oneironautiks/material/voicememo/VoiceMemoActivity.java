package com.oneironautiks.material.voicememo;

import com.oneironautiks.material.BaseScreenActivity;

import com.oneironautiks.material.R;

import android.app.Activity;
import android.media.MediaMetadataRetriever;
import android.media.MediaPlayer;
import android.media.MediaRecorder;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.SystemClock;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.ImageButton;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Single-screen voice memo recorder for the Material unit. Standard android.media APIs only,
 * no HKMC dependency. Record/stop with running timer, list saved memos, play and delete.
 */
public class VoiceMemoActivity extends BaseScreenActivity {

    private static final String TAG = "VoiceMemo";
    // Memos live under a dedicated folder on shared storage (justifies WRITE_EXTERNAL_STORAGE).
    private static final String DIR_NAME = "VoiceMemo";
    private static final SimpleDateFormat FILE_STAMP =
            new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US);
    private static final SimpleDateFormat META_DATE =
            new SimpleDateFormat("M월 d일 HH:mm", Locale.KOREA);

    private final Handler handler = new Handler();

    private TextView clock;
    private TextView timer;
    private TextView status;
    private TextView empty;
    private ImageButton recordButton;
    private ListView listView;

    private File memoDir;
    private MemoAdapter adapter;

    private MediaRecorder recorder;
    private MediaPlayer player;
    private File currentFile;
    private boolean recording;
    private long recordStartMs;

    private final Runnable clockTick = new Runnable() {
        @Override public void run() {
            clock.setText(new SimpleDateFormat("HH:mm", Locale.US).format(new Date()));
            handler.postDelayed(this, 1000);
        }
    };

    private final Runnable timerTick = new Runnable() {
        @Override public void run() {
            if (!recording) return;
            timer.setText(formatDuration(SystemClock.elapsedRealtime() - recordStartMs));
            handler.postDelayed(this, 250);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.voicememo_activity_main);

        clock = (TextView) findViewById(R.id.voicememo_clock);
        timer = (TextView) findViewById(R.id.voicememo_timer);
        status = (TextView) findViewById(R.id.voicememo_status);
        empty = (TextView) findViewById(R.id.voicememo_empty);
        recordButton = (ImageButton) findViewById(R.id.voicememo_record_button);
        listView = (ListView) findViewById(R.id.voicememo_memo_list);

        memoDir = new File(Environment.getExternalStorageDirectory(), DIR_NAME);
        if (!memoDir.exists() && !memoDir.mkdirs()) {
            Log.w(TAG, "could not create memo dir " + memoDir); // TODO: confirm on device
        }

        adapter = new MemoAdapter();
        listView.setAdapter(adapter);

        recordButton.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (recording) stopRecording();
                else startRecording();
            }
        });

        refreshList();
    }

    @Override
    protected void onStart() {
        super.onStart();
        handler.post(clockTick);
    }

    @Override
    protected void onStop() {
        super.onStop();
        handler.removeCallbacks(clockTick);
        // Don't leave hardware held if the screen leaves the foreground.
        if (recording) stopRecording();
        stopPlayback();
    }

    // --- Recording -------------------------------------------------------

    private void startRecording() {
        File out = new File(memoDir, "Memo_" + FILE_STAMP.format(new Date()) + ".m4a");
        MediaRecorder r = new MediaRecorder();
        try {
            r.setAudioSource(MediaRecorder.AudioSource.MIC);
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
            r.setOutputFile(out.getAbsolutePath());
            r.prepare();
            r.start();
        } catch (IOException | RuntimeException e) {
            Log.e(TAG, "record start failed", e);
            r.release();
            Toast.makeText(this, R.string.voicememo_record_failed, Toast.LENGTH_SHORT).show();
            return;
        }

        stopPlayback();
        recorder = r;
        currentFile = out;
        recording = true;
        recordStartMs = SystemClock.elapsedRealtime();
        recordButton.setBackgroundResource(R.drawable.voicememo_bg_record_button_active);
        recordButton.setImageResource(R.drawable.voicememo_ic_stop);
        status.setText(R.string.voicememo_recording);
        timer.setText(formatDuration(0));
        handler.post(timerTick);
    }

    private void stopRecording() {
        recording = false;
        handler.removeCallbacks(timerTick);
        if (recorder != null) {
            try {
                recorder.stop();
            } catch (RuntimeException e) {
                // stop() throws if stopped immediately with no frames; drop the empty file.
                Log.w(TAG, "record stop with no data", e);
                if (currentFile != null) currentFile.delete();
            } finally {
                recorder.release();
                recorder = null;
            }
        }
        currentFile = null;
        recordButton.setBackgroundResource(R.drawable.voicememo_bg_record_button);
        recordButton.setImageResource(R.drawable.voicememo_ic_mic);
        status.setText(R.string.voicememo_tap_to_record);
        timer.setText(formatDuration(0));
        refreshList();
    }

    // --- Playback --------------------------------------------------------

    private void play(File file) {
        stopPlayback();
        MediaPlayer p = new MediaPlayer();
        try {
            p.setDataSource(file.getAbsolutePath());
            p.prepare();
            p.start();
        } catch (IOException | RuntimeException e) {
            Log.e(TAG, "playback failed", e);
            p.release();
            Toast.makeText(this, R.string.voicememo_play_failed, Toast.LENGTH_SHORT).show();
            return;
        }
        p.setOnCompletionListener(new MediaPlayer.OnCompletionListener() {
            @Override public void onCompletion(MediaPlayer mp) {
                stopPlayback();
            }
        });
        player = p;
    }

    private void stopPlayback() {
        if (player != null) {
            try {
                player.stop();
            } catch (RuntimeException ignored) {
            }
            player.release();
            player = null;
        }
    }

    // --- List ------------------------------------------------------------

    private void refreshList() {
        File[] files = memoDir.listFiles();
        List<File> memos = new ArrayList<File>();
        if (files != null) {
            for (File f : files) {
                if (f.isFile() && f.getName().endsWith(".m4a")) memos.add(f);
            }
        }
        // Newest first.
        Collections.sort(memos, new Comparator<File>() {
            @Override public int compare(File a, File b) {
                return Long.compare(b.lastModified(), a.lastModified());
            }
        });
        adapter.setItems(memos);
        empty.setVisibility(memos.isEmpty() ? View.VISIBLE : View.GONE);
    }

    static String formatDuration(long ms) {
        if (ms < 0) ms = 0;
        long totalSec = ms / 1000;
        return String.format(Locale.US, "%02d:%02d", totalSec / 60, totalSec % 60);
    }

    private String readDuration(File file) {
        MediaMetadataRetriever mmr = new MediaMetadataRetriever();
        try {
            mmr.setDataSource(file.getAbsolutePath());
            String d = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
            return formatDuration(d == null ? 0 : Long.parseLong(d));
        } catch (RuntimeException e) {
            return "--:--";
        } finally {
            try {
                mmr.release();
            } catch (Exception ignored) {
            }
        }
    }

    private class MemoAdapter extends BaseAdapter {
        private final List<File> items = new ArrayList<File>();

        void setItems(List<File> files) {
            items.clear();
            items.addAll(files);
            notifyDataSetChanged();
        }

        @Override public int getCount() { return items.size(); }
        @Override public File getItem(int position) { return items.get(position); }
        @Override public long getItemId(int position) { return position; }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            View row = convertView;
            if (row == null) {
                row = LayoutInflater.from(VoiceMemoActivity.this)
                        .inflate(R.layout.voicememo_row_memo, parent, false);
            }
            final File file = getItem(position);

            ((TextView) row.findViewById(R.id.voicememo_memo_name)).setText(file.getName());
            String meta = readDuration(file) + "  ·  " + META_DATE.format(new Date(file.lastModified()));
            ((TextView) row.findViewById(R.id.voicememo_memo_meta)).setText(meta);

            row.findViewById(R.id.voicememo_btn_play).setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { play(file); }
            });
            row.findViewById(R.id.voicememo_btn_delete).setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    stopPlayback();
                    if (!file.delete()) {
                        Toast.makeText(VoiceMemoActivity.this, R.string.voicememo_delete_failed, Toast.LENGTH_SHORT).show();
                    }
                    refreshList();
                }
            });
            return row;
        }
    }
}
