package com.oneironautiks.material.wifi;

import com.oneironautiks.material.BaseScreenActivity;

import com.oneironautiks.material.R;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.IntentFilter;
import android.net.wifi.ScanResult;
import android.net.wifi.WifiConfiguration;
import android.net.wifi.WifiManager;
import android.os.Bundle;
import android.text.InputType;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.ListView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

public class MainActivity extends BaseScreenActivity {

    private static final String TAG = "WifiScreen";
    // Stock Wi-Fi settings package for the fallback launch (spec).
    private static final String STOCK_WIFI_PKG = "com.hkmc.wifisettings";

    private WifiManager wifi;
    private Switch wifiToggle;
    private Switch hotspotToggle;
    private TextView hotspotState;
    private TextView emptyText;
    private ListView networkList;

    private final List<ScanResult> results = new ArrayList<ScanResult>();
    private NetworkAdapter adapter;
    private boolean updatingUi = false;

    private final BroadcastReceiver scanReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            refreshNetworks();
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.wifi_activity_main);

        wifi = (WifiManager) getApplicationContext().getSystemService(Context.WIFI_SERVICE);

        wifiToggle = (Switch) findViewById(R.id.wifi_wifiToggle);
        hotspotToggle = (Switch) findViewById(R.id.wifi_hotspotToggle);
        hotspotState = (TextView) findViewById(R.id.wifi_hotspotState);
        emptyText = (TextView) findViewById(R.id.wifi_emptyText);
        networkList = (ListView) findViewById(R.id.wifi_networkList);

        adapter = new NetworkAdapter();
        networkList.setAdapter(adapter);
        networkList.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                onNetworkTapped(results.get(position));
            }
        });

        wifiToggle.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                if (updatingUi) return;
                setWifiEnabled(isChecked);
            }
        });

        hotspotToggle.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                if (updatingUi) return;
                setHotspotEnabled(isChecked);
            }
        });

        ((Button) findViewById(R.id.wifi_scanButton)).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startScan();
            }
        });

        ((Button) findViewById(R.id.wifi_openStockButton)).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openStockWifi();
            }
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        registerReceiver(scanReceiver, new IntentFilter(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION));
        syncToggles();
        startScan();
    }

    @Override
    protected void onPause() {
        super.onPause();
        try {
            unregisterReceiver(scanReceiver);
        } catch (IllegalArgumentException ignored) {
            // Not registered; ignore.
        }
    }

    private void syncToggles() {
        updatingUi = true;
        if (wifi != null) {
            wifiToggle.setChecked(wifi.isWifiEnabled());
        }
        hotspotToggle.setChecked(isHotspotOn());
        updatingUi = false;
        updateHotspotStateLabel();
    }

    // ---- Wi-Fi ----

    private void setWifiEnabled(boolean enabled) {
        if (wifi == null) return;
        wifi.setWifiEnabled(enabled);
        if (enabled) startScan();
        else refreshNetworks();
    }

    private void startScan() {
        if (wifi == null || !wifi.isWifiEnabled()) {
            refreshNetworks();
            return;
        }
        // startScan() is deprecated/throttled on newer devices but valid at API 19.
        wifi.startScan();
        refreshNetworks();
    }

    private void refreshNetworks() {
        results.clear();
        if (wifi != null && wifi.isWifiEnabled()) {
            List<ScanResult> scan = wifi.getScanResults();
            if (scan != null) {
                for (ScanResult r : scan) {
                    if (r.SSID != null && r.SSID.length() > 0) results.add(r);
                }
            }
        }
        adapter.notifyDataSetChanged();
        boolean empty = results.isEmpty();
        emptyText.setVisibility(empty ? View.VISIBLE : View.GONE);
        networkList.setVisibility(empty ? View.GONE : View.VISIBLE);
    }

    private void onNetworkTapped(final ScanResult result) {
        if (isSecured(result)) {
            promptPasswordAndConnect(result);
        } else {
            connect(result.SSID, null);
        }
    }

    private boolean isSecured(ScanResult r) {
        String caps = r.capabilities == null ? "" : r.capabilities;
        return caps.contains("WPA") || caps.contains("WEP") || caps.contains("EAP");
    }

    private void promptPasswordAndConnect(final ScanResult result) {
        final EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        new AlertDialog.Builder(this)
                .setTitle(result.SSID)
                .setMessage(R.string.wifi_password)
                .setView(input)
                .setPositiveButton(R.string.wifi_connect, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        connect(result.SSID, input.getText().toString());
                    }
                })
                .setNegativeButton(R.string.wifi_cancel, null)
                .show();
    }

    // password == null -> open network. Handles open + WPA/PSK (spec: open/WPA).
    private void connect(String ssid, String password) {
        if (wifi == null) return;
        WifiConfiguration conf = new WifiConfiguration();
        conf.SSID = "\"" + ssid + "\"";
        if (password == null) {
            conf.allowedKeyManagement.set(WifiConfiguration.KeyMgmt.NONE);
        } else {
            conf.preSharedKey = "\"" + password + "\"";
        }
        int netId = wifi.addNetwork(conf);
        if (netId == -1) {
            Toast.makeText(this, "Could not add " + ssid, Toast.LENGTH_SHORT).show();
            return;
        }
        wifi.disconnect();
        wifi.enableNetwork(netId, true);
        wifi.reconnect();
        Toast.makeText(this, "Connecting to " + ssid, Toast.LENGTH_SHORT).show();
    }

    // ---- Hotspot (tethering) : hidden APIs via reflection ----
    // TODO: confirm tether scope on device.

    private void setHotspotEnabled(boolean enabled) {
        if (wifi == null) return;
        try {
            if (enabled && wifi.isWifiEnabled()) {
                // AP and STA usually can't be on together at API 19.
                wifi.setWifiEnabled(false);
            }
            Method m = WifiManager.class.getMethod(
                    "setWifiApEnabled", WifiConfiguration.class, boolean.class);
            m.invoke(wifi, null, enabled); // null config -> keep current AP config
        } catch (Exception e) {
            Log.w(TAG, "setWifiApEnabled unavailable", e);
            Toast.makeText(this, "Hotspot not available", Toast.LENGTH_SHORT).show();
        }
        updateHotspotStateLabel();
        syncToggles();
    }

    private boolean isHotspotOn() {
        if (wifi == null) return false;
        try {
            Method m = WifiManager.class.getMethod("getWifiApState");
            int state = (Integer) m.invoke(wifi);
            // WIFI_AP_STATE_ENABLED == 13 at API 19 (hidden constant).
            // TODO: confirm on device.
            return state == 13;
        } catch (Exception e) {
            Log.w(TAG, "getWifiApState unavailable", e);
            return false;
        }
    }

    private void updateHotspotStateLabel() {
        hotspotState.setText(isHotspotOn() ? "On" : "Off");
    }

    // ---- Fallback ----

    private void openStockWifi() {
        Intent i = getPackageManager().getLaunchIntentForPackage(STOCK_WIFI_PKG);
        if (i != null) {
            startActivity(i);
        } else {
            Toast.makeText(this, "Stock Wi-Fi not found", Toast.LENGTH_SHORT).show();
        }
    }

    // ---- List adapter ----

    private class NetworkAdapter extends BaseAdapter {
        @Override
        public int getCount() {
            return results.size();
        }

        @Override
        public Object getItem(int position) {
            return results.get(position);
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            View row = convertView;
            if (row == null) {
                row = getLayoutInflater().inflate(R.layout.wifi_row_network, parent, false);
            }
            ScanResult r = results.get(position);
            ((TextView) row.findViewById(R.id.wifi_ssid)).setText(r.SSID);
            ImageView lock = (ImageView) row.findViewById(R.id.wifi_lockIcon);
            lock.setVisibility(isSecured(r) ? View.VISIBLE : View.GONE);
            // Signal strength -> 0..4 buckets; icon is a placeholder so just keep it visible.
            ImageView signal = (ImageView) row.findViewById(R.id.wifi_signalIcon);
            int bars = WifiManager.calculateSignalLevel(r.level, 5);
            signal.setAlpha(0.4f + 0.15f * bars); // fade weaker signals
            return row;
        }
    }
}
