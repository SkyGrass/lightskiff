({
    data: {
        title: 'Worker 演示',
        subtitle: '多线程数据处理',
        logs: [],
        result: '',
        isProcessing: false,
        workerCount: 0,
        maxWorkers: 3
    },
    worker: null,

    onLoad: function(params, pageId) {
        console.log('Worker 演示页面加载');
        wx.setNavigationBarTitle({ title: 'Worker 多线程' });

        // 获取 Worker 信息
        this.updateWorkerInfo();
    },

    // 创建 Worker
    createWorker: function() {
        var self = this;

        if (this.worker) {
            wx.showToast({ title: 'Worker 已存在', icon: 'none' });
            return;
        }

        wx.showLoading({ title: '创建 Worker...' });

        // 创建数据处理 Worker
        wx.createWorker({
            scriptWorker: 'workers/data-processor.js',
            onMessage: function(data) {
                console.log('[页面] 收到 Worker 消息:', data);
                self.handleWorkerMessage(data);
            }
        }).then(function(worker) {
            wx.hideLoading();
            self.worker = worker;
            self.updateWorkerInfo();
            self.addLog('Worker 创建成功: ' + worker.workerId);
            wx.showToast({ title: 'Worker 创建成功', icon: 'success' });
        }).catch(function(err) {
            wx.hideLoading();
            self.addLog('Worker 创建失败: ' + err.message);
            wx.showToast({ title: '创建失败', icon: 'none' });
        });
    },

    // 发送排序任务
    sendSortTask: function() {
        if (!this.worker) {
            wx.showToast({ title: '请先创建 Worker', icon: 'none' });
            return;
        }

        // 模拟大数据排序（不会阻塞 UI）
        var largeArray = [];
        for (var i = 0; i < 10000; i++) {
            largeArray.push(Math.floor(Math.random() * 100000));
        }

        this.addLog('发送排序任务，数组长度: ' + largeArray.length);
        this.setData({ isProcessing: true });

        this.worker.postMessage({
            type: 'sort',
            requestId: 'sort_' + Date.now(),
            payload: largeArray
        });
    },

    // 发送过滤任务
    sendFilterTask: function() {
        if (!this.worker) {
            wx.showToast({ title: '请先创建 Worker', icon: 'none' });
            return;
        }

        var items = [
            { id: 1, name: '苹果', category: '水果', price: 5 },
            { id: 2, name: '香蕉', category: '水果', price: 3 },
            { id: 3, name: '白菜', category: '蔬菜', price: 2 },
            { id: 4, name: '胡萝卜', category: '蔬菜', price: 4 },
            { id: 5, name: '牛肉', category: '肉类', price: 30 }
        ];

        this.addLog('发送过滤任务：筛选水果');
        this.setData({ isProcessing: true });

        this.worker.postMessage({
            type: 'filter',
            requestId: 'filter_' + Date.now(),
            payload: items,
            criteria: { category: '水果' }
        });
    },

    // 发送聚合任务
    sendAggregateTask: function() {
        if (!this.worker) {
            wx.showToast({ title: '请先创建 Worker', icon: 'none' });
            return;
        }

        var numbers = [10, 20, 30, 40, 50, 60, 70, 80, 90, 100];

        this.addLog('发送聚合任务：计算统计值');
        this.setData({ isProcessing: true });

        this.worker.postMessage({
            type: 'aggregate',
            requestId: 'agg_' + Date.now(),
            payload: numbers
        });
    },

    // 发送心跳
    sendPing: function() {
        if (!this.worker) {
            wx.showToast({ title: '请先创建 Worker', icon: 'none' });
            return;
        }

        this.addLog('发送心跳检测...');
        this.worker.postMessage({ type: 'ping', timestamp: Date.now() });
    },

    // 终止 Worker
    terminateWorker: function() {
        if (!this.worker) {
            return;
        }

        this.worker.terminate();
        this.worker = null;
        this.addLog('Worker 已终止');
        this.updateWorkerInfo();
        wx.showToast({ title: 'Worker 已终止', icon: 'success' });
    },

    // 处理 Worker 返回的消息
    handleWorkerMessage: function(data) {
        var self = this;
        this.setData({ isProcessing: false });

        switch(data.type) {
            case 'sort_result':
                var preview = data.result.slice(0, 10);
                this.addLog('排序完成，前10个: ' + preview.join(', '));
                this.setData({ result: '排序结果 (前10个): ' + preview.join(', ') + '...' });
                break;

            case 'filter_result':
                var names = data.result.map(function(item) { return item.name; });
                this.addLog('过滤完成，结果: ' + names.join(', '));
                this.setData({ result: '过滤结果: ' + names.join(', ') });
                break;

            case 'aggregate_result':
                var agg = data.result;
                this.addLog('聚合完成: 和=' + agg.sum + ', 平均=' + agg.avg.toFixed(2));
                this.setData({
                    result: '统计: 和=' + agg.sum + ', 平均=' + agg.avg.toFixed(2) +
                            ', 最小=' + agg.min + ', 最大=' + agg.max
                });
                break;

            case 'pong':
                var latency = Date.now() - (data.timestamp || 0);
                this.addLog('心跳响应，延迟: ' + latency + 'ms');
                this.setData({ result: '心跳正常，延迟: ' + latency + 'ms' });
                break;
        }
    },

    // 添加日志
    addLog: function(message) {
        var logs = this.data.logs || [];
        var timestamp = new Date().toLocaleTimeString();
        logs.unshift({ time: timestamp, msg: message });
        if (logs.length > 10) {
            logs.pop();
        }
        this.setData({ logs: logs });
    },

    // 更新 Worker 信息
    updateWorkerInfo: function() {
        var self = this;
        try {
            var count = wx.getWorkerCount();
            var max = wx.getMaxWorkerCount();
            self.setData({ workerCount: count || 0, maxWorkers: max || 3 });
        } catch(e) {
            self.setData({ workerCount: 0, maxWorkers: 3 });
        }
    },

    // 页面卸载时清理
    onUnload: function() {
        if (this.worker) {
            this.worker.terminate();
            this.worker = null;
            console.log('页面卸载，Worker 已清理');
        }
    }
})
