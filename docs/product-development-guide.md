# 开发与配置参考

[返回产品介绍](../README.md)

## 开发与构建

推荐使用 Android Studio 或 JDK 21，安装 Android SDK Platform 36.1 与 Build Tools 36.1.0，使用仓库的 Gradle Wrapper。构建 SDK 与最低运行系统是不同概念；本分支只保留兼容版，最低运行系统为 API 14。

```powershell
.\gradlew.bat --no-daemon testCompatDebugUnitTest lintCompatDebug assembleCompatDebug
```

Debug APK 位于 `app/build/outputs/apk/compat/debug/`。

### 天气构建配置

天气请求优先使用 `https://weather.greenlandshadow.me`。遇到网络故障、超时、HTTP 408、5xx 或无法解析的 JSON 响应时，客户端会保留原路径和参数，改用 `https://clockmods-weather.ibristlecone.workers.dev` 重试一次。下一次请求仍优先使用主域名。两个入口共用每天 1,500 次的额度，收到 HTTP 429 时不重试。签名由 Worker 完成，客户端不会自动直连和风天气。实况通过天气 v1 按纬度、经度查询。旧版手选城市若只保存了 ID，会先查本地城市表，必要时再通过 GeoAPI v2 补齐坐标。

备用直连构建默认关闭。启用后，客户端在每次发出请求时按当前时间签发 Ed25519 JWT，`iat` 回退 30 秒，`exp` 为 `iat` 加 900 秒。构建时不生成固定 Token。

如需本地测试，按 [qweather.properties.example](../qweather.properties.example) 配置专属 API Host、凭据 ID、开发者 ID、项目 ID 与 PKCS#8 Ed25519 私钥，并在构建时显式传入 `-Pqweather.direct=true`。可用 `-Pqweather.file=/path/to/qweather.properties` 指定外部文件。默认构建忽略该文件。`privateKeyFile` 指向独立测试用的 PKCS#8 PEM 文件，相对路径从配置文件所在目录解析。留空时兼容 `privateKeyBase64`。请勿使用线上 Worker 的私钥。**直连 APK 中的私钥可被提取，请勿公开分发。**

本分支没有 CI 工作流。请勿提交本地凭据。

### 源码结构

```text
app/src/main/    时钟、农历、网络与背景逻辑
app/src/compat/  旧系统平台控件、设置面板与适配
app/src/test/    共享逻辑单元测试
```

修改后运行 `testCompatDebugUnitTest`、`lintCompatDebug` 与 `assembleCompatDebug` 验证；权限与旧系统行为仍需真机确认。
