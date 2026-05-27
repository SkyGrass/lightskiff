// assets/shared/page-wrapper.js
(function() {
     console.log('===== 开始加载页面: __PAGE_ID__ =====');

    var pageConfig;
    try {
        pageConfig = (function() {
            return __PAGE_JS_CODE__;
        })();
    } catch (e) {
        console.error('执行页面 JS 代码时出错:',JSON.stringify(e));
        return;
    }

    if (!pageConfig || typeof pageConfig !== 'object') {
        console.error('页面配置无效', pageConfig);
        return;
    }

    __pageManager.register('__PAGE_ID__', pageConfig);
    var page = __pageManager.get('__PAGE_ID__');
    if (!page) {
        console.error('页面注册失败');
        return;
    }

    page.pageId = '__PAGE_ID__';

    if (typeof page.onLoad === 'function') {
        try {
            var params = __PARAMS__;
            page.onLoad(params, page.pageId);
        } catch (e) {
            console.error('onLoad 执行异常:', e);
        }
    }

    if (typeof page.onShow === 'function') {
            try {
                var params = __PARAMS__;
                page.onShow(params, page.pageId);
            } catch (e) {
                console.error('onShow 执行异常:', e);
            }
    }

    if (page.data) {
        MiniAppBridge.setData(page.pageId, JSON.stringify(page.data));
        console.log('首次渲染 setData 已发送');
    }

    console.log('===== 页面加载完成: __PAGE_ID__ =====');
})();