package com.skygrass.lightskiff.core;

import android.graphics.Color;
import android.util.Log;

import com.quickjs.JSContext;
import com.quickjs.QuickJS;
import com.skygrass.lightskiff.core.cons.Cons;
import com.skygrass.lightskiff.core.manager.WebViewManager;
import com.skygrass.lightskiff.core.router.PageRouter;
import com.skygrass.lightskiff.core.service.AppServices;
import com.skygrass.lightskiff.core.worker.WorkerBridge;

import android.content.Context;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.Headers;
import okhttp3.MediaType;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

public class LogicEngine {
    private QuickJS quickJS;
    private JSContext jsContext;
    private final Context context;

    private static final Map<String, String> JS_CACHE = new HashMap<>();

    public LogicEngine(Context context) {
        this.context = context;
        // jsContext 由 injectNativeBridge() 负责创建，不在构造函数里创建
    }

    /**
     * 初始化全局环境（每次 Activity 创建时调用一次）
     */
    public void injectNativeBridge() {
        Log.d(Cons.TAG, "🔧 开始注入 Native Bridge...");
        // 强制销毁旧引擎
        if (jsContext != null) {
            jsContext.close();
            jsContext = null;
        }
        if (quickJS != null) {
            quickJS.close();
            quickJS = null;
        }
        quickJS = QuickJS.createRuntime();
        jsContext = quickJS.createContext();


        // 0. 先注入 MiniAppBridge 对象（必须在任何 JS 使用之前）
        jsContext.addJavascriptInterface(new MiniAppBridge(), "MiniAppBridge");

        // 0.1 注入 WorkerBridge（Worker 管理）
        WorkerBridge workerBridge = new WorkerBridge();
        jsContext.addJavascriptInterface(workerBridge, "WorkerBridge");

        // 1. 基础 polyfill
        loadJsFile("bridge.js");

        // 2. 页面管理器
        loadJsFile("page-manager.js");

        // 3. wx API
        loadJsFile("wx-api.js");

        Log.d(Cons.TAG, "✅ Native Bridge 注入完成");
    }

    /**
     * 动态加载页面 JS 文件，创建页面实例
     *
     * @param pageId     由 Native 生成的唯一 ID
     * @param jsBasePath 路由路径，用于定位 JS 文件（如 "pages/index/index"）
     * @param paramsJson 启动参数（JSON 字符串）
     */
    public void loadPageScript(String pageId, String jsBasePath, String paramsJson) {
        try {
            // 1. 读取页面 JS 文件（如 pages/index/index.js）
            String pageJsPath = jsBasePath + ".js";
            InputStream pageJsIs = context.getAssets().open(pageJsPath);
            byte[] pageJsBuffer = new byte[pageJsIs.available()];
            pageJsIs.read(pageJsBuffer);
            pageJsIs.close();
            String pageJsCode = new String(pageJsBuffer, StandardCharsets.UTF_8);

            // 2. 读取包装模板文件
            InputStream wrapperIs = context.getAssets().open("shared/page-wrapper.js");
            byte[] wrapperBuffer = new byte[wrapperIs.available()];
            wrapperIs.read(wrapperBuffer);
            wrapperIs.close();
            String wrapperTemplate = new String(wrapperBuffer, StandardCharsets.UTF_8);

            // 3. 替换占位符
            String filledWrapper = wrapperTemplate
                    .replace("__PAGE_ID__", pageId)
                    .replace("__PAGE_JS_CODE__", pageJsCode)
                    .replace("__PARAMS__", paramsJson.equals("{}") ? "{}" : "JSON.parse('" + paramsJson.replace("'", "\\'") + "')");

            // 4. 执行包装后的脚本
            evaluateScript(filledWrapper, "page-wrapper-" + pageId + ".js");
            loadPageConfig(jsBasePath, pageId);
        } catch (IOException e) {
            Log.e(Cons.TAG, "加载页面脚本失败: " + jsBasePath, e);
        } catch (Exception e) {
            Log.e(Cons.TAG, "执行页面脚本异常", e);
        }
    }

    public void loadPageConfig(String routePath, String pageId) {
        // 在 JS 线程中执行（loadPageScript 也是在此线程）
        String configPath = routePath + ".json";
        try {
            InputStream is = context.getAssets().open(configPath);
            byte[] buffer = new byte[is.available()];
            is.read(buffer);
            is.close();
            String jsonStr = new String(buffer, StandardCharsets.UTF_8);
            JSONObject config = new JSONObject(jsonStr);

            // 切换到主线程更新 UI（因为导航栏操作需在主线程）
            PageRouter.getInstance().applyPageConfig(pageId, config);
        } catch (IOException e) {
            // 配置文件不存在，忽略（使用默认值）
            Log.d(Cons.TAG, "feature-list.json not found: " + configPath);
        } catch (JSONException e) {
            Log.e(Cons.TAG, "feature-list.json parse error", e);
        }
    }

    /**
     * 触发页面的视图层事件（由 NativeBridge 转发）
     */
    public void callPageViewEvent(String pageId, String event, String param) {
        String script =
                "var pages = __pageManager.get('" + pageId + "');\n" +
                        "if (pages && typeof pages.onViewEvent === 'function') {\n" +
                        "  pages.onViewEvent('" + event + "', '" + param + "');\n" +
                        "} else {\n" +
                        "  console.error('Page.onViewEvent not found for pageId: " + pageId + "');\n" +
                        "}";
        evaluateScript(script, "event-" + pageId + ".js");
    }

    /**
     * 销毁页面实例（页面关闭时调用）
     */
    public void destroyPage(String pageId) {
        String script =
                "if (__pageManager.pages) {\n" +
                        "  delete __pageManager.pages['" + pageId + "'];\n" +
                        "}";
        evaluateScript(script, "destroy-" + pageId + ".js");
        // 注意：JSObject 在 QuickJS 中由 GC 管理，我们只需删除引用
    }

    public void evaluateScript(String script, String fileName) {
        try {
            jsContext.executeVoidScript(script, fileName);
        } catch (Exception e) {
            Log.e("LogicEngine", "Script执行失败: " + fileName, e);
        }
    }

    public void callPageMethod(String pageId, String method, String argsJson) {
        String script;
        try {
            // 验证 pageId 有效
            if (pageId == null || pageId.isEmpty()) {
                Log.e("LogicEngine", "callPageMethod: pageId 无效");
                return;
            }

            // 先检查页面是否已注册
            String checkScript = "typeof __pageManager !== 'undefined' && __pageManager.pages && __pageManager.pages['" + pageId + "'] !== undefined";
            try {
                Object result = jsContext.executeScript(checkScript, "check-page-" + pageId + ".js");
                Log.d("LogicEngine", "页面是否存在: pageId=" + pageId + ", exists=" + (result != null));
            } catch (Exception e) {
                Log.d("LogicEngine", "检查页面存在性异常: pageId=" + pageId);
            }

            if (argsJson != null) {
                // 参数应该是 JSON 对象字符串（如 {"path":"..."}），直接作为 JS 对象解析
                // 确保参数是有效的 JSON
                JSONObject testParse = new JSONObject(argsJson);
                script = "__pageManager.call('" + pageId + "', '" + method + "', [JSON.parse('"
                        + argsJson.replace("\\", "\\\\").replace("'", "\\'") + "')]);";
            } else {
                script = "__pageManager.call('" + pageId + "', '" + method + "');";
            }
            Log.d("LogicEngine", "callPageMethod: pageId=" + pageId + ", method=" + method + ", script=" + script);
            evaluateScript(script, "call-" + method + "-" + pageId + ".js");
        } catch (Exception e) {
            Log.e("LogicEngine", "callPageMethod 异常: pageId=" + pageId + ", method=" + method + ", argsJson=" + argsJson, e);
        }
    }

    // ------------------------------------------------------------
    // Native Bridge 类（供 JS 调用）
    // ------------------------------------------------------------
    public class MiniAppBridge {
        @android.webkit.JavascriptInterface
        public void setData(String pageId, String jsonData) {
            try {
                Log.d("LogicEngine", "✅ setData: pageId=" + pageId + ", data=" + jsonData);
                if (pageId == null || pageId.isEmpty()) {
                    Log.w("LogicEngine", "setData: pageId 无效");
                    return;
                }
                WebViewManager wvm = PageRouter.getInstance().getWebViewManager(pageId);
                if (wvm == null) {
                    Log.w("LogicEngine", "setData: WebViewManager not found for pageId=" + pageId + "，忽略");
                    return;
                }
                wvm.sendData(pageId, jsonData);
            } catch (Exception e) {
                Log.e("LogicEngine", "setData 异常: pageId=" + pageId, e);
            }
        }

