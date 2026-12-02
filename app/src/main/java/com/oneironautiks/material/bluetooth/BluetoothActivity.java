package com.oneironautiks.material.bluetooth;

import com.oneironautiks.material.BaseScreenActivity;

import com.oneironautiks.material.R;

import android.app.Activity;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothClass;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothProfile;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Bundle;
import android.os.Handler;
import android.view.View;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.ImageView;
import android.widget.ListView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Standalone Bluetooth devices screen (oneironautiks mod). Standard android.bluetooth APIs only.
 * See bluetooth-interface-spec.md / shared-design-build.md.
 */
public class BluetoothActivity extends BaseScreenActivity {

    private BluetoothAdapter mAdapter;

    private Switch mSwitch;
    private TextView mToggleLabel;
    private TextView mClock;
    private Button mScanButton;

    private final List<BluetoothDevice> mPaired = new ArrayList<BluetoothDevice>();
    private final List<BluetoothDevice> mAvailable = new ArrayList<BluetoothDevice>();
    private DeviceAdapter mPairedAdapter;
    private DeviceAdapter mAvailableAdapter;

    /** Addresses the profile proxies report as connected. */
    private final Set<String> mConnected = new HashSet<String>();

    private BluetoothProfile mA2dp;
    private BluetoothProfile mHeadset;

