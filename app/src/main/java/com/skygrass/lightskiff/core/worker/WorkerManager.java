package com.skygrass.lightskiff.core.worker;

import android.util.Log;

import com.quickjs.JSContext;
import com.quickjs.QuickJS;
import com.skygrass.lightskiff.core.cons.Cons;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Worker 管理器
 *
 * 功能：
 * 1. 创建/销毁 Worker 实例
 * 2. 管理 Worker 线程池
 * 3. 处理 Worker 与主线程之间的通信
 *
 * 约束：
 * - 每个小程序最多 3 个 Worker
 * - 每个 Worker 有独立的 QuickJS Runtime
 */
public class WorkerManager {
    private static final String TAG = Cons.TAG;
    public static final int MAX_WORKERS_PER_APP = 3;

    // 单例
    private static volatile WorkerManager instance;

    // Worker 线程池
    private final ExecutorService workerExecutor;

    // 活跃的 Worker 集合
    private final Map<String, WorkerContext> workers = new ConcurrentHashMap<>();

    // Worker ID 计数器
    private final AtomicInteger workerIdCounter = new AtomicInteger(1);

    // Worker 脚本缓存
    private final Map<String, String> scriptCache = new ConcurrentHashMap<>();

    // Worker 消息监听器
    private WorkerMessageListener messageListener;

    private WorkerManager() {
        workerExecutor = Executors.newCachedThreadPool(r -> {
            Thread t = new Thread(r, "Worker-Thread-" + workerIdCounter.getAndIncrement());
            t.setDaemon(true);
            return t;
        });
        Log.d(TAG, "WorkerManager 初始化完成，最大 Worker 数: " + MAX_WORKERS_PER_APP);
    }

    public static WorkerManager getInstance() {
        if (instance == null) {
            synchronized (WorkerManager.class) {
                if (instance == null) {
                    instance = new WorkerManager();
                }
            }
        }
        return instance;
    }

    /**
     * 创建新的 Worker 实例
     */
    public String createWorker(String scriptPath, WorkerCallback callback) {
        if (workers.size() >= MAX_WORKERS_PER_APP) {
            Log.w(TAG, "Worker 数量已达上限 (" + MAX_WORKERS_PER_APP + ")，创建失败");
            if (callback != null) {
                callback.onError("Worker 数量已达上限，最多支持 " + MAX_WORKERS_PER_APP + " 个");
            }
            return null;
        }

        final String workerId = "worker_" + workerIdCounter.getAndIncrement();

        workerExecutor.execute(() -> {
            try {
                // 1. 创建独立的 QuickJS Runtime
                QuickJS runtime = QuickJS.createRuntime();

                // 2. 创建独立的 JS Context
                JSContext context = runtime.createContext();

                // 3. 加载 Worker 脚本（scriptPath 已经包含相对路径，如 "workers/data-processor.js"）
                String workerScript = loadWorkerScript(scriptPath);

                if (workerScript == null) {
                    Log.e(TAG, "Worker 脚本加载失败: " + scriptPath);
                    runtime.close();
                    if (callback != null) {
                        callback.onError("脚本加载失败: " + scriptPath);
                    }
                    return;
                }

                // 4. 注入 Worker API（分片注入，每个脚本块独立执行）
                String[] apiScripts = buildWorkerAPIScripts(workerId);
                for (int i = 0; i < apiScripts.length; i++) {
                    context.executeVoidScript("worker-api-" + i + ".js", apiScripts[i]);
                }

                // 5. 执行 Worker 脚本
                context.executeVoidScript(scriptPath, workerScript);

                // 6. 创建 WorkerContext
                WorkerContext workerContext = new WorkerContext(workerId, runtime, context, scriptPath);
                workers.put(workerId, workerContext);

                Log.d(TAG, "Worker 创建成功: " + workerId + ", 脚本: " + scriptPath);

                if (callback != null) {
                    callback.onSuccess(workerId);
                }

            } catch (Exception e) {
                Log.e(TAG, "Worker 创建异常: " + workerId, e);
                if (callback != null) {
                    callback.onError("创建失败: " + e.getMessage());
                }
            }
        });

        return workerId;
    }

    /**
     * 向 Worker 发送消息
     */
    public void postMessage(String workerId, String data) {
        WorkerContext worker = workers.get(workerId);
        if (worker == null) {
            Log.w(TAG, "postMessage: Worker 不存在 " + workerId);
            return;
        }

        workerExecutor.execute(() -> {
            try {
                // 直接调用 self.onmessage({data: parsedData})
                String script = "try { var _d = JSON.parse('" + data.replace("\\", "\\\\").replace("'", "\\'") + "'); if (self.onmessage) { self.onmessage({ data: _d }); } } catch(e) { console.error('[Worker] 消息处理异常:', e); }";
                worker.context.executeVoidScript("worker-msg-" + workerId + ".js", script);
                Log.d(TAG, "Worker 消息发送成功: " + workerId);
            } catch (Exception e) {
                Log.e(TAG, "Worker 消息发送失败: " + workerId, e);
            }
        });
    }

