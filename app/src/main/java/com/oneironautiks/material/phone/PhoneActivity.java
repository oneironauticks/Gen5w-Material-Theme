package com.oneironautiks.material.phone;

import com.oneironautiks.material.BaseScreenActivity;

import com.oneironautiks.material.R;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.database.Cursor;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Bundle;
import android.provider.CallLog;
import android.provider.ContactsContract;
import android.telephony.PhoneStateListener;
import android.telephony.TelephonyManager;
import android.text.TextUtils;
import android.text.format.DateFormat;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/**
 * Material phone screen. Standalone, launched by NEMESIS Manager (MAIN/DEFAULT, no LAUNCHER).
 * Framework views only, API 19, dark palette. See _build/spec/phone-interface-spec.md.
 */
public class PhoneActivity extends BaseScreenActivity {

    private static final String TAG = "PhoneScreen";
    private static final String[] KEYS = {"1", "2", "3", "4", "5", "6", "7", "8", "9", "*", "0", "#"};

    private TextView numberView;
    private TextView clockView;
    private boolean showContacts = false;
    private View inCallBar;
    private TextView inCallNumber;
    private final StringBuilder dialed = new StringBuilder();

    private TelephonyManager telephony;
    private AudioManager audio;

    private final BroadcastReceiver clockReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) { updateClock(); }
    };

    private final PhoneStateListener callStateListener = new PhoneStateListener() {
        @Override public void onCallStateChanged(int state, String incomingNumber) {
            switch (state) {
                case TelephonyManager.CALL_STATE_RINGING:
                case TelephonyManager.CALL_STATE_OFFHOOK:
                    showInCall(incomingNumber);
                    break;
                case TelephonyManager.CALL_STATE_IDLE:
                default:
                    hideInCall();
                    break;
            }
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.phone_activity_phone);

        telephony = (TelephonyManager) getSystemService(Context.TELEPHONY_SERVICE);
        audio = (AudioManager) getSystemService(Context.AUDIO_SERVICE);

        clockView = (TextView) findViewById(R.id.phone_clock);
        numberView = (TextView) findViewById(R.id.phone_number);
        inCallBar = findViewById(R.id.phone_incall_bar);
        inCallNumber = (TextView) findViewById(R.id.phone_incall_number);

        buildDialpad();
        wireButtons();
    }

    @Override
    protected void onResume() {
        super.onResume();
        updateClock();
        registerReceiver(clockReceiver, new IntentFilter(Intent.ACTION_TIME_TICK));
        telephony.listen(callStateListener, PhoneStateListener.LISTEN_CALL_STATE);
        reloadList();
    }

    @Override
    protected void onPause() {
        super.onPause();
        try { unregisterReceiver(clockReceiver); } catch (IllegalArgumentException ignored) {}
        telephony.listen(callStateListener, PhoneStateListener.LISTEN_NONE);
    }

    // --- Dial pad -------------------------------------------------------------

    private void buildDialpad() {
        // 4 rows x 3 cols of weighted buttons (LinearLayout weights are API 19-safe; GridLayout
        // weight specs are API 21).
        LinearLayout pad = (LinearLayout) findViewById(R.id.phone_dialpad);
        LinearLayout row = null;
        for (int i = 0; i < KEYS.length; i++) {
            if (i % 3 == 0) {
                row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setLayoutParams(new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
                pad.addView(row);
            }
            final String key = KEYS[i];
            Button b = new Button(this);
            b.setText(key);
            b.setTextColor(getResources().getColor(R.color.text));
            b.setTextSize(28);
            b.setBackgroundResource(R.drawable.phone_bg_key);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                    LinearLayout.LayoutParams.MATCH_PARENT, 1f);
            lp.setMargins(6, 6, 6, 6);
            b.setLayoutParams(lp);
            b.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { appendDigit(key); }
            });
            row.addView(b);
        }
    }

    private void wireButtons() {
        findViewById(R.id.phone_btn_call).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { dial(dialed.toString()); }
        });
        findViewById(R.id.phone_btn_backspace).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (dialed.length() > 0) { dialed.deleteCharAt(dialed.length() - 1); numberView.setText(dialed); }
            }
        });
        findViewById(R.id.phone_btn_stock).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openStockDialer(); }
        });
        final Button toggle = (Button) findViewById(R.id.phone_btn_toggle);
        toggle.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                showContacts = !showContacts;
                ((TextView) findViewById(R.id.phone_list_title)).setText(
                        showContacts ? R.string.phone_contacts : R.string.phone_recent_calls);
                toggle.setText(showContacts ? R.string.phone_recent_calls : R.string.phone_contacts);
                reloadList();
            }
        });
        findViewById(R.id.phone_btn_mute).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (audio != null) audio.setMicrophoneMute(!audio.isMicrophoneMute());
            }
        });
        findViewById(R.id.phone_btn_end).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                // Ending an active call is not a public API at API 19, and the car's telephony may be
                // owned by the HKMC BT hands-free stack. Just dismiss the bar here.
                // TODO: confirm on device whether an end-call hook is available.
                hideInCall();
            }
        });
    }

    private void appendDigit(String key) {
        dialed.append(key);
        numberView.setText(dialed);
    }

    // --- Dialing --------------------------------------------------------------

    private void dial(String number) {
        if (TextUtils.isEmpty(number)) return;
        // ACTION_CALL may be intercepted by the car's BT hands-free stack; that is acceptable per spec.
        try {
            Intent call = new Intent(Intent.ACTION_CALL, Uri.parse("tel:" + Uri.encode(number)));
            call.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(call);
        } catch (Exception e) {
            Log.w(TAG, "ACTION_CALL failed", e);
        }
    }

    private void openStockDialer() {
        // TODO: confirm stock dialer package on device.
        String pkg = "com.android.dialer";
        Intent launch = getPackageManager().getLaunchIntentForPackage(pkg);
        if (launch != null) {
            startActivity(launch);
        } else {
            Log.w(TAG, "Stock dialer package not found: " + pkg);
        }
    }

    // --- In-call bar ----------------------------------------------------------

    private void showInCall(String number) {
        inCallNumber.setText(TextUtils.isEmpty(number) ? getString(R.string.phone_app_name) : number);
        inCallBar.setVisibility(View.VISIBLE);
    }

    private void hideInCall() {
        inCallBar.setVisibility(View.GONE);
        if (audio != null && audio.isMicrophoneMute()) audio.setMicrophoneMute(false);
    }

    // --- Clock ----------------------------------------------------------------

    private void updateClock() {
        clockView.setText(DateFormat.format("HH:mm", new Date()));
    }

    // --- Recent calls / contacts ----------------------------------------------

    private void reloadList() {
        if (showContacts) loadContacts(); else loadRecentCalls();
    }

    private void loadContacts() {
        final ListView list = (ListView) findViewById(R.id.phone_recent);
        final View empty = findViewById(R.id.phone_recent_empty);
        final List<String> labels = new ArrayList<String>();
        final List<String> numbers = new ArrayList<String>();

        Cursor c = null;
        try {
            c = getContentResolver().query(
                    ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                    new String[]{ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                            ContactsContract.CommonDataKinds.Phone.NUMBER},
                    null, null, ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " ASC");
            if (c != null) {
                int iName = c.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME);
                int iNum = c.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER);
                while (c.moveToNext()) {
                    String num = c.getString(iNum);
                    if (TextUtils.isEmpty(num)) continue;
                    String name = c.getString(iName);
                    numbers.add(num);
                    labels.add(TextUtils.isEmpty(name) ? num : name + "    " + num);
                }
            }
        } catch (Exception e) {
            // READ_CONTACTS may be denied or the provider absent on the head unit.
            Log.w(TAG, "Contacts query failed", e);
        } finally {
            if (c != null) c.close();
        }
        bindList(list, empty, labels, numbers, R.string.phone_no_contacts);
    }

    private void bindList(ListView list, View empty, List<String> labels,
                          final List<String> numbers, int emptyText) {
        if (labels.isEmpty()) {
            list.setVisibility(View.GONE);
            ((TextView) empty).setText(emptyText);
            empty.setVisibility(View.VISIBLE);
            return;
        }
        list.setVisibility(View.VISIBLE);
        empty.setVisibility(View.GONE);
        list.setAdapter(new ArrayAdapter<String>(this, R.layout.phone_list_item_call, labels));
        list.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override public void onItemClick(AdapterView<?> parent, View v, int position, long id) {
                dial(numbers.get(position));
            }
        });
    }

    private void loadRecentCalls() {
        final ListView list = (ListView) findViewById(R.id.phone_recent);
        final View empty = findViewById(R.id.phone_recent_empty);
        final List<String> labels = new ArrayList<String>();
        final List<String> numbers = new ArrayList<String>();

        Cursor c = null;
        try {
            c = getContentResolver().query(
                    CallLog.Calls.CONTENT_URI,
                    new String[]{CallLog.Calls.NUMBER, CallLog.Calls.TYPE, CallLog.Calls.DATE},
                    null, null, CallLog.Calls.DATE + " DESC");
            if (c != null) {
                int iNum = c.getColumnIndex(CallLog.Calls.NUMBER);
                int iType = c.getColumnIndex(CallLog.Calls.TYPE);
                int iDate = c.getColumnIndex(CallLog.Calls.DATE);
                int count = 0;
                while (c.moveToNext() && count < 50) {
                    String num = c.getString(iNum);
                    if (TextUtils.isEmpty(num)) continue;
                    numbers.add(num);
                    labels.add(typeGlyph(c.getInt(iType)) + "  " + num + "    "
                            + DateFormat.format("MM-dd HH:mm", c.getLong(iDate)));
                    count++;
                }
            }
        } catch (Exception e) {
            // READ_CALL_LOG may be denied or the provider absent on the head unit.
            Log.w(TAG, "CallLog query failed", e);
        } finally {
            if (c != null) c.close();
        }

        bindList(list, empty, labels, numbers, R.string.phone_no_recent);
    }

    private String typeGlyph(int type) {
        switch (type) {
            case CallLog.Calls.INCOMING_TYPE: return "↙"; // down-left arrow
            case CallLog.Calls.OUTGOING_TYPE: return "↗"; // up-right arrow
            case CallLog.Calls.MISSED_TYPE:   return "✕"; // cross
            default:                          return "•"; // bullet
        }
    }
}
