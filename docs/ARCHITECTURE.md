# 架构说明

## 1. 分层

```
UI（Activity + XML 布局）
        ↓ 只在主线程操作 View
VaultRepository（会话、缓存、事务）
        ↓                    ↓
RecordDao / VaultMetaDao     SearchManager（内存索引）
        ↓
VaultDatabase（SQLiteOpenHelper）
        ↓
CryptoManager / VaultKeyManager / KdfManager
        ↓
JCA + Android Keystore
```

- UI 不直接接触 SQL 或密钥材料。
- 仓库持有解锁后的 DEK、解密后的记录缓存与搜索索引；锁定即清空。
- 导入导出层是纯 Java（`org.json` + JCA），可脱离 Android 在 JVM 上测试。

## 2. 关键类

| 类 | 职责 |
|---|---|
| `VaultApp` | 全局单例，持有仓库/设置，监听 Activity 生命周期实现后台自动锁定 |
| `VaultRepository` | 创建/解锁/锁定、记录缓存、事务写入、搜索入口、完整性校验、改主密码 |
| `VaultKeyManager` | 主密码 → KEK → 包装/解包 DEK；DEK 校验值 |
| `KdfManager` | PBKDF2-HMAC-SHA256（基于平台 HMAC 的 RFC 8018 实现，带测试向量） |
| `CryptoManager` | AES-256-GCM 封装（12B nonce、128-bit tag、AAD） |
| `BiometricKeyManager` | Keystore auth-per-use 密钥创建、包装/解包 DEK、失效判断 |
| `BiometricUnlocker` | API 28+ BiometricPrompt / API 24-27 FingerprintManager 兼容层 |
| `VaultDatabase` | 表结构、PRAGMA（secure_delete、DELETE 日志）、升级入口 |
| `RecordDao` | 记录密文的增删改查、损坏记录收集、全量认证校验 |
| `VaultMetaDao` | 单行元数据读写（KDF 参数、加密 DEK、DEK 校验值、库 UUID） |
| `SearchManager` | 全字段内存索引与 AND 搜索；密码、密钥、两步验证密钥永不入索引 |
| `VaultExporter` / `VaultImporter` | TXT(JSONL)/JSON 导出导入、格式与版本校验 |
| `ExportCrypto` | 独立备份密码 KDF、字段加密信封、AAD、密码校验 |
| `ImportPlanner` | 重复检测与 5 种冲突策略 |
| `FieldPolicy` | 导出字段级加密策略（仅影响导出） |

## 3. 主要流程

### 3.1 创建密码库

1. `VaultKeyManager.createVault(password)`：`SecureRandom` 生成 32B DEK、16B 盐、
   UUID、DEK 校验值。
2. PBKDF2 派生 KEK，AES-GCM 包装 DEK（AAD 含库 UUID）。
3. `VaultMetaDao` 写入元数据行；仓库持有 DEK，进入解锁状态。

### 3.2 解锁

1. 主密码路径：读取元数据 → 派生 KEK → 解密 DEK（GCM 认证失败即密码错误或
   元数据损坏）→ 校验 DEK 校验值 → 加载全部记录。主密码最低 4 位；解锁时字符集
   不合规只显示红字提示，不阻止尝试，以兼容旧密码库。
2. 指纹路径：Keystore 解密出 DEK → 同样校验 → 加载。
3. 加载时逐条解密；单条失败记入损坏列表，不影响其他记录。
4. 构建 `SearchManager` 索引；内存中只保留解密后的记录对象。

### 3.3 增删改

- 编辑页只在内存构造 `VaultRecord`，保存时才加密入库（单事务）。
- 写入成功后更新缓存与索引，不重建全部索引。
- 删除为物理删除；`secure_delete` 会清零被释放页面。

### 3.4 搜索

- 输入经 120ms 防抖后在主线程执行内存搜索（数千条记录为微秒级）。
- 查询按空白拆分，所有词必须命中（AND）；中文按子串匹配。
- 额外维护“压缩文本”（去空格、`-`、`.`、`@` 等），支持手机号分开书写时的
  部分匹配。
- 密码、密钥、两步验证器密钥/恢复密钥与类型为 `password` 的自定义字段不进入索引。

### 3.5 导入导出

- 导出：SAF 创建文档 → 后台线程直接写入 `ContentResolver` 流，不落地临时文件。
  备份密码留空时，先提示并校验主登录密码，再以主密码作为备份密码；非空备份密码
  至少 4 位，界面提供随机密码生成按钮。
- 导入：SAF 打开文档 → 限制 64MB → 解析（TXT 行级/JSON 整体）→ 如含加密字段
  则派生备份密钥并校验 → 预览（总数/有效/错误/重复）→ 选择冲突策略 → 事务写入。
- 任何一条加密字段解密失败时，该记录整体不导入。

### 3.6 锁定与自动锁定

- 手动锁定：清空 DEK（字节数组清零）、缓存、索引，关闭数据库。
- 自动锁定：所有 Activity 进入 stopped 后按设置的延迟执行锁定；回到前台时
  基类 `BaseActivity` 发现仓库已锁定即跳转解锁页。
- 应用切到后台期间到达超时也会主动锁定，而不仅是回到前台时检查。

## 4. 线程模型

- UI 线程：所有 View 操作、搜索、列表刷新。
- 后台线程：PBKDF2、AES 批量解密、导入解析、SAF 读写、完整性校验。
- 仓库方法使用 `synchronized` 保护会话状态，UI 通过 `runOnUiThread` 回传结果。

## 5. UI 结构

| 页面 | 说明 |
|---|---|
| `UnlockActivity` | 创建密码库（主密码至少 4 位，字符不合规时输入框下方红字提示）/ 主密码解锁 / 指纹解锁；开启指纹后自动发起验证，失败退避 |
| `MainActivity` | 搜索框、分类 Chips、标签筛选、记录列表、结果计数、空状态 |
| `RecordDetailActivity` | 分组字段、密码/密钥默认隐藏、复制按钮、网站显式点击打开 |
| `RecordEditActivity` | 主题/分类/APP 与网站（普通输入框，填写即生效）/密钥/两步验证/状态/注册时间等表单；密码字符校验红字提示；备注高度最大约屏幕 60%；密码生成器（记忆长度、推荐 20）；未保存修改确认 |
| `SettingsActivity` | 自动锁定、剪贴板、防截屏（关闭时红字风险提示）、指纹、改主密码、策略、完整性验证 |
| `ExportPolicyActivity` | 逐字段导出加密开关 |
| `ImportExportActivity` | 导出选项、导入预览、冲突策略、逐条询问 |

不使用 AndroidX/Material Components；动作栏、对话框、列表均使用平台控件。

## 6. 扩展性

- `VaultRecord` 的 JSON 载荷可平滑增加 `cardNumber`、`idCard` 等字段；旧记录读取
  时缺失字段按空值处理。
- 记录格式版本由数据库 `format_version` 与导出文件 `version` 分别管理。
- KDF 元数据包含算法名与参数，未来可切换到 Argon2id 并在解锁时按需升级。

## 7. 非目标

- 不做云同步、浏览器插件、自动填充服务。
- 不防御已 Root 设备的内存读取。
- 不追求跨平台。
