package com.clockmods.pro.timer;

import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import com.clockmods.R;

import java.util.function.Consumer;

/** Circular keys for right-aligned HH:MM:SS entry. */
public final class CountdownKeypad extends LinearLayout {
    private final Consumer<String> changed;
    private final boolean landscape;
    private String digits;

    public CountdownKeypad(Context context, String digits, int keyColor, int ink, Consumer<String> changed) {
        super(context);
        this.digits = digits;
        this.changed = changed;
        landscape = getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE;
        setOrientation(VERTICAL);
        for (String[] keys : new String[][] {{"1","2","3"},{"4","5","6"},{"7","8","9"},{"00","0","⌫"}}) {
            LinearLayout row = new LinearLayout(context);
            row.setGravity(Gravity.CENTER);
            LayoutParams rowParams = new LayoutParams(-1, -2);
            if (getChildCount() > 0) rowParams.topMargin = keyRowGap();
            addView(row, rowParams);
            for (String key : keys) {
                Button button = new Button(context);
                button.setText(key);
                button.setTextSize(22);
                button.setTextColor(ink);
                button.setPadding(0, 0, 0, 0);
                GradientDrawable shape = new GradientDrawable();
                shape.setShape(GradientDrawable.OVAL);
                shape.setColor(keyColor);
                button.setBackground(new RippleDrawable(ColorStateList.valueOf((ink & 0xffffff) | 0x25000000), shape, null));
                button.setStateListAnimator(null);
                LayoutParams cell = new LayoutParams(dp(60), dp(60));
                if (row.getChildCount() > 0) cell.setMarginStart(dp(8));
                row.addView(button, cell);
                boolean erase = "⌫".equals(key);
                if (erase) {
                    button.setContentDescription(context.getString(R.string.countdown_backspace));
                    button.setOnLongClickListener(v -> { setDigits(""); return true; });
                }
                button.setOnClickListener(v -> {
                    String current = this.digits;
                    if (erase) setDigits(current.substring(0, Math.max(0, current.length() - 1)));
                    else if (current.length() < 6 && !(current.isEmpty() && key.startsWith("0"))) {
                        String next = current + key;
                        setDigits(next.substring(0, Math.min(6, next.length())));
                    }
                });
            }
        }
    }

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        int available = MeasureSpec.getSize(widthSpec) - getPaddingLeft() - getPaddingRight();
        int heightLimit = landscape
                ? Math.max(dp(48), (dp(getResources().getConfiguration().screenHeightDp - 132) - 3 * keyRowGap()) / 4)
                : dp(60);
        int size = Math.max(1, Math.min(Math.min(dp(60), heightLimit), (available - 2 * dp(8)) / 3));
        for (int i = 0; i < getChildCount(); i++) {
            LinearLayout row = (LinearLayout) getChildAt(i);
            for (int k = 0; k < row.getChildCount(); k++) {
                LayoutParams params = (LayoutParams) row.getChildAt(k).getLayoutParams();
                params.width = size;
                params.height = size;
            }
        }
        super.onMeasure(widthSpec, heightSpec);
    }

    private int keyRowGap() {
        return dp(!landscape ? 6 : getResources().getConfiguration().screenHeightDp < 340 ? 2 : 4);
    }

    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }

    private void setDigits(String next) {
        digits = next;
        changed.accept(next);
    }
}
