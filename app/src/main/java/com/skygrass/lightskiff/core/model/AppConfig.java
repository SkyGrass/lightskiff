package com.skygrass.lightskiff.core.model;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

public class AppConfig {
    private String[] pages;
    private WindowConfig window;

    public static class WindowConfig {
        public String navigationBarTitleText;
        public String navigationBarBackgroundColor;
        public String navigationBarTextStyle;
        public String backgroundColor;

        public static WindowConfig fromJson(JSONObject json) {
            WindowConfig config = new WindowConfig();
            config.navigationBarTitleText = json.optString("navigationBarTitleText", "轻舟");
            config.navigationBarBackgroundColor = json.optString("navigationBarBackgroundColor", "#07C160");
            config.navigationBarTextStyle = json.optString("navigationBarTextStyle", "white");
            config.backgroundColor = json.optString("backgroundColor", "#f5f5f5");
            return config;
        }
    }

    public WindowConfig getWindow() {
        return window;
    }

    public static AppConfig fromJson(JSONObject json) {
        AppConfig config = new AppConfig();
        // 解析 pages 数组
        if (json.has("pages")) {
            JSONArray pagesArray = json.optJSONArray("pages");
            if (pagesArray != null) {
                String[] pages = new String[pagesArray.length()];
                for (int i = 0; i < pagesArray.length(); i++) {
                    pages[i] = pagesArray.optString(i);
                }
                config.pages = pages;
            }
        }
        // 解析 window 对象
        if (json.has("window")) {
            JSONObject windowObj = json.optJSONObject("window");
            if (windowObj != null) {
                config.window = WindowConfig.fromJson(windowObj);
            }
        }
        return config;
    }

    public String[] getPages() {
        return pages;
    }
}