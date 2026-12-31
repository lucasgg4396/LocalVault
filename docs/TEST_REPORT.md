# 测试报告

本报告只记录实际执行过的测试结果，未执行的项目会明确标注。

## 1. 测试环境

| 项 | 值 |
|---|---|
| 操作系统 | Windows |
| JDK | 17.0.12 (LTS) |
| Gradle | 8.14.5 |
| Android Gradle Plugin | 8.7.3 |
| compileSdk / targetSdk / minSdk | 35 / 34 / 24 |
| 测试设备 | 优先使用已连接真机；检测不到真机时才使用模拟器。自动化跑在 Android 模拟器 Android 16（API 36，`sdk_gphone64_x86_64`）；另在真机（Android 14）与旧真机 Android 7.1（API 25）上做了安装与部分用例验证 |
| 构建类型 | Debug（测试）、Release（安装/体积验证） |

## 2. 执行命令与结果

| 命令 | 结果 |
|---|---|
| `.\gradlew.bat testDebugUnitTest` | **55 项通过，0 失败** |
| `.\gradlew.bat connectedDebugAndroidTest` | **12 项通过，0 失败**（API 36 模拟器） |
| `.\gradlew.bat lintDebug` | **0 error**（旧 targetSdk 等 warning 已知） |
| `.\gradlew.bat assembleDebug` | 成功 |
| `.\gradlew.bat assembleRelease` | 成功（R8 + 资源压缩） |

## 3. JVM 单元测试（55 项）

| 测试类 | 数量 | 覆盖内容 |
|---|---|---|
| `KdfManagerTest` | 3 | PBKDF2-HMAC-SHA256 与 Python `hashlib` 向量一致；确定性；盐敏感性；拒绝不安全参数 |
| `CryptoManagerTest` | 5 | GCM 往返；密文篡改被拒；AAD 不匹配被拒；512 次 nonce 不重复；非法 nonce 长度 |
| `VaultKeyManagerTest` | 5 | 创建/解锁；错误密码；篡改包装 DEK；修改主密码保留 DEK；DEK 校验值拒绝错误密钥 |
| `BytesTest` | 4 | Base64 全长度往返；与 JDK 结果一致；非法输入；清零与常量时间比较 |
| `SearchManagerTest` | 13 | 空查询；大小写；中文；多关键词 AND；手机号分隔/部分匹配；邮箱/辅助邮箱；网址；备注；标签；自定义字段；**主密码不匹配**；**密码类自定义字段不匹配**；全角归一化；更新/删除索引一致性 |
| `ExportImportTest` | 11 | TXT 明文往返；TXT 加密往返 + 错误密码；JSON 加密往返；密钥/两步验证/状态/注册时间等新字段往返；密文篡改记录被拒；字段互换被 AAD 拒绝；高版本拒绝；非法行不影响其他记录；无密码拒绝加密导出 |
| `ImportPlannerTest` | 7 | 主题+登录名都相同才判重（登录名为空、主题不同、站点/应用/邮箱/电话相同均不判重）；ID 冲突重新生成；跳过；覆盖保留 ID；合并保留旧值与并集；逐条决策 |
| `TagUtilsTest` | 4 | 半角逗号拆分；全角逗号拆分；混合分隔符与首尾空白；空白输入返回空列表 |
| `ExportFileNameTest` | 3 | 明文导出为 vault-plain- 前缀；加密导出为 vault-enc- 前缀；扩展名随格式保持 .txt / .json |

## 4. 设备端测试（12 项，模拟器 API 36）

| 测试类 / 用例 | 覆盖内容 |
|---|---|
| `VaultRepositoryTest.createUnlockWrongPasswordAndCrud` | 创建、解锁、错误密码失败、增删改查、完整性校验、邮箱可搜、密码不可搜 |
| `VaultRepositoryTest.databaseFileContainsNoPlaintext` | 直接读取 `vault.db` 与 `payload` BLOB，确认不含明文邮箱/密码/名称/备注 |
| `VaultRepositoryTest.changeMasterPasswordKeepsData` | 改主密码后旧密码失效、新密码可解锁、数据仍在 |
| `VaultRepositoryTest.tamperedRecordIsDetectedButOthersSurvive` | 篡改一条密文后仅该条损坏，其他记录正常，完整性检查报告 1 条 |
| `VaultRepositoryTest.importTransactionSavesAllRecords` | 50 条批量导入单事务写入、搜索可命中 |
| `UiFlowTest.createVaultAddRecordSearchAndNeverRevealPassword` | 真实 UI 流程：创建密码库 → 新增记录 → 列表显示 → 搜索命中 → 密码搜索无结果 → 详情页密码默认隐藏 |
| `UiFlowTest.newRecordFieldsAreEditableAndDisplayed` | 新字段 UI 流程：APP/网站作为普通输入框、密钥、两步验证器/密钥/恢复密钥、注册时间、状态改为已删除、密码 `-` 显示红字并阻止保存、详情页展示与密钥隐藏、主密码校验 |
| `UiFlowTest.masterPasswordAllowsFourCharactersAndRejectsInvalidChars` | 主密码最小 4 位可创建；3 位提示“至少 4 位”；含 `-` 显示红字提示 |
| `UiFlowTest.biometricKeyCreationWorks` | Keystore 指纹密钥可创建并初始化 Cipher（无指纹硬件/未录入时跳过） |
| `LayoutSmokeTest.settingsPageLoads` | 设置页加载 |
| `LayoutSmokeTest.exportPolicyPageLoads` | 导出字段策略页加载 |
| `LayoutSmokeTest.importExportPageLoads` | 导入导出页加载 |

