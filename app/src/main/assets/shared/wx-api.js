// ========== 网络请求 API ==========
var global = globalThis || this;
global.__requestCallbacks = global.__requestCallbacks || {};

var wx = global.wx = global.wx || {};

wx.request = function(options) {
    var requestId = 'req_' + Date.now() + '_' + Math.random().toString(36).substr(2);
    global.__requestCallbacks[requestId] = {
        success: options.success,
        fail: options.fail,
        complete: options.complete
    };
    MiniAppBridge.request(requestId, JSON.stringify(options));
};

// 响应处理函数（供 Native 调用）
global.__handleRequestResponse = function(requestId, responseJson) {
    var cb = global.__requestCallbacks[requestId];
    if (!cb) {
        console.error('请求回调未找到:', requestId);
        return;
    }
    try {
        var res = JSON.parse(responseJson);
        var isSuccess = res.statusCode >= 200 && res.statusCode < 300;
        if (isSuccess && cb.success) cb.success(res);
        else if (!isSuccess && cb.fail) cb.fail(res);
        if (cb.complete) cb.complete(res);
    } catch(e) {
        console.error('响应处理失败', e);
        cb.fail(e);
    } finally {
        delete global.__requestCallbacks[requestId];
    }
};

// ========== 反馈 API ==========
wx.showLoading = function(options) {
    options = options || {};
    MiniAppBridge.showLoading(options.title || '加载中');
};

wx.hideLoading = function() {
    MiniAppBridge.hideLoading();
};

wx.showToast = function(options) {
    options = options || {};
    MiniAppBridge.showToast(options.title || '', options.icon || 'success', options.duration || 1500);
};

wx.hideToast = function() {
    MiniAppBridge.hideToast();
};

// 可继续扩展其他 API...

// ========== 存储 API ==========
wx.setStorage = function(options) {
    options = options || {};
    var key = options.key;
    var data = options.data;
    // 将数据序列化为 JSON 字符串（可扩展支持更多类型）
    var value = JSON.stringify(data);
    MiniAppBridge.setStorage(key, value);
    if (options.success) options.success();
    if (options.complete) options.complete();
};

wx.getStorage = function(options) {
    options = options || {};
    var key = options.key;
    var valueStr = MiniAppBridge.getStorage(key);
    var data = null;
    try {
        data = JSON.parse(valueStr);
    } catch(e) {
        data = valueStr; // 非 JSON 字符串原样返回
    }
    if (options.success) options.success({ data: data });
    if (options.complete) options.complete();
};

wx.removeStorage = function(options) {
    options = options || {};
    var key = options.key;
    MiniAppBridge.removeStorage(key);
    if (options.success) options.success();
    if (options.complete) options.complete();
};

wx.clearStorage = function(options) {
    options = options || {};
    MiniAppBridge.clearStorage();
    if (options.success) options.success();
    if (options.complete) options.complete();
};


// ========== 导航栏 API ==========
wx.setNavigationBarTitle = function(options) {
    options = options || {};
    var title = options.title || '';
    MiniAppBridge.setNavigationBarTitle(title);
    if (options.success) options.success();
    if (options.complete) options.complete();
};

wx.setNavigationBarColor = function(options) {
    options = options || {};
    var frontColor = options.frontColor || '#ffffff';
    var backgroundColor = options.backgroundColor || '#07c160';
    // 注意：微信小程序支持 frontColor 和 backgroundColor，这里简化只设置背景
    MiniAppBridge.setNavigationBarColor(backgroundColor);
    if (options.success) options.success();
    if (options.complete) options.complete();
};

// ========== Worker API ==========
// Worker 实例存储
global.__workerInstances = global.__workerInstances || {};
global.__workerCallback = global.__workerCallback || {};
global.__workerIdCounter = global.__workerIdCounter || 0;

/**
 * 创建 Worker
 * @param {Object} options
 * @param {String} options.scriptWorker - Worker 脚本路径
 * @param {Function} [options.onMessage] - 收到 Worker 消息的回调
 * @returns {Worker} Worker 实例
 */
wx.createWorker = function(options) {
    options = options || {};
    var scriptWorker = options.scriptWorker;

    if (!scriptWorker) {
        console.error('wx.createWorker: scriptWorker 参数必填');
        return null;
    }

    // 生成回调 ID
    var callbackId = 'worker_cb_' + (++global.__workerIdCounter);

    // 创建 Promise 风格的回调
    var workerPromise = new Promise(function(resolve, reject) {
        global.__workerCallback[callbackId] = function(workerId) {
            // 创建成功
            console.log('Worker 创建成功, ID:', workerId);

            // 创建 Worker 实例对象
            var worker = new WorkerInstance(workerId);
            global.__workerInstances[workerId] = worker;

            // 如果有 onMessage 回调，注册它
            if (options.onMessage) {
                worker.onMessage(options.onMessage);
            }

            resolve(worker);
        };

        // 创建失败
        setTimeout(function() {
            if (global.__workerCallback[callbackId]) {
                delete global.__workerCallback[callbackId];
                reject(new Error('Worker 创建超时'));
            }
        }, 5000);
    });

    // 调用 Native 创建 Worker
    WorkerBridge.createWorker(scriptWorker, callbackId);

    // 返回 Promise（兼容同步调用）
    // 注意：实际返回 Worker 实例，但创建是异步的
    // 微信小程序的 wx.createWorker 返回 Promise
    return workerPromise;
};

/**
 * Worker 实例类
 */
function WorkerInstance(workerId) {
    this.workerId = workerId;
    this._onMessage = null;

    // 存储实例引用
    global.__workerInstances[workerId] = this;
}

/**
 * 发送消息到 Worker
 */
WorkerInstance.prototype.postMessage = function(data) {
    var messageData = typeof data === 'object' ? JSON.stringify(data) : String(data);
    WorkerBridge.postMessage(this.workerId, messageData);
};

/**
 * 注册消息回调
 */
WorkerInstance.prototype.onMessage = function(callback) {
    this._onMessage = callback;
};

/**
 * 监听 Worker 错误
 */
WorkerInstance.prototype.onError = function(callback) {
    this._onError = callback;
};

/**
 * 终止 Worker
 */
WorkerInstance.prototype.terminate = function() {
    WorkerBridge.terminate(this.workerId);
    delete global.__workerInstances[this.workerId];
    console.log('Worker 已终止:', this.workerId);
};

/**
 * Worker 内部调用 - 收到主线程消息
 * 由 Native 桥接调用
 */
global.__onWorkerMessage = function(workerId, data) {
    var worker = global.__workerInstances[workerId];
    if (worker && worker._onMessage) {
        try {
            var parsedData = JSON.parse(data);
            worker._onMessage(parsedData);
        } catch(e) {
            worker._onMessage(data);
        }
    }
};

/**
 * 获取当前 Worker 数量
 */
wx.getWorkerCount = function() {
    return WorkerBridge.getWorkerCount();
};

/**
 * 获取最大 Worker 数量
 */
wx.getMaxWorkerCount = function() {
    return WorkerBridge.getMaxWorkers();
};

console.log('✅ wx-api.js loaded with Worker support');