package com.skygrass.lightskiff.core.manager;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.os.Build;
import android.view.View;
import android.webkit.JavascriptInterface;


import com.skygrass.lightskiff.core.LogicEngine;
import com.skygrass.lightskiff.core.cons.Cons;
import com.skygrass.lightskiff.core.service.AppServices;

import android.util.Log;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import org.json.JSONObject;

import java.io.File;
import java.io.FileDescriptor;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

public class WebViewManager {
    private WebView webView;
    private String pageId;
    private NativeBridge nativeBridge;
    private Context mContext;
    private String pendingTemplate; // 暂存模板内容（已转义为 JS 字符串）

    // 新增：设置新的 pageId（在从池中取出时调用）
    public void setPageId(String pageId) {
        Log.d(Cons.TAG, "setPageId: old=" + this.pageId + ", new=" + pageId);
        this.pageId = pageId;
        nativeBridge.updatePageId(pageId);
    }

    // 页面加载状态标志
    private boolean pageLoaded = false;
    // 当前正在加载的目标 URL，用于 onPageFinished 校验
    private String targetUrl = null;
    // 待发送的数据队列（页面加载完成前收到的 setData）
    private final List<String> pendingData = new ArrayList<>();

    public WebViewManager(Context context, String pageId) {
        this.pageId = pageId;
        mContext = context;
        webView = new WebView(context);

        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setAllowFileAccess(true);
        settings.setAllowFileAccessFromFileURLs(true);
        settings.setAllowUniversalAccessFromFileURLs(true);
        settings.setLoadWithOverviewMode(true);
        settings.setUseWideViewPort(true);
        settings.setBuiltInZoomControls(false);
        settings.setDisplayZoomControls(false);

        // ✅ 注入 NativeBridge，同时传入 pageId
        nativeBridge = new NativeBridge(pageId);
        webView.addJavascriptInterface(nativeBridge, "NativeBridge");

        // ✅ 关键修复：监听页面加载完成
        webView.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageStarted(WebView view, String url, Bitmap favicon) {
                super.onPageStarted(view, url, favicon);
                Log.d(Cons.TAG, "onPageStarted: pageId=" + pageId + ", url=" + url + ", view=" + view.hashCode());
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                super.onPageFinished(view, url);

                Log.d(Cons.TAG, "onPageFinished: pageId=" + pageId + ", url=" + url + ", targetUrl=" + targetUrl + ", view=" + view.hashCode());

                // ✅ 关键修复：只处理目标 URL 的加载完成回调
                // WebView 初始化或 about:blank 阶段可能触发 onPageFinished，
                // 此时不能设置 pageLoaded=true，否则 pendingData 会被过早 flush
                if (targetUrl == null || !targetUrl.equals(url)) {
                    Log.d(Cons.TAG, "onPageFinished: 忽略非目标URL, url=" + url);
                    return;
                }

                pageLoaded = true;
                Log.d(Cons.TAG, "pendingData size: " + pendingData.size());

                // 用回调链保证执行顺序：注入模板 → 注入事件代理 → 执行 pendingData
                // 这样可以避免 evaluateJavascript 的异步调度顺序问题
                if (pendingTemplate != null) {
                    final String templateJs = "window.__pageTemplate = " + pendingTemplate + ";";
                    pendingTemplate = null; // 先清空，防止重入
                    webView.evaluateJavascript(templateJs, result -> {
                        Log.d(Cons.TAG, "模板注入完成, pageId=" + pageId);
                        // 模板注入完成后，再注入事件代理
                        injectEventProxy(() -> {
                            // 事件代理注入完成后，再执行缓存的 setData
                            flushPendingData();
                        });
                    });
                } else {
                    // 无模板，直接注入事件代理和执行 pendingData
                    injectEventProxy(() -> flushPendingData());
                }
            }
        });

        webView.setBackgroundColor(Color.WHITE);
        // 注意：不禁用硬件加速，保持 application 级别的 hardwareAccelerated=true
        // software layer type 会强制 WebView 离屏渲染到 Bitmap，极大影响性能并导致白屏
        webView.setWillNotDraw(false);
        webView.setDrawingCacheEnabled(true);
    }

    public WebView getWebView() {
        return webView;
    }


    // 新增：重置 WebView 状态（准备复用）
    public void resetForReuse() {
        if (webView == null) {
            Log.w(Cons.TAG, "resetForReuse: webView 已为空，跳过");
            return;
        }
        webView.stopLoading();
        webView.clearHistory();
        webView.clearCache(true);
        webView.setVisibility(View.GONE);
        webView.scrollTo(0, 0);
        pendingData.clear();
        pendingTemplate = null;
        pageLoaded = false;
        targetUrl = null; // ✅ 清空目标URL，防止 about:blank 的回调被误处理
        // 强制加载空白页，彻底释放旧页面资源
        webView.loadUrl("about:blank");
        // 强制重绘
        webView.invalidate();
        webView.requestLayout();

        Log.d(Cons.TAG, "resetForReuse: 已清理并重置 WebViewClient");
    }

    // 新增：加载新页面（在从池中取出后调用）
    public void loadPage(String routePath, String paramsJson) {
        Log.d(Cons.TAG, "loadPage: preparing for pageId=" + pageId + ", thread=" + Thread.currentThread().getName());

        // ✅ 关键修复：每次加载前重置状态，避免残留的 pageLoaded=true 导致 setData 被提前执行
        pageLoaded = false;
        pendingData.clear();
        pendingTemplate = null;
        targetUrl = "file:///android_asset/page_template.html";

        // ✅ 确保 WebView 可用
        if (webView == null) {
            Log.e(Cons.TAG, "loadPage: webView 为空，无法加载页面 pageId=" + pageId);
            return;
        }

        new File(routePath).getPath();
        // routePath 格式: "pages/lifecycle-demo/lifecycle-demo" (目录+文件名，不含扩展名)
        // 1. 模板在目录下: pages/lifecycle-demo/template.mustache
        // 2. JS 文件: pages/lifecycle-demo/lifecycle-demo.js
        
        // 计算目录路径（去掉最后一个路径段）
        int lastSlashIdx = routePath.lastIndexOf('/');
        String dirPath = routePath.substring(0, lastSlashIdx + 1);  // "pages/lifecycle-demo/"
        String templateAssetPath = dirPath + "template.mustache";
        String jsBasePath = routePath;  // routePath 已经是目录+文件名，如 "pages/lifecycle-demo/lifecycle-demo"
        try {
            InputStream is = mContext.getAssets().open(templateAssetPath);
            byte[] buffer = new byte[is.available()];
            is.read(buffer);
            is.close();
            pendingTemplate = JSONObject.quote(new String(buffer, StandardCharsets.UTF_8));
            Log.d(Cons.TAG, "模板加载成功，长度=" + pendingTemplate.length());
        } catch (IOException e) {
            Log.w(Cons.TAG, "模板文件不存在: " + templateAssetPath + "，使用默认空模板");
            pendingTemplate = "\"\""; // 空模板
        }

        // 3. 通知逻辑层加载页面脚本（会在 JS 线程执行，可能立即调用 setData）
        AppServices.getInstance().getLogicEngine()
                .loadPageScript(pageId, jsBasePath, paramsJson);

        webView.loadUrl("file:///android_asset/page_template.html");
    }

    /**
     * Native -> JS：推送 setData 更新视图
     */
    public void sendData(String pageId, String jsonData) {
        // 参数校验：确保是发给自己的数据
        if ("pooled".equals(this.pageId)) {
            Log.d(Cons.TAG, "sendData: 接受数据并更新 pageId 从 pooled 到 " + pageId);
            this.pageId = pageId;
            // 同时更新 NativeBridge 中的 pageId
            if (nativeBridge != null) {
                nativeBridge.updatePageId(pageId);
            }
        } else if (!this.pageId.equals(pageId)) {
            Log.w(Cons.TAG, "pageId不匹配，忽略: " + pageId);
            return;
        }

        if (pageLoaded) {
            executeSetData(jsonData);
        } else {
            // 页面未加载完成，缓存数据
            Log.d(Cons.TAG, "页面未加载完成，缓存数据: " + jsonData);
            pendingData.add(jsonData);
        }
    }

    /**
     * 将 pendingData 队列中的所有数据一次性发送到 WebView
     */
    private void flushPendingData() {
        if (pendingData.isEmpty()) return;
        List<String> snapshot = new ArrayList<>(pendingData);
        pendingData.clear();
        for (String data : snapshot) {
            executeSetData(data);
        }
    }

    /**
     * 实际执行 evaluateJavascript（UI线程，直接调用无需 post）
     */
    private void executeSetData(String jsonData) {
        if (webView == null) {
            Log.w(Cons.TAG, "executeSetData: webView 已销毁，跳过 pageId=" + pageId);
            return;
        }
        if (jsonData == null) {
            Log.w(Cons.TAG, "executeSetData: jsonData 为空，跳过 pageId=" + pageId);
            return;
        }
        try {
            Log.d(Cons.TAG, "executeSetData: pageId=" + pageId);
            String safeJson = jsonData.replace("\\", "\\\\").replace("'", "\\'").replace("\n", "\\n").replace("\r", "");
            String js = String.format("window.MiniAppView && window.MiniAppView.setData('%s', '%s');", pageId, safeJson);
            Log.d(Cons.TAG, "executeSetData: js=" + js);
            webView.evaluateJavascript(js, value -> {
                Log.d(Cons.TAG, "evaluateJavascript callback: " + value);
            });
        } catch (Exception e) {
            Log.e(Cons.TAG, "executeSetData 异常: pageId=" + pageId, e);
        }
    }

    public void destroy() {
        if (webView != null) {
            webView.destroy();
            webView = null;
        }
    }

    /**
     * 标记 WebView 已销毁（用于同步销毁场景）
     */
    public void markDestroyed() {
        webView = null;
    }

    private LogicEngine getLogicEngine() {
        return AppServices.getInstance().getLogicEngine();
    }

    public String getPageId() {
        return this.pageId;
    }

    // ------------------------------------------------------------
    // ✅ NativeBridge：JS -> Native 的通信桥
    // ------------------------------------------------------------
    private class NativeBridge {
        private String mPageId;

        public NativeBridge(String pageId) {
            this.mPageId = pageId;
        }

        public void updatePageId(String pageId) {
            this.mPageId = pageId;
        }

        /**
         * 统一事件入口：JS 调用 NativeBridge.call('methodName', param)
         */
        @JavascriptInterface
        public void call(String methodName, String params) {
            try {
                Log.d("NativeBridge", "call: pageId=" + mPageId + ", method=" + methodName + ", params=" + params);
                if (mPageId == null || "pooled".equals(mPageId)) {
                    Log.e("NativeBridge", "call: pageId 无效，忽略调用 method=" + methodName);
                    return;
                }
                getLogicEngine()
                        .callPageMethod(mPageId, methodName, params);
            } catch (Exception e) {
                Log.e("NativeBridge", "call 异常: method=" + methodName, e);
            }
        }
    }

    /**
     * 注入事件代理脚本（每个 WebView 只注入一次），完成后执行回调
     */
    private void injectEventProxy(Runnable onComplete) {
        if (webView == null) {
            Log.w(Cons.TAG, "injectEventProxy: webView 已销毁，跳过注入");
            if (onComplete != null) onComplete.run();
            return;
        }

        String safePageId = pageId != null ? pageId : "unknown";
        String escapedPageId = safePageId.replace("'", "\\'");

        // 从 assets 读取事件代理脚本
        String scriptContent = null;
        try {
            InputStream is = mContext.getAssets().open("shared/event-proxy.js");
            byte[] buffer = new byte[is.available()];
            is.read(buffer);
            is.close();
            scriptContent = new String(buffer, StandardCharsets.UTF_8);
        } catch (IOException e) {
            Log.e(Cons.TAG, "加载事件代理脚本失败", e);
            if (onComplete != null) onComplete.run();
            return;
        }

        // 替换占位符
        String finalScript = scriptContent.replace("__PAGE_ID__", escapedPageId);

        // 执行脚本，完成后触发回调
        webView.evaluateJavascript(finalScript, result -> {
            if (webView == null) {
                Log.w(Cons.TAG, "event-proxy 回调时 webView 已销毁，跳过");
                if (onComplete != null) onComplete.run();
                return;
            }
            Log.d(Cons.TAG, "event-proxy 注入完成, pageId=" + safePageId);
            if (onComplete != null) onComplete.run();
        });
    }
}