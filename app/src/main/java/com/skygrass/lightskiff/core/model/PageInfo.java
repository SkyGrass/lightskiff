package com.skygrass.lightskiff.core.model;

public class PageInfo {
    public String pageId;
    public String url;        // 视图模板路径（目前固定 assets 页面）
    public String routePath;  // 路由路径，如 "pages/index/index"
    public Object params;     // 启动参数（JSON 对象）

    public String title;          // 页面标题
    public int titleColor;        // 标题颜色（可暂缓）
    public int backgroundColor;    // 背景颜色
    public boolean showBackButton; // 是否显示返回按钮（由页面栈决定，通常不存，动态计算）

    public PageInfo(String pageId, String routePath, Object params) {
        this.pageId = pageId;
        this.url = "file:///android_asset/page_template.html"; // 目前固定模板
        this.routePath = routePath;
        this.params = params;
        this.title = "";           // 默认标题
        this.backgroundColor = 0xFF07C160; // 默认绿色（示例）
    }
}
