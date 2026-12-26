package com.rseeliyur.caelum.util;

import android.os.SystemClock;
import android.view.View;

public abstract class DebouncedClickListener implements View.OnClickListener {
    private final long minimumInterval;
    private long lastClickTime;

    public DebouncedClickListener() {
        this(1000); // Default 1 second
    }

    public DebouncedClickListener(long minimumInterval) {
        this.minimumInterval = minimumInterval;
    }

    public abstract void onDebouncedClick(View v);

    @Override
    public void onClick(View v) {
        if (SystemClock.elapsedRealtime() - lastClickTime < minimumInterval) {
            return;
        }
        lastClickTime = SystemClock.elapsedRealtime();
        onDebouncedClick(v);
    }

    public static void set(View view, View.OnClickListener listener) {
        if (view == null) return;
        view.setOnClickListener(new DebouncedClickListener() {
            @Override
            public void onDebouncedClick(View v) {
                listener.onClick(v);
            }
        });
    }
}
