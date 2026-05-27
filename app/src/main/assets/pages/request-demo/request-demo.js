({
    data: {
        title: '网络请求演示',
        isLoading: false,
        result: null,
        error: null,
        history: [],
        customUrl: 'https://jsonplaceholder.typicode.com/posts/1',
        method: 'GET'
    },
    onLoad: function() {
        wx.setNavigationBarTitle({ title: '网络请求' });
    },
    getParams: function(param) {
        return typeof param === 'string' ? JSON.parse(param) : (param || {});
    },
    onViewEvent: function(event, param) {
        var params = this.getParams(param);
        switch(event) {
            case 'onUrlInput':
                this.data.customUrl = params.value || '';
                MiniAppBridge.setData(this.pageId, JSON.stringify(this.data));
                break;
            case 'sendRequest':
                this.doSendRequest();
                break;
            case 'usePreset':
                this.doUsePreset(params.url, params.method);
                break;
        }
    },
    doSendRequest: function() {
        if (this.data.isLoading) return;

        var url = this.data.customUrl.trim();
        if (!url) {
            wx.showToast({ title: '请输入 URL', icon: 'none' });
            return;
        }

        this.data.isLoading = true;
        this.data.result = null;
        this.data.error = null;
        MiniAppBridge.setData(this.pageId, JSON.stringify(this.data));
        wx.showLoading({ title: '请求中...' });

        var self = this;
        wx.request({
            url: url,
            method: this.data.method,
            header: {
                'Content-Type': 'application/json'
            },
            success: function(res) {
                self.data.result = JSON.stringify(res.data, null, 2);
                self.data.history.unshift({
                    time: new Date().toLocaleTimeString(),
                    url: url,
                    status: res.statusCode
                });
                if (self.data.history.length > 10) self.data.history.pop();
                wx.showToast({ title: '请求成功', icon: 'success' });
            },
            fail: function(err) {
                self.data.error = err.errMsg || JSON.stringify(err);
                wx.showToast({ title: '请求失败', icon: 'none' });
            },
            complete: function() {
                self.data.isLoading = false;
                wx.hideLoading();
                MiniAppBridge.setData(self.pageId, JSON.stringify(self.data));
            }
        });
    },
    doUsePreset: function(url, method) {
        this.data.customUrl = url;
        this.data.method = method;
        MiniAppBridge.setData(this.pageId, JSON.stringify(this.data));
        this.doSendRequest();
    }
})