## 5. 人工验证（Release APK）

- Release APK 安装到 API 36 模拟器并成功启动解锁页。
- 通过 ADB 驱动完整流程：创建密码库 → 主列表 → 新增记录 → 保存 → 列表出现记录。
- 截屏验证：由于默认启用 `FLAG_SECURE`，`adb screencap` 得到黑屏，说明防截屏生效。
- Release APK 权限仅 `USE_BIOMETRIC` / `USE_FINGERPRINT`，**无 INTERNET**。

## 6. 测试期间发现并修复的问题

| 问题 | 修复 |
|---|---|
| targetSdk 35 在 Android 15+ 强制 edge-to-edge，内容绘制到状态栏/ActionBar 下方，顶部按钮点击被拦截 | targetSdk 降为 34（继续支持 Android 15/16，但不强制 edge-to-edge） |
| `FieldLabel`/`FieldValue` 样式缺少布局宽高，编辑页 inflate 崩溃 | 在样式中补充 `layout_width`/`layout_height` |
| `PRAGMA secure_delete=ON` 用 `execSQL` 执行会因返回结果行而失败 | 统一改用 `rawQuery` 执行 PRAGMA |
| 指纹加密初始化未处理 `KeyStore.load` 的 `IOException` | 捕获并转换为 `GeneralSecurityException` |
| 导入加密文件时非法 Base64 可能抛出未捕获运行时异常 | 统一转换为加密异常，按“密码错误/文件损坏”处理 |
| 同一手机号/邮箱被跨站点误判为重复，默认“跳过重复”会丢记录 | 判重改为仅按账号标识（站点/应用 + 用户名，或名称 + 站点/用户名），邮箱与电话不参与判重 |
| 搜索索引删除后仍可被懒加载命中 | 移除懒加载，索引状态严格跟随仓库 |

## 7. 未执行/未覆盖项（明确声明）

以下项目**没有**在本次环境中验证，不应视为已通过：

1. **Android 7 真机全流程**：已在 Android 7.1（API 25）真机实测 KDF 耗时、
   创建/解锁与 `UiFlowTest` 4 项用例；未覆盖该机型上的指纹交互、SAF 导入导出
   与全量 UI 回归。
2. **Android 8/10/11/13/14 多版本矩阵**：同上。
3. **指纹硬件流程**：已在 API 36 模拟器录入指纹并完整走通启用流程
   （点击启用 → 系统指纹 → 状态“已启用”，无需输入主密码）；真机 Android 7.1 的
   Keystore 密钥创建与 Cipher 初始化已实测通过；新真机 Android 14 仅完成安装与
   创建密码库，完整指纹交互仍需人工回归。
4. **SAF 交互式导入导出**：系统文件选择器无法在自动化测试中稳定操作；
   导出/导入核心逻辑由 55 项 JVM 测试覆盖，但未做端到端文件选择验证。
5. **深色主题视觉检查**、多语言、超大记录集（数万条）性能压测。
6. **R8 混淆后的完整手工回归**：仅验证了 Release 安装与启动；Debug 包完成了
   完整 UI 流程测试。

## 8. 结论

- 加密核心、数据库加密、搜索、导入导出逻辑均有自动化测试覆盖。
- 设备端验证了“数据库中无明文”“错误密码无法解锁”“篡改可检测”“密码不参与
  搜索”等关键验收点。
- 发布前仍需补充真机指纹启用/解锁的人工回归；旧真机（API 25）主密码派生约 11 秒，
  低端设备体验需重点关注。

## 9. 增量验证（字段扩展、应用改名、主密码规则与生成器调整）

本次修改后重新执行的验证：

