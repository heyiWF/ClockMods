package com.clockmods.pro;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.util.TypedValue;

import androidx.appcompat.widget.AppCompatTextView;

import com.clockmods.ui.ClockTimeText;

/** Keep the running digits centered as the first hour slides into view. */
public final class StopwatchDisplay extends AppCompatTextView {
    private final float maximumSize;
    private final ValueAnimator reveal = ValueAnimator.ofFloat(0f, 1f);
    private float progress = 1f;
    private boolean initialized;
    private boolean hasHours;

    public StopwatchDisplay(Context context, AttributeSet attrs) {
        super(context, attrs);
        maximumSize = getTextSize();
        reveal.setDuration(360);
        reveal.addUpdateListener(frame -> {
            progress = (float) frame.getAnimatedValue();
            invalidate();
        });
    }

    void showTime(String time) {
        boolean hours = time.length() > "00:00.00".length();
        if (hours != hasHours) {
            reveal.cancel();
            progress = 1f;
            if (hours && initialized && isShown() && ValueAnimator.areAnimatorsEnabled()) {
                progress = 0f;
                reveal.start();
            }
            hasHours = hours;
        }
        initialized = true;
        setText(time);
    }

    @Override protected void onDetachedFromWindow() {
        reveal.cancel();
        progress = 1f;
        super.onDetachedFromWindow();
    }

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        int width = MeasureSpec.getSize(widthSpec) - getCompoundPaddingLeft() - getCompoundPaddingRight();
        int height = MeasureSpec.getSize(heightSpec) - getCompoundPaddingTop() - getCompoundPaddingBottom();
        if (width > 0 && height > 0) {
            Paint measure = new Paint(getPaint());
            measure.setTextSize(maximumSize);
            float fit = Math.min(width / ClockTimeText.stableWidth("00:00.00", measure),
                    height / measure.getFontSpacing());
            float size = maximumSize * Math.min(1f, fit);
            if (size != getTextSize()) setTextSize(TypedValue.COMPLEX_UNIT_PX, size);
        }
        super.onMeasure(widthSpec, heightSpec);
    }

    @Override protected void onDraw(Canvas canvas) {
        String time = getText().toString();
        if (time.isEmpty()) return;
        int split = Math.max(0, time.length() - "00:00.00".length());
        String prefix = time.substring(0, split);
        String rest = time.substring(split);
        Paint paint = getPaint();
        paint.setColor(getCurrentTextColor());
        float prefixWidth = ClockTimeText.stableWidth(prefix, paint);
        float restWidth = ClockTimeText.stableWidth(rest, paint);
        float width = restWidth + prefixWidth * progress;
        float center = getWidth() / 2f;
        float scale = Math.min(1f, (getWidth() - getCompoundPaddingLeft() - getCompoundPaddingRight()) / width);
        int save = canvas.save();
        canvas.translate(getScrollX(), getScrollY());
        canvas.scale(scale, scale, center, getHeight() / 2f);
        float start = center - width / 2f;
        if (split > 0) {
            int alpha = paint.getAlpha();
            paint.setAlpha(Math.round(alpha * progress));
            // Reveal from the trailing colon without overlapping the live minutes.
            canvas.clipRect(start, 0f, getWidth(), getHeight());
            ClockTimeText.drawStable(canvas, prefix, start - prefixWidth * (1f - progress), getBaseline(), paint);
            paint.setAlpha(alpha);
        }
        ClockTimeText.drawStable(canvas, rest, start + prefixWidth * progress, getBaseline(), paint);
        canvas.restoreToCount(save);
    }
}
