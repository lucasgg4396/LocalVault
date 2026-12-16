# LocalVault — 轻量级离线密码管理器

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

- 创建密码库（主密码至少 4 位）、主密码解锁
- 指纹解锁（Keystore 硬件密钥保护 DEK，非布尔开关模拟）；开启后打开应用自动发起指纹验证
- 新增 / 编辑 / 删除 / 复制记录
- 记录字段：主题、分类（可输入或选择）、APP / 网站（填写即生效，无需勾选）、登录名、密码、密钥、
  关联手机号、邮箱、辅助邮箱、辅助手机号、两步验证器及密钥/恢复密钥、
  账号注册时间、状态（正常/已删除）、备注、标签、自定义字段
- 全字段内存搜索：中文、大小写不敏感、部分匹配、多关键词 AND、
  手机号/邮箱/网址/备注/自定义字段；**密码、密钥与两步验证密钥永不参与搜索**
- 密码详情默认隐藏、视线图标切换、复制后自动清理剪贴板
- 密码生成器（SecureRandom），字符集限制为 `a-zA-Z0-9` 与 `!@#$%^&*()_+={}[];:,?`；
  记住上次选择长度，并提供“推荐 20”按钮
- 密码字符校验：`a-zA-Z0-9` 表示字母与数字范围（不含 `-`），输入不合规时在输入框下方显示红字提示
- TXT（JSON Lines）与 JSON 导入导出
- 字段级加密导出（默认策略可配置）、独立备份密码；备份密码留空时可确认使用
  主登录密码加密导出，填写时至少 4 位
- 导入预览、错误行报告、5 种冲突处理策略、事务写入
- 自动锁定、防截屏（关闭时显示红色风险提示）、剪贴板超时、完整性验证
- 外观设置：跟随系统 / 浅色 / 深色，切换全局生效并记住选择；顶部状态栏与标题栏
  统一浅色/深色设计，状态栏图标对比度自适应深浅色
- 语言设置：跟随系统 / 简体中文 / English，切换全局生效并记住选择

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

仓库根目录的 `mock-data.json` 是一份可直接导入的明文示例（JSON，8 条记录、
全字段填充），用于快速体验列表、搜索与详情页。

## 测试

```powershell
.\gradlew.bat testDebugUnitTest          # JVM 单元测试：44 项
.\gradlew.bat connectedDebugAndroidTest  # 设备测试：12 项（需连接设备/模拟器）
.\gradlew.bat lintDebug                  # Android Lint：0 error
```

测试结果、覆盖范围与未覆盖项见 [docs/TEST_REPORT.md](docs/TEST_REPORT.md)。

> 设备测试优先使用已连接的真机；只有检测不到真机时，才启动或使用模拟器。

## 安全设计摘要

| 项目 | 实现 |
|---|---|
| 密钥体系 | 主密码 → PBKDF2-HMAC-SHA256(600000) → KEK → AES-256-GCM 包装随机 DEK |
| 主密码 | 从不写入磁盘；修改主密码只需重新包装 DEK |
| 记录存储 | 整条记录 JSON 经 AES-256-GCM 加密后存 BLOB，AAD 绑定记录 UUID |
| 搜索 | 解锁后内存索引；密码、密钥、两步验证密钥与密码类自定义字段永不入索引 |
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
└── util/                       Base64/Hex、剪贴板、密码生成、UI 工具、外观与语言配置（UiConfig）
```

主题与语言通过 `util/UiConfig` 在 `attachBaseContext` 中覆盖 `Configuration` 的 `uiMode` 与 `locale` 全局应用，切换后重建页面生效，未引入 AppCompat 等依赖；深色语义色由 `res/values-night/colors.xml` 统一覆盖，英文文案位于 `res/values-en/strings.xml`。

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

- **Android 7 真机覆盖不完整**：已在 Android 7.1 真机实测 PBKDF2 派生、创建/解锁
  与 `UiFlowTest` 4 项用例通过；但多版本矩阵、SAF 文件选择与指纹人工回归仍未覆盖。
  项目在 API 24 上刻意避开 `java.util.Base64`、`PBKDF2WithHmacSHA256` 等较高版本 API，
  正式发布前仍建议补齐全流程真机回归。
- **指纹流程**：已在 API 36 模拟器录入指纹并完整验证启用（点击启用 → 系统指纹 →
  状态“已启用”，无需输入主密码）；真机指纹解锁与失效回退仍需人工回归。
- **低端设备派生较慢**：PBKDF2-HMAC-SHA256 600,000 次在 Android 7 老机型实测约
  11 秒/次，创建密码库与解锁需要等待，界面会显示进度。
- **Argon2id 未启用**：见 [CRYPTO.md](docs/CRYPTO.md#为什么默认使用-pbkdf2-而不是-argon2id)。
  KDF 参数可升级，已预留算法字段。
- **主密码最低 4 位**：这是产品下限，4 位口令可被离线快速爆破；实际使用建议
  12 位以上，并使用应用内生成器。解锁时的字符集提示不会阻止尝试，以兼容旧密码库。
- 内存中的 Java `String` 无法可靠清零；锁定时会清空缓存与密钥并依赖 GC，
  无法防御 Root/内存取证。
- 明文导出会把敏感信息写入用户选择的文件，界面会明确警告。
- 备份密码留空时会改用主登录密码加密导出；主密码一旦泄露将同时影响密码库与
  备份文件。
- 非空备份密码目前只要求至少 4 位，4 位密码不足以抵抗离线爆破，建议使用界面中
  的“生成”按钮产生 12 位以上随机密码。
- SQLite 的 `secure_delete` 只能降低残留风险，不能保证闪存层物理擦除。

## 许可证

MIT License，见 [LICENSE](LICENSE)。
