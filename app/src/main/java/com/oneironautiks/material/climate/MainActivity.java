package com.oneironautiks.material.climate;

import com.oneironautiks.material.BaseScreenActivity;
import com.oneironautiks.material.R;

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
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Date;

/**
 * Full material climate control. State comes from com.hkmc.intent.action.CLIMATE_CHANGE
 * (keys reversed from HKMC_Climate.odex: tempCOfDriver/tempCOfPassenger, blowerLevel, autoMode,
 * modeIndex, tempUnit). Control is sent as com.hkmc.intent.action.CLIMATE_HARD_KEY_INTENT with an
 * int extra KEY_VALUE — the same intent the physical climate buttons emit. The per-function KEY_VALUE
 * codes are integer constants in stock bytecode (not reversible offline), so they are discovered on
 * device: this screen LOGS KEY_VALUE whenever a physical button is pressed (tag "ClimateUI"); fill
 * CODE_* below from that log. Until a code is known it is -1 and the control shows a hint instead of
 * broadcasting a wrong value.
 */
public class MainActivity extends BaseScreenActivity {

    private static final String TAG = "ClimateUI";
    private static final int BG = 0xFF0E1416, CARD = 0xFF1B262B, BORDER = 0xFF263238,
            TEXT = 0xFFE6EDEF, TEXT2 = 0xFF8A979B, ACCENT = 0xFF4DD9C4, SEL = 0xFF12302C;

    private static final String ACTION_STATE = "com.hkmc.intent.action.CLIMATE_CHANGE";
    private static final String ACTION_HARDKEY = "com.hkmc.intent.action.CLIMATE_HARD_KEY_INTENT";
    private static final String EXTRA_KEY = "KEY_VALUE";
    private static final String STOCK_PKG = "com.hkmc.telematics.service.apps.climate";

    // Hard-key KEY_VALUE codes — fill from on-device log (press the matching physical button).
    private static final int CODE_DRIVER_UP = -1, CODE_DRIVER_DOWN = -1,
            CODE_PASS_UP = -1, CODE_PASS_DOWN = -1, CODE_BLOWER_UP = -1, CODE_BLOWER_DOWN = -1,
            CODE_AC = -1, CODE_AUTO = -1, CODE_SYNC = -1, CODE_MODE = -1,
            CODE_FRONT_DEFOG = -1, CODE_REAR_DEFOG = -1, CODE_OFF = -1;

    private final Handler handler = new Handler();
    private TextView clock, driverTemp, passTemp, blowerVal, acChip, autoChip, syncChip, modeChip, fDefog, rDefog;
    private LinearLayout fanBars;
    private static final int FAN_STEPS = 8;

    private final Runnable clockTick = new Runnable() {
        public void run() { clock.setText(DateFormat.format("HH:mm", new Date())); handler.postDelayed(this, 10000); }
    };

