package com.clockmods.pro.timer;

import android.content.Context;
import android.content.res.Configuration;
import android.content.res.ColorStateList;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.appcompat.widget.AppCompatTextView;
import androidx.core.widget.TextViewCompat;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.clockmods.R;
import com.clockmods.ui.ClockTimeText;

import java.util.function.BiConsumer;

/** Right-aligned HH:MM:SS entry. The six entered digits stay visible until Start normalizes them. */
public final class CountdownKeypad extends LinearLayout {
    private final TextView display;
    private final EditText label;
    private final LinearLayout keypad;
    private final boolean landscape;
    private final BiConsumer<String, String> changed;
    private String digits;

    public CountdownKeypad(Context context, String digits, String name, int keyColor, int ink,
                           BiConsumer<String, String> changed) {
        super(context);
        this.digits = digits;
        this.changed = changed;
        landscape = getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE;
        setOrientation(landscape ? HORIZONTAL : VERTICAL);
        setGravity(Gravity.CENTER_VERTICAL);
        setFocusableInTouchMode(true);
        LinearLayout fields = new LinearLayout(context);
        fields.setOrientation(VERTICAL);
        LayoutParams fieldParams = landscape ? new LayoutParams(0, -2, 1) : new LayoutParams(-1, -2);
        if (landscape) fieldParams.setMarginEnd(dp(20));
        addView(fields, fieldParams);
        if (landscape) {
            TextView title = new TextView(context);
            title.setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_HeadlineSmall);
            title.setTextColor(ink);
            title.setText(R.string.countdown_new);
            title.setAccessibilityHeading(true);
            LayoutParams titleParams = new LayoutParams(-1, -2);
            titleParams.bottomMargin = dp(16);
            fields.addView(title, titleParams);
        }
        display = new AppCompatTextView(context);
        display.setTextColor(ink);
        display.setGravity(Gravity.CENTER);
        display.setSingleLine();
        TextViewCompat.setAutoSizeTextTypeUniformWithConfiguration(display, 16, 36, 1,
                android.util.TypedValue.COMPLEX_UNIT_SP);
        display.setAccessibilityLiveRegion(ACCESSIBILITY_LIVE_REGION_POLITE);
        fields.addView(display, new LayoutParams(-1, dp(60)));

        TextInputLayout nameField = new TextInputLayout(context, null,
                com.google.android.material.R.attr.textInputOutlinedStyle);
        nameField.setHint(R.string.countdown_label);
        label = new TextInputEditText(nameField.getContext());
        label.setSingleLine();
        label.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        label.setText(name);
        label.setTextColor(ink);
        nameField.addView(label, new LayoutParams(-1, -2));
        LayoutParams nameParams = new LayoutParams(-1, -2);
        nameParams.topMargin = dp(12);
        fields.addView(nameField, nameParams);
        keypad = new LinearLayout(context);
        keypad.setOrientation(VERTICAL);
        LayoutParams keypadParams = new LayoutParams(landscape ? -2 : -1, -2);
        if (!landscape) keypadParams.topMargin = dp(16);
        addView(keypad, keypadParams);
        showDigits();
        for (String[] keys : new String[][] {{"1","2","3"},{"4","5","6"},{"7","8","9"},{"00","0","⌫"}}) {
            LinearLayout row = new LinearLayout(context);
            row.setGravity(Gravity.CENTER);
            LayoutParams rowParams = new LayoutParams(-1, -2);
            if (keypad.getChildCount() > 0) rowParams.topMargin = keyRowGap();
            keypad.addView(row, rowParams);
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
        label.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            public void onTextChanged(CharSequence s, int start, int before, int count) { changed.accept(CountdownKeypad.this.digits, s.toString()); }
            public void afterTextChanged(Editable s) {}
        });
    }

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        int available = MeasureSpec.getSize(widthSpec) - getPaddingLeft() - getPaddingRight();
        int limit = landscape ? available / 2 : available;
        int heightLimit = landscape
                ? Math.max(dp(48), (dp(getResources().getConfiguration().screenHeightDp - 132) - 3 * keyRowGap()) / 4)
                : dp(60);
        int size = Math.max(1, Math.min(Math.min(dp(60), heightLimit), (limit - 2 * dp(8)) / 3));
        keypad.getLayoutParams().width = landscape ? 3 * size + 2 * dp(8) : -1;
        for (int i = 0; i < keypad.getChildCount(); i++) {
            LinearLayout row = (LinearLayout) keypad.getChildAt(i);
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
        showDigits();
        changed.accept(next, label.getText().toString());
    }

    private void showDigits() {
        String six = "000000".substring(digits.length()) + digits;
        display.setText(ClockTimeText.align(six.substring(0, 2) + ":" + six.substring(2, 4) + ":" + six.substring(4)));
    }
}