    private final Handler mHandler = new Handler();
    private final SimpleDateFormat mClockFmt = new SimpleDateFormat("HH:mm", Locale.US);

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.bluetooth_activity_bluetooth);

        mClock = (TextView) findViewById(R.id.bluetooth_clock);
        mSwitch = (Switch) findViewById(R.id.bluetooth_bt_switch);
        mToggleLabel = (TextView) findViewById(R.id.bluetooth_toggle_label);
        mScanButton = (Button) findViewById(R.id.bluetooth_scan_button);

        mPairedAdapter = new DeviceAdapter(mPaired, false);
        mAvailableAdapter = new DeviceAdapter(mAvailable, true);
        ((ListView) findViewById(R.id.bluetooth_paired_list)).setAdapter(mPairedAdapter);
        ((ListView) findViewById(R.id.bluetooth_available_list)).setAdapter(mAvailableAdapter);

        mAdapter = BluetoothAdapter.getDefaultAdapter();
        if (mAdapter == null) {
            mSwitch.setEnabled(false);
            mScanButton.setEnabled(false);
            mToggleLabel.setText(R.string.bluetooth_no_bluetooth);
            return;
        }

        mSwitch.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton v, boolean checked) {
                if (checked == mAdapter.isEnabled()) {
                    return; // programmatic sync, not a user toggle
                }
                // enable()/disable() are deprecated-but-present on API 19; lint flags NewApi, not deprecation.
                if (checked) {
                    mAdapter.enable();
                } else {
                    mAdapter.cancelDiscovery();
                    mAdapter.disable();
                }
            }
        });

        mScanButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (!mAdapter.isEnabled()) {
                    return;
                }
                if (mAdapter.isDiscovering()) {
                    mAdapter.cancelDiscovery();
                } else {
                    mAvailable.clear();
                    mAvailableAdapter.notifyDataSetChanged();
                    mAdapter.startDiscovery();
                }
            }
        });
    }

    @Override
    protected void onResume() {
        super.onResume();

        IntentFilter filter = new IntentFilter();
        filter.addAction(BluetoothAdapter.ACTION_STATE_CHANGED);
        filter.addAction(BluetoothAdapter.ACTION_DISCOVERY_STARTED);
        filter.addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED);
        filter.addAction(BluetoothDevice.ACTION_FOUND);
        filter.addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED);
        // A2DP / HEADSET connection-state changes refresh the "Connected" marker.
        filter.addAction(BluetoothA2dpConnectionAction());
        filter.addAction(BluetoothHeadsetConnectionAction());
        registerReceiver(mReceiver, filter);

        if (mAdapter != null) {
            // Profile proxies (connection state). getProfileProxy is async; states refresh in the listener.
            mAdapter.getProfileProxy(this, mProfileListener, BluetoothProfile.A2DP);
            mAdapter.getProfileProxy(this, mProfileListener, BluetoothProfile.HEADSET);
            syncAdapterState();
        }

        mHandler.post(mClockTick);
    }

    @Override
    protected void onPause() {
        super.onPause();
        mHandler.removeCallbacks(mClockTick);
        try {
            unregisterReceiver(mReceiver);
        } catch (IllegalArgumentException ignored) {
            // not registered; safe to ignore
        }
        if (mAdapter != null) {
            if (mAdapter.isDiscovering()) {
                mAdapter.cancelDiscovery();
            }
            if (mA2dp != null) {
                mAdapter.closeProfileProxy(BluetoothProfile.A2DP, mA2dp);
                mA2dp = null;
            }
            if (mHeadset != null) {
                mAdapter.closeProfileProxy(BluetoothProfile.HEADSET, mHeadset);
                mHeadset = null;
            }
        }
    }

    // --- clock ---------------------------------------------------------------

    private final Runnable mClockTick = new Runnable() {
        @Override
        public void run() {
            mClock.setText(mClockFmt.format(new Date()));
            mHandler.postDelayed(this, 10000);
        }
    };

    // --- adapter / list state ------------------------------------------------

    private void syncAdapterState() {
        boolean on = mAdapter.isEnabled();
        mSwitch.setChecked(on);
        mToggleLabel.setText(on ? R.string.bluetooth_bt_on : R.string.bluetooth_bt_off);
        mScanButton.setEnabled(on);
        refreshPaired();
        if (!on) {
            mAvailable.clear();
            mAvailableAdapter.notifyDataSetChanged();
            mScanButton.setText(R.string.bluetooth_scan);
        }
    }

    private void refreshPaired() {
        mPaired.clear();
        if (mAdapter.isEnabled()) {
            mPaired.addAll(mAdapter.getBondedDevices());
        }
        mPairedAdapter.notifyDataSetChanged();
    }

    private void refreshConnected() {
        mConnected.clear();
        collectConnected(mA2dp);
        collectConnected(mHeadset);
        mPairedAdapter.notifyDataSetChanged();
    }

    private void collectConnected(BluetoothProfile proxy) {
        if (proxy == null) {
            return;
        }
        for (BluetoothDevice d : proxy.getConnectedDevices()) {
            mConnected.add(d.getAddress());
        }
    }

    private boolean contains(List<BluetoothDevice> list, String address) {
        for (BluetoothDevice d : list) {
            if (d.getAddress().equals(address)) {
                return true;
            }
        }
        return false;
    }

    private void removeByAddress(List<BluetoothDevice> list, String address) {
        for (int i = list.size() - 1; i >= 0; i--) {
            if (list.get(i).getAddress().equals(address)) {
                list.remove(i);
            }
        }
    }

    // --- profile proxy -------------------------------------------------------

    private final BluetoothProfile.ServiceListener mProfileListener =
            new BluetoothProfile.ServiceListener() {
                @Override
                public void onServiceConnected(int profile, BluetoothProfile proxy) {
                    if (profile == BluetoothProfile.A2DP) {
                        mA2dp = proxy;
                    } else if (profile == BluetoothProfile.HEADSET) {
                        mHeadset = proxy;
                    }
                    refreshConnected();
                }

                @Override
                public void onServiceDisconnected(int profile) {
                    if (profile == BluetoothProfile.A2DP) {
                        mA2dp = null;
                    } else if (profile == BluetoothProfile.HEADSET) {
                        mHeadset = null;
                    }
                    refreshConnected();
                }
            };

    // --- receiver ------------------------------------------------------------

    private final BroadcastReceiver mReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            String action = intent.getAction();
            if (action == null) {
                return;
            }
            if (BluetoothAdapter.ACTION_STATE_CHANGED.equals(action)) {
                syncAdapterState();

            } else if (BluetoothAdapter.ACTION_DISCOVERY_STARTED.equals(action)) {
                mScanButton.setText(R.string.bluetooth_scanning);

            } else if (BluetoothAdapter.ACTION_DISCOVERY_FINISHED.equals(action)) {
                mScanButton.setText(R.string.bluetooth_scan);

            } else if (BluetoothDevice.ACTION_FOUND.equals(action)) {
                BluetoothDevice device =
                        intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
                if (device != null
                        && device.getBondState() != BluetoothDevice.BOND_BONDED
                        && !contains(mAvailable, device.getAddress())) {
                    mAvailable.add(device);
                    mAvailableAdapter.notifyDataSetChanged();
                }

            } else if (BluetoothDevice.ACTION_BOND_STATE_CHANGED.equals(action)) {
                BluetoothDevice device =
                        intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
                int bond = intent.getIntExtra(BluetoothDevice.EXTRA_BOND_STATE,
                        BluetoothDevice.BOND_NONE);
                if (device != null && bond == BluetoothDevice.BOND_BONDED) {
                    removeByAddress(mAvailable, device.getAddress());
                    mAvailableAdapter.notifyDataSetChanged();
                }
                refreshPaired();

            } else {
                // A2DP / HEADSET connection-state change
                refreshConnected();
            }
        }
    };

    /**
     * BluetoothA2dp / BluetoothHeadset ACTION_CONNECTION_STATE_CHANGED string constants.
     * The classes are public on API 19 but their action constants are not exposed through a
     * stable field here, so the string values are used directly.
     * // TODO: confirm on device
     */
    private static String BluetoothA2dpConnectionAction() {
        return "android.bluetooth.a2dp.profile.action.CONNECTION_STATE_CHANGED";
    }

    private static String BluetoothHeadsetConnectionAction() {
        return "android.bluetooth.headset.profile.action.CONNECTION_STATE_CHANGED";
    }

    // --- list adapter --------------------------------------------------------

    private String stateText(BluetoothDevice device) {
        if (mConnected.contains(device.getAddress())) {
            return getString(R.string.bluetooth_state_connected);
        }
        switch (device.getBondState()) {
            case BluetoothDevice.BOND_BONDING:
                return getString(R.string.bluetooth_state_pairing);
            case BluetoothDevice.BOND_BONDED:
                return getString(R.string.bluetooth_state_disconnected);
            default:
                return device.getAddress();
        }
    }

    private void unpair(BluetoothDevice device) {
        try {
            Boolean ok = (Boolean) BluetoothDevice.class.getMethod("removeBond").invoke(device);
            if (ok == null || !ok) {
                Toast.makeText(this, R.string.bluetooth_unpair_failed, Toast.LENGTH_SHORT).show();
            }
            // ACTION_BOND_STATE_CHANGED refreshes the list on success.
        } catch (Exception e) {
            Toast.makeText(this, R.string.bluetooth_unpair_failed, Toast.LENGTH_SHORT).show();
        }
    }

    private int iconFor(BluetoothDevice device) {
        // BluetoothClass available on API 19; used only to decide a placeholder icon.
        BluetoothClass cls = device.getBluetoothClass();
        if (cls != null) {
            // TODO: confirm on device — map major class to per-type icons when real icons ship.
        }
        return R.drawable.bluetooth_ic_device;
    }

    private final class DeviceAdapter extends BaseAdapter {
        private final List<BluetoothDevice> mItems;
        private final boolean mShowPair;

        DeviceAdapter(List<BluetoothDevice> items, boolean showPair) {
            mItems = items;
            mShowPair = showPair;
        }

        @Override
        public int getCount() {
            return mItems.size();
        }

        @Override
        public Object getItem(int position) {
            return mItems.get(position);
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public View getView(int position, View convertView, android.view.ViewGroup parent) {
            View row = convertView;
            if (row == null) {
                row = getLayoutInflater().inflate(R.layout.bluetooth_item_device, parent, false);
            }
            final BluetoothDevice device = mItems.get(position);

            String name = device.getName();
            ((TextView) row.findViewById(R.id.bluetooth_device_name))
                    .setText(name != null ? name : device.getAddress());
            ((ImageView) row.findViewById(R.id.bluetooth_device_icon)).setImageResource(iconFor(device));

            TextView state = (TextView) row.findViewById(R.id.bluetooth_device_state);
            TextView action = (TextView) row.findViewById(R.id.bluetooth_device_action);

            if (mShowPair) {
                state.setText(device.getAddress());
                action.setVisibility(View.VISIBLE);
                action.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        mAdapter.cancelDiscovery();
                        // createBond() is public since API 19.
                        if (!device.createBond()) {
                            Toast.makeText(BluetoothActivity.this,
                                    R.string.bluetooth_state_disconnected, Toast.LENGTH_SHORT).show();
                        }
                    }
                });
            } else {
                state.setText(stateText(device));
                action.setVisibility(View.GONE);
                // Public BluetoothProfile exposes no connect()/disconnect(); only state is shown.
                // Long-press unpairs (removeBond is hidden on API 19 -> reflection, graceful failure).
                row.setOnClickListener(null);
                row.setOnLongClickListener(new View.OnLongClickListener() {
                    @Override public boolean onLongClick(View v) { unpair(device); return true; }
                });
            }
            return row;
        }
    }
}