    private final BroadcastReceiver receiver = new BroadcastReceiver() {
        public void onReceive(Context c, Intent it) {
            if (it == null || it.getAction() == null) return;
            Bundle ex = it.getExtras();
            if (ex != null) for (String k : ex.keySet()) Log.d(TAG, it.getAction() + " | " + k + "=" + ex.get(k));
            if (ACTION_HARDKEY.equals(it.getAction())) return; // logged above = code discovery
            applyState(ex);
        }
    };

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        buildUi();
    }

    private void applyState(Bundle ex) {
        if (ex == null) return;
        boolean fahrenheit = "F".equalsIgnoreCase(str(ex, "tempUnit"));
        String dr = str(ex, fahrenheit ? "tempFOfDriver" : "tempCOfDriver", "tempCOfDriver", "driverTemp");
        String pa = str(ex, fahrenheit ? "tempFOfPassenger" : "tempCOfPassenger", "tempCOfPassenger", "passengerTemp");
        if (dr != null) driverTemp.setText(dr + "°");
        if (pa != null) passTemp.setText(pa + "°");
        Integer bl = intOf(ex, "blowerLevel", "blower");
        if (bl != null) { blowerVal.setText(String.valueOf(bl)); buildFanBars(bl); }
        Integer auto = intOf(ex, "autoMode");
        if (auto != null) setChip(autoChip, auto != 0);
        Integer ac = intOf(ex, "acState", "airconState", "ac");
        if (ac != null) setChip(acChip, ac != 0);
        Integer sync = intOf(ex, "syncState", "sync");
        if (sync != null) setChip(syncChip, sync != 0);
    }

    // ---- control ----
    private void send(int code, String name) {
        if (code < 0) {
            Toast.makeText(this, name + ": 코드 미확정 (물리버튼을 눌러 로그 확인)", Toast.LENGTH_SHORT).show();
            Log.i(TAG, "control " + name + " has no KEY_VALUE yet; press the physical button and read the logged code");
            return;
        }
        try { sendBroadcast(new Intent(ACTION_HARDKEY).putExtra(EXTRA_KEY, code)); }
        catch (Exception e) { Log.w(TAG, "send " + name, e); }
    }

    // ---- UI ----
    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(24), dp(14), dp(24), dp(14));
        TextView title = new TextView(this); title.setText("공조"); title.setTextColor(TEXT); title.setTextSize(22);
        bar.addView(title, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        clock = new TextView(this); clock.setTextColor(ACCENT); clock.setTextSize(22); bar.addView(clock);
        root.addView(bar, mw());
        View line = new View(this); line.setBackgroundColor(BORDER); root.addView(line, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 1));

        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.HORIZONTAL);
        body.setPadding(dp(24), dp(18), dp(24), dp(18));

        driverTemp = big("--°");
        passTemp = big("--°");
        blowerVal = big("-");
        body.addView(tempZone("운전석", driverTemp, CODE_DRIVER_UP, CODE_DRIVER_DOWN, "운전석 온도"), zoneLp());

        // center column: blower + chips
        LinearLayout center = new LinearLayout(this);
        center.setOrientation(LinearLayout.VERTICAL);
        center.setGravity(Gravity.CENTER_HORIZONTAL);
        center.setPadding(dp(18), 0, dp(18), 0);
        TextView blowerLabel = new TextView(this); blowerLabel.setText("송풍"); blowerLabel.setTextColor(TEXT2); blowerLabel.setTextSize(16); blowerLabel.setGravity(Gravity.CENTER);
        center.addView(blowerLabel);
        fanBars = new LinearLayout(this); fanBars.setGravity(Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        LinearLayout.LayoutParams fbLp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(60)); fbLp.topMargin = dp(8); fbLp.bottomMargin = dp(8);
        center.addView(fanBars, fbLp);
        buildFanBars(0);
        LinearLayout blowBtns = new LinearLayout(this); blowBtns.setGravity(Gravity.CENTER);
        blowBtns.addView(ctrlBtn("−", CODE_BLOWER_DOWN, "송풍 -"));
        blowBtns.addView(ctrlBtn("+", CODE_BLOWER_UP, "송풍 +"));
        center.addView(blowBtns);
        LinearLayout chips = new LinearLayout(this); chips.setGravity(Gravity.CENTER); LinearLayout.LayoutParams chLp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT); chLp.topMargin = dp(14);
        acChip = chip("A/C", CODE_AC, "A/C"); autoChip = chip("AUTO", CODE_AUTO, "AUTO"); syncChip = chip("SYNC", CODE_SYNC, "SYNC"); modeChip = chip("MODE", CODE_MODE, "MODE");
        chips.addView(acChip); chips.addView(autoChip); chips.addView(syncChip); chips.addView(modeChip);
        center.addView(chips, chLp);
        LinearLayout chips2 = new LinearLayout(this); chips2.setGravity(Gravity.CENTER); LinearLayout.LayoutParams ch2Lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT); ch2Lp.topMargin = dp(10);
        fDefog = chip("앞유리", CODE_FRONT_DEFOG, "전면 열선"); rDefog = chip("뒷유리", CODE_REAR_DEFOG, "후면 열선");
        TextView off = chip("OFF", CODE_OFF, "공조 OFF");
        chips2.addView(fDefog); chips2.addView(rDefog); chips2.addView(off);
        center.addView(chips2, ch2Lp);
        body.addView(center, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1.4f));

        body.addView(tempZone("동승석", passTemp, CODE_PASS_UP, CODE_PASS_DOWN, "동승석 온도"), zoneLp());

        root.addView(body, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root);
    }

    private LinearLayout tempZone(String label, TextView tempView, final int upCode, final int downCode, final String name) {
        LinearLayout z = new LinearLayout(this);
        z.setOrientation(LinearLayout.VERTICAL);
        z.setGravity(Gravity.CENTER);
        z.setBackground(round(CARD, BORDER, dp(18)));
        z.setPadding(dp(18), dp(18), dp(18), dp(18));
        TextView l = new TextView(this); l.setText(label); l.setTextColor(TEXT2); l.setTextSize(17); l.setGravity(Gravity.CENTER);
        z.addView(l);
        z.addView(ctrlBtn("+", upCode, name + " +"));
        tempView.setTextColor(TEXT); tempView.setTextSize(56); tempView.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT); tlp.topMargin = dp(8); tlp.bottomMargin = dp(8);
        z.addView(tempView, tlp);
        z.addView(ctrlBtn("−", downCode, name + " -"));
        return z;
    }

    private View ctrlBtn(String label, final int code, final String name) {
        TextView t = new TextView(this);
        t.setText(label); t.setTextColor(TEXT); t.setTextSize(28); t.setGravity(Gravity.CENTER);
        t.setBackground(round(SEL, ACCENT, dp(14)));
        t.setPadding(dp(26), dp(6), dp(26), dp(6));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT); lp.setMargins(dp(8), dp(6), dp(8), dp(6));
        t.setLayoutParams(lp);
        t.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { send(code, name); } });
        return t;
    }

    private TextView chip(String label, final int code, final String name) {
        TextView t = new TextView(this);
        t.setText(label); t.setTextColor(TEXT); t.setTextSize(16); t.setGravity(Gravity.CENTER);
        t.setBackground(round(CARD, BORDER, dp(16)));
        t.setPadding(dp(16), dp(10), dp(16), dp(10));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT); lp.setMargins(dp(5), 0, dp(5), 0);
        t.setLayoutParams(lp);
        t.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { send(code, name); } });
        return t;
    }

    private void setChip(TextView chip, boolean on) {
        chip.setBackground(round(on ? SEL : CARD, on ? ACCENT : BORDER, dp(16)));
        chip.setTextColor(on ? ACCENT : TEXT);
    }

    private void buildFanBars(int level) {
        fanBars.removeAllViews();
        for (int i = 0; i < FAN_STEPS; i++) {
            View barV = new View(this);
            int h = dp(14 + i * 4);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(10), h);
            lp.gravity = Gravity.BOTTOM; if (i > 0) lp.leftMargin = dp(6);
            barV.setLayoutParams(lp);
            barV.setBackgroundColor(i < level ? ACCENT : BORDER);
            fanBars.addView(barV);
        }
    }

    private TextView big(String s) { TextView t = new TextView(this); t.setText(s); return t; }
    private LinearLayout.LayoutParams mw() { return new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT); }
    private LinearLayout.LayoutParams zoneLp() { LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f); lp.setMargins(dp(6), 0, dp(6), 0); return lp; }

    private GradientDrawable round(int fill, int stroke, int r) { GradientDrawable g = new GradientDrawable(); g.setColor(fill); g.setCornerRadius(r); g.setStroke(dp(1), stroke); return g; }

    private String str(Bundle ex, String... keys) { for (String k : keys) if (ex.containsKey(k) && ex.get(k) != null) return String.valueOf(ex.get(k)); return null; }
    private Integer intOf(Bundle ex, String... keys) {
        String s = str(ex, keys); if (s == null) return null;
        try { return Integer.valueOf(s.replaceAll("[^0-9-]", "")); } catch (NumberFormatException e) { return null; }
    }

    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density + 0.5f); }

    @Override protected void onResume() {
        super.onResume();
        handler.post(clockTick);
        IntentFilter f = new IntentFilter();
        f.addAction(ACTION_STATE);
        f.addAction(ACTION_HARDKEY);
        try { registerReceiver(receiver, f); } catch (Exception e) { Log.w(TAG, "register", e); }
        try { sendBroadcast(new Intent(STOCK_PKG + ".REQUEST_CLIMATE")); } catch (Exception e) { Log.w(TAG, "request", e); }
    }

    @Override protected void onPause() {
        super.onPause();
        handler.removeCallbacks(clockTick);
        try { unregisterReceiver(receiver); } catch (Exception e) { /* not registered */ }
    }
}
