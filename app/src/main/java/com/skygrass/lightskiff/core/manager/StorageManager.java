package com.skygrass.lightskiff.core.manager;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

public class StorageManager {
    private static final String STORAGE_NAME = "wx_storage";
    private final SharedPreferences sp;

    public StorageManager(Context context) {
        // 使用 ApplicationContext 避免内存泄漏
        this.sp = context.getApplicationContext().getSharedPreferences(STORAGE_NAME, Context.MODE_PRIVATE);
    }

    // 存储数据（支持 String、Number、Boolean 等，实际以 String 存储，由 JS 层序列化）
    public void setItem(String key, String value) {
        sp.edit().putString(key, value).apply();
        Log.d("StorageManager", "setItem: " + key + " = " + value);
    }

    public String getItem(String key) {
        String value = sp.getString(key, null);
        Log.d("StorageManager", "getItem: " + key + " = " + value);
        return value;
    }

    public void removeItem(String key) {
        sp.edit().remove(key).apply();
        Log.d("StorageManager", "removeItem: " + key);
    }

    public void clear() {
        sp.edit().clear().apply();
        Log.d("StorageManager", "clear");
    }
}