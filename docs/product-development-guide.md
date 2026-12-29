# 开发与配置参考

[返回产品介绍](../README.md)

## 天气与校时配置

### XHR 天气代理

天气请求优先使用 `https://weather.greenlandshadow.me`。遇到网络故障、超时、HTTP 408、5xx 或无法解析的 JSON 响应时，客户端会保留原路径和参数，改用 `https://clockmods-weather.ibristlecone.workers.dev` 重试一次。下一次请求仍优先使用主域名。两个入口共用每天 1,500 次的额度，收到 HTTP 429 时不重试。签名由 Worker 完成，客户端不会自动直连和风天气。手动启用的自定义天气地址不参与主备切换。

备用代理为每次上游请求单独签发 Ed25519 JWT，城市查询与后续实况请求各取当前时间。浏览器不签名。`iat` 回退 30 秒，`exp` 为 `iat` 加 900 秒。构建产物不包含私钥或固定 Token。填写城市 ID 即可，页面先通过 GeoAPI v2 解析城市，再请求天气 v1 实况。要恢复原有自建代理，请勾选「使用自定义天气代理」，旧地址仍会保留。

#### 可选的自定义代理

建议使用同源代理，避免旧内核的跨域与服务端 TLS 支持差异。代理地址中的 `{location}` 会替换为配置的城市 ID；没有占位符时会追加 `location` 查询参数。

部署 [Cloudflare Worker 示例](../proxy/cloudflare-worker.js) 后，在浏览器中填写 `https://<Worker 域名>/weather` 和城市 ID。示例通过 GeoAPI v2 查询坐标，再请求天气 v1 实况，页面读取 `condition`、`temperature.value` 和相对湿度等字段。已保存的旧实况路径会在请求时切换到 `/weather`。

请将 Worker 的 `QWEATHER_API_HOST` 设置为和风控制台「设置」分配的[专属 API Host](https://dev.qweather.com/docs/configuration/api-host/)（仅域名，不含协议和路径）。在 Worker Secrets 中添加 `QWEATHER_DEVELOPER_ID`（开发者 ID），并保留 `QWEATHER_CREDENTIAL_ID`、`QWEATHER_PROJECT_ID` 和 `QWEATHER_PRIVATE_KEY`。代理使用天气 v1 和 GeoAPI v2，旧代理的路径白名单需要同步更新。

自建代理也可以直接返回以下结构，也支持数据位于 `data`、`now` 或 `results[0].now`：

```json
{
  "city": "深圳",
  "text": "晴",
  "temperature": "29",
  "feelsLike": "31",
  "humidity": "72",
  "windDir": "东南风",
  "windScale": "2"
}
```

天气缓存用于请求失败时继续显示最近一次结果。旧内核是否能连接服务，还取决于代理的 HTTPS、跨域响应与宿主网络能力。

### HTTP 校时

校时地址需要允许 HEAD 并返回 `Date` 头。跨域服务还应允许来源，并设置 `Access-Control-Expose-Headers: Date`；HTTPS 页面需选择 HTTPS 地址。这是 HTTP 时间估算，不是原生 UDP NTP。网络失败不阻止基础时钟继续运行。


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

### IE 内核验证

`npm run dev` 用于现代开发环境，Vite 会注入模块化热更新脚本。IE 验证请执行 `npm run build`，然后用 `npm run preview` 或其他静态服务访问生产页面。

```text
index.html                  单时钟页面与设置面板
public/legacy-clock.css     IE 11 兼容主题与布局
public/legacy-clock.js      ES5 时钟、设置、XHR 与存储逻辑
public/legacy-lunar.js      lunar-javascript UMD 农历引擎
public/legacy-language.js   界面文案和繁体字转换
tests/                      直接加载兼容入口的布局、全屏和运行测试
```

测试包含生产入口与 ES5 兼容契约，并在禁用部分现代 API 的环境中验证启动。此类检查及现代浏览器预览不能替代真实 IE 11 / Trident 验收；发布兼容性变更前应检查目标内核中的设置、布局、天气与校时。

反馈问题请注明宿主、IE 文档模式、系统版本、主题、窗口尺寸和复现步骤。贡献时优先保留兼容入口的语法与 API 边界，不应直接引入现代 Web 的构建入口。


## 本轮兼容改进与验证

- 设置提供隔离的实时预览，颜色、字号、字体名称和字重等草稿即时显示；预览不保存配置、不发起天气或校时请求，取消销毁预览。
- 日期与辅助文字分别分配空间，互不牵动；时间字号在区域上限以内具有可见缩放。支持输入已安装字体名称及选择 100–900 字重，缺少中文字形时使用系统回退字体。旧内核不枚举本机字体库。
- 设置和时区城市名称完整跟随简体、繁体、英语；自定义留言不翻译。鼠标静止三秒隐藏，设置打开时保持光标；天气来源提示只随鼠标移动短暂显示。触屏双击可打开设置。
- 此兼容入口仍只有时钟，不包含现代版的月历、世界时钟或多页滑动，也不新增旧内核缺失的高斯模糊与字体枚举。繁体转换使用 OpenCC 字符表，许可见 `public/licenses/opencc.txt`。
