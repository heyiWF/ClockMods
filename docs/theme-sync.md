# ClockMods Ultimate 主题目录

两个 Ultimate 分支的默认构建和 CI 均未配置主题服务地址。主题库和商店使用本地数据，不显示同步按钮，也不请求主题目录。已缓存的主题样式和个人设置仍然可用。

以后启用时，在构建命令中显式传入 `-Pthemes.baseUrl=https://themes.example.org/clockmods`（统一部署示例，末尾不加斜杠）。客户端只访问 [ClockMods-Backend](https://github.com/heyiWF/ClockMods-Backend) 的 HTTPS 接口，数据库和访问凭据留在服务端。进入商店或点击同步时向 `/v1/catalog` 发起条件请求，304 复用本地目录。完整快照须先通过产品、版本、类型及渲染器校验，再用 AtomicFile 持久化并替换内存目录。

## 发布规则

- 每个 ID 绑定一种原生渲染器，标题可改，版本单调递增。只接收声明式样式，禁止远端代码、路径和任意资源。内置主题和初始安装列表保持独立。已安装远程主题同步后采用新版，无需重装应用；下架会从推荐页隐藏，保留原安装、收藏和设置。
- remote.clock. 使用可配色的五款时钟模板。options 支持 background、panel、accent（#FFRRGGBB），blur、cardShadow（布尔），blurStrength、blurBrightness（0 到 100）。每个选项独立解析，用户修改过的颜色不会随发布重置，其他选项继续继承作者默认值。
- remote.calendar. 复用五款日历布局，支持 20 项 #AARRGGBB 色值及 0 到 48 的 cornerRadiusDp。字体、每周起始日、周末高亮等值仍按主题 ID 隔离。
- 新选项先在 StoreThemes.Variant 和服务端 contract.py 中声明类型、范围和默认值，再接入两个分支的真实渲染和预览。新增不兼容能力要使用新协议版本或独立目录，保留旧客户端可用的快照。

`app/src/test/resources/clockmods-catalog.json` 来自后端两个示例的实际响应。执行 testUltimateDebugUnitTest、lintUltimateDebug、assembleUltimateDebug 和设备 ThemeLibraryAcceptance 验证。
