package com.oneironautiks.material.profile;

import com.oneironautiks.material.BaseScreenActivity;

import com.oneironautiks.material.R;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ProviderInfo;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.Locale;

/**
 * Standalone Profile screen for Material-mod. Framework views only, no AndroidX.
 * Profiles live in this app's own SharedPreferences (name, avatar color, preferences).
 */
public class ProfileActivity extends BaseScreenActivity {

    private static final String TAG = "OnebornProfile";
    private static final String PREFS = "profiles";
    private static final String STOCK_PKG = "com.hkmc.system.app.userprofile";

    // Avatar color palette offered when editing (hex strings).
    private static final int[] AVATAR_COLORS = {
            0xFF4DD9C4, 0xFFE6A24D, 0xFF6E8CFF, 0xFFD96E9A, 0xFF8ED96E, 0xFFB388FF
    };

    private final ArrayList<Profile> profiles = new ArrayList<Profile>();
    private final ArrayList<TextView> cardTitles = new ArrayList<TextView>();
    private final ArrayList<View> cardAvatars = new ArrayList<View>();
    private int selected = 0;

    private LinearLayout profilesContainer;
    private LinearLayout colorRow;
    private EditText nameInput;
    private Switch prefAssist;
    private Switch prefTips;
    private TextView clock;

