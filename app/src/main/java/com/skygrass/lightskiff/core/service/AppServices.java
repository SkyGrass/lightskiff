package com.skygrass.lightskiff.core.service;

import android.content.Context;
import android.util.Log;
import android.widget.FrameLayout;

import com.skygrass.lightskiff.core.LogicEngine;
import com.skygrass.lightskiff.core.cons.Cons;
import com.skygrass.lightskiff.core.manager.HttpClientManager;
import com.skygrass.lightskiff.core.manager.IndicatorManager;
import com.skygrass.lightskiff.core.manager.StorageManager;
import com.skygrass.lightskiff.core.model.AppConfig;
import com.skygrass.lightskiff.core.router.PageRouter;

import org.json.JSONObject;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;

public class AppServices {
    private static AppServices instance;

    private final Context appContext;
    private final PageRouter pageRouter;
    private LogicEngine logicEngine;
    private final IndicatorManager indicatorManager;
    private final HttpClientManager httpClientManager;
    private final StorageManager storageManager;
    private AppConfig appConfig;

    private AppServices(Context context, FrameLayout rootLayout) {
        this.appContext = context.getApplicationContext();
        this.pageRouter = PageRouter.getInstance(); // 假设 PageRouter 已单例
        this.logicEngine = new LogicEngine(context); // 需传入 Context 读取 assets
        this.indicatorManager = new IndicatorManager(rootLayout);
        this.httpClientManager = new HttpClientManager();
        this.storageManager = new StorageManager(context); // 传入 Context
        this.appConfig = loadAppConfig(context);
    }

    public static void init(Context context, FrameLayout rootLayout) {
        // 强制重置已有实例
        if (instance != null) {
            resetInstance(); // 会销毁 logicEngine 等
        }
        instance = new AppServices(context, rootLayout);
    }

    public static AppServices getInstance() {
        if (instance == null) {
            throw new IllegalStateException("AppServices 未初始化");
        }
        return instance;
    }

    public static void resetInstance() {
        if (instance != null) {
            // 销毁内部资源
            if (instance.logicEngine != null) {
                instance.logicEngine.destroy();
                instance.logicEngine = null;
            }
            // 如果有其他管理器也需销毁
            instance = null;
        }
    }

    public PageRouter getPageRouter() {
        return pageRouter;
    }

    public LogicEngine getLogicEngine() {
        return logicEngine;
    }

    public IndicatorManager getIndicatorManager() {
        return indicatorManager;
    }

    public HttpClientManager getHttpClientManager() {
        return httpClientManager;
    }

    public Context getAppContext() {
        return appContext;
    }

    public StorageManager getStorageManager() {
        return storageManager;
    }

    private AppConfig loadAppConfig(Context context) {
        try {
            InputStream is = context.getAssets().open("app.json");
            byte[] buffer = new byte[is.available()];
            is.read(buffer);
            is.close();
            String jsonStr = new String(buffer, StandardCharsets.UTF_8);
            JSONObject json = new JSONObject(jsonStr);
            return AppConfig.fromJson(json);
        } catch (Exception e) {
            Log.e(Cons.TAG, "加载 app.json 失败", e);
            return new AppConfig(); // 返回默认配置
        }
    }

    public AppConfig getAppConfig() {
        return appConfig;
    }
}
