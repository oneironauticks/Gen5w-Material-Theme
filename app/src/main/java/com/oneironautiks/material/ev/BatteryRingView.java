package com.oneironautiks.material.ev;

import com.oneironautiks.material.R;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

/** Battery state-of-charge ring with the percentage drawn in the centre. */
public class BatteryRingView extends View {

    private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint arc = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint label = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF oval = new RectF();

    /** -1 = unknown (shows "--"); otherwise clamped to 0..100. */
    private int percent = -1;

    public BatteryRingView(Context context, AttributeSet attrs) {
        super(context, attrs);
        float stroke = dp(18);
        track.setStyle(Paint.Style.STROKE);
        track.setStrokeWidth(stroke);
        // getColor(int) is deprecated but is the API 19 call (getColor(int,Theme) is API 23).
        track.setColor(getResources().getColor(R.color.inactive_track));

        arc.setStyle(Paint.Style.STROKE);
        arc.setStrokeWidth(stroke);
        arc.setStrokeCap(Paint.Cap.ROUND);
        arc.setColor(getResources().getColor(R.color.accent));

        label.setColor(getResources().getColor(R.color.text));
        label.setTextAlign(Paint.Align.CENTER);
        label.setTextSize(dp(52));
    }

    public void setPercent(int p) {
        percent = p < 0 ? -1 : Math.min(p, 100);
        invalidate();
    }

    private float dp(float v) {
        return v * getResources().getDisplayMetrics().density;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float pad = dp(14);
        oval.set(pad, pad, getWidth() - pad, getHeight() - pad);
        canvas.drawArc(oval, 0f, 360f, false, track);
        if (percent >= 0) {
            canvas.drawArc(oval, -90f, 360f * percent / 100f, false, arc);
        }
        String s = percent >= 0 ? percent + "%" : "--";
        float cy = getHeight() / 2f - (label.descent() + label.ascent()) / 2f;
        canvas.drawText(s, getWidth() / 2f, cy, label);
    }
}