    private final Handler clockHandler = new Handler();
    private final SimpleDateFormat clockFmt = new SimpleDateFormat("HH:mm", Locale.US);
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            clock.setText(clockFmt.format(new Date()));
            clockHandler.postDelayed(this, 10000);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.profile_activity_profile);

        profilesContainer = (LinearLayout) findViewById(R.id.profile_profilesContainer);
        colorRow = (LinearLayout) findViewById(R.id.profile_colorRow);
        nameInput = (EditText) findViewById(R.id.profile_nameInput);
        prefAssist = (Switch) findViewById(R.id.profile_prefAssist);
        prefTips = (Switch) findViewById(R.id.profile_prefTips);
        clock = (TextView) findViewById(R.id.profile_clock);

        load();
        if (selected >= profiles.size()) selected = 0;

        buildColorSwatches();
        renderCards();
        bindEditPanel();
        bindStockButton();

        findViewById(R.id.profile_add).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { addProfile(); }
        });

        logStockProfileProvider();
    }

    @Override protected void onResume() {
        super.onResume();
        tick.run();
    }

    @Override protected void onPause() {
        super.onPause();
        clockHandler.removeCallbacks(tick);
    }

    // ---- edit panel ----

    private void bindEditPanel() {
        nameInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int st, int c, int a) {}
            @Override public void onTextChanged(CharSequence s, int st, int b, int c) {}
            @Override public void afterTextChanged(Editable s) {
                Profile p = profiles.get(selected);
                p.name = s.toString();
                cardTitles.get(selected).setText(p.name);
                save();
            }
        });

        prefAssist.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(CompoundButton v, boolean on) {
                profiles.get(selected).assist = on;
                save();
            }
        });
        prefTips.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(CompoundButton v, boolean on) {
                profiles.get(selected).tips = on;
                save();
            }
        });

        loadEditPanel();
    }

    private void loadEditPanel() {
        Profile p = profiles.get(selected);
        nameInput.setText(p.name);
        nameInput.setSelection(nameInput.getText().length());
        prefAssist.setChecked(p.assist);
        prefTips.setChecked(p.tips);
        refreshColorSwatches();
    }

    // ---- profile cards ----

    private void renderCards() {
        profilesContainer.removeAllViews();
        cardTitles.clear();
        cardAvatars.clear();

        for (int i = 0; i < profiles.size(); i++) {
            final int index = i;
            Profile p = profiles.get(i);

            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.HORIZONTAL);
            card.setGravity(Gravity.CENTER_VERTICAL);
            card.setPadding(dp(18), dp(16), dp(18), dp(16));
            card.setBackgroundResource(
                    i == selected ? R.drawable.profile_card_bg_selected : R.drawable.profile_card_bg);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (i > 0) lp.topMargin = dp(14);
            card.setLayoutParams(lp);

            View avatar = new View(this);
            avatar.setBackground(circle(p.color));
            LinearLayout.LayoutParams av = new LinearLayout.LayoutParams(dp(44), dp(44));
            av.rightMargin = dp(16);
            avatar.setLayoutParams(av);
            cardAvatars.add(avatar);

            LinearLayout texts = new LinearLayout(this);
            texts.setOrientation(LinearLayout.VERTICAL);

            TextView name = new TextView(this);
            name.setText(p.name);
            name.setTextColor(getResources().getColor(R.color.text));
            name.setTextSize(19);
            cardTitles.add(name);

            TextView role = new TextView(this);
            role.setText(p.role);
            role.setTextColor(getResources().getColor(
                    i == selected ? R.color.accent : R.color.text_secondary));
            role.setTextSize(13);

            texts.addView(name);
            texts.addView(role);

            card.addView(avatar);
            card.addView(texts);

            card.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    if (selected == index) return;
                    selected = index;
                    save();
                    renderCards();
                    loadEditPanel();
                }
            });
            card.setOnLongClickListener(new View.OnLongClickListener() {
                @Override public boolean onLongClick(View v) { deleteProfile(index); return true; }
            });

            profilesContainer.addView(card);
        }
    }

    // ---- avatar color swatches ----

    private void buildColorSwatches() {
        colorRow.removeAllViews();
        for (int i = 0; i < AVATAR_COLORS.length; i++) {
            final int color = AVATAR_COLORS[i];
            View swatch = new View(this);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(40), dp(40));
            lp.rightMargin = dp(14);
            swatch.setLayoutParams(lp);
            swatch.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    Profile p = profiles.get(selected);
                    p.color = color;
                    cardAvatars.get(selected).setBackground(circle(p.color));
                    refreshColorSwatches();
                    save();
                }
            });
            colorRow.addView(swatch);
        }
        refreshColorSwatches();
    }

    private void refreshColorSwatches() {
        int current = profiles.get(selected).color;
        for (int i = 0; i < colorRow.getChildCount(); i++) {
            View swatch = colorRow.getChildAt(i);
            boolean on = AVATAR_COLORS[i] == current;
            GradientDrawable d = new GradientDrawable();
            d.setShape(GradientDrawable.OVAL);
            d.setColor(AVATAR_COLORS[i]);
            if (on) d.setStroke(dp(3), getResources().getColor(R.color.text));
            swatch.setBackground(d);
        }
    }

    private GradientDrawable circle(int color) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(color);
        return d;
    }

    // ---- add / delete profile ----

    private void addProfile() {
        Profile p = new Profile();
        p.name = getString(R.string.profile_new_name);
        p.role = getString(R.string.profile_role_guest);
        p.color = AVATAR_COLORS[profiles.size() % AVATAR_COLORS.length];
        p.tips = true;
        profiles.add(p);
        selected = profiles.size() - 1;
        save();
        renderCards();
        loadEditPanel();
    }

    private void deleteProfile(int index) {
        if (profiles.size() <= 1) {
            Toast.makeText(this, R.string.profile_delete_last, Toast.LENGTH_SHORT).show();
            return;
        }
        profiles.remove(index);
        if (selected >= profiles.size()) selected = profiles.size() - 1;
        else if (selected > index) selected--;
        save();
        renderCards();
        loadEditPanel();
    }

    // ---- stock profile fallback ----

    private void bindStockButton() {
        Button openStock = (Button) findViewById(R.id.profile_openStock);
        openStock.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                try {
                    Intent i = getPackageManager().getLaunchIntentForPackage(STOCK_PKG);
                    if (i != null) {
                        startActivity(i);
                    } else {
                        Toast.makeText(ProfileActivity.this,
                                R.string.profile_stock_unavailable, Toast.LENGTH_SHORT).show();
                    }
                } catch (Exception e) {
                    Log.w(TAG, "openStock failed", e);
                    Toast.makeText(ProfileActivity.this,
                            R.string.profile_stock_unavailable, Toast.LENGTH_SHORT).show();
                }
            }
        });
    }

    /**
     * Discovery aid only: log the stock user-profile package's exposed providers so a schema
     * can be decided on device. Do not assume a schema.
     * // TODO: confirm on device — read the stock provider's columns once the authority is known.
     */
    private void logStockProfileProvider() {
        try {
            PackageInfo pi = getPackageManager().getPackageInfo(
                    STOCK_PKG, PackageManager.GET_PROVIDERS);
            if (pi.providers == null) {
                Log.i(TAG, "stock pkg " + STOCK_PKG + " exposes no providers");
                return;
            }
            for (ProviderInfo p : pi.providers) {
                Log.i(TAG, "stock provider authority=" + p.authority
                        + " exported=" + p.exported);
            }
        } catch (Exception e) {
            Log.i(TAG, "stock pkg " + STOCK_PKG + " not found: " + e.getMessage());
        }
    }

    // ---- SharedPreferences persistence ----

    private void load() {
        SharedPreferences sp = getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        int count = sp.getInt("count", 0);
        if (count == 0) {
            seedDefaults();
            save();
            return;
        }
        profiles.clear();
        for (int i = 0; i < count; i++) {
            Profile p = new Profile();
            p.name = sp.getString("name_" + i, "Profile " + (i + 1));
            p.role = sp.getString("role_" + i, "");
            p.color = sp.getInt("color_" + i, AVATAR_COLORS[0]);
            p.assist = sp.getBoolean("assist_" + i, false);
            p.tips = sp.getBoolean("tips_" + i, true);
            profiles.add(p);
        }
        selected = sp.getInt("selected", 0);
    }

    private void save() {
        SharedPreferences.Editor e = getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit();
        e.clear();
        e.putInt("count", profiles.size());
        e.putInt("selected", selected);
        for (int i = 0; i < profiles.size(); i++) {
            Profile p = profiles.get(i);
            e.putString("name_" + i, p.name);
            e.putString("role_" + i, p.role);
            e.putInt("color_" + i, p.color);
            e.putBoolean("assist_" + i, p.assist);
            e.putBoolean("tips_" + i, p.tips);
        }
        e.apply();
    }

    private void seedDefaults() {
        profiles.clear();
        Profile driver = new Profile();
        driver.name = getString(R.string.profile_role_driver);
        driver.role = getString(R.string.profile_role_driver);
        driver.color = AVATAR_COLORS[0];
        driver.assist = true;
        driver.tips = true;
        profiles.add(driver);

        Profile guest = new Profile();
        guest.name = getString(R.string.profile_role_guest);
        guest.role = getString(R.string.profile_role_guest);
        guest.color = AVATAR_COLORS[2];
        guest.assist = false;
        guest.tips = true;
        profiles.add(guest);

        selected = 0;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    /** Local profile record. */
    private static final class Profile {
        String name = "";
        String role = "";
        int color = Color.GRAY;
        boolean assist;
        boolean tips;
    }
}
