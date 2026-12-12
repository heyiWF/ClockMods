package com.clockmods.ui;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.res.TypedArray;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.TextView;

// The clock owns its drawing behavior, so this deliberately extends the framework TextView.
@SuppressLint("AppCompatCustomView")
public final class ClockTextView extends TextView {
    private boolean includeFontPadding = true;
    private int stableBaseline = -1;
    private String sizingText;
    private float maximumTextSize;
    private int fittedWidth, fittedHeight;
    private Typeface fittedTypeface;

    public ClockTextView(Context context) { this(context, null); }

    public ClockTextView(Context context, AttributeSet attrs) {
        super(context, attrs);
        TypedArray attributes = context.obtainStyledAttributes(
                attrs, new int[] {android.R.attr.includeFontPadding});
        includeFontPadding = attributes.getBoolean(0, true);
        attributes.recycle();
        getPaint().setTextAlign(Paint.Align.CENTER);
    }

    @Override
    public void setIncludeFontPadding(boolean includePadding) {
        super.setIncludeFontPadding(includePadding);
        includeFontPadding = includePadding;
    }

    /** Fits a fixed time pattern to the available space independently of the displayed digits. */
    public void fitTextToBounds(String sample) {
        sizingText = sample;
        maximumTextSize = getTextSize();
        fittedWidth = 0;
        requestLayout();
    }

    private void fitText(int widthSpec, int heightSpec) {
        if (sizingText == null || MeasureSpec.getMode(widthSpec) == MeasureSpec.UNSPECIFIED) return;
        int width = MeasureSpec.getSize(widthSpec) - getCompoundPaddingLeft() - getCompoundPaddingRight();
        int height = MeasureSpec.getMode(heightSpec) == MeasureSpec.UNSPECIFIED ? Integer.MAX_VALUE
                : MeasureSpec.getSize(heightSpec) - getCompoundPaddingTop() - getCompoundPaddingBottom();
        Typeface typeface = getTypeface();
        if (width <= 0 || height <= 0
                || width == fittedWidth && height == fittedHeight && typeface == fittedTypeface) return;
        fittedWidth = width;
        fittedHeight = height;
        fittedTypeface = typeface;
        Paint measure = new Paint(getPaint());
        measure.setTextSize(maximumTextSize);
        float textWidth = ClockTextLayout.stableTextWidth(sizingText, measure);
        Paint.FontMetrics metrics = measure.getFontMetrics();
        float textHeight = includeFontPadding ? metrics.bottom - metrics.top : metrics.descent - metrics.ascent;
        float scale = Math.min(1f, Math.min(width / textWidth, height / textHeight));
        setTextSize(TypedValue.COMPLEX_UNIT_PX, maximumTextSize * scale);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        stableBaseline = -1;
        fitText(widthMeasureSpec, heightMeasureSpec);
        super.onMeasure(widthMeasureSpec, heightMeasureSpec);
        Paint.FontMetricsInt metrics = getPaint().getFontMetricsInt();
        int fontTop = includeFontPadding ? metrics.top : metrics.ascent;
        int fontBottom = includeFontPadding ? metrics.bottom : metrics.descent;
        int desiredWidth = getMeasuredWidth();
        if (MeasureSpec.getMode(widthMeasureSpec) != MeasureSpec.EXACTLY) {
            desiredWidth = Math.round(ClockTextLayout.stableTextWidth(
                    getText().toString(), getPaint())) + getCompoundPaddingLeft()
                    + getCompoundPaddingRight();
        }
        int desiredHeight = ClockTextLayout.stableTextHeight(metrics.top, metrics.ascent,
                metrics.descent, metrics.bottom, includeFontPadding,
                getCompoundPaddingTop(), getCompoundPaddingBottom(), getSuggestedMinimumHeight());
        int measuredWidth = resolveSizeAndState(desiredWidth, widthMeasureSpec, getMeasuredState());
        int measuredHeight = MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.EXACTLY
                ? getMeasuredHeight()
                : resolveSizeAndState(desiredHeight, heightMeasureSpec,
                        getMeasuredState() << MEASURED_HEIGHT_STATE_SHIFT);
        setMeasuredDimension(measuredWidth, measuredHeight);
        stableBaseline = ClockTextLayout.stableBaseline(getMeasuredHeight(), fontTop, fontBottom,
                getCompoundPaddingTop(), getCompoundPaddingBottom(),
                getGravity() & Gravity.VERTICAL_GRAVITY_MASK);
    }

    @Override
    public int getBaseline() {
        return stableBaseline >= 0 ? stableBaseline : super.getBaseline();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        String text = getText().toString();
        Paint paint = getPaint();
        paint.setColor(getCurrentTextColor());
        float digitWidth = ClockTextLayout.widestDigitWidth(paint);
        float textWidth = ClockTextLayout.stableTextWidth(text, paint, digitWidth);
        int horizontalGravity = Gravity.getAbsoluteGravity(getGravity(), getLayoutDirection())
                & Gravity.HORIZONTAL_GRAVITY_MASK;
        boolean alignRight = horizontalGravity == Gravity.RIGHT;
        float cursor;
        if (alignRight) {
            cursor = getWidth() - getCompoundPaddingRight() - textWidth;
        } else if (horizontalGravity == Gravity.CENTER_HORIZONTAL) {
            cursor = (getWidth() - textWidth) / 2f;
        } else {
            cursor = getCompoundPaddingLeft();
        }
        int saved = -1;
        if (sizingText != null) {
            float available = getWidth() - getCompoundPaddingLeft() - getCompoundPaddingRight();
            if (available > 0 && textWidth > available) {
                saved = canvas.save();
                float anchor = horizontalGravity == Gravity.CENTER_HORIZONTAL ? getWidth() / 2f
                        : alignRight ? getWidth() - getCompoundPaddingRight()
                        : getCompoundPaddingLeft();
                canvas.scale(available / textWidth, 1f, anchor, 0f);
            }
        }
        float baseline = getBaseline();
        for (int index = 0; index < text.length(); index++) {
            String character = text.substring(index, index + 1);
            float characterWidth = ClockTextLayout.stableCharacterWidth(
                    character, paint, digitWidth);
            canvas.drawText(character, cursor + characterWidth / 2f,
                    ClockTextLayout.alignedCharacterBaseline(character, baseline, paint), paint);
            cursor += characterWidth;
        }
        if (saved != -1) canvas.restoreToCount(saved);
    }
}
