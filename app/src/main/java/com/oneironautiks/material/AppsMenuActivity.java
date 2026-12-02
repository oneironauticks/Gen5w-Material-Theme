package com.oneironautiks.material;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.text.format.DateFormat;
import android.view.Gravity;
import android.view.View;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Date;

/** All-apps menu: a horizontal row of large icons + labels. Internal screens + stock-app launch tiles. */
public class AppsMenuActivity extends Activity {

    private static final int BG = 0xFF0E1416, TEXT = 0xFFE6EDEF, TEXT2 = 0xFF8A979B, ACCENT = 0xFF4DD9C4;

    // Our own material screens.
    private static final int[] ICONS = { R.drawable.naturesound_ic_forest, R.drawable.music_ic_launcher, R.drawable.radio_ic_launcher, R.drawable.settings_ic_launcher, R.drawable.bluetooth_ic_bluetooth, R.drawable.climate_ic_launcher, R.drawable.ev_ic_launcher, R.drawable.weather_ic_launcher, R.drawable.phone_ic_phone, R.drawable.profile_ic_launcher, R.drawable.voicememo_ic_mic, R.drawable.notifications_ic_notifications, R.drawable.valet_ic_valet, R.drawable.vr_ic_launcher, R.drawable.sports_ic_launcher_sports, R.drawable.iot_ic_iot, R.drawable.navichrome_ic_launcher };
    private static final int[] LABELS = { R.string.naturesound_app_name, R.string.music_app_name, R.string.radio_app_name, R.string.settings_app_name, R.string.bluetooth_app_name, R.string.climate_app_name, R.string.ev_app_name, R.string.weather_app_name, R.string.phone_app_name, R.string.profile_app_name, R.string.voicememo_app_name, R.string.notifications_app_name, R.string.valet_app_name, R.string.vr_app_name, R.string.sports_app_name, R.string.iot_app_name, R.string.navichrome_app_name };
    private static final String[] TARGETS = { "com.oneironautiks.material.naturesound.NatureSoundActivity", "com.oneironautiks.material.music.MusicActivity", "com.oneironautiks.material.radio.RadioActivity", "com.oneironautiks.material.settings.SettingsActivity", "com.oneironautiks.material.bluetooth.BluetoothActivity", "com.oneironautiks.material.climate.MainActivity", "com.oneironautiks.material.ev.EvActivity", "com.oneironautiks.material.weather.WeatherActivity", "com.oneironautiks.material.phone.PhoneActivity", "com.oneironautiks.material.profile.ProfileActivity", "com.oneironautiks.material.voicememo.VoiceMemoActivity", "com.oneironautiks.material.notifications.NotificationsActivity", "com.oneironautiks.material.valet.ValetActivity", "com.oneironautiks.material.vr.VoicerecognitionActivity", "com.oneironautiks.material.sports.SportsActivity", "com.oneironautiks.material.iot.ConnectedActivity", "com.oneironautiks.material.navichrome.ConfigActivity" };

    // Stock features we don't reimplement: material tile launches the stock app ("pkg/component", or "pkg").
    private static final int[] EXT_ICONS = { R.drawable.ext_ic_projection, R.drawable.ext_ic_dashcam, R.drawable.navichrome_ic_launcher, R.drawable.ext_ic_dmb, R.drawable.ext_ic_usbvideo, R.drawable.music_ic_launcher, R.drawable.ext_ic_voiceassist, R.drawable.ext_ic_rearseat, R.drawable.settings_ic_launcher, R.drawable.ext_ic_findcar };
    private static final String[] EXT_LABELS = { "폰 프로젝션", "빌트인 캠", "내비게이션", "DMB", "USB 비디오", "뮤직 스트리밍", "카카오 i", "뒷좌석", "차량 설정", "내 차 찾기" };
    private static final String[] EXT_TARGETS = {
            "com.daudio.app.phoneprojection/com.daudio.app.phoneprojection.settings.ui.DeviceConnectionSettings",
            "com.daudio.app.dvrs/com.daudio.app.dvrs.ui.DvrsActivity",
            "com.mnsoft.navi/com.mnsoft.navi.NaviApp",
            "com.daudio.av.app.dmb/com.daudio.av.app.dmb.ui.DMBActivity",
            "com.daudio.av.app.usbvideo/com.daudio.av.app.usbvideo.ui.VideoActivity",
            "com.daudio.app.musicstreaming/com.daudio.app.musicstreaming.UI.MainActivity",
            "com.Kakaoi/com.Kakaoi.page.KakaoiActivity",
            "com.android.rear_care/com.android.rear_care.RearCareModeMainActivity",
            "com.android.vehiclesettings/com.android.vehiclesettings.VehicleSetting",
            "com.daudio.app.findmyvehicle" };

