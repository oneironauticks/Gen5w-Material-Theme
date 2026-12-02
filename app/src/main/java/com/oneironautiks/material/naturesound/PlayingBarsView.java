package com.oneironautiks.material.naturesound;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.View;

/**
 * A tiny "now playing" indicator: three vertical accent bars whose heights
 * bob up and down out of phase, like an equalizer. Pure framework drawing
 * (no AndroidX, no VectorDrawable) so it is safe on API 19.
 *
 * Animation is self-scheduled via {@link #postInvalidateDelayed} while
 * visible; it stops drawing frames as soon as the view is hidden/detached.
 */
public class PlayingBarsView extends View {

    private static final int BAR_COUNT = 3;
    private static final long FRAME_MS = 70;     // ~14 fps is plenty for this
    private static final long CYCLE_MS = 900;    // one full bob

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private long startMs;

    public PlayingBarsView(Context context) {
        super(context);
        init();
    }

    public PlayingBarsView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public PlayingBarsView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        // Accent color from the palette (#4DD9C4); hardcoded here to keep the
        // view self-contained and avoid a resources lookup during drawing.
        paint.setColor(Color.parseColor("#4DD9C4"));
        paint.setStyle(Paint.Style.FILL);
        startMs = System.currentTimeMillis();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);

        final int w = getWidth();
        final int h = getHeight();
        if (w == 0 || h == 0) return;

        final float gap = w * 0.12f;
        final float barW = (w - gap * (BAR_COUNT - 1)) / BAR_COUNT;
        final float phase = ((System.currentTimeMillis() - startMs) % CYCLE_MS)
                / (float) CYCLE_MS; // 0..1

        for (int i = 0; i < BAR_COUNT; i++) {
            // Each bar is offset by 1/3 of the cycle -> staggered bobbing.
            double t = (phase + i / (float) BAR_COUNT) * 2.0 * Math.PI;
            float frac = 0.35f + 0.65f * (float) ((Math.sin(t) + 1.0) / 2.0); // 0.35..1.0
            float barH = h * frac;
            float left = i * (barW + gap);
            float top = h - barH;
            float r = barW * 0.5f;
            canvas.drawRoundRect(left, top, left + barW, h, r, r, paint);
        }

        if (isShown()) {
            postInvalidateDelayed(FRAME_MS); // keep animating only while visible
        }
    }

    @Override
    protected void onVisibilityChanged(View changedView, int visibility) {
        super.onVisibilityChanged(changedView, visibility);
        if (visibility == VISIBLE) {
            startMs = System.currentTimeMillis();
            invalidate();
        }
    }
}
