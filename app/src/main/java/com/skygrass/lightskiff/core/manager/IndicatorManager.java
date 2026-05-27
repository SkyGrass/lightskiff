package com.skygrass.lightskiff.core.manager;

import android.os.Handler;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.skygrass.lightskiff.R;

public class IndicatorManager {
    private final FrameLayout rootLayout;
    private View indicatorView;
    private LinearLayout loadingLayout;
    private LinearLayout toastLayout;
    private TextView loadingText;
    private TextView toastText;
    private ImageView toastIcon;

    private int loadingCount = 0;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private Runnable hideToastRunnable;

    public IndicatorManager(FrameLayout rootLayout) {
        this.rootLayout = rootLayout;
        initView();
    }

    private void initView() {
        indicatorView = LayoutInflater.from(rootLayout.getContext())
                .inflate(R.layout.layout_indicator, rootLayout, false);
        rootLayout.addView(indicatorView);

        loadingLayout = indicatorView.findViewById(R.id.loading_layout);
        toastLayout = indicatorView.findViewById(R.id.toast_layout);
        loadingText = indicatorView.findViewById(R.id.loading_text);
        toastText = indicatorView.findViewById(R.id.toast_text);
        toastIcon = indicatorView.findViewById(R.id.toast_icon);
    }

    public void showLoading(String title) {
        mainHandler.post(() -> {
            if (loadingCount == 0) {
                indicatorView.setVisibility(View.VISIBLE);
                loadingLayout.setVisibility(View.VISIBLE);
                toastLayout.setVisibility(View.GONE);
            }
            loadingCount++;
            if (title != null && !title.isEmpty()) {
                loadingText.setText(title);
                loadingText.setVisibility(View.VISIBLE);
            } else {
                loadingText.setVisibility(View.GONE);
            }
        });
    }

    public void hideLoading() {
        mainHandler.post(() -> {
            loadingCount--;
            if (loadingCount <= 0) {
                loadingCount = 0;
                loadingLayout.setVisibility(View.GONE);
                if (toastLayout.getVisibility() != View.VISIBLE) {
                    indicatorView.setVisibility(View.GONE);
                }
            }
        });
    }

    public void showToast(String title, String icon, int duration) {
        mainHandler.post(() -> {
            if (hideToastRunnable != null) {
                mainHandler.removeCallbacks(hideToastRunnable);
            }
            indicatorView.setVisibility(View.VISIBLE);
            toastLayout.setVisibility(View.VISIBLE);
            loadingLayout.setVisibility(View.GONE);

            toastText.setText(title);
            if ("success".equals(icon)) {
                toastIcon.setImageResource(android.R.drawable.ic_menu_edit); // 替换为你的资源
                toastIcon.setVisibility(View.VISIBLE);
            } else if ("loading".equals(icon)) {
                toastIcon.setImageResource(android.R.drawable.ic_menu_rotate);
                toastIcon.setVisibility(View.VISIBLE);
            } else {
                toastIcon.setVisibility(View.GONE);
            }

            if (duration > 0) {
                hideToastRunnable = () -> hideToast();
                mainHandler.postDelayed(hideToastRunnable, duration);
            }
        });
    }

    public void hideToast() {
        mainHandler.post(() -> {
            if (hideToastRunnable != null) {
                mainHandler.removeCallbacks(hideToastRunnable);
                hideToastRunnable = null;
            }
            toastLayout.setVisibility(View.GONE);
            if (loadingLayout.getVisibility() != View.VISIBLE) {
                indicatorView.setVisibility(View.GONE);
            }
        });
    }
}