    private final Handler handler = new Handler();
    private TextView clock;
    private final Runnable tick = new Runnable() {
        public void run() { clock.setText(DateFormat.format("HH:mm", new Date())); handler.postDelayed(this, 1000); }
    };

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(24), dp(16), dp(24), dp(12));
        TextView profile = new TextView(this);
        profile.setText("☰  게스트");
        profile.setTextColor(TEXT);
        profile.setTextSize(18);
        profile.setPadding(0, dp(6), dp(16), dp(6));
        profile.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { finish(); } });
        bar.addView(profile, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView date = new TextView(this);
        date.setText(DateFormat.format("M월 d일 (EEE)", new Date()));
        date.setTextColor(TEXT);
        date.setTextSize(18);
        bar.addView(date);
        clock = new TextView(this);
        clock.setTextColor(TEXT2);
        clock.setTextSize(18);
        clock.setPadding(dp(16), 0, 0, 0);
        bar.addView(clock);
        root.addView(bar, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        hs.setFillViewport(true);
        LinearLayout rowc = new LinearLayout(this);
        rowc.setOrientation(LinearLayout.HORIZONTAL);
        rowc.setGravity(Gravity.CENTER_VERTICAL);
        rowc.setPadding(dp(24), 0, dp(24), 0);
        for (int i = 0; i < TARGETS.length; i++) rowc.addView(tile(ICONS[i], getString(LABELS[i]), internal(TARGETS[i])));
        for (int j = 0; j < EXT_TARGETS.length; j++) rowc.addView(tile(EXT_ICONS[j], EXT_LABELS[j], external(EXT_TARGETS[j])));
        hs.addView(rowc);
        root.addView(hs, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout dots = new LinearLayout(this);
        dots.setGravity(Gravity.CENTER);
        dots.setPadding(0, 0, 0, dp(16));
        int total = TARGETS.length + EXT_TARGETS.length;
        int pages = (total + 5) / 6;
        for (int p = 0; p < pages; p++) {
            TextView d = new TextView(this);
            d.setText("•");
            d.setTextColor(p == 0 ? ACCENT : TEXT2);
            d.setTextSize(16);
            d.setPadding(dp(5), 0, dp(5), 0);
            dots.addView(d);
        }
        root.addView(dots, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        setContentView(root);
    }

    private View tile(int iconRes, String label, final Runnable onClick) {
        LinearLayout it = new LinearLayout(this);
        it.setOrientation(LinearLayout.VERTICAL);
        it.setGravity(Gravity.CENTER);
        it.setPadding(dp(8), dp(8), dp(8), dp(8));
        ImageView icon = new ImageView(this);
        icon.setImageResource(iconRes);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(dp(104), dp(104));
        ilp.bottomMargin = dp(16);
        it.addView(icon, ilp);
        TextView label2 = new TextView(this);
        label2.setText(label);
        label2.setTextColor(TEXT);
        label2.setTextSize(17);
        label2.setGravity(Gravity.CENTER);
        it.addView(label2);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(176), LinearLayout.LayoutParams.WRAP_CONTENT);
        it.setLayoutParams(lp);
        it.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { onClick.run(); } });
        return it;
    }

    private Runnable internal(final String cls) {
        return new Runnable() {
            public void run() {
                Intent in = new Intent();
                in.setClassName(AppsMenuActivity.this, cls);
                startActivity(in);
            }
        };
    }

    private Runnable external(final String target) {
        return new Runnable() {
            public void run() {
                try {
                    Intent in;
                    int slash = target.indexOf('/');
                    if (slash > 0) {
                        in = new Intent(Intent.ACTION_MAIN);
                        in.setComponent(new ComponentName(target.substring(0, slash), target.substring(slash + 1)));
                    } else {
                        in = getPackageManager().getLaunchIntentForPackage(target);
                    }
                    if (in == null) throw new android.content.ActivityNotFoundException(target);
                    in.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    startActivity(in);
                } catch (Exception e) {
                    Toast.makeText(AppsMenuActivity.this, "설치되지 않음", Toast.LENGTH_SHORT).show();
                }
            }
        };
    }

    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density + 0.5f); }

    @Override protected void onResume() { super.onResume(); handler.post(tick); }
    @Override protected void onPause() { super.onPause(); handler.removeCallbacks(tick); }
}