| 命令 | 结果 |
|---|---|
| `.\gradlew.bat testDebugUnitTest` | 通过（当时 44 项；`ExportImportTest` 包含密钥、两步验证器密钥、状态、注册时间等新字段的往返断言） |
| `.\gradlew.bat lintDebug` | **0 error**（仅既有 targetSdk warning） |
| `.\gradlew.bat assembleDebug` | 成功 |
| `.\gradlew.bat connectedDebugAndroidTest` | **12 项通过**（API 36 模拟器，含指纹 Keystore 与新增字段 UI 用例）；另在真机 Android 7.1（API 25）上通过 `am instrument` 执行 `UiFlowTest` 4 项均通过 |

模拟器上额外人工验证：

- 解锁页、主界面标题与关于页均显示 `LocalVault`。
- 主密码 3 位时输入框下方显示“主密码至少需要 4 个字符”；4 位 `Ab12` 可成功创建。
- 密码包含 `-` 时输入框下方显示红色字符集提示，保存被阻止。
- 设置页关闭防截屏后显示红色“当前应用允许截屏，请注意安全风险”；开启时截屏返回黑屏。
- 编辑页中 APP / 网站已改为普通输入框，无勾选框；主题、密钥、两步验证、注册时间、
  状态、备注等布局正常。
- 密码生成器默认 20 位，记住上次选择；“推荐 20”按钮可将长度恢复为 20。
- 点击启用指纹后直接拉起系统指纹认证，无需输入主密码；
  模拟器（已录入指纹）实测最终状态变为“已启用”。
- 旧真机 KDF 实测（**早期实现**）：PBKDF2-HMAC-SHA256 600,000 次约 **11.3 秒/次**
  （创建 11.4s、验证 11.3s），这是当时创建密码库慢与“点确认像没反应”的原因。
  当前默认已改为 210,000 次并使用预计算 HMAC 中间状态的实现，该历史数据仅作对照。
- 未覆盖：真机系统指纹弹窗的人工回归、SAF 文件选择器的导出/导入端到端流程。

## 10. 增量验证（Android 7 / API 24–27 兼容）

### 10.1 根因确认

- 在真机 vivo X7（Android 7.1.1 / API 25）上直接用系统自带 `org.json` 解析
  `example-data.json`：整份解析成功（`version=1`、`records=8`），逐行解析则有 223 行失败。
- 结论：**低版本 JSON 解析器不存在兼容问题**；“存在错误记录 / 非法 JSON”来自导入器在
  整份解析失败后静默回退逐行解析。本次仅调整该错误分支：美化排版的多行 JSON
  不再逐行误报，改为提示“文件不是可导入的密码库 JSON（缺少 records 数组）”。
  正常 JSON / TXT(JSONL) 导入逻辑与所有高版本行为保持不变。
- 指纹根因：API < 28 走 `FingerprintManager`，该 API 本身不提供任何系统界面，
  原实现既无自绘弹窗也无超时，导致“看不到指纹框、解锁页一直 loading 且密码框被禁用”。

### 10.2 本次改动

| 文件 | 内容 |
|---|---|
| `auth/BiometricUnlocker.java` | legacy 分支新增自绘指纹弹窗（标题/进度/提示/取消），失败可重试、取消或错误统一回调一次，页面退后台时正确回调解锁状态 |
| `res/layout/dialog_fingerprint.xml` | 新增指纹提示弹窗布局 |
| `res/values/strings.xml` | 修正“启用指纹解锁需要验证主密码”的过期文案，新增启用提示 |
| `ui/settings/SettingsActivity.java` | 启用指纹时传入按压指纹的提示文案 |
| `importexport/VaultImporter.java` | 多行 JSON 解析失败时给出准确错误，不再逐行误报“非法 JSON” |
| `test/.../ExportImportTest.java` | 新增 2 项：多行非密码库 JSON 只报 1 条错误；多行密码库 JSON 正常导入 |

### 10.3 验证结果

| 命令 | 结果 |
|---|---|
| `.\gradlew.bat testDebugUnitTest` | 通过（当时 46 项） |
| `.\gradlew.bat lintDebug` | 0 error |
| `.\gradlew.bat assembleRelease` | 成功；release APK **114,232 → 115,572 字节（+1,340 B，约 +1.2%）**，未引入任何新依赖 |

真机 vivo X7（API 25，release 包）：

- 解锁页已显示自绘指纹弹窗：标题“解锁密码库”、提示“使用指纹解锁”、取消按钮，
  不再出现“一直 loading 且无法输入主密码”的状态。
- 该机型屏蔽了 adb 模拟触控（`input tap/keyevent` 对应用无效），
  指纹按压/取消后回退主密码的最终人工操作需在手机上完成。
- 未覆盖：API 25 真机上完整的指纹启用、解锁按压路径（需人工按压传感器）；
  文件选择器导入实际文件的端到端流程。
