 ({
    data: {
        title: '详情页',
        content: '商品详情',
        id: null,
        isDetail:true
    },
    onLoad: function(params) {
        console.log('详情页 onLoad', params);
        if (params && params.id) {
            this.data.id = params.id;
            this.data.content = '商品ID: ' + params.id;
        }
        wx.setNavigationBarTitle({ title: this.data.content })
    },
    goBack:function(){
        MiniAppBridge.navigateBack();
    },
    onViewEvent: function(event, param) {
        if (event === 'click') {
        }
    }
})