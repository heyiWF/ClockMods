# ClockMods Desktop

ClockMods 桌面版使用 **Tauri 2**。TypeScript 前端提供时钟、月历和时间工具，Rust 原生进程负责托盘、提醒调度、独立小组件和窗口控制。

- 十二套时钟主题，五套日历主题，最多六个世界时钟。
- 离线农历、节气、节日与宜忌；天气、留言轮播、字体与图片背景。
- 番茄钟、闹钟、倒计时、秒表、整点与半点视觉报时。
- 四类独立桌面小组件、六套外观、独立时区与显示设置。
- 窗口置顶、全屏、保持常亮；关闭主窗口后保留托盘提醒。
- 简体中文、繁體中文、English。

## 开发

安装 Node.js 24、Rust 1.99，以及 [Tauri 2 系统依赖](https://v2.tauri.app/start/prerequisites/)。Linux 需要 WebKitGTK **4.1** 和 GTK 3。

```bash
cd desktop
npm ci
npm test
npm run build
cargo test --locked --manifest-path src-tauri/Cargo.toml
npm run desktop:dev
```

打包：`npm run desktop:build`；仅打包 Linux AppImage 可使用 `npm run desktop:build -- --bundles appimage`。输出位于 `desktop/src-tauri/target/release/bundle/`。

## 平台与架构

| 系统 | 目标架构 | 构建方式 |
| --- | --- | --- |
| Windows | x86、x86_64、ARM64 | GitHub Actions，NSIS 安装包 |
| macOS | Intel x86_64、Apple Silicon ARM64 | 对应 macOS runner，DMG |
| Linux | x86_64、ARM64 | 对应 Linux runner，AppImage/DEB/RPM |
| Linux | x86、ARMv7、RISC-V 64、LoongArch64 | 目标架构原生 runner，压缩包 |

各目标在对应的操作系统、CPU 和发行版执行 CI 与桌面验收。额外架构需要发行版提供 WebKitGTK 4.1、GTK 3 和 Rust 工具链，详见 [桌面移植与验证说明](docs/desktop-port.md)。

每次 push 到 `desktop` 都触发 [桌面 CI](.github/workflows/build-desktop.yml)，产物在 Actions 的 Artifacts 中下载。额外 Linux 架构配置好自托管 runner 后，设置仓库变量 `CLOCKMODS_NATIVE_ARCHES`（JSON 数组）即可随每次 push 构建，详见移植说明。

AppImage 需要赋予执行权限后运行；没有 FUSE 的环境可使用 `APPIMAGE_EXTRACT_AND_RUN=1 ./ClockMods_*.AppImage`。当前 Linux 构建基线为 glibc 2.39。

“国产 CPU”按指令集划分：国产 x86/ARM CPU 使用对应版本，龙芯使用 LoongArch64。

## 提醒和数据

应用运行期间由原生进程调度提醒，支持切换页面、最小化和隐藏到托盘；恢复运行后补发到期提醒。

用户设置、背景图和天气缓存保存在本地 WebView 数据目录。提醒和小组件配置保存在系统应用数据目录。时钟、日历与时间工具支持离线使用。

天气请求优先使用 `https://weather.greenlandshadow.me`。遇到网络故障、超时、HTTP 408、5xx 或无法解析的 JSON 响应时，客户端会保留原路径和参数，改用 `https://clockmods-weather.ibristlecone.workers.dev` 重试一次。下一次请求仍优先使用主域名。两个入口共用每天 1,500 次的额度，收到 HTTP 429 时不重试。签名由 Worker 完成，客户端不会自动直连和风天气。

备用直连模式默认关闭。启用后，客户端用用户提供的独立测试密钥为每次直连请求单独签发 Ed25519 JWT。代理请求不附加客户端凭据。`iat` 回退 30 秒，`exp` 为 `iat` 加 900 秒。构建产物不包含私钥或固定 Token。默认构建忽略本地旧凭据。需要旧设置页和客户端签名时，在构建前设置 `VITE_QWEATHER_DIRECT=true`，或在手动运行 Actions 时勾选 `direct_weather`。

天气直连需要填写和风控制台「设置」分配的[专属 API Host](https://dev.qweather.com/docs/configuration/api-host/)（仅域名，不含协议和路径）和 QWeather 签名凭据（凭据 ID、开发者 ID、项目 ID、私钥），也可填写自建 HTTPS 代理地址。使用 [Cloudflare Worker 示例](desktop/proxy/cloudflare-worker.js) 可将签名密钥保留在服务端。

使用自建 Worker 时，请先更新代理并设置 `QWEATHER_API_HOST`，在 Worker Secrets 中添加 `QWEATHER_DEVELOPER_ID`（开发者 ID），并保留 `QWEATHER_CREDENTIAL_ID`、`QWEATHER_PROJECT_ID` 和 `QWEATHER_PRIVATE_KEY`。代理使用天气 v1 和 GeoAPI v2，旧代理的路径白名单需要同步更新。

桌面小组件是可拖动的独立窗口。透明度、托盘、定位、通知、常亮等能力取决于桌面环境；Wayland 特别需要目标环境验收。

## 许可

本项目使用 [MIT 许可证](LICENSE)。字体、QWeather 图标、tyme4ts、holiday-cn、CLDR 和 OpenCC 许可见 `desktop/public/licenses/` 与 `desktop/src/assets/fonts/`。
