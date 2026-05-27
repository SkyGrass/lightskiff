// 页面管理器 __pageManager
var __pageManager = (function() {
    var pages = {};
    return {
        register: function(pageId, page) {
            pages[pageId] = page;
            console.log('__pageManager.register: ' + pageId + ', methods=' + Object.keys(page).join(','));
        },
        get: function(pageId) {
            return pages[pageId];
        },
        call: function(pageId, method, args) {
            console.log('__pageManager.call: pageId=' + pageId + ', method=' + method + ', args=' + JSON.stringify(args));
            var page = pages[pageId];
            if (!page) {
                console.error('__pageManager.call: 页面不存在 pageId=' + pageId);
                return;
            }
            
            // 直接方法调用
            if (typeof page[method] === 'function') {
                try {
                    var result = page[method].apply(page, args || []);
                    console.log('__pageManager.call: 成功 pageId=' + pageId + ', method=' + method);
                    return result;
                } catch(e) {
                    console.error('__pageManager.call: 方法执行异常 pageId=' + pageId + ', method=' + method + ', error=' + e);
                    throw e;
                }
            }
            
            // Fallback: 如果有 onViewEvent，调用它
            if (typeof page.onViewEvent === 'function') {
                try {
                    console.log('__pageManager.call: 方法不存在，回调到 onViewEvent, method=' + method);
                    var param = (args && args.length > 0) ? args[0] : null;
                    return page.onViewEvent(method, param);
                } catch(e) {
                    console.error('__pageManager.call: onViewEvent 执行异常 pageId=' + pageId + ', error=' + e);
                }
            }
            
            console.error('__pageManager.call: 方法不存在 pageId=' + pageId + ', method=' + method + 
                ', 可用方法: ' + Object.keys(page).filter(function(k) { return typeof page[k] === 'function'; }).join(','));
        },
        pages: pages
    };
})();

console.log('✅ page-manager.js loaded');