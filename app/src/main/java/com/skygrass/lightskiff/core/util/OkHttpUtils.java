package com.skygrass.lightskiff.core.util;

import android.os.Handler;
import android.os.Looper;

import androidx.annotation.NonNull;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.FormBody;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.logging.HttpLoggingInterceptor;

import java.io.IOException;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * OkHttp网络请求工具类
 */
public class OkHttpUtils {
    // 单例实例
    private static volatile OkHttpUtils instance;
    // OkHttpClient实例（核心）
    private final OkHttpClient okHttpClient;
    // 主线程Handler，用于将回调切换到主线程
    private final Handler mainHandler;

    // JSON媒体类型
    public static final MediaType MEDIA_TYPE_JSON = MediaType.parse("application/json; charset=utf-8");
    // 表单媒体类型
    public static final MediaType MEDIA_TYPE_FORM = MediaType.parse("application/x-www-form-urlencoded; charset=utf-8");

    /**
     * 私有构造方法，初始化OkHttpClient和Handler
     */
    private OkHttpUtils() {
        // 日志拦截器（开发环境开启，生产环境关闭）
        HttpLoggingInterceptor loggingInterceptor = new HttpLoggingInterceptor();
        loggingInterceptor.setLevel(HttpLoggingInterceptor.Level.BODY);

        // 构建OkHttpClient，设置超时时间和拦截器
        okHttpClient = new OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS) // 连接超时
                .readTimeout(15, TimeUnit.SECONDS)    // 读取超时
                .writeTimeout(15, TimeUnit.SECONDS)   // 写入超时
                .addInterceptor(loggingInterceptor)   // 添加日志拦截器
                .build();

        // 初始化主线程Handler
        mainHandler = new Handler(Looper.getMainLooper());
    }

    /**
     * 获取单例实例（双重校验锁）
     */
    public static OkHttpUtils getInstance() {
        if (instance == null) {
            synchronized (OkHttpUtils.class) {
                if (instance == null) {
                    instance = new OkHttpUtils();
                }
            }
        }
        return instance;
    }

    /**
     * GET请求（异步）
     *
     * @param url      请求地址
     * @param callback 结果回调
     */
    public void get(String url, @NonNull final HttpCallback callback) {
        // 构建Request
        Request request = new Request.Builder()
                .url(url)
                .get() // GET方法（可省略，默认就是GET）
                .build();

        // 执行异步请求
        executeRequest(request, callback);
    }

    /**
     * POST表单请求（异步）
     *
     * @param url      请求地址
     * @param params   表单参数（key-value）
     * @param callback 结果回调
     */
    public void postForm(String url, Map<String, String> params, @NonNull final HttpCallback callback) {
        // 构建表单请求体
        FormBody.Builder formBuilder = new FormBody.Builder();
        if (params != null && !params.isEmpty()) {
            for (Map.Entry<String, String> entry : params.entrySet()) {
                formBuilder.add(entry.getKey(), entry.getValue());
            }
        }
        RequestBody requestBody = formBuilder.build();

        // 构建Request
        Request request = new Request.Builder()
                .url(url)
                .post(requestBody)
                .build();

        // 执行异步请求
        executeRequest(request, callback);
    }

    /**
     * POST JSON请求（异步）
     *
     * @param url      请求地址
     * @param jsonStr  JSON字符串
     * @param callback 结果回调
     */
    public void postJson(String url, String jsonStr, @NonNull final HttpCallback callback) {
        // 构建JSON请求体
        RequestBody requestBody = RequestBody.create(jsonStr, MEDIA_TYPE_JSON);

        // 构建Request
        Request request = new Request.Builder()
                .url(url)
                .post(requestBody)
                .build();

        // 执行异步请求
        executeRequest(request, callback);
    }

    /**
     * 通用请求执行方法
     *
     * @param request  请求对象
     * @param callback 结果回调
     */
    private void executeRequest(Request request, final HttpCallback callback) {
        // 异步执行请求
        okHttpClient.newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(@NonNull Call call, @NonNull final IOException e) {
                // 切换到主线程回调失败
                mainHandler.post(() -> callback.onFailure(e.getMessage()));
            }

            @Override
            public void onResponse(@NonNull Call call, @NonNull Response response) throws IOException {
                try {
                    if (response.isSuccessful()) {
                        // 响应成功，获取响应体字符串
                        final String responseData = response.body().string();
                        // 切换到主线程回调成功
                        mainHandler.post(() -> callback.onSuccess(responseData));
                    } else {
                        // 响应失败（状态码非200）
                        final String errorMsg = "请求失败，状态码：" + response.code();
                        mainHandler.post(() -> callback.onFailure(errorMsg));
                    }
                } catch (Exception e) {
                    // 解析响应体失败
                    mainHandler.post(() -> callback.onFailure("解析响应数据失败：" + e.getMessage()));
                } finally {
                    // 关闭响应体，避免内存泄漏
                    if (response.body() != null) {
                        response.body().close();
                    }
                }
            }
        });
    }

    /**
     * 网络请求回调接口
     */
    public interface HttpCallback {
        /**
         * 请求成功
         *
         * @param responseData 响应数据（字符串）
         */
        void onSuccess(String responseData);

        /**
         * 请求失败
         *
         * @param errorMsg 错误信息
         */
        void onFailure(String errorMsg);
    }

    /**
     * 取消所有正在进行的请求
     */
    public void cancelAllRequests() {
        okHttpClient.dispatcher().cancelAll();
    }
}
