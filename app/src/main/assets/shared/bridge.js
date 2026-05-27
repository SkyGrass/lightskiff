// 基础 polyfill
var global = globalThis || this;
var window = global;  // 让 QuickJS 中有 window 对象

// 控制台 polyfill（输出到 Native log）
var console = {
    log: function(msg) {
        if (typeof MiniAppBridge !== 'undefined' && MiniAppBridge._nativeLog) {
            MiniAppBridge._nativeLog(msg);
        }
    },
    error: function(msg) {
        if (typeof MiniAppBridge !== 'undefined' && MiniAppBridge._nativeLog) {
            MiniAppBridge._nativeLog('[ERROR] ' + msg);
        }
    },
    warn: function(msg) {
        if (typeof MiniAppBridge !== 'undefined' && MiniAppBridge._nativeLog) {
            MiniAppBridge._nativeLog('[WARN] ' + msg);
        }
    }
};

console.log('✅ bridge.js loaded');