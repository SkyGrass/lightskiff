package com.skygrass.lightskiff;

import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;

import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AppCompatActivity;

import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.webkit.WebView;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.skygrass.lightskiff.core.cons.Cons;
import com.skygrass.lightskiff.core.inter.NavigationBarController;
import com.skygrass.lightskiff.core.router.PageRouter;
import com.skygrass.lightskiff.core.service.AppServices;

public class MainActivity extends AppCompatActivity implements NavigationBarController {

    // 静态 Application Context 引用（供 Worker 等组件使用）
    private static android.content.Context appContext;

    private LinearLayout titleBar;
    private TextView titleText;
    private ImageButton btnBack;
    private ImageButton btnClose;
    private View placeholderLeft, placeholderRight;
    private FrameLayout webviewContainer;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
        setContentView(R.layout.activity_main);

        // 初始化静态 Application Context
        appContext = getApplicationContext();

        titleBar = findViewById(R.id.title_bar);
        titleText = findViewById(R.id.title_text);
        btnBack = findViewById(R.id.btn_back);
        btnClose = findViewById(R.id.btn_close);
        placeholderLeft = findViewById(R.id.placeholder_left);
        placeholderRight = findViewById(R.id.placeholder_right);
        // 根布局
        webviewContainer = findViewById(R.id.webview_container);

        setupTitleBarHeight();
        // 设置点击事件
        btnBack.setOnClickListener(v -> PageRouter.getInstance().navigateBack());
        btnClose.setOnClickListener(v -> {
            finish();
        });

        // 1. 先初始化 PageRouter（此时 webviewContainer 已创建）
        PageRouter.init(this, webviewContainer);
        // 2. 再初始化全局服务（内部会使用 PageRouter.getInstance()）
        AppServices.init(this, webviewContainer);

        // 3. 注入 Native Bridge（通过 AppServices 获取 LogicEngine）
        AppServices.getInstance().getLogicEngine().injectNativeBridge();

        PageRouter.getInstance().setNavigationBarController(this);
        // 4. 打开首页（路径格式：目录名/文件名，不含扩展名）
        PageRouter.getInstance().navigateTo("pages/feature-list/feature-list", "{}");

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                Log.d("MainActivity", "OnBackPressedDispatcher triggered");
                if (!PageRouter.getInstance().onBackPressed()) {
                    finish();
                }
            }
        });
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        Log.d(Cons.TAG, "onSaveInstanceState");
    }

    @Override
    protected void onRestoreInstanceState(Bundle savedInstanceState) {
        super.onRestoreInstanceState(savedInstanceState);
        Log.d(Cons.TAG, "onRestoreInstanceState");
    }

    private void setupTitleBarHeight() {
        // 1. 获取状态栏高度（不变）
        int statusBarHeight = 0;
        int resourceId = getResources().getIdentifier("status_bar_height", "dimen", "android");
        if (resourceId > 0) {
            statusBarHeight = getResources().getDimensionPixelSize(resourceId);
        }

        // 2. 内容区域高度固定为 48-56dp（根据你的偏好选择）
        float density = getResources().getDisplayMetrics().density;
        int contentHeight = (int) (48 * density); // 52dp 是折中值

        // 3. 总高度
        int totalHeight = statusBarHeight + contentHeight;

        // 4. 设置标题栏总高度
        ViewGroup.LayoutParams params = titleBar.getLayoutParams();
        params.height = totalHeight;
        titleBar.setLayoutParams(params);

        // 5. 设置内边距，让内容下移状态栏高度
        titleBar.setPadding(0, statusBarHeight, 0, 0);

        Log.d("TitleBar", "statusBar=" + statusBarHeight + ", content=" + contentHeight +
                ", total=" + totalHeight + ", density=" + density);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        // ✅ 关键修复：传递 this 以便 PageRouter 检查是否是当前 Activity
        // 防止旧的 Activity 销毁新 Activity 的 WebView
        PageRouter.resetInstance(this);
        AppServices.resetInstance();
    }

    /**
     * 获取 Application Context
     * 供 Worker 等组件加载 assets 文件使用
     */
    public static android.content.Context getAppContext() {
        return appContext;
    }

    @Override
    public void setTitle(String title) {
        runOnUiThread(() -> {
            if (titleText != null) {
                titleText.setText(title != null ? title : "");
            }
        });
    }

    @Override
    public void setBackgroundColor(int color) {
        runOnUiThread(() -> {
            if (titleBar != null) {
                titleBar.setBackgroundColor(color);
                getWindow().setStatusBarColor(color);
            }
        });
    }


    @Override
    public void setShowBackButton(boolean show) {
        runOnUiThread(() -> {
            if (btnBack != null) {
                btnBack.setVisibility(show ? View.VISIBLE : View.GONE);
            }
            if (placeholderLeft != null) {
                // 返回按钮隐藏时显示占位
                placeholderLeft.setVisibility(show ? View.GONE : View.VISIBLE);
            }
        });
    }

    @Override
    public void setShowExitButton(boolean show) {
        runOnUiThread(() -> {
            if (btnClose != null) {
                btnClose.setVisibility(show ? View.VISIBLE : View.GONE);
            }
            if (placeholderRight != null) {
                // 关闭按钮隐藏时显示占位
                placeholderRight.setVisibility(show ? View.GONE : View.VISIBLE);
            }
        });
    }

    @Override
    public void show() {
        runOnUiThread(() -> {
            if (titleBar != null) {
                titleBar.setVisibility(View.VISIBLE);
            }
        });
    }

    @Override
    public void hide() {
        runOnUiThread(() -> {
            if (titleBar != null) {
                titleBar.setVisibility(View.GONE);
            }
        });
    }
}