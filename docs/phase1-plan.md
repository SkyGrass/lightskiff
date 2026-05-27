# LightSkiff 第一阶段改造计划

> 目标：将 LightSkiff 打造成真正可用的微信小程序容器框架
> 预计工期：2-3 周
> 优先级：🔴 高 | 🟡 中 | 🟢 低

---

## 模块一：Worker 线程支持 🔴 高

### 1.1 现状分析
- 当前：单 QuickJS Runtime，所有页面 JS 在同一线程执行
- 问题：复杂计算（如长列表排序、JSON解析大文件）会阻塞UI

### 1.2 目标
支持微信小程序 Worker API，实现逻辑层多线程

### 1.3 实施方案

```
┌─────────────────────────────────────────────────────────────┐
│                     Main Thread (UI)                        │
│  ┌─────────────┐    ┌─────────────┐    ┌─────────────┐    │
│  │ Page JS A   │    │ Page JS B   │    │ Page JS C   │    │
│  │ (QuickJS-1) │    │ (QuickJS-2) │    │ (QuickJS-3) │    │
│  └─────────────┘    └─────────────┘    └─────────────┘    │
└─────────────────────────────────────────────────────────────┘
                              ↕ postMessage
┌─────────────────────────────────────────────────────────────┐
│                   Worker Thread Pool                        │
│  ┌─────────────┐    ┌─────────────┐                        │
│  │ Worker #1   │    │ Worker #2   │    ...                 │
│  │ (独立VM)    │    │ (独立VM)    │                        │
│  └─────────────┘    └─────────────┘                        │
└─────────────────────────────────────────────────────────────┘
```

### 1.4 实施步骤

| 步骤 | 任务 | 文件变更 | 工期 |
|------|------|---------|------|
| 1 | 创建 WorkerManager 类 | 新增 `core/worker/WorkerManager.java` | 1天 |
| 2 | 实现 Worker Runtime 池 | WorkerManager 使用线程池管理 | 1天 |
| 3 | 实现 Worker 通信协议 | postMessage / onMessage / terminate | 1天 |
| 4 | 实现 Worker API | `wx.createWorker()` / `worker.postMessage()` | 1天 |
| 5 | Worker 内置 API | 限制性 wx API（无 UI 操作） | 0.5天 |
| 6 | 单元测试 | Worker 通信测试 | 0.5天 |

### 1.5 关键代码结构

```java
// 1. WorkerManager.java
public class WorkerManager {
    private final ExecutorService workerPool;
    private final Map<String, WorkerContext> workers;
    
    public String createWorker(String scriptPath);
    public void postMessage(String workerId, String data);
    public void terminate(String workerId);
}

// 2. WorkerContext.java
public class WorkerContext {
    private QuickJS workerRuntime;
    private JSContext workerContext;
    private String workerId;
    private MessageQueue messageQueue;
}

// 3. wx-api.js 新增
wx.createWorker = function(options) {
    // 调用 NativeBridge.createWorker(scriptPath)
}
```

### 1.6 约束条件
- Worker 内禁止调用：setData、navigateTo、showToast 等UI相关API
- Worker 数量限制：每个小程序最多 3 个 Worker
- Worker 脚本必须位于 `/workers/` 目录

---

## 模块二：分包加载机制 🔴 高

### 2.1 现状分析
- 当前：所有页面打包在 assets/pages/ 下
- 问题：包体积无法控制，无法实现按需加载

### 2.2 目标
支持主包 + 分包，实现小程序包体积控制和按需加载

### 2.3 app.json 配置扩展

```json
{
  "pages": [
    "pages/index/index",
    "pages/detail/detail"
  ],
  "subPackages": [
    {
      "root": "pages/sub-package-a",
      "pages": [
        "pages/games/game-list",
        "pages/games/game-detail"
      ]
    },
    {
      "root": "pages/sub-package-b",
      "pages": [
        "pages/shop/cart",
        "pages/shop/checkout"
      ]
    }
  ],
  "preloadRules": {
    "pages/index/index": {
      "network": "all",
      "packages": ["pages/sub-package-a"]
    }
  }
}
```

### 2.4 实施方案

| 步骤 | 任务 | 文件变更 | 工期 |
|------|------|---------|------|
| 1 | 解析分包配置 | 修改 `AppConfig.java` 增加 subPackages 解析 | 0.5天 |
| 2 | 路径映射表 | 新增 `RouteTable.java` 管理页面路径 | 0.5天 |
| 3 | 分包下载器 | 新增 `SubPackageLoader.java` | 1天 |
| 4 | 分包加载 API | `wx.loadSubPackage()` | 0.5天 |
| 5 | 预加载规则 | 根据 preloadRules 预加载分包 | 1天 |
| 6 | 集成测试 | 完整分包流程测试 | 1天 |

### 2.5 关键代码结构

```java
// 1. SubPackageInfo.java
public class SubPackageInfo {
    public String root;           // "pages/sub-package-a"
    public List<String> pages;   // ["pages/games/game-list", ...]
    public long size;             // 分包大小
    public boolean loaded;        // 是否已加载
}

// 2. RouteTable.java
public class RouteTable {
    private Map<String, RouteInfo> mainPackage;  // 主包页面
    private Map<String, RouteInfo> subPackages;  // 分包页面
    
    public RouteInfo resolve(String path);
    public boolean isSubPackage(String path);
}

// 3. SubPackageLoader.java
public class SubPackageLoader {
    public void loadSubPackage(String root, Callback callback);
    public void preloadPackages(List<String> roots);
    public boolean isLoaded(String root);
}
```

### 2.6 文件结构

```
小程序包/
├── app.json              # 主包配置
├── app.js                 # 主包入口
├── app.wxss              # 主包样式
├── pages/                # 主包页面
│   ├── index/
│   └── detail/
├── shared/               # 主包共享资源
│   ├── bridge.js
│   └── utils.js
├── workers/              # Worker 脚本（主包）
├── sub-package-a/        # 分包 A
│   ├── app.json          # 可选的独立配置
│   ├── pages/
│   │   ├── game-list/
│   │   └── game-detail/
│   └── workers/         # 分包 Worker
└── sub-package-b/        # 分包 B
    └── ...
```

---

## 模块三：API 补全 🔴 高

### 3.1 API 优先级

| 优先级 | API | 状态 | 工作量 |
|--------|-----|------|--------|
| 🔴 P0 | wx.login | ❌ | 1天 |
| 🔴 P0 | wx.checkSession | ❌ | 0.5天 |
| 🔴 P0 | wx.getUserProfile | ❌ | 1天 |
| 🔴 P0 | wx.createSelectorQuery | ❌ | 2天 |
| 🔴 P0 | wx.requestPayment | ❌ | 1天（模拟） |
| 🟡 P1 | wx.getSystemInfo | ⚠️ 部分 | 0.5天 |
| 🟡 P1 | wx.getDeviceInfo | ❌ | 0.5天 |
| 🟡 P1 | wx.getLocation | ❌ | 1天 |
| 🟡 P1 | wx.scanCode | ❌ | 1天 |
| 🟡 P1 | wx.canIUse | ❌ | 0.5天 |

### 3.2 核心 API 实现方案

#### 3.2.1 wx.login + wx.getUserProfile

```java
// MiniAppBridge.java
@JavascriptInterface
public void login(String callbackId) {
    // 微信模式：调用微信授权获取 code
    // 当前实现：生成模拟 openid/session_key
    JSONObject result = new JSONObject();
    result.put("code", "模拟code_" + System.currentTimeMillis());
    result.put("errMsg", "login:ok");
    
    evaluateCallback(callbackId, result.toString());
}

@JavascriptInterface
public void getUserProfile(String callbackId) {
    // 需要用户授权
    // 返回模拟用户信息（实际需接入微信授权）
    JSONObject result = new JSONObject();
    result.put("userInfo", new JSONObject()
        .put("nickName", "模拟用户")
        .put("avatarUrl", "")
        .put("country", "China"));
    result.put("errMsg", "getUserProfile:ok");
    
    evaluateCallback(callbackId, result.toString());
}
```

#### 3.2.2 wx.createSelectorQuery

这是最重要的API，用于节点查询和布局信息获取。

```java
// SelectorQuery.java
public class SelectorQuery {
    private String pageId;
    
    public SelectorQuery select(String selector);
    public SelectorQuery selectAll(String selector);
    public SelectorQuery selectViewport();
    public void boundingClientRect(Callback callback);
    public void scrollOffset(Callback callback);
    public void fields(Field fields, Callback callback);
    public void exec();
}
```

```javascript
// wx-api.js
wx.createSelectorQuery = function() {
    return new SelectorQueryBridge();
};

class SelectorQueryBridge {
    constructor() {
        this._pageId = __pageId__;
    }
    
    select(selector) {
        return this;
    }
    
    boundingClientRect(callback) {
        // 调用 Native 获取节点信息
        NativeBridge.getNodeRect(this._pageId, selector, callback);
        return this;
    }
    
    exec(callback) {
        // 执行所有队列中的查询
    }
}
```

