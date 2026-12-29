# 开发与配置参考

[返回产品介绍](../README.md)

## 天气与校时配置

### 天气代理与可选直连

天气请求优先使用 `https://weather.greenlandshadow.me`。遇到网络故障、超时、HTTP 408、5xx 或无法解析的 JSON 响应时，客户端会保留原路径和参数，改用 `https://clockmods-weather.ibristlecone.workers.dev` 重试一次。下一次请求仍优先使用主域名。两个入口共用每天 1,500 次的额度，收到 HTTP 429 时不重试。签名由 Worker 完成，客户端不会自动直连和风天气。

备用直连模式默认关闭。启用后，客户端用用户提供的独立测试密钥为每次直连请求单独签发 Ed25519 JWT。代理请求不附加客户端凭据。`iat` 回退 30 秒，`exp` 为 `iat` 加 900 秒。构建产物不包含私钥或固定 Token。浏览器默认不读取或覆盖旧凭据。只有在构建前设置 `VITE_QWEATHER_DIRECT=true` 才会恢复旧设置和客户端签名。Pages 工作流对应仓库变量为 `CLOCKMODS_WEB_DIRECT_WEATHER`，设为 `true` 后重新构建即可恢复旧版，取消变量并重建可切回 Worker。

直连模式在设置中填写和风控制台「设置」分配的[专属 API Host](https://dev.qweather.com/docs/configuration/api-host/)（仅域名，不含协议和路径）、凭据 ID、开发者 ID、项目 ID 与 PKCS#8 Ed25519 私钥 Base64，浏览器生成 JWT 请求天气。自动定位需要浏览器位置权限，也可手动选城市。天气支持缓存、更新间隔、详细轮播与摄氏 / 华氏切换。

也可配置自己的代理 URL，将签名留在服务端。仓库提供 [Cloudflare Worker 示例](../proxy/cloudflare-worker.js)，部署前按文件说明填写环境变量与允许的来源；其他平台需要适配各自请求入口。页面本身仍是静态站点。

使用自建 Worker 时，请先更新代理并设置 `QWEATHER_API_HOST`，在 Worker Secrets 中添加 `QWEATHER_DEVELOPER_ID`（开发者 ID），并保留 `QWEATHER_CREDENTIAL_ID`、`QWEATHER_PROJECT_ID` 和 `QWEATHER_PRIVATE_KEY`。代理使用天气 v1 和 GeoAPI v2，旧代理的路径白名单需要同步更新。客户端配置代理时只填 Worker 根地址，无需在浏览器中填写主机或签名凭据。

### HTTP 校时

填写允许 HEAD 请求且返回 `Date` 头的 HTTP / HTTPS 地址。跨域地址还需允许站点来源，并通过 `Access-Control-Expose-Headers: Date` 公开该响应头；HTTPS 页面应使用 HTTPS 校时服务。失败时基础时钟继续使用本地时间或已有有效偏移。


## 开发与构建

开发环境推荐 Node.js 22.12+ 与 npm，使用仓库锁文件安装依赖：

```bash
npm ci
npm run dev
npm run typecheck
npm test
npm run build
npm run preview
```

生产文件输出到 `dist/`，可部署到静态站点服务。天气代理是可选的独立服务，不属于静态页面部署的必需组件。

### 源码与贡献

```text
src/              TypeScript 页面、设置、时间与天气逻辑
src/styles/       Material 令牌、交互样式与主题布局
public/           图标、静态资源与许可文件
proxy/            可选天气代理示例
tests/            核心逻辑、DOM 与主题测试
```

Material 风格由共享颜色、字阶、形状和动效令牌构成，界面同时保留键盘聚焦与状态反馈。构建使用 Vite 与 TypeScript，PWA 缓存由构建插件生成。

反馈问题时请附浏览器 / 系统版本、主题、窗口尺寸及复现步骤。提交变更应运行类型检查、测试和生产构建；布局与动效需检查窄屏和横屏，离线与安装体验需用生产预览验证。
