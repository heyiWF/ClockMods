# 开发与配置参考

[返回产品介绍](../README.md)



## 开发与构建

推荐使用 Android Studio 或 JDK 21（CI 使用版本），安装 Android SDK Platform 36.1 与 Build Tools 36.1.0，使用仓库的 Gradle Wrapper。构建 SDK 与最低运行系统是不同概念；三个 flavor 的最低系统仍为 API 14 / 23 / 31。

```powershell
# 按需要选择 flavor；这里示例只构建兼容版
.\gradlew.bat --no-daemon testCompatDebugUnitTest lintCompatDebug assembleCompatDebug

# 检查与构建三个版本
.\gradlew.bat --no-daemon testCompatDebugUnitTest testModernDebugUnitTest testProDebugUnitTest lintCompatDebug lintModernDebug lintProDebug assembleCompatDebug assembleModernDebug assembleProDebug
```

Debug APK 位于 `app/build/outputs/apk/<flavor>/debug/`。在同一次 Gradle 调用中组合所需任务，共享依赖可复用；只修改某个 flavor 时，日常验证可先选择对应任务，跨版本变更需覆盖三个 flavor。

### 天气构建配置

天气请求优先使用 `https://weather.greenlandshadow.me`。遇到网络故障、超时、HTTP 408、5xx 或无法解析的 JSON 响应时，客户端会保留原路径和参数，改用 `https://clockmods-weather.ibristlecone.workers.dev` 重试一次。下一次请求仍优先使用主域名。两个入口共用每天 1,500 次的额度，收到 HTTP 429 时不重试。签名由 Worker 完成，客户端不会自动直连和风天气。实况和每日预报通过天气 v1 按纬度、经度查询。旧版手选城市若只保存了 ID，会先查本地城市表，必要时再通过 GeoAPI v2 补齐坐标。

备用直连构建默认关闭。启用后，客户端在每次发出请求时按当前时间签发 Ed25519 JWT，`iat` 回退 30 秒，`exp` 为 `iat` 加 900 秒。构建时不生成固定 Token。

如需本地测试，按 [qweather.properties.example](../qweather.properties.example) 配置专属 API Host、凭据 ID、开发者 ID、项目 ID 与 PKCS#8 Ed25519 私钥，并在构建时显式传入 `-Pqweather.direct=true`。可用 `-Pqweather.file=/path/to/qweather.properties` 指定外部文件。默认构建忽略该文件。`privateKeyFile` 指向独立测试用的 PKCS#8 PEM 文件，相对路径从配置文件所在目录解析。留空时兼容 `privateKeyBase64`。请勿使用线上 Worker 的私钥。**直连 APK 中的私钥可被提取，请勿公开分发。**

GitHub Actions 仅在手动运行时勾选 `direct_weather` 才读取仓库变量 `QWEATHER_API_HOST` 和 Secrets `QWEATHER_CREDENTIAL_ID`、`QWEATHER_DEVELOPER_ID`、`QWEATHER_PROJECT_ID`、`QWEATHER_PRIVATE_KEY`（PEM 或 Base64，未设置时沿用 `QWEATHER_PRIVATE_KEY_BASE64`）。推送、PR 和普通手动构建均使用 Worker。

### 源码与贡献

```text
app/src/main/    三个版本共享的时钟、农历、网络与背景逻辑
app/src/compat/  旧系统平台控件与适配
app/src/modern/  Material 3 设置与平台适配
app/src/pro/     专业版工具、提醒与离线资产
app/src/test/    共享逻辑单元测试
```

反馈问题时请附 flavor、Android 版本、复现步骤及相关设置；涉及显示效果可附截图，涉及动效请附短录像。提交修复时应维持最低 API 与三种版本边界，并运行受影响 flavor 的单元测试、lint 和构建；权限、闹钟与旧系统行为还需设备验证。