### 3.3 API 文件变更清单

```
assets/shared/wx-api.js    # 新增/完善 API
core/
├── bridge/
│   └── AuthBridge.java    # 新增：登录/授权相关
├── bridge/
│   └── SelectorBridge.java # 新增：节点查询
├── bridge/
│   └── PaymentBridge.java  # 新增：支付
├── bridge/
│   └── DeviceBridge.java   # 新增：设备信息
└── bridge/
    └── LocationBridge.java # 新增：位置
```

---

## 模块四：安全加固 🔴 高

### 4.1 安全项清单

| 安全项 | 说明 | 优先级 |
|--------|------|--------|
| 域名白名单 | request/url-link 域名校验 | 🔴 |
| WebView 域名限制 | 限制 iframe/file 加载来源 | 🔴 |
| 代码签名验证 | 小程序包完整性校验 | 🔴 |
| 本地存储加密 | 敏感数据加密存储 | 🔴 |
| JS 沙箱隔离 | 防止全局变量污染 | 🟡 |
| API 权限控制 | 敏感 API 需要授权 | 🟡 |

### 4.2 域名白名单方案

```json
// app.json
{
  "appid": "wx1234567890",
  "networkTimeout": {
    "request": 60000
  },
  "allowedDomains": [
    {
      "type": "https",
      "domain": "api.example.com"
    },
    {
      "type": "https",
      "domain": "cdn.example.com"
    }
  ]
}
```

```java
// NetworkSecurityPolicy.java
public class NetworkSecurityPolicy {
    private Set<String> allowedDomains = new HashSet<>();
    
    public boolean isRequestAllowed(String url) {
        // 校验逻辑：
        // 1. 支持 http/https/wss
        // 2. 域名必须在白名单中
        // 3. 支持通配符 *.example.com
    }
}
```

### 4.3 实施方案

| 步骤 | 任务 | 文件变更 | 工期 |
|------|------|---------|------|
| 1 | 网络安全策略 | 新增 `NetworkSecurityPolicy.java` | 1天 |
| 2 | 白名单配置解析 | AppConfig 增加 allowedDomains | 0.5天 |
| 3 | request 拦截器 | OkHttp 添加域名校验拦截器 | 0.5天 |
| 4 | WebView 安全加固 | 限制 file:// / data:// 协议 | 1天 |
| 5 | 本地存储加密 | 替换 SharedPreferences 为加密方案 | 1天 |
| 6 | 安全测试 | 渗透测试用例 | 1天 |

### 4.4 WebView 安全加固

```java
// WebViewManager.java 增强
private void configureWebView() {
    WebSettings settings = webView.getSettings();
    
    // 禁用 file:// 协议访问
    settings.setAllowFileAccess(false);
    
    // 禁用 content:// 协议
    settings.setAllowContentAccess(false);
    
    // 禁止通过 JavaScript 访问本地文件
    settings.setAllowFileAccessFromFileURLs(false);
    settings.setAllowUniversalAccessFromFileURLs(false);
    
    // 启用安全模式
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        settings.setSafeBrowsingEnabled(true);
    }
}
```

---

## 总体排期

```
Week 1:
├── Day 1-2: Worker 线程支持（核心实现）
├── Day 3-4: Worker API + 通信协议
└── Day 5:   Worker 测试 + 调试

Week 2:
├── Day 1-2: 分包加载机制
├── Day 3-4: API 补全（login/selectorQuery）
└── Day 5:   支付/设备 API

Week 3:
├── Day 1-2: API 补全 + 完善
├── Day 3-4: 安全加固
└── Day 5:   集成测试 + 修复
```

---

## 验收标准

### Worker 线程
- [ ] Worker 实例数量正确限制（≤3）
- [ ] postMessage / onMessage 通信正常
- [ ] Worker 内部无法调用 UI API
- [ ] Worker terminate 正常释放资源

### 分包加载
- [ ] 主包页面正常加载
- [ ] 分包页面按需加载
- [ ] preloadRules 预加载生效
- [ ] 分包切换页面栈正确

### API 补全
- [ ] wx.login 返回正确的 code
- [ ] wx.createSelectorQuery 返回节点信息
- [ ] wx.getSystemInfo 返回设备信息
- [ ] 回调格式与微信一致

### 安全加固
- [ ] 非白名单域名请求被拦截
- [ ] file:// 协议无法加载
- [ ] 本地存储数据已加密
- [ ] 异常请求有日志记录
