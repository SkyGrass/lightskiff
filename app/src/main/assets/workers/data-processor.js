// Worker 示例：数据处理 Worker
// 这个 Worker 运行在独立线程，不会阻塞 UI

// self 是 Worker 内部的全局对象（类似 Web Worker）
console.log('[Worker] 数据处理 Worker 启动');

// 监听主线程消息
self.onmessage = function(event) {
    var data = event.data;
    console.log('[Worker] 收到消息:', JSON.stringify(data));

    // 根据消息类型处理
    switch(data.type) {
        case 'sort':
            // 执行排序任务
            var sorted = sortArray(data.payload);
            self.postMessage({
                type: 'sort_result',
                requestId: data.requestId,
                result: sorted
            });
            break;

        case 'filter':
            // 执行过滤任务
            var filtered = filterArray(data.payload, data.criteria);
            self.postMessage({
                type: 'filter_result',
                requestId: data.requestId,
                result: filtered
            });
            break;

        case 'aggregate':
            // 执行聚合计算
            var aggregated = aggregate(data.payload);
            self.postMessage({
                type: 'aggregate_result',
                requestId: data.requestId,
                result: aggregated
            });
            break;

        case 'ping':
            // 心跳检测
            self.postMessage({
                type: 'pong',
                timestamp: Date.now()
            });
            break;

        default:
            console.log('[Worker] 未知消息类型:', data.type);
    }
};

// 排序算法
function sortArray(arr) {
    if (!Array.isArray(arr)) return [];
    var sorted = arr.slice(); // 浅拷贝
    sorted.sort(function(a, b) {
        return a - b;
    });
    return sorted;
}

// 过滤算法
function filterArray(arr, criteria) {
    if (!Array.isArray(arr)) return [];
    return arr.filter(function(item) {
        if (typeof criteria === 'function') {
            return criteria(item);
        }
        if (typeof criteria === 'object') {
            for (var key in criteria) {
                if (item[key] !== criteria[key]) {
                    return false;
                }
            }
            return true;
        }
        return true;
    });
}

// 聚合计算
function aggregate(arr) {
    if (!Array.isArray(arr) || arr.length === 0) {
        return { sum: 0, avg: 0, min: 0, max: 0, count: 0 };
    }

    var sum = 0;
    var min = arr[0];
    var max = arr[0];

    for (var i = 0; i < arr.length; i++) {
        var val = Number(arr[i]) || 0;
        sum += val;
        if (val < min) min = val;
        if (val > max) max = val;
    }

    return {
        sum: sum,
        avg: sum / arr.length,
        min: min,
        max: max,
        count: arr.length
    };
}

// Worker 终止时的钩子
self.onterminate = function() {
    console.log('[Worker] Worker 即将终止');
};

console.log('[Worker] Worker 初始化完成，等待消息...');
