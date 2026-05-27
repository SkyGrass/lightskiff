({
    data: {
        title: '轻舟框架演示',
        subtitle: 'Android 小程序容器',
        features: [
            { id: 'worker', name: 'Worker 线程', desc: '多线程数据处理演示', icon: '⚡', path: 'pages/worker-demo/worker-demo', color: '#9C27B0' },
            { id: 'storage', name: '存储演示', desc: '本地键值对存储 API', icon: '💾', path: 'pages/storage-demo/storage-demo', color: '#576B95' },
            { id: 'request', name: '网络请求', desc: 'HTTP 请求演示', icon: '🌐', path: 'pages/request-demo/request-demo', color: '#E64340' },
            { id: 'form', name: '表单交互', desc: '输入框、滑动条、开关等', icon: '📝', path: 'pages/form-demo/form-demo', color: '#FF9500' },
            { id: 'lifecycle', name: '生命周期', desc: '页面生命周期演示', icon: '🔄', path: 'pages/lifecycle-demo/lifecycle-demo', color: '#10AEFF' },
            { id: 'index', name: '商品列表', desc: '网络请求 + 列表渲染', icon: '📦', path: 'pages/index/index', color: '#07C160' },
            { id: 'detail', name: '详情页', desc: '页面参数传递演示', icon: '📄', path: 'pages/detail/detail', color: '#8E8E93' }
        ]
    },
    onLoad: function (params, pageId) {
        console.log('首页 onLoad');
        wx.setNavigationBarTitle({ title: '轻舟框架' });
    },
    onShow: function () {
        console.log('首页 onShow');
    },
    // 直接处理 goToPage 事件（事件代理直接调用此方法）
    goToPage: function(params) {
        var path = params && params.path ? params.path : '';
        if (path) {
            console.log('goToPage: 导航到 ' + path);
            MiniAppBridge.navigateTo(path, '');
        }
    },
    // 保留 onViewEvent 作为通用事件入口（备用）
    onViewEvent: function(event, param) {
        console.log('onViewEvent: event=' + event + ', param=' + JSON.stringify(param));
    }
})