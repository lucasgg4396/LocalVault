# 第三方依赖清单与许可证

## 1. 运行时依赖

**无。**

应用只使用 Android 框架自带能力：

- `android.app.*`、`android.widget.*`、`android.view.*`
- `android.database.sqlite.*`
- `android.security.keystore.*`
- `android.hardware.biometrics.BiometricPrompt`（API 28+）
- `android.hardware.fingerprint.FingerprintManager`（API 24-27）
- `org.json`（Android 平台内置）
- `javax.crypto`、`java.security`（JCA）

因此 APK 中没有 AndroidX、Material Components、OkHttp、Gson、Room、
Glide、Dagger/Hilt、统计或广告 SDK。

## 2. 构建工具

| 工具 | 版本 | 许可证 |
|---|---|---|
| Gradle | 8.14.5 | Apache License 2.0 |
| Android Gradle Plugin | 8.7.3 | Apache License 2.0 |
| Android SDK Build-Tools | 35.0.0 | Android SDK License |

## 3. 测试依赖（不会打入 APK）

| 依赖 | 版本 | 用途 | 许可证 |
|---|---|---|---|
| JUnit | 4.13.2 | JVM 单元测试 | Eclipse Public License 1.0 |
| org.json | 20240303 | JVM 测试中的 `org.json` 实现 | Public Domain |
| androidx.test.ext:junit | 1.2.1 | 设备测试 JUnit4 支持 | Apache License 2.0 |
| androidx.test:runner | 1.6.2 | Instrumentation 运行器 | Apache License 2.0 |
| androidx.test.espresso:espresso-core | 3.6.1 | UI 自动化测试 | Apache License 2.0 |

这些依赖仅存在于 `testImplementation` / `androidTestImplementation` 配置，
不会进入 Release APK（可通过 APK 内容清单确认，见
[APK_SIZE.md](APK_SIZE.md)）。

## 4. 供应链说明

- 没有网络库与动态加载，应用运行时不会下载任何代码。
- 无自定义 Gradle 插件、无远程脚本执行。
- 所有加密原语来自 JCA / Android Keystore；PBKDF2 是基于平台 HMAC 的
  RFC 8018 标准实现，并有公开测试向量校验。
- 仓库只包含本项目源码与构建配置。
