package com.oneironautiks.material;

import android.app.Activity;
import android.content.Intent;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Shared chrome for every internal screen: the unit is full-screen with no system
 * nav bar, so each screen would otherwise have no way back. This wraps the screen's
 * own content under a slim nav strip (Back + Home). Screens just change
 * `extends Activity` to `extends BaseScreenActivity`; no per-layout edits needed.
 */
public class BaseScreenActivity extends Activity {

    private int dp(float v) { return (int) (getResources().getDisplayMetrics().density * v + 0.5f); }

    @Override
    public void setContentView(int layoutResID) {
        setContentView(getLayoutInflater().inflate(layoutResID, null));
    }

    @Override
    public void setContentView(View content) {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xFF0E1416);

        root.addView(buildNavBar(), new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(52)));
        root.addView(content, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        super.setContentView(root);
    }

    private View buildNavBar() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackgroundColor(0xFF141A1C);
        bar.setPadding(dp(8), 0, dp(8), 0);

        bar.addView(navButton("‹  뒤로", new View.OnClickListener() {
            public void onClick(View v) { finish(); }
        }));
        bar.addView(navButton("☰  메뉴", new View.OnClickListener() {
            public void onClick(View v) {
                Intent it = new Intent(BaseScreenActivity.this, HomeActivity.class);
                it.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                startActivity(it);
                finish();
            }
        }));
        return bar;
    }

    private TextView navButton(String label, View.OnClickListener onClick) {
        TextView t = new TextView(this);
        t.setText(label);
        t.setTextColor(0xFFE6EDEF);
        t.setTextSize(18f);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(18), dp(10), dp(18), dp(10));
        t.setClickable(true);
        t.setFocusable(true);
        t.setOnClickListener(onClick);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT);
        lp.rightMargin = dp(4);
        t.setLayoutParams(lp);
        return t;
    }
}
