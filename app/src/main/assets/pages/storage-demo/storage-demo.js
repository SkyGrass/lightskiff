({
    data: {
        title: '存储演示',
        inputKey: '',
        inputValue: '',
        storageList: [],
        log: []
    },
    onLoad: function() {
        this.refreshList();
        this.logEvent('onLoad');
    },
    onShow: function() {
        this.refreshList();
        this.logEvent('onShow');
    },
    onHide: function() {
        this.logEvent('onHide');
    },
    logEvent: function(event) {
        var time = new Date().toLocaleTimeString();
        this.data.log.unshift(time + ' - ' + event);
        if (this.data.log.length > 5) this.data.log.pop();
        MiniAppBridge.setData(this.pageId, JSON.stringify(this.data));
    },
    getParams: function(param) {
        return typeof param === 'string' ? JSON.parse(param) : (param || {});
    },
    onViewEvent: function(event, param) {
        var params = this.getParams(param);
        switch(event) {
            case 'onKeyInput':
                this.data.inputKey = params.value || '';
                MiniAppBridge.setData(this.pageId, JSON.stringify(this.data));
                break;
            case 'onValueInput':
                this.data.inputValue = params.value || '';
                MiniAppBridge.setData(this.pageId, JSON.stringify(this.data));
                break;
            case 'setStorage':
                this.doSetStorage();
                break;
            case 'getStorage':
                this.doGetStorage();
                break;
            case 'removeStorage':
                this.doRemoveStorage();
                break;
            case 'clearStorage':
                this.doClearStorage();
                break;
        }
    },
    doSetStorage: function() {
        var key = this.data.inputKey.trim();
        var value = this.data.inputValue.trim();
        if (!key) {
            wx.showToast({ title: '请输入 key', icon: 'none' });
            return;
        }
        wx.setStorage({
            key: key,
            data: value || '默认值',
            success: () => {
                wx.showToast({ title: '保存成功', icon: 'success' });
                this.refreshList();
            }
        });
    },
    doGetStorage: function() {
        var key = this.data.inputKey.trim();
        if (!key) {
            wx.showToast({ title: '请输入 key', icon: 'none' });
            return;
        }
        wx.getStorage({
            key: key,
            success: (res) => {
                wx.showToast({ title: '读取成功: ' + res.data, icon: 'none', duration: 2000 });
            },
            fail: () => {
                wx.showToast({ title: 'key 不存在', icon: 'none' });
            }
        });
    },
    doRemoveStorage: function() {
        var key = this.data.inputKey.trim();
        if (!key) {
            wx.showToast({ title: '请输入 key', icon: 'none' });
            return;
        }
        wx.removeStorage({
            key: key,
            success: () => {
                wx.showToast({ title: '删除成功', icon: 'success' });
                this.refreshList();
            }
        });
    },
    doClearStorage: function() {
        wx.showLoading({ title: '清空中...' });
        setTimeout(() => {
            wx.clearStorage({
                success: () => {
                    wx.hideLoading();
                    wx.showToast({ title: '已清空全部', icon: 'success' });
                    this.refreshList();
                }
            });
        }, 300);
    },
    refreshList: function() {
        this.data.storageList = [
            { key: 'user_name', value: '示例数据' },
            { key: 'last_login', value: '2026-03-31' },
            { key: 'theme', value: 'dark' }
        ];
        MiniAppBridge.setData(this.pageId, JSON.stringify(this.data));
    }
})
