package com.skygrass.lightskiff.core.worker;

import android.util.Log;

import com.skygrass.lightskiff.core.cons.Cons;

/**
 * Worker Bridge - 供 JS（QuickJS）调用的 Native 接口
 *
 * 注意：这不是 WebView 的 JavascriptInterface，而是供 QuickJS 直接调用的接口
 */
public class WorkerBridge {

    private static final String TAG = Cons.TAG;

    @android.webkit.JavascriptInterface
    public void createWorker(String scriptPath, String callbackId) {
        Log.d(TAG, "createWorker: script=" + scriptPath + ", callbackId=" + callbackId);

        WorkerManager.getInstance().createWorker(scriptPath, new WorkerManager.WorkerCallback() {
            @Override
            public void onSuccess(String workerId) {
                Log.d(TAG, "Worker 创建成功: " + workerId);
                executeJSCallback(callbackId, true, workerId, null);
            }

            @Override
            public void onError(String error) {
                Log.e(TAG, "Worker 创建失败: " + error);
                executeJSCallback(callbackId, false, null, error);
            }
        });
    }

    @android.webkit.JavascriptInterface
    public void postMessage(String workerId, String data) {
        Log.d(TAG, "postMessage: workerId=" + workerId + ", data=" + data);
        WorkerManager.getInstance().postMessage(workerId, data);
    }

    @android.webkit.JavascriptInterface
    public void terminate(String workerId) {
        Log.d(TAG, "terminate: workerId=" + workerId);
        WorkerManager.getInstance().terminate(workerId);
    }

    @android.webkit.JavascriptInterface
    public int getWorkerCount() {
        return WorkerManager.getInstance().getWorkerCount();
    }

    @android.webkit.JavascriptInterface
    public int getMaxWorkers() {
        return WorkerManager.MAX_WORKERS_PER_APP;
    }

    /**
     * 执行 JS 回调
     */
    private void executeJSCallback(String callbackId, boolean success, String workerId, String error) {
        try {
            String script;
            // 安全转义所有字符串参数
            String safeCallbackId = callbackId != null ? callbackId.replace("\\", "\\\\").replace("'", "\\'") : "";
            String safeWorkerId = workerId != null ? workerId.replace("\\", "\\\\").replace("'", "\\'") : "null";
            String safeError = error != null ? error.replace("\\", "\\\\").replace("'", "\\'") : "unknown";

            if (success) {
                script = "try { if (globalThis.__workerCallback && globalThis.__workerCallback['" + safeCallbackId + "']) { " +
                        "globalThis.__workerCallback['" + safeCallbackId + "']('" + safeWorkerId + "'); " +
                        "delete globalThis.__workerCallback['" + safeCallbackId + "']; } } catch(e) { console.error('[WorkerBridge] 回调执行异常:', e); }";
            } else {
                script = "try { if (globalThis.__workerCallback && globalThis.__workerCallback['" + safeCallbackId + "']) { " +
                        "globalThis.__workerCallback['" + safeCallbackId + "'](new Error('" + safeError + "')); " +
                        "delete globalThis.__workerCallback['" + safeCallbackId + "']; } } catch(e) { console.error('[WorkerBridge] 回调执行异常:', e); }";
            }

            com.skygrass.lightskiff.core.LogicEngine engine =
                com.skygrass.lightskiff.core.service.AppServices.getInstance().getLogicEngine();
            if (engine != null) {
                engine.evaluateScript(script, "worker-callback.js");
            }
        } catch (Exception e) {
            Log.e(TAG, "executeJSCallback 异常", e);
        }
    }
}