    /**
     * 终止 Worker
     */
    public void terminate(String workerId) {
        WorkerContext worker = workers.remove(workerId);
        if (worker == null) {
            Log.w(TAG, "terminate: Worker 不存在 " + workerId);
            return;
        }

        workerExecutor.execute(() -> {
            try {
                worker.context.executeVoidScript("worker-terminate.js", "if (self.onterminate) { self.onterminate(); }");
            } catch (Exception e) {
                // ignore
            }
            worker.close();
            Log.d(TAG, "Worker 已终止: " + workerId);
        });
    }

    /**
     * 获取 Worker 数量
     */
    public int getWorkerCount() {
        return workers.size();
    }

    /**
     * 销毁所有 Worker
     */
    public void terminateAll() {
        for (String workerId : new HashMap<>(workers).keySet()) {
            terminate(workerId);
        }
    }

    /**
     * 加载 Worker 脚本
     */
    private String loadWorkerScript(String path) {
        if (scriptCache.containsKey(path)) {
            return scriptCache.get(path);
        }

        try {
            InputStream is = com.skygrass.lightskiff.MainActivity.getAppContext().getAssets().open(path);
            byte[] buffer = new byte[is.available()];
            is.read(buffer);
            is.close();
            String script = new String(buffer, StandardCharsets.UTF_8);
            scriptCache.put(path, script);
            Log.d(TAG, "Worker 脚本加载: " + path);
            return script;
        } catch (Exception e) {
            Log.e(TAG, "Worker 脚本加载失败: " + path, e);
            return null;
        }
    }

    /**
     * 构建 Worker API 脚本（逐块独立注入，每块最小化，精确错误定位）
     * 注意：每块脚本必须完全自包含、语法正确，不依赖其他块的变量
     */
    private String[] buildWorkerAPIScripts(String workerId) {
        return new String[] {
            // 块 0: 全局对象引用 + console polyfill
            "var _g = typeof globalThis !== 'undefined' ? globalThis : this; " +
            "if (typeof _g.console === 'undefined') { _g.console = { log: function(){}, error: function(){}, warn: function(){} }; }",

            // 块 1: self / worker 全局对象（Web Worker 标准）
            "var _s = { workerId: '" + workerId + "', onmessage: null, onterminate: null }; " +
            "_s.postMessage = function(data) { if (typeof this.onmessage === 'function') { this.onmessage({ data: data }); } }; " +
            "_s.close = function() { if (typeof this.onterminate === 'function') { this.onterminate(); } }; " +
            "self = _s; worker = _s; _g.self = _s; _g.worker = _s;",

            // 块 2: setTimeout / setInterval polyfill
            "var _tt = {}; var _ti = 0; " +
            "function _st(fn, ms) { var id = ++_ti; _tt[id] = fn; return id; } " +
            "function _ct(id) { delete _tt[id]; } " +
            "_g.setTimeout = _st; _g.clearTimeout = _ct; _g.setInterval = _st; _g.clearInterval = _ct; " +
            "setTimeout = _st; clearTimeout = _ct; setInterval = _st; clearInterval = _ct;",

            // 块 3: wx API（限制性，仅允许通用 API）
            "_g.wx = { setTimeout: _st, clearTimeout: _ct, setInterval: _st, clearInterval: _ct, console: _g.console, Worker: function() { throw new Error('禁止在 Worker 内创建 Worker'); } };",

            // 块 4: 日志
            "_g.console.log('[Worker-" + workerId + "] ready');"
        };
    }

    /**
     * 设置消息监听器
     */
    public void setWorkerMessageListener(WorkerMessageListener listener) {
        this.messageListener = listener;
    }

    /**
     * Worker 消息监听器接口
     */
    public interface WorkerMessageListener {
        void onMessage(String workerId, String data);
    }

    /**
     * Worker 回调接口
     */
    public interface WorkerCallback {
        void onSuccess(String workerId);
        void onError(String error);
    }

    /**
     * Worker 上下文
     */
    static class WorkerContext {
        public final String id;
        public final QuickJS runtime;
        public final JSContext context;
        public final String scriptPath;

        WorkerContext(String id, QuickJS runtime, JSContext context, String scriptPath) {
            this.id = id;
            this.runtime = runtime;
            this.context = context;
            this.scriptPath = scriptPath;
        }

        void close() {
            try {
                context.close();
                runtime.close();
            } catch (Exception e) {
                Log.e(TAG, "WorkerContext.close 异常: " + id, e);
            }
        }
    }
}
