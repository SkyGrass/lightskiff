({
    data: {
        title: '首页',
        content: '这是首页',
        isList:true,
        list: [
            {id:1, name: '商品1', value: '¥100' },
            {id:2, name: '商品2', value: '¥200' }
        ]
    },
    onLoad: function(params, pageId) {
        console.log('首页 onLoad', params);
        console.error(this.pageId);
        this.pageId = pageId;  // 保存到实例，方便其他地方使用
        if (params && params.from) {
            this.data.content = '来自: ' + params.from;
        }
        wx.setNavigationBarTitle({ title: '新标题' })
    },
    onShow: function() {
        console.log('首页 onShow');
    },
    doRequest: function() {
         wx.request({
             url: 'https://api.github.com/repos/quickjs/quickjs',
             method: 'GET',
             header: {
                 'User-Agent': 'MiniAppContainer'
             },
             success: function(res) {
                 console.log('🎉 成功', res);
                 var starCount = res.data.stargazers_count;
                 // 更新视图
                 this.data.content = '⭐ stars: ' + starCount;
                 MiniAppBridge.setData(this.pageId, JSON.stringify(this.data));
             },
             fail: (err) => {
                 console.error(JSON.stringify(this));
                 console.error('❌ 失败22', this.pageId);

                 this.data.content = '请求失败: ' + err.errMsg;
                try {
                    MiniAppBridge.setData(this.pageId, JSON.stringify(this.data));
                } catch(e) {
                    console.error('setData 异常:', e);
                }
             }
         });
    },
    gotoDetail:function(param){
       MiniAppBridge.navigateTo('pages/detail/detail', JSON.stringify({ id: param }));
    }
})