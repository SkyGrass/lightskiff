package com.skygrass.lightskiff.core.manager;

import android.content.Context;
import android.util.Log;

import com.skygrass.lightskiff.core.router.PageRouter;

import java.util.LinkedList;
import java.util.Queue;

public class WebViewPool {
    private static final int MAX_POOL_SIZE = 30; // 可根据需要调整
    private final Context context;
    private final Queue<WebViewManager> pool = new LinkedList<>();

    public WebViewPool(Context context) {
        this.context = context;
        // 只有启用池时才预创建 WebView
        if (PageRouter.ENABLE_POOL) {
            for (int i = 0; i < MAX_POOL_SIZE; i++) {
                pool.offer(createNewWebViewManager());
            }
        }
    }

    private WebViewManager createNewWebViewManager() {
        // 临时 pageId 用 "pooled"，后续会通过 setPageId 更新
        return new WebViewManager(context, "pooled");
    }

    /**
     * 借出一个 WebViewManager，并为其设置真实的 pageId
     */
    public synchronized WebViewManager acquire(String pageId) {
        WebViewManager wvm = pool.poll();
        if (wvm == null) {
            wvm = createNewWebViewManager();
        }
        Log.d("WebViewPool", "acquire: before setPageId, wvm.pageId=" + wvm.getPageId());
        wvm.setPageId(pageId);
        wvm.resetForReuse();
        Log.d("WebViewPool", "acquire: after setPageId, wvm.pageId=" + wvm.getPageId());
        return wvm;
    }

    /**
     * 归还一个 WebViewManager
     */
    public synchronized void release(WebViewManager wvm) {
        if (pool.size() < MAX_POOL_SIZE) {
            wvm.resetForReuse();
            pool.offer(wvm);
        } else {
            // 池已满，直接销毁
            wvm.destroy();
        }
    }

    /**
     * 销毁所有（应用退出时）
     */
    public synchronized void destroyAll() {
        for (WebViewManager wvm : pool) {
            wvm.destroy();
        }
        pool.clear();
    }
}