package com.skygrass.lightskiff.core.router;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Rect;
import android.util.Log;
import android.view.MotionEvent;
import android.view.ViewTreeObserver;
import android.webkit.WebView;
import android.widget.FrameLayout;

import com.skygrass.lightskiff.core.LogicEngine;
import com.skygrass.lightskiff.core.cons.Cons;
import com.skygrass.lightskiff.core.inter.NavigationBarController;
import com.skygrass.lightskiff.core.manager.WebViewManager;
import com.skygrass.lightskiff.core.manager.WebViewPool;
import com.skygrass.lightskiff.core.model.AppConfig;
import com.skygrass.lightskiff.core.model.PageInfo;
import com.skygrass.lightskiff.core.service.AppServices;

import android.view.View;
import android.view.ViewGroup;

import org.json.JSONObject;

import java.util.HashMap;
import java.util.Map;
import java.util.Stack;

/**
 * 页面路由管理器
 * 职责：
 * 1. 管理页面栈（Stack<PageInfo>）
 * 2. 管理 WebView 实例（Map<pageId, WebViewManager>）
 * 3. 提供导航 API（navigateTo, redirectTo, navigateBack）
 * 4. 处理物理返回键
 * 5. 通知逻辑层页面生命周期
 */
public class PageRouter {
    public static boolean ENABLE_POOL = false; // 默认为 true（启用池），设为 false 可禁用
    private static PageRouter instance;
    private Context context;
    private FrameLayout rootLayout;          // 根容器，用于添加/移除 WebView

    private final Stack<PageInfo> pageStack;        // 页面栈
    private final Map<String, WebViewManager> pageMap; // pageId -> WebViewManager
    private int pageCounter = 0;                    // 生成唯一 pageId

    private WebViewPool webViewPool;
    private NavigationBarController navController;
    private Map<String, PageInfo> pageInfoMap = new HashMap<>(); // pageId -> PageInfo

    // ✅ 新增：记录初始化时的 Activity 标识，防止旧 Activity 的 onDestroy 销毁新 Activity 的 WebView
    private int ownerActivityHash = 0;

    // ============================================================
    // 初始化与单例
    // ============================================================
    private PageRouter(Context context, FrameLayout rootLayout) {
        this.context = context;
        this.rootLayout = rootLayout;
        this.pageStack = new Stack<>();
        this.pageMap = new HashMap<>();
        this.webViewPool = new WebViewPool(context);
        this.ownerActivityHash = System.identityHashCode(context);
        Log.d(Cons.TAG, "PageRouter created, ownerActivityHash=" + ownerActivityHash);
    }

    public static void init(Context context, FrameLayout rootLayout) {
        int currentHash = System.identityHashCode(context);
        Log.d(Cons.TAG, "PageRouter.init: currentHash=" + currentHash);

        if (instance == null) {
            instance = new PageRouter(context, rootLayout);
        } else {
            Log.d(Cons.TAG, "PageRouter.init: existing instance, ownerHash=" + instance.ownerActivityHash);

            // ✅ 关键修复：检查是否是同一个 Activity
            // 如果 ownerActivityHash 不同，说明是新的 Activity，应该重置所有状态
            if (instance.ownerActivityHash != currentHash) {
                Log.d(Cons.TAG, "PageRouter.init: New Activity detected, resetting state");
                // ✅ 修复：在重置时，不通知逻辑层（因为 AppServices 可能还没初始化）
                // 只清理 WebView 相关资源
                instance.destroyWebViewsOnly(); // 只销毁 WebView，不通知逻辑层
                instance.ownerActivityHash = currentHash;
            }

            instance.context = context;
            instance.rootLayout = rootLayout;
        }
    }

    public static void resetInstance(Context context) {
        if (instance != null) {
            // ✅ 关键修复：检查是否是当前 Activity
            // 防止旧的 Activity onDestroy 销毁新 Activity 的 WebView
            int currentHash = System.identityHashCode(context);
            Log.d(Cons.TAG, "PageRouter.resetInstance: currentHash=" + currentHash +
                    ", ownerHash=" + instance.ownerActivityHash);

            if (instance.ownerActivityHash == currentHash) {
                // 是同一个 Activity，可以安全销毁
                instance.destroyAll();
                instance = null;
                Log.d(Cons.TAG, "PageRouter.resetInstance: instance destroyed");
            } else {
                // 不是同一个 Activity，跳过销毁（可能新的 Activity 已经在使用）
                Log.d(Cons.TAG, "PageRouter.resetInstance: skipped (different Activity)");
            }
        }
    }

    // 兼容旧调用方式（如果 context 相同才销毁）
    public static void resetInstance() {
        // 这个方法已弃用，使用带参数的版本
        if (instance != null) {
            resetInstance(instance.context);
        }
    }

    // 设置控制器（由 MainActivity 在初始化时调用）
    public void setNavigationBarController(NavigationBarController controller) {
        this.navController = controller;
    }

    public static PageRouter getInstance() {
        if (instance == null) {
            throw new IllegalStateException("PageRouter 未初始化，请先调用 init()");
        }
        return instance;
    }

    private LogicEngine getLogicEngine() {
        return AppServices.getInstance().getLogicEngine();
    }

    public void updateNavigationBar(PageInfo page) {
        if (navController == null) return;

        navController.setTitle(page.title);
        navController.setBackgroundColor(page.backgroundColor);
        boolean showBack = pageStack.size() > 1;
        navController.setShowBackButton(showBack);
        boolean showExit = pageStack.size() > 0;
        navController.setShowExitButton(showExit);
        navController.show(); // 确保导航栏显示

    }

    // ============================================================
    // 核心导航 API
    // ============================================================

    /**
     * 打开新页面（压栈）
     *
     * @param routePath  页面路径，对应 assets 中的 JS 文件
     * @param paramsJson 启动参数 JSON 字符串
     */
    public void navigateTo(String routePath, String paramsJson) {
        try {
            String pageId = "page_" + (++pageCounter);
            Log.d(Cons.TAG, "navigateTo: 开始导航到 " + routePath + ", pageId=" + pageId);
            
            // 从全局配置获取默认值
            AppConfig.WindowConfig defaultWindow = AppServices.getInstance().getAppConfig().getWindow();
            PageInfo pageInfo = new PageInfo(pageId, routePath, paramsJson);
            // 设置默认导航栏标题和背景色（后续页面 config.json 可覆盖）
            if (defaultWindow != null) {
                pageInfo.title = defaultWindow.navigationBarTitleText;
                try {
                    pageInfo.backgroundColor = Color.parseColor(defaultWindow.navigationBarBackgroundColor);
                } catch (Exception e) {
                    Log.w(Cons.TAG, "导航栏背景色解析失败，使用默认颜色");
                    pageInfo.backgroundColor = Color.parseColor("#07C160");
                }
            }
            pageInfoMap.put(pageId, pageInfo);
            // 1. 创建 WebView 并添加到布局
            WebViewManager wvm;
            if (ENABLE_POOL) {
                wvm = webViewPool.acquire(pageId);
            } else {
                // 直接创建新的 WebViewManager（不经过池）
                wvm = new WebViewManager(context, pageId);
            }
            pageMap.put(pageId, wvm);
            rootLayout.addView(wvm.getWebView());
            rootLayout.requestLayout();
            rootLayout.invalidate();
            // 2. 压入页面栈
            pageStack.push(pageInfo);
            //3. 再加载页面（此时 onLoad 能通过栈获取当前页面）
            wvm.loadPage(routePath, paramsJson);

            // 4. 显示当前页面（隐藏其他）
            showPage(pageId);

            Log.d(Cons.TAG, "navigateTo: 完成 " + routePath + ", pageId=" + pageId);
        } catch (Exception e) {
            Log.e(Cons.TAG, "navigateTo 异常: routePath=" + routePath, e);
        }
    }

    /**
     * 重定向（替换当前页面）
     *
     * @param routePath  页面路径
     * @param paramsJson 启动参数
     */
    public void redirectTo(String routePath, String paramsJson) {
        if (pageStack.isEmpty()) {
            navigateTo(routePath, paramsJson);
            return;
        }

        // 1. 弹出当前页面并销毁
        PageInfo current = pageStack.pop();
        destroyPage(current.pageId);

        // 2. 创建新页面
        navigateTo(routePath, paramsJson);
    }

    /**
     * 返回上一页（出栈）
     */
    public void navigateBack() {
        if (pageStack.size() <= 1) {
            // 只剩首页，可根据需求处理：关闭容器、回到桌面或忽略
            Log.d(Cons.TAG, "已是首页，无法返回");
            return;
        }

        // 1. 弹出当前页面并销毁
        PageInfo current = pageStack.pop();
        destroyPage(current.pageId);

        // 2. 显示前一页
        PageInfo previous = pageStack.peek();
        showPage(previous.pageId);

        // 3. 通知逻辑层：前一页的 onShow 生命周期
        getLogicEngine()
                .callPageMethod(previous.pageId, "onShow", null);

        Log.d(Cons.TAG, "navigateBack, current pages destroyed: " + current.pageId);
    }

    // ============================================================
    // 页面管理私有方法
    // ============================================================

    /**
     * 销毁指定页面（移除 WebView，清理资源，通知逻辑层）
     */
    private void destroyPage(String pageId) {
        // 1. 移除 WebView
        WebViewManager wvm = pageMap.remove(pageId);
        if (wvm != null) {
            rootLayout.removeView(wvm.getWebView());
            if (ENABLE_POOL) {
                webViewPool.release(wvm);
            } else {
                // ✅ 关键修复：使用反射同步销毁 WebView，避免异步销毁导致的问题
                // Android 的 WebView.destroy() 是异步的，可能在消息队列中延迟执行
                // 在快速关闭/重新打开场景下，异步销毁可能干扰新的 WebView 创建
                syncDestroyWebView(wvm.getWebView());
                wvm.markDestroyed(); // 标记为已销毁，防止后续调用
            }
        }

        // 2. 通知逻辑层销毁页面实例
        getLogicEngine().destroyPage(pageId);

        Log.d(Cons.TAG, "destroyPage: " + pageId);
    }

    /**
     * 同步销毁 WebView，避免异步销毁导致的竞态问题
     */
    private void syncDestroyWebView(WebView webView) {
        if (webView == null) return;

        try {
            // 停止所有加载
            webView.stopLoading();

            // 移除所有回调，防止后续回调触发
            webView.setWebViewClient(null);
            webView.setWebChromeClient(null);

            // 清除 Cookie
            android.webkit.CookieManager.getInstance().removeAllCookies(null);

            // 清除数据库
            webView.clearCache(true);
            webView.clearHistory();
            webView.clearFormData();

            // 移除父容器（如果还在的话）
            if (webView.getParent() != null) {
                ((ViewGroup) webView.getParent()).removeView(webView);
            }

            // 销毁 WebView（Android 4.4+ 必须在 UI 线程调用）
            // 为了确保同步执行，使用 postSync 如果可能的话
            if (rootLayout != null && rootLayout.isAttachedToWindow()) {
                // 创建 CountDownLatch 确保销毁完成
                java.util.concurrent.CountDownLatch latch = new java.util.concurrent.CountDownLatch(1);
                rootLayout.post(() -> {
                    try {
                        webView.destroy();
                    } finally {
                        latch.countDown();
                    }
                });
                // 等待最多 500ms，避免永久阻塞
                try {
                    latch.await(500, java.util.concurrent.TimeUnit.MILLISECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            } else {
                webView.destroy();
            }

            Log.d(Cons.TAG, "syncDestroyWebView: 销毁完成");
        } catch (Exception e) {
            Log.e(Cons.TAG, "syncDestroyWebView 异常", e);
        }
    }

    /**
     * 显示指定页面，隐藏其他所有页面
     */
    private void showPage(String pageId) {
        for (Map.Entry<String, WebViewManager> entry : pageMap.entrySet()) {
            View webView = entry.getValue().getWebView();
            if (webView == null) {
                Log.w(Cons.TAG, "showPage: webView 为空，跳过 pageId=" + entry.getKey());
                continue;
            }
            webView.setVisibility(entry.getKey().equals(pageId) ? View.VISIBLE : View.GONE);
            try {
                Log.d(Cons.TAG, "webView.isAttachedToWindow() = " + webView.isAttachedToWindow());
                Log.d(Cons.TAG, "准备执行 webView.post for pageId=" + entry.getKey());
                webView.postOnAnimation(() -> {
                    if (webView == null) return;
                    Log.d(Cons.TAG, "WebView hasWindowFocus: " + webView.hasWindowFocus());
                    Log.d(Cons.TAG, "WebView isEnabled: " + webView.isEnabled());
                    Log.d(Cons.TAG, "WebView isClickable: " + webView.isClickable());
                    Log.d(Cons.TAG, "WebView global visible rect: " + webView.getGlobalVisibleRect(new Rect()));
                });
            } catch (Exception e) {
                Log.d(Cons.TAG, "showPage: " + e.getMessage());
            }
        }
        for (PageInfo info : pageStack) {
            if (info.pageId.equals(pageId)) {
                updateNavigationBar(info);
                break;
            }
        }
        Log.d(Cons.TAG, "showPage: " + pageId);
        Log.d(Cons.TAG, "webview_container height: " + rootLayout.getHeight());

    }

    // 根据 pageId 获取 PageInfo
    public PageInfo getPageInfo(String pageId) {
        return pageInfoMap.get(pageId);
    }

    public void applyPageConfig(String pageId, JSONObject config) {
        PageInfo page = getPageInfo(pageId);
        if (page == null) return;

        boolean needUpdate = false;

        if (config.has("navigationBarTitleText")) {
            page.title = config.optString("navigationBarTitleText");
            needUpdate = true;
        }
        if (config.has("navigationBarBackgroundColor")) {
            String colorStr = config.optString("navigationBarBackgroundColor");
            try {
                int color = Color.parseColor(colorStr);
                page.backgroundColor = color;
                needUpdate = true;
            } catch (Exception e) {
                Log.e(Cons.TAG, "颜色解析失败: " + colorStr);
            }
        }
        // 可继续扩展其他配置...

        if (needUpdate) {
            updateNavigationBar(page);
        }
    }

    // 设置标题等方法也需更新
    public void setCurrentPageTitle(String title) {
        if (pageStack.isEmpty()) return;
        PageInfo current = pageStack.peek();
        current.title = title;
        updateNavigationBar(current);
    }

    public void setCurrentPageBackgroundColor(int color) {
        if (pageStack.isEmpty()) return;
        PageInfo current = pageStack.peek();
        current.backgroundColor = color;
        updateNavigationBar(current);
    }

    // ============================================================
    // 公共查询方法（供外部调用）
    // ============================================================

    /**
     * 根据 pageId 获取 WebViewManager（用于逻辑层转发 setData）
     */
    public WebViewManager getWebViewManager(String pageId) {
        return pageMap.get(pageId);
    }

    /**
     * 获取当前页面栈大小
     */
    public int getPageStackSize() {
        return pageStack.size();
    }

    /**
     * 获取当前页面（栈顶）的 pageId
     */
    public String getCurrentPageId() {
        if (pageStack.isEmpty()) return null;
        return pageStack.peek().pageId;
    }

    // ============================================================
    // 物理返回键处理
    // ============================================================

    /**
     * 处理物理返回键
     *
     * @return true 表示已消费返回事件，false 表示交由系统处理
     */
    public boolean onBackPressed() {
        if (pageStack.size() > 1) {
            navigateBack();
            return true;
        }
        return false; // 首页，让系统处理（退出 App）
    }

    public void destroy() {
        webViewPool.destroyAll();
    }

    // ============================================================
    // 清理全部（应用退出时调用）
    // ============================================================
    public void destroyAll() {
        // 从栈底到栈顶依次销毁
        while (!pageStack.isEmpty()) {
            PageInfo page = pageStack.pop();
            destroyPage(page.pageId);
        }
        pageMap.clear();
        webViewPool.destroyAll(); // 需要 WebViewPool 实现此方法
        Log.d(Cons.TAG, "destroyAll: 所有页面已销毁");
    }

    // ============================================================
    // 仅清理 WebView（Activity 重启时调用，不通知逻辑层）
    // ============================================================
    /**
     * 仅销毁 WebView，不通知逻辑层
     * 用于 App 重启时清理旧的 WebView，避免依赖尚未初始化的 AppServices
     */
    private void destroyWebViewsOnly() {
        Log.d(Cons.TAG, "destroyWebViewsOnly: 开始清理 WebView...");

        // 从栈底到栈顶依次销毁 WebView
        while (!pageStack.isEmpty()) {
            PageInfo page = pageStack.pop();
            // 只清理 WebView，不通知逻辑层
            WebViewManager wvm = pageMap.remove(page.pageId);
            if (wvm != null) {
                rootLayout.removeView(wvm.getWebView());
                syncDestroyWebView(wvm.getWebView());
                wvm.markDestroyed();
            }
            Log.d(Cons.TAG, "destroyWebViewsOnly: 销毁 pageId=" + page.pageId);
        }
        pageMap.clear();
        webViewPool.destroyAll();
        Log.d(Cons.TAG, "destroyWebViewsOnly: WebView 清理完成");
    }
}