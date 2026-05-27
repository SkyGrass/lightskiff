({
    data: {
        title: '生命周期演示',
        logs: [],
        counter: 0,
        isActive: true,
        tab: 'lifecycle'
    },
    onLoad: function(params, pageId) {
        this.pageId = pageId;
        this.addLog('onLoad', '页面加载时调用，可获取页面参数');
        wx.setNavigationBarTitle({ title: '生命周期演示' });
    },
    onShow: function() {
        this.data.isActive = true;
        this.addLog('onShow', '页面显示时调用');
        MiniAppBridge.setData(this.pageId, JSON.stringify(this.data));
    },
    onHide: function() {
        this.data.isActive = false;
        this.addLog('onHide', '页面隐藏时调用');
        MiniAppBridge.setData(this.pageId, JSON.stringify(this.data));
    },
    onUnload: function() {
        this.addLog('onUnload', '页面卸载时调用');
    },
    getParams: function(param) {
        return typeof param === 'string' ? JSON.parse(param) : (param || {});
    },
    onViewEvent: function(event, param) {
        var params = this.getParams(param);
        switch(event) {
            case 'switchTab':
                this.data.tab = params.tab || 'lifecycle';
                MiniAppBridge.setData(this.pageId, JSON.stringify(this.data));
                break;
            case 'clearLogs':
                this.doClearLogs();
                break;
            case 'triggerScroll':
                this.addLog('模拟滚动', '手动触发的滚动事件');
                MiniAppBridge.setData(this.pageId, JSON.stringify(this.data));
                break;
            case 'triggerBottom':
                this.addLog('模拟触底', '手动触发的触底事件');
                MiniAppBridge.setData(this.pageId, JSON.stringify(this.data));
                break;
            case 'navigateToOther':
                MiniAppBridge.navigateTo('pages/feature-list/feature-list', JSON.stringify({ from: 'lifecycle-demo' }));
                break;
        }
    },
    addLog: function(event, desc) {
        var time = new Date().toLocaleTimeString();
        this.data.logs.unshift({
            time: time,
            event: event,
            desc: desc,
            count: ++this.data.counter
        });
        if (this.data.logs.length > 20) this.data.logs.pop();
    },
    doClearLogs: function() {
        this.data.logs = [];
        this.data.counter = 0;
        MiniAppBridge.setData(this.pageId, JSON.stringify(this.data));
        wx.showToast({ title: '日志已清空', icon: 'success' });
    }
})
