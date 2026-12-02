package com.oneironautiks.material.weather;

import com.oneironautiks.material.BaseScreenActivity;

import com.oneironautiks.material.R;

import android.app.Activity;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Bundle;
import android.os.Handler;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Single exported MAIN/DEFAULT activity for the oneironautiks Weather screen.
 * Landscape, dark palette (see shared-design-build.md). KitKat (minSdk/targetSdk 19), no AndroidX.
 */
public class WeatherActivity extends BaseScreenActivity implements WeatherReceiver.Listener {

    private static final String TAG = WeatherReceiver.TAG;

    private static final String ACTION_REQUEST_UPDATE = "com.hkmc.intent.action.request_weather_update";
    private static final String STOCK_WEATHER_PKG = "com.hkmc.telematics.Weather";

    private TextView tvClock;
    private TextView tvTemp;
    private TextView tvCondition;
    private TextView tvHumidity;
    private TextView tvWind;
    private ImageView ivCondition;
    private LinearLayout llForecast;

    private final Handler clockHandler = new Handler();
    private final SimpleDateFormat clockFormat = new SimpleDateFormat("HH:mm", Locale.US);

    private final Runnable clockTick = new Runnable() {
        @Override
        public void run() {
            tvClock.setText(clockFormat.format(new Date()));
            // Re-run at the top of the next minute.
            long now = System.currentTimeMillis();
            clockHandler.postDelayed(this, 60000 - (now % 60000));
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
        setContentView(R.layout.weather_activity_weather);

        tvClock = (TextView) findViewById(R.id.weather_tvClock);
        tvTemp = (TextView) findViewById(R.id.weather_tvTemp);
        tvCondition = (TextView) findViewById(R.id.weather_tvCondition);
        tvHumidity = (TextView) findViewById(R.id.weather_tvHumidity);
        tvWind = (TextView) findViewById(R.id.weather_tvWind);
        ivCondition = (ImageView) findViewById(R.id.weather_ivCondition);
        llForecast = (LinearLayout) findViewById(R.id.weather_llForecast);

        Button btnOpenStock = (Button) findViewById(R.id.weather_btnOpenStock);
        btnOpenStock.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openStockWeather();
            }
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        clockHandler.post(clockTick);

        WeatherReceiver.setListener(this);
        // Also register dynamically so we get updates while in the foreground.
        registerReceiver(foregroundReceiver, new IntentFilter(WeatherReceiver.ACTION_WEATHER_UPDATE));

        requestWeatherUpdate();
    }

    @Override
    protected void onPause() {
        super.onPause();
        clockHandler.removeCallbacks(clockTick);
        WeatherReceiver.setListener(null);
        try {
            unregisterReceiver(foregroundReceiver);
        } catch (IllegalArgumentException ignored) {
            // Not registered; ignore.
        }
    }

    // Dynamic receiver delegates to the shared logging + listener path.
    private final WeatherReceiver foregroundReceiver = new WeatherReceiver();

    private void requestWeatherUpdate() {
        try {
            sendBroadcast(new Intent(ACTION_REQUEST_UPDATE));
            Log.i(TAG, "sent " + ACTION_REQUEST_UPDATE);
        } catch (Exception e) {
            Log.w(TAG, "failed to broadcast request_weather_update", e);
        }
        // TODO: confirm on device whether the request needs an explicit target package/permission.
    }

    @Override
    public void onWeatherUpdate(Bundle extras) {
        // Extras already logged by WeatherReceiver.logExtras(). Best-effort read below.
        if (extras == null) {
            return;
        }
        // Real keys reversed from the stock launcher (live-interfaces-spec.md).
        String temp = firstString(extras, "com.hkmc.extras.weather.current_temperature");
        if (temp != null) {
            tvTemp.setText(temp + "°");
        }
        String condition = firstString(extras, "com.hkmc.extras.weather.weather_condition_string",
                "com.hkmc.extras.weather.weather_condition");
        if (condition != null) {
            tvCondition.setText(condition);
        }
        // No humidity in the stock feed; show air quality in that slot instead.
        String air = firstString(extras, "com.hkmc.extras.weather.air_quality_level",
                "com.hkmc.extras.weather.air_quality");
        if (air != null) {
            tvHumidity.setText(air);
        }
        String wind = firstString(extras, "com.hkmc.extras.weather.wind");
        if (wind != null) {
            tvWind.setText(wind);
        }
        // TODO: build forecast cards into llForecast once the forecast extra's
        // shape (array? parcelable? delimited string?) is known from the device log.
    }

    /** Return the first present key's value as a String, else null. */
    private static String firstString(Bundle extras, String... keys) {
        for (String k : keys) {
            if (extras.containsKey(k)) {
                Object v = extras.get(k);
                if (v != null) {
                    return String.valueOf(v);
                }
            }
        }
        return null;
    }

    private void openStockWeather() {
        Intent launch = getPackageManager().getLaunchIntentForPackage(STOCK_WEATHER_PKG);
        if (launch != null) {
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(launch);
        } else {
            Log.w(TAG, "stock Weather package not found: " + STOCK_WEATHER_PKG);
            // TODO: confirm stock Weather package name on device.
        }
    }
}
