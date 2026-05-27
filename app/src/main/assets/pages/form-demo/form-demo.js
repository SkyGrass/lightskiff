({
    data: {
        title: '表单交互演示',
        username: '',
        password: '',
        gender: '0',
        hobby: [],
        agree: false,
        sliderValue: 50,
        switchChecked: false,
        stepperValue: 1,
        result: null,
        showResult: false
    },
    onLoad: function() {
        wx.setNavigationBarTitle({ title: '表单演示' });
    },
    getParams: function(param) {
        return typeof param === 'string' ? JSON.parse(param) : (param || {});
    },
    onViewEvent: function(event, param) {
        var params = this.getParams(param);
        switch(event) {
            case 'onUsernameInput':
                this.data.username = params.value || '';
                MiniAppBridge.setData(this.pageId, JSON.stringify(this.data));
                break;
            case 'onPasswordInput':
                this.data.password = params.value || '';
                MiniAppBridge.setData(this.pageId, JSON.stringify(this.data));
                break;
            case 'onGenderChange':
                // 获取选中的 radio 值
                var radios = document.querySelectorAll('input[name="gender"]:checked');
                if (radios.length > 0) {
                    this.data.gender = radios[0].value;
                }
                MiniAppBridge.setData(this.pageId, JSON.stringify(this.data));
                break;
            case 'onHobbyChange':
                // 获取所有选中的 checkbox
                var checkboxes = document.querySelectorAll('input[type="checkbox"]:checked');
                var hobbies = [];
                checkboxes.forEach(function(cb) {
                    hobbies.push(cb.value);
                });
                this.data.hobby = hobbies;
                MiniAppBridge.setData(this.pageId, JSON.stringify(this.data));
                break;
            case 'onSliderChange':
                this.data.sliderValue = parseInt(params.value) || 0;
                MiniAppBridge.setData(this.pageId, JSON.stringify(this.data));
                break;
            case 'onSwitchChange':
                this.data.switchChecked = params.checked === true || params.checked === 'true';
                MiniAppBridge.setData(this.pageId, JSON.stringify(this.data));
                break;
            case 'onStepperChange':
                if (params.action === 'plus') {
                    this.data.stepperValue = Math.min(this.data.stepperValue + 1, 99);
                } else {
                    this.data.stepperValue = Math.max(this.data.stepperValue - 1, 1);
                }
                MiniAppBridge.setData(this.pageId, JSON.stringify(this.data));
                break;
            case 'onAgreeChange':
                this.data.agree = params.checked === true || params.checked === 'true';
                MiniAppBridge.setData(this.pageId, JSON.stringify(this.data));
                break;
            case 'submitForm':
                this.doSubmitForm();
                break;
            case 'resetForm':
                this.doResetForm();
                break;
        }
    },
    doSubmitForm: function() {
        if (!this.data.username) {
            wx.showToast({ title: '请输入用户名', icon: 'none' });
            return;
        }
        if (!this.data.password) {
            wx.showToast({ title: '请输入密码', icon: 'none' });
            return;
        }
        if (!this.data.agree) {
            wx.showToast({ title: '请同意用户协议', icon: 'none' });
            return;
        }
        var self = this;
        wx.showLoading({ title: '提交中...' });
        setTimeout(function() {
            wx.hideLoading();
            self.data.result = {
                username: self.data.username,
                gender: self.data.gender === '1' ? '男' : '女',
                hobby: self.data.hobby.join(', ') || '无',
                sliderValue: self.data.sliderValue,
                switchChecked: self.data.switchChecked ? '开启' : '关闭',
                stepperValue: self.data.stepperValue
            };
            self.data.showResult = true;
            MiniAppBridge.setData(self.pageId, JSON.stringify(self.data));
            wx.showToast({ title: '提交成功', icon: 'success' });
        }, 500);
    },
    doResetForm: function() {
        this.data = {
            title: '表单交互演示',
            username: '',
            password: '',
            gender: '0',
            hobby: [],
            agree: false,
            sliderValue: 50,
            switchChecked: false,
            stepperValue: 1,
            result: null,
            showResult: false
        };
        MiniAppBridge.setData(this.pageId, JSON.stringify(this.data));
        wx.showToast({ title: '已重置', icon: 'success' });
    }
})
