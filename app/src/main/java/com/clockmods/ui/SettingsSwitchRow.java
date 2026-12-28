package com.clockmods.ui;

import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.CompoundButton;
import android.widget.LinearLayout;

/** One native switch keeps the title, summary, thumb and accessible state in the same hit target. */
final class SettingsSwitchRow {
    private SettingsSwitchRow() {}

    static void add(LinearLayout parent, CompoundButton control, int summaryRes, int summaryColor) {
        SpannableStringBuilder label = new SpannableStringBuilder(control.getText()).append('\n');
        int start = label.length();
        label.append(control.getResources().getText(summaryRes));
        label.setSpan(new RelativeSizeSpan(14f / 16f), start, label.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        label.setSpan(new ForegroundColorSpan(summaryColor), start, label.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);

        float density = control.getResources().getDisplayMetrics().density;
        int inset = Math.round(12 * density);
        control.setPadding(control.getPaddingLeft(), inset, control.getPaddingRight(), inset);
        control.setMinimumHeight(Math.round(72 * density));
        control.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        control.setSingleLine(false);
        control.setEllipsize(null);
        control.setTextSize(16);
        control.setLineSpacing(0, 1.12f);
        control.setText(label);
        parent.addView(control, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }
}