        @android.webkit.JavascriptInterface
        public void _nativeLog(String msg) {
            Log.d("QuickJS", msg);
        }

        @android.webkit.JavascriptInterface
        public void request(String requestId, String optionsJson) {
            Log.d("OkHttp", "📡 请求: requestId=" + requestId + ", options=" + optionsJson);

            try {
                JSONObject options = new JSONObject(optionsJson);
                String url = options.getString("url");
                String method = options.optString("method", "GET").toUpperCase();
                JSONObject headers = options.optJSONObject("header");
                String bodyData = options.optString("data");

                // 1. 构建 Request
                Request.Builder requestBuilder = new Request.Builder()
                        .url(url)
                        .method(method, buildRequestBody(method, bodyData, headers));

                // 2. 添加请求头
                if (headers != null) {
                    Iterator<String> keys = headers.keys();
                    while (keys.hasNext()) {
                        String key = keys.next();
                        String value = headers.getString(key);
                        requestBuilder.addHeader(key, value);
                    }
                }

                Request okRequest = requestBuilder.build();

                // 3. 异步请求（子线程执行，回调自动在子线程）
                AppServices.getInstance().getHttpClientManager().getOkHttpClient().newCall(okRequest).enqueue(new Callback() {
                    @Override
                    public void onFailure(Call call, IOException e) {
                        Log.e("OkHttp", "请求失败", e);
                        // 构造错误响应
                        JSONObject errorRes = new JSONObject();
                        try {
                            errorRes.put("statusCode", 0);
                            errorRes.put("errMsg", e.getMessage());
                            errorRes.put("data", "");
                        } catch (JSONException ex) {
                        }

                        // 回到主线程执行 JS 回调
                        String finalResponse = errorRes.toString();
                        String callbackScript =
                                "try { globalThis.__handleRequestResponse('" + requestId + "', '" +
                                        finalResponse.replace("'", "\\'") + "'); }" +
                                        "catch(e){ console.error('请求回调失败11:', e); }";
                        evaluateScript(callbackScript, "api-err-" + requestId + ".js");
                    }

                    @Override
                    public void onResponse(Call call, Response response) throws IOException {
                        // 读取响应体
                        String responseBody = "";
                        if (response.body() != null) {
                            responseBody = response.body().string();
                        }

                        // 构建标准响应 JSON（与微信小程序对齐）
                        JSONObject resJson = new JSONObject();
                        try {
                            resJson.put("statusCode", response.code());
                            resJson.put("data", responseBody);

                            // 响应头
                            JSONObject headerJson = new JSONObject();
                            Headers headers = response.headers();
                            for (String name : headers.names()) {
                                headerJson.put(name, headers.get(name));
                            }
                            resJson.put("header", headerJson);
                            resJson.put("errMsg", "");
                        } catch (JSONException e) {
                        }

                        String finalResponse = resJson.toString();
                        String finalResponseBody = responseBody; // 用于日志

                        // 回到主线程执行 JS 回调
                        String callbackScript =
                                "try { globalThis.__handleRequestResponse('" + requestId + "', '" +
                                        finalResponse.replace("'", "\\'") + "'); }" +
                                        "catch(e){ console.error('请求回调失败:', e); }";
                        evaluateScript(callbackScript, "api-res-" + requestId + ".js");

                        Log.d("OkHttp", "✅ 响应已转发, status=" + response.code() +
                                ", body=" + finalResponseBody.substring(0, Math.min(100, finalResponseBody.length())));
                    }
                });

            } catch (Exception e) {
                Log.e("OkHttp", "请求参数解析异常", e);
                // 快速失败回调
                JSONObject errorRes = new JSONObject();
                try {
                    errorRes.put("statusCode", 0);
                    errorRes.put("errMsg", "参数错误: " + e.getMessage());
                } catch (JSONException ex) {
                }

                String finalResponse = errorRes.toString();
                String callbackScript =
                        "try { globalThis.__handleRequestResponse('" + requestId + "', '" +
                                finalResponse.replace("'", "\\'") + "'); }" +
                                "catch(e){ console.error('请求回调失败:', e); }";
                evaluateScript(callbackScript, "api-err-" + requestId + ".js");
            }
        }

        // ============================================================
        // Loading 指示器
        // ============================================================
        @android.webkit.JavascriptInterface
        public void showLoading(String title) {
            AppServices.getInstance().getIndicatorManager().showLoading(title);
        }

        @android.webkit.JavascriptInterface
        public void hideLoading() {
            AppServices.getInstance().getIndicatorManager().hideLoading();
        }

        // ============================================================
        // Toast 消息
        // ============================================================
        @android.webkit.JavascriptInterface
        public void showToast(String title, String icon, int duration) {
            AppServices.getInstance().getIndicatorManager().showToast(title, icon, duration);
        }

        @android.webkit.JavascriptInterface
        public void hideToast() {
            AppServices.getInstance().getIndicatorManager().hideToast();
        }


        // 路由 API（直接转发给 PageRouter）
        @android.webkit.JavascriptInterface
        public void navigateTo(String routePath, String paramsJson) {
            PageRouter.getInstance().navigateTo(routePath, paramsJson);
        }

        @android.webkit.JavascriptInterface
        public void navigateBack() {
            PageRouter.getInstance().navigateBack();
        }

        @android.webkit.JavascriptInterface
        public void setStorage(String key, String value) {
            AppServices.getInstance().getStorageManager().setItem(key, value);
        }

        @android.webkit.JavascriptInterface
        public String getStorage(String key) {
            return AppServices.getInstance().getStorageManager().getItem(key);
        }

        @android.webkit.JavascriptInterface
        public void removeStorage(String key) {
            AppServices.getInstance().getStorageManager().removeItem(key);
        }

        @android.webkit.JavascriptInterface
        public void clearStorage() {
            AppServices.getInstance().getStorageManager().clear();
        }

        @android.webkit.JavascriptInterface
        public void setNavigationBarTitle(String title) {
            PageRouter.getInstance().setCurrentPageTitle(title);
        }

        @android.webkit.JavascriptInterface
        public void setNavigationBarColor(String colorHex) {
            // 解析颜色字符串，如 "#FF0000"
            try {
                int color = Color.parseColor(colorHex);
                PageRouter.getInstance().setCurrentPageBackgroundColor(color);
            } catch (Exception e) {
                Log.e("NavBar", "颜色格式错误", e);
            }
        }
    }

    /**
     * 从 assets 加载并执行 JS 文件
     *
     * @param fileName assets 中的文件路径（如 "bridge.js"）
     */
    private void loadJsFile(String fileName) {
        String fullPath = "shared/" + fileName;
        if (JS_CACHE.containsKey(fullPath)) {
            evaluateScript(JS_CACHE.get(fullPath), fileName);
            Log.d(Cons.TAG, "✅ 从缓存加载 JS 文件: " + fileName);
            return;
        }
        try {
            InputStream is = context.getAssets().open(fullPath);
            byte[] buffer = new byte[is.available()];
            is.read(buffer);
            is.close();
            String script = new String(buffer, StandardCharsets.UTF_8);
            JS_CACHE.put(fullPath, script);
            evaluateScript(script, fileName);
            Log.d(Cons.TAG, "✅ 加载 JS 文件: " + fileName);
        } catch (IOException e) {
            Log.e(Cons.TAG, "❌ 加载 JS 文件失败: " + fileName, e);
        }
    }

    /**
     * 根据 HTTP 方法和 body 数据构建 RequestBody
     */
    private RequestBody buildRequestBody(String method, String bodyData, JSONObject headers) {
        if ("GET".equals(method) || "HEAD".equals(method)) {
            return null;
        }

        if (bodyData == null || bodyData.isEmpty()) {
            return RequestBody.create(null, new byte[0]);
        }

        // 尝试从 Content-Type 头获取媒体类型
        MediaType mediaType = MediaType.parse("application/json; charset=utf-8");
        if (headers != null) {
            String contentType = headers.optString("Content-Type");
            if (!contentType.isEmpty()) {
                mediaType = MediaType.parse(contentType);
            }
        }

        return RequestBody.create(bodyData, mediaType);
    }

    public void destroy() {
        if (jsContext != null) {
            jsContext.close();
            jsContext = null;
        }
        if (quickJS != null) {
            quickJS.close();
            quickJS = null;
        }
    }
}