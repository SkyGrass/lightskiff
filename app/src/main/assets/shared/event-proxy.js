// assets/shared/event-proxy.js
(function() {
    if (window.__eventProxyInjected) return;
    window.__eventProxyInjected = true;

    // 注入当前页面的 pageId，供日志使用
    var PAGE_ID = '__PAGE_ID__';

    var EVENTS = ['click', 'input', 'change', 'longpress'];

    // 收集元素的所有 data-* 属性作为参数
    function getParams(el, e) {
        try {
            // 优先使用 data-params JSON
            var paramsAttr = el.dataset.params;
            if (paramsAttr) return paramsAttr;

            // 收集所有 data-* 属性（排除 params 和 paramKey）
            var params = {};
            for (var key in el.dataset) {
                if (key !== 'params' && key !== 'paramKey' && key !== 'event') {
                    var val = el.dataset[key];
                    // 确保值是字符串，避免 undefined
                    params[key] = (val !== undefined && val !== null) ? String(val) : '';
                }
            }

            // 如果有 paramKey，从事件源获取对应值
            var paramKey = el.dataset.paramKey;
            if (paramKey && e && e.target) {
                if (paramKey === 'value') params.value = e.target.value || '';
                if (paramKey === 'checked') params.checked = e.target.checked;
            }

            // 如果没有收集到任何参数，返回空对象
            var keys = Object.keys(params);
            if (keys.length === 0) {
                return '{}';
            }
            return JSON.stringify(params);
        } catch(err) {
            console.error('[事件代理] getParams 异常:', err);
            return '{}';
        }
    }

    function handleEvent(e) {
        var target = e.target.closest('[data-event]');
        if (!target) return;
        if (e.__eventProxyProcessed) return;
        e.__eventProxyProcessed = true;

        var eventName = target.dataset.event;
        if (!eventName) {
            console.warn('[事件代理] eventName 为空');
            return;
        }
        
        var params;
        try {
            params = getParams(target, e);
            console.log('[事件代理] 事件: ' + eventName + ', 参数: ' + params);
        } catch(err) {
            console.error('[事件代理] getParams 异常:', err);
            params = '{}';
        }

        if (window.NativeBridge && typeof window.NativeBridge.call === 'function') {
            try {
                window.NativeBridge.call(eventName, params);
                e.preventDefault();
            } catch(err) {
                console.error('[事件代理] NativeBridge.call 异常:', err);
            }
        } else {
            console.error('[事件代理] NativeBridge 不可用');
        }
    }

    EVENTS.forEach(function(type) {
        document.addEventListener(type, handleEvent, false);
    });

    console.log('[事件代理] WebView 注入成功, pageId=' + PAGE_ID);
})();