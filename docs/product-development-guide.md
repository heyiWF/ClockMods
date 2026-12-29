# 开发与配置参考

[返回产品介绍](../README.md)



## 开发与构建

推荐使用 Android Studio 或 JDK 21（CI 使用版本），安装 Android SDK Platform 37 与 Build Tools 37.0.0，使用仓库的 Gradle Wrapper。最低运行系统保持为 API 31。

```powershell
.\gradlew.bat --no-daemon testUltimateDebugUnitTest lintUltimateDebug assembleUltimateDebug
```

Debug APK 位于 `app/build/outputs/apk/ultimate/debug/`。组合所需任务可复用共享依赖，避免为同一变更分别启动多次 Gradle；设备行为、动态画面和桌面小组件需在相应宿主中验证。

### 天气构建配置

天气请求优先使用 `https://weather.greenlandshadow.me`。遇到网络故障、超时、HTTP 408、5xx 或无法解析的 JSON 响应时，客户端会保留原路径和参数，改用 `https://clockmods-weather.ibristlecone.workers.dev` 重试一次。下一次请求仍优先使用主域名。两个入口共用每天 1,500 次的额度，收到 HTTP 429 时不重试。签名由 Worker 完成，客户端不会自动直连和风天气。实况和每日预报通过天气 v1 按纬度、经度查询。旧版手选城市若只保存了 ID，会先查本地城市表，必要时再通过 GeoAPI v2 补齐坐标。

备用直连构建默认关闭。启用后，客户端在每次发出请求时按当前时间签发 Ed25519 JWT，`iat` 回退 30 秒，`exp` 为 `iat` 加 900 秒。构建时不生成固定 Token。

如需本地测试，按 [qweather.properties.example](../qweather.properties.example) 配置专属 API Host、凭据 ID、开发者 ID、项目 ID 与 PKCS#8 Ed25519 私钥，并在构建时显式传入 `-Pqweather.direct=true`。可用 `-Pqweather.file=/path/to/qweather.properties` 指定外部文件。默认构建忽略该文件。`privateKeyFile` 指向独立测试用的 PKCS#8 PEM 文件，相对路径从配置文件所在目录解析。留空时兼容 `privateKeyBase64`。请勿使用线上 Worker 的私钥。**直连 APK 中的私钥可被提取，请勿公开分发。**

GitHub Actions 仅在手动运行时勾选 `direct_weather` 才读取仓库变量 `QWEATHER_API_HOST` 和 Secrets `QWEATHER_CREDENTIAL_ID`、`QWEATHER_DEVELOPER_ID`、`QWEATHER_PROJECT_ID`、`QWEATHER_PRIVATE_KEY`（PEM 或 Base64，未设置时沿用 `QWEATHER_PRIVATE_KEY_BASE64`）。推送、PR 和普通手动构建均使用 Worker。

### 源码与扩展

```text
app/src/main/       Kotlin 核心逻辑、Compose 主题与共享资源
app/src/ultimate/   Compose 页面、Canvas 时钟、提醒、RemoteViews 与离线资产
app/src/main/java/com/clockmods/sdk/clock/  时钟样式契约
app/src/test/       核心逻辑单元测试
app/src/testUltimate/  主题与工具测试
```

时钟主题通过元数据、能力声明与渲染器接入，见 [Clock Style SDK](clock-style-sdk.md)；这是源码扩展机制，新增主题需要编译。桌面小组件继续使用 Android RemoteViews，见 [小组件契约](WIDGET_CONTRACT.md)。

Compose 日历的布局对应关系见 [日历主题说明](ultimate-calendar-parity.md)，缓存与滑动优化见 [日历性能说明](calendar-swipe-performance.md)。反馈问题时请注明本分支、主题、Android 版本和复现步骤；涉及走秒、滚动或切换动画请附短录像。
