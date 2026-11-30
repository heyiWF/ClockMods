package com.clockmods.pro;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.os.Handler;
import android.os.Looper;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.AbsoluteSizeSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.animation.LayoutTransition;
import androidx.fragment.app.Fragment;
import com.clockmods.R;
import com.clockmods.pro.timer.CountdownTimers;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.chip.Chip;
import com.google.android.material.progressindicator.CircularProgressIndicator;

import java.util.LinkedHashMap;
import java.util.Map;

/** A stable row and digit animator for each countdown, including while another timer changes. */
final class CountdownPage extends LinearLayout {
    private static final int[] PRESET_MINUTES = {5, 10, 15, 20, 30, 60};
    private static final int TICK_MS = 250;
    private final Fragment host;
    private final CountdownTimers store;
    private final LinearLayout list;
    private final ScrollView scroll;
    private final View topSpace;
    private final FrameLayout headerArea;
    private final LinearLayout header;
    private final LinearLayout expanded;
    private final int presetColumns;
    private final MaterialButton[] presetButtons = new MaterialButton[PRESET_MINUTES.length];
    private final MaterialButton customDuration;
    private int presetDiameter, presetGap;
    private boolean empty;
    private final Map<String, Row> rows = new LinkedHashMap<>();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable reload = this::reload;
    private final SharedPreferences.OnSharedPreferenceChangeListener listener = (p, key) -> {
        if (key == null || key.startsWith("countdown")) {
            handler.removeCallbacks(reload);
            handler.post(reload);
        }
    };
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            long now = System.currentTimeMillis();
            boolean running = false;
            for (Row row : rows.values()) {
                row.renderTime(now);
                running |= row.timer.running;
            }
            if (running) handler.postDelayed(this, TICK_MS);
        }
    };

    CountdownPage(Fragment host) {
        super(host.requireContext());
        this.host = host;
        store = new CountdownTimers(getContext());
        presetColumns = getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE ? 3 : 2;
        setOrientation(VERTICAL);
        setPadding(dp(16), dp(8), dp(16), 0);
        topSpace = new View(getContext());
        addView(topSpace, new LayoutParams(1, 0));
        headerArea = new FrameLayout(getContext());
        addView(headerArea, new LayoutParams(-1, -2));
        header = new LinearLayout(getContext());
        header.setGravity(Gravity.CENTER_VERTICAL);
        headerArea.addView(header, new FrameLayout.LayoutParams(-1, -2));
        HorizontalScrollView presets = new HorizontalScrollView(getContext());
        presets.setHorizontalScrollBarEnabled(false);
        header.addView(presets, new LayoutParams(0, -2, 1));
        MaterialButton custom = new MaterialButton(getContext());
        custom.setText(R.string.timer_custom);
        custom.setIconResource(R.drawable.ultimate_ic_add);
        custom.setOnClickListener(v -> edit(null));
        header.addView(custom);
        LinearLayout choices = new LinearLayout(getContext());
        presets.addView(choices);
        for (int minutes : PRESET_MINUTES) {
            Chip chip = new Chip(getContext());
            chip.setText(getResources().getString(R.string.timer_minutes, minutes));
            chip.setOnClickListener(v -> store.startNew(minutes * 60_000L, ""));
            LayoutParams params = new LayoutParams(-2, -2);
            params.setMarginEnd(dp(8));
            choices.addView(chip, params);
        }
        expanded = new LinearLayout(getContext());
        expanded.setOrientation(VERTICAL);
        expanded.setGravity(Gravity.CENTER);
        headerArea.addView(expanded, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        for (int i = 0; i < PRESET_MINUTES.length; i += presetColumns) {
            LinearLayout pair = new LinearLayout(getContext());
            LayoutParams row = new LayoutParams(-2, -2);
            expanded.addView(pair, row);
            for (int j = i; j < i + presetColumns; j++) {
                int minutes = PRESET_MINUTES[j];
                MaterialButton preset = new MaterialButton(getContext(), null,
                        com.google.android.material.R.attr.materialButtonTonalStyle);
                preset.setContentDescription(getResources().getString(R.string.timer_minutes, minutes));
                preset.setAllCaps(false);
                preset.setIncludeFontPadding(false);
                preset.setGravity(Gravity.CENTER);
                preset.setStrokeWidth(0);
                prepareGridButton(preset);
                preset.setPadding(0, 0, 0, 0);
                preset.setOnClickListener(v -> store.startNew(minutes * 60_000L, ""));
                LayoutParams cell = new LayoutParams(0, 0);
                pair.addView(preset, cell);
                presetButtons[j] = preset;
            }
        }
        customDuration = new MaterialButton(getContext());
        customDuration.setText(R.string.timer_custom);
        customDuration.setIconResource(R.drawable.ultimate_ic_add);
        customDuration.setIconGravity(MaterialButton.ICON_GRAVITY_TEXT_START);
        customDuration.setOnClickListener(v -> edit(null));
        prepareGridButton(customDuration);
        expanded.addView(customDuration, new LayoutParams(0, 0));
        scroll = new ScrollView(getContext());
        list = new LinearLayout(getContext());
        list.setOrientation(VERTICAL);
        LayoutTransition transition = new LayoutTransition();
        transition.setDuration(200);
        transition.setAnimateParentHierarchy(false);
        list.setLayoutTransition(transition);
        list.setPadding(dp(1), dp(4), dp(1), dp(12));
        scroll.addView(list);
        addView(scroll, new LayoutParams(-1, 0, 1));
        setEmpty(store.all().isEmpty(), false);
        ProFontApplier.apply(headerArea);
    }

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        int width = MeasureSpec.getSize(widthSpec);
        int inset = Math.max(dp(16), (width - dp(648)) / 2);
        setPadding(inset, getPaddingTop(), inset, getPaddingBottom());
        int availableHeight = MeasureSpec.getSize(heightSpec) - getPaddingTop() - getPaddingBottom();
        int presetRows = PRESET_MINUTES.length / presetColumns;
        int gap = Math.max(0, Math.min(dp(12), (availableHeight - (presetRows + 1) * dp(48)) / presetRows));
        int diameter = Math.max(dp(48), Math.min(dp(96),
                Math.min((width - 2 * inset - (presetColumns - 1) * gap) / presetColumns,
                        (availableHeight - presetRows * gap) / (presetRows + 1))));
        if (diameter != presetDiameter || gap != presetGap) {
            presetDiameter = diameter;
            presetGap = gap;
            String unit = getResources().getString(R.string.timer_minutes_unit);
            java.text.NumberFormat numbers = java.text.NumberFormat.getIntegerInstance(
                    getResources().getConfiguration().getLocales().get(0));
            int numberSize = Math.min(sp(36), Math.round(diameter * .44f));
            int unitSize = Math.min(sp(14), Math.round(diameter * .21f));
            for (int i = 0; i < presetButtons.length; i++) {
                MaterialButton preset = presetButtons[i];
                String number = numbers.format(PRESET_MINUTES[i]);
                SpannableString label = new SpannableString(number + "\n" + unit);
                label.setSpan(new AbsoluteSizeSpan(numberSize), 0, number.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                label.setSpan(new AbsoluteSizeSpan(unitSize), number.length() + 1, label.length(),
                        Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                preset.setText(label);
                preset.setCornerRadius(diameter / 2);
                LayoutParams cell = (LayoutParams) preset.getLayoutParams();
                cell.width = diameter;
                cell.height = diameter;
                int column = i % presetColumns;
                cell.setMarginEnd(column < presetColumns - 1 ? gap : 0);
                cell.resolveLayoutDirection(getLayoutDirection());
                if (column == 0) {
                    ((LayoutParams) ((View) preset.getParent()).getLayoutParams()).bottomMargin = gap;
                }
            }
            customDuration.setCornerRadius(diameter / 2);
            customDuration.getLayoutParams().width = presetColumns * diameter + (presetColumns - 1) * gap;
            customDuration.getLayoutParams().height = diameter;
        }
        super.onMeasure(widthSpec, heightSpec);
    }

    private static void prepareGridButton(MaterialButton button) {
        button.setInsetTop(0);
        button.setInsetBottom(0);
        button.setMinimumWidth(0);
        button.setMinWidth(0);
    }

    private int sp(int value) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, value,
                getResources().getDisplayMetrics()));
    }

    private void setEmpty(boolean value, boolean animate) {
        if (animate && isLaidOut() && android.animation.ValueAnimator.areAnimatorsEnabled()) {
            android.transition.TransitionSet motion = new android.transition.TransitionSet();
            motion.addTransition(new android.transition.ChangeBounds().addTarget(headerArea).addTarget(scroll));
            motion.addTransition(new android.transition.Fade().addTarget(header).addTarget(expanded));
            motion.setDuration(300);
            android.transition.TransitionManager.beginDelayedTransition(this, motion);
        }
        empty = value;
        topSpace.setLayoutParams(new LayoutParams(1, 0, value ? 1f : 0f));
        header.setVisibility(value ? GONE : VISIBLE);
        expanded.setVisibility(value ? VISIBLE : GONE);
    }

    private void edit(String id) {
        if (host.getChildFragmentManager().findFragmentByTag("countdown_editor") == null)
            CountdownDialog.open(host, id);
    }

    void resume() {
        store.preferences.registerOnSharedPreferenceChangeListener(listener);
        reload();
    }

    void pause() {
        store.preferences.unregisterOnSharedPreferenceChangeListener(listener);
        handler.removeCallbacksAndMessages(null);
    }

    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }

    private void reload() {
        Map<String, Row> next = new LinkedHashMap<>();
        int index = 0;
        java.util.List<CountdownTimers.Timer> timers = store.all();
        if (timers.isEmpty() != empty) setEmpty(timers.isEmpty(), true);
        for (CountdownTimers.Timer timer : timers) {
            Row row = rows.get(timer.id);
            if (row == null) {
                row = new Row(timer);
                LayoutParams params = new LayoutParams(-1, -2);
                params.bottomMargin = dp(10);
                list.addView(row.card, index, params);
                if (index == 0 && !rows.isEmpty()) scroll.scrollTo(0, 0);
            }
            row.bind(timer);
            next.put(timer.id, row);
            index++;
        }
        for (Row row : rows.values()) if (!next.containsKey(row.timer.id)) {
            row.digits.dispose();
            list.removeView(row.card);
        }
        rows.clear();
        rows.putAll(next);
        handler.removeCallbacks(tick);
        tick.run();
    }

    private final class Row {
        final MaterialCardView card = new MaterialCardView(getContext());
        final TextView name = new TextView(getContext());
        final CircularProgressIndicator ring = new CircularProgressIndicator(getContext());
        final MaterialButton toggle = new MaterialButton(getContext());
        final MaterialButton minute = new MaterialButton(getContext(), null,
                com.google.android.material.R.attr.materialButtonTonalStyle);
        final RollingTimeText digits;
        CountdownTimers.Timer timer;
        boolean bound;
        private boolean ringReady;
        private long lastSecond = -1;
        private long lastDuration = -1;
        private boolean lastRunning;

        Row(CountdownTimers.Timer timer) {
            this.timer = timer;
            Context context = getContext();
            LinearLayout body = new LinearLayout(context);
            body.setPadding(dp(14), dp(8), dp(14), dp(12));
            body.setOrientation(VERTICAL);
            card.addView(body);
            LinearLayout heading = new LinearLayout(context);
            heading.setGravity(Gravity.CENTER_VERTICAL);
            body.addView(heading);
            name.setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_TitleMedium);
            name.setMaxLines(2);
            name.setEllipsize(android.text.TextUtils.TruncateAt.END);
            name.setGravity(Gravity.CENTER_VERTICAL);
            name.setMinimumHeight(dp(48));
            name.setOnClickListener(v -> edit(timer.id));
            android.util.TypedValue selectable = new android.util.TypedValue();
            context.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, selectable, true);
            name.setBackgroundResource(selectable.resourceId);
            heading.addView(name, new LayoutParams(0, -2, 1));
            heading.addView(iconButton(R.drawable.widget_config_close, R.string.countdown_delete,
                    () -> store.remove(timer.id)), new LayoutParams(dp(48), dp(48)));
            androidx.appcompat.widget.AppCompatTextView time = new androidx.appcompat.widget.AppCompatTextView(context);
            time.setSingleLine();
            time.setGravity(Gravity.CENTER);
            androidx.core.widget.TextViewCompat.setAutoSizeTextTypeUniformWithConfiguration(time, 15, 52, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
            body.addView(time, new LayoutParams(-1, dp(60)));
            digits = new RollingTimeText(time);

            LinearLayout actions = new LinearLayout(context);
            actions.setGravity(Gravity.CENTER);
            body.addView(actions, new LayoutParams(-1, -2));
            actions.addView(iconButton(R.drawable.tool_ic_reset, R.string.timer_reset,
                    () -> store.reset(timer.id)), new LayoutParams(dp(48), dp(48)));
            FrameLayout dial = new FrameLayout(context);
            LayoutParams dialParams = new LayoutParams(dp(76), dp(76));
            dialParams.setMarginStart(dp(12));
            actions.addView(dial, dialParams);
            ring.setIndeterminate(false);
            ring.setIndicatorSize(dp(72));
            ring.setIndicatorInset(0);
            ring.setTrackThickness(dp(4));
            ring.setMax(1000);
            dial.addView(ring, new FrameLayout.LayoutParams(dp(72), dp(72), Gravity.CENTER));
            toggle.setInsetTop(0);
            toggle.setInsetBottom(0);
            toggle.setPadding(0, 0, 0, 0);
            toggle.setIconGravity(MaterialButton.ICON_GRAVITY_TEXT_START);
            toggle.setIconPadding(0);
            ToolButtonMotion.install(toggle);
            toggle.setOnClickListener(v -> store.toggle(timer.id));
            dial.addView(toggle, new FrameLayout.LayoutParams(dp(56), dp(56), Gravity.CENTER));

            minute.setText(R.string.countdown_minute);
            minute.setSingleLine();
            minute.setPadding(dp(10), 0, dp(10), 0);
            minute.setOnClickListener(v -> store.addMinute(timer.id));
            LayoutParams minuteParams = new LayoutParams(-2, -2);
            minuteParams.setMarginStart(dp(12));
            actions.addView(minute, minuteParams);
            ProFontApplier.apply(body);
        }

        void bind(CountdownTimers.Timer current) {
            boolean changed = bound && timer.running != current.running;
            timer = current;
            name.setText(timer.name(getContext()));
            toggle.setContentDescription(getResources().getString(timer.running ? R.string.timer_pause : R.string.timer_start));
            ToolButtonMotion.running(toggle, timer.running);
            toggle.setIconResource(timer.running ? R.drawable.tool_ic_pause : R.drawable.tool_ic_play);
            minute.setEnabled(timer.running);
            minute.setImportantForAccessibility(timer.running ? IMPORTANT_FOR_ACCESSIBILITY_YES : IMPORTANT_FOR_ACCESSIBILITY_NO);
            if (changed) {
                android.transition.TransitionSet motion = new android.transition.TransitionSet();
                motion.addTransition(new android.transition.ChangeBounds());
                motion.addTransition(new android.transition.Fade().addTarget(minute));
                motion.setDuration(180);
                android.transition.TransitionManager.beginDelayedTransition((android.view.ViewGroup) minute.getParent(), motion);
                minute.setVisibility(timer.running ? VISIBLE : GONE);
                toggle.setScaleX(0.9f);
                toggle.setScaleY(0.9f);
                toggle.animate().scaleX(1).scaleY(1).setDuration(180).start();
            } else if (!bound) {
                minute.setVisibility(timer.running ? VISIBLE : GONE);
            }
            bound = true;
        }

        void renderTime(long now) {
            long remaining = timer.remainingAt(now);
            if (timer.running && remaining == 0) store.complete(timer.id);
            digits.set(CountdownTimers.time(remaining), true);
            renderRing(remaining);
        }

        /**
         * Takes one sample per displayed second and lets the determinate spring ease to it
         * instead of stepping. Pausing samples the exact remainder for the same eased settle.
         */
        void renderRing(long remaining) {
            long seconds = (remaining + 999) / 1000;
            boolean first = !ringReady;
            boolean restart = first || !lastRunning
                    || seconds != lastSecond || timer.duration != lastDuration;
            ringReady = true;
            lastRunning = timer.running;
            lastSecond = seconds;
            lastDuration = timer.duration;
            if (!restart) return;
            int progress = (int) Math.min(1000, 1000d * remaining / Math.max(1, timer.duration));
            // The arc starts at the real remainder rather than sweeping up from empty.
            if (first) ring.setProgressCompat(progress, false);
            else if (ring.getProgress() != progress) ring.setProgressCompat(progress, true);
        }

        private MaterialButton iconButton(int icon, int label, Runnable action) {
            MaterialButton button = new MaterialButton(getContext(), null, com.google.android.material.R.attr.materialIconButtonStyle);
            button.setIconResource(icon);
            button.setIconPadding(0);
            button.setPadding(0, 0, 0, 0);
            button.setIconGravity(MaterialButton.ICON_GRAVITY_TEXT_START);
            button.setContentDescription(getResources().getString(label));
            button.setOnClickListener(v -> action.run());
            return button;
        }
    }
}
