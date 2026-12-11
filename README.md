# Vault — 轻量级离线密码管理器

一个完全离线、开源、可审计的 Android 原生密码管理器。类似 Aegis 的加密密码库，
但管理的是账号、密码、手机号、邮箱、辅助邮箱、网站、备注与自定义字段。

- 语言：Java（无 Kotlin）
- UI：Android 原生 View + XML
- 数据库：原生 `SQLiteDatabase`
- 加密：JCA + Android Keystore
- 最低版本：Android 7.0（API 24）
- 无网络权限、无统计、无广告、无云同步
- Release APK：**约 106 KB**（无第三方运行时依赖）

## 功能

- 创建密码库、主密码解锁
- 指纹解锁（Keystore 硬件密钥保护 DEK，非布尔开关模拟）
- 新增 / 编辑 / 删除 / 复制记录
- 全字段内存搜索：中文、大小写不敏感、部分匹配、多关键词 AND、
  手机号/邮箱/网址/备注/自定义字段；**密码永不参与搜索**
- 密码详情默认隐藏、视线图标切换、复制后自动清理剪贴板
- 密码生成器（SecureRandom）
- TXT（JSON Lines）与 JSON 导入导出
- 字段级加密导出（默认策略可配置）、独立备份密码
- 导入预览、错误行报告、5 种冲突处理策略、事务写入
- 自动锁定、防截屏、剪贴板超时、完整性验证
- 浅色 / 深色主题

## 快速开始

环境要求：

- JDK 17
- Android SDK Platform 35、Build-Tools 35.0.0
- Gradle 8.14.5（仓库已带 wrapper）

构建：

```powershell
.\gradlew.bat assembleDebug        # app/build/outputs/apk/debug/app-debug.apk
.\gradlew.bat assembleRelease      # app/build/outputs/apk/release/app-release.apk
```

> Release 默认使用 debug 签名，仅用于本地验证。正式分发前请在
> `app/build.gradle` 中替换为自己的 `signingConfig`。

安装：

```powershell
adb install -r app\build\outputs\apk\release\app-release.apk
```

## 测试

```powershell
.\gradlew.bat testDebugUnitTest          # JVM 单元测试：44 项
.\gradlew.bat connectedDebugAndroidTest  # 设备测试：9 项（需连接设备/模拟器）
.\gradlew.bat lintDebug                  # Android Lint：0 error
```

测试结果、覆盖范围与未覆盖项见 [docs/TEST_REPORT.md](docs/TEST_REPORT.md)。

## 安全设计摘要

| 项目 | 实现 |
|---|---|
| 密钥体系 | 主密码 → PBKDF2-HMAC-SHA256(600000) → KEK → AES-256-GCM 包装随机 DEK |
| 主密码 | 从不写入磁盘；修改主密码只需重新包装 DEK |
| 记录存储 | 整条记录 JSON 经 AES-256-GCM 加密后存 BLOB，AAD 绑定记录 UUID |
| 搜索 | 解锁后内存索引；密码与密码类自定义字段永不入索引 |
| 指纹 | Keystore auth-per-use AES 密钥包装 DEK；密钥失效自动回退主密码 |
| 导出加密 | 独立 PBKDF2 盐与备份密码，字段级 AES-GCM 信封 + AAD |
| 剪贴板 | Android 13+ 敏感标记；到期仅在内容未被他人修改时清空 |
| 截屏 | 默认 `FLAG_SECURE`；可在设置中关闭 |
| 数据库残留 | `secure_delete=ON` + DELETE 回滚日志（非 WAL） |
| 备份 | `allowBackup=false`，并排除全部数据域 |

详细设计见 [docs/CRYPTO.md](docs/CRYPTO.md) 与 [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md)。

## 目录结构

```
app/src/main/java/com/localvault/
├── VaultApp.java               应用入口、会话与自动锁定
├── auth/                       生物识别兼容层
├── crypto/                     KDF、AES-GCM、DEK/KEK、Keystore
├── database/                   SQLite、记录/元数据 DAO
├── model/                      VaultRecord、CustomField、VaultMeta
├── repository/                 解锁会话、缓存、事务写入
├── search/                     内存搜索引擎
├── codec/                      记录 JSON 编解码
├── importexport/               TXT/JSON 导入导出、冲突处理
├── settings/                   设置与字段加密策略
├── ui/                         解锁、列表、详情、编辑、设置、导入导出
└── util/                       Base64/Hex、剪贴板、密码生成、UI 工具
```

## 文档

- [架构说明](docs/ARCHITECTURE.md)
- [加密设计](docs/CRYPTO.md)
- [TXT 格式规范](docs/FORMAT_TXT.md)
- [JSON 格式规范](docs/FORMAT_JSON.md)
- [数据库结构](docs/DATABASE.md)
- [测试报告](docs/TEST_REPORT.md)
- [第三方依赖与许可证](docs/DEPENDENCIES.md)
- [APK 体积分析](docs/APK_SIZE.md)

## 已知限制

- **Android 7 真机未实测**：当前环境只有 Android 16（API 36）模拟器。项目在
  API 24 上刻意避开 `java.util.Base64`、`PBKDF2WithHmacSHA256` 等较高版本 API，
  但正式发布前仍应在 Android 7 真机回归。
- **指纹流程未在真实硬件验证**：模拟器无安全锁屏/已录入指纹，代码按官方
  Keystore/BiometricPrompt 规范实现，失败时安全回退主密码。
- **Argon2id 未启用**：见 [CRYPTO.md](docs/CRYPTO.md#为什么默认使用-pbkdf2-而不是-argon2id)。
  KDF 参数可升级，已预留算法字段。
- 内存中的 Java `String` 无法可靠清零；锁定时会清空缓存与密钥并依赖 GC，
  无法防御 Root/内存取证。
- 明文导出会把敏感信息写入用户选择的文件，界面会明确警告。
- SQLite 的 `secure_delete` 只能降低残留风险，不能保证闪存层物理擦除。

## 许可证

MIT License，见 [LICENSE](LICENSE)。
