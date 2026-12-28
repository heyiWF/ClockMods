package com.clockmods.ui;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.LinearLayout;

import com.clockmods.R;

final class WeatherAttribution {
    private WeatherAttribution() {}

    static void appendTo(LinearLayout parent) {
        View footer = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.weather_attribution, parent, false);
        footer.setOnClickListener(view -> {
            try {
                view.getContext().startActivity(new Intent(Intent.ACTION_VIEW,
                        Uri.parse("https://www.qweather.com")));
            } catch (ActivityNotFoundException ignored) {
                // Dedicated clock devices may not have a browser.
            }
        });
        // The 48dp link already provides its own bottom inset.
        parent.setPadding(parent.getPaddingLeft(), parent.getPaddingTop(), parent.getPaddingRight(), 0);
        parent.addView(footer);
    }
}
