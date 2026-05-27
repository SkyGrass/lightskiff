package com.skygrass.lightskiff.core.inter;

// NavigationBarController.java
public interface NavigationBarController {
    void setTitle(String title);
    void setBackgroundColor(int color);
    void setShowBackButton(boolean show);
    void setShowExitButton(boolean show); // 新增
    void show(); // 显示导航栏（可选）
    void hide(); // 隐藏导航栏（可选）
}
