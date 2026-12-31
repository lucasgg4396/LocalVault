# 加密设计

## 1. 威胁模型

防护目标：

- 设备丢失/被他人拿到时，未解锁无法读取记录。
- 攻击者获取应用数据库文件后，无法离线读取明文（只能尝试口令爆破）。
- 备份文件泄露时，没有备份密码无法读取加密字段。
- 应用自身不联网，不存在传输侧泄露。

不防护：

- 已 Root 且能实时读取进程内存的攻击者。
- 系统输入法、恶意无障碍服务、屏幕录制（可由用户开启防截屏降低风险）。
- 用户主动明文导出后的文件扩散。
- 弱主密码/弱备份密码被离线爆破。
- 未修改默认密码时的数据库：默认密码 `6666` 公开在源码中，此时拿到 `vault.db`
  等同拿到明文（详见 README「已知限制」）。

## 2. 密钥体系

```
主密码 ──PBKDF2-HMAC-SHA256(210000, 随机16B盐)──▶ KEK (32B)
                                                   │
                                                   │ AES-256-GCM 包装
                                                   ▼
随机 DEK (32B) ◀────────────────────────────── 加密后的 DEK + nonce
      │
      │ AES-256-GCM（每条记录独立 nonce）
      ▼
records.payload (BLOB)
```

主密码最低 4 位是产品下限；4 位口令空间很小，只能防误输入，无法抵抗离线爆破。
字符集校验（字母、数字与指定符号）只保证格式，强度仍取决于长度与随机性，
建议使用 12 位以上随机密码。

性能：早期实现（每次迭代重建 HMAC）在 Android 7 老机型实测 PBKDF2-HMAC-SHA256
600,000 次约 11 秒/次；当前默认 210,000 次，并使用预计算 HMAC 中间状态的实现，
创建密码库与解锁耗时明显下降。迭代次数已写入密码库元数据，后续调整只影响新库。

### 2.1 DEK

- 32 字节，`SecureRandom` 生成。
- 只在解锁会话内存在于内存；锁定/进程退出即清零或随进程销毁。
- 修改主密码时不更换 DEK，仅重新包装，避免全库重加密。

### 2.2 KEK 与 KDF

- 算法：PBKDF2-HMAC-SHA256，迭代 **210000**（OWASP 2023 建议 600000，
  这里按 Android 平台性能折中，理由见 2.3）。
- 盐：16 字节随机值，每个密码库/每次修改主密码重新生成。
- 输出：32 字节。
- 参数（算法名、迭代次数、盐）存入 `vault_meta`，便于未来升级。
- 迁移：旧库迭代次数高于当前默认值（例如历史版本的 600000）时，首次成功解锁后
  会用新盐按 210000 次重新包装 DEK，记录数据本身不重新加密。
- 导入/读取外部参数时限制迭代次数在 **100000 ~ 5000000**，防止篡改为资源
  耗尽攻击，同时拒绝过低强度参数。

实现说明：Android 7（API 24）的 `SecretKeyFactory` 不保证提供
`PBKDF2WithHmacSHA256`，因此使用平台 `Mac("HmacSHA256")` 按 RFC 8018
实现标准 PBKDF2 循环。这是对公开标准的直接实现，不是自定义算法，并用
Python `hashlib.pbkdf2_hmac` 生成的向量做了校验。

### 2.3 为什么默认使用 PBKDF2 而不是 Argon2id

评估结论：

1. 项目禁止自行实现 Argon2；可信的 Argon2 实现通常是 NDK 库（每个 ABI 增加
   数百 KB 至 1MB，且需要额外供应链审计）或体量较大的纯 Java 库。
2. 本项目 APK 目标是 3～6 MB，实际做到约 106 KB；引入 Argon2 会使体积翻数倍。
3. 规范允许在评估后使用 PBKDF2-HMAC-SHA256 作为轻量替代，前提是迭代次数足够。
   210000 次已显著高于旧版默认值，且 PBKDF2-HMAC-SHA256 在 Android 7 上可用。
4. 元数据中保存 `kdf_algorithm` 与参数，后续可在不影响旧数据的前提下迁移到
   Argon2id。

因此这是一个明确的、可升级的工程取舍，而不是为了省代码降低强度。

## 3. 记录加密

- 算法：`AES/GCM/NoPadding`，256 位密钥，128 位认证标签。
- nonce：12 字节 `SecureRandom`，每次加密唯一（同密钥下不回退）。
- AAD：`vault-record-v1|<recordId>`，防止密文被搬运到另一条记录。
- 解密失败直接抛异常，不返回部分明文。
- 数据库只存：`id`、密文 BLOB、nonce、创建/更新时间。
- 分类、邮箱、手机号、用户名、备注、自定义字段全部在密文内，无明文索引。

## 4. DEK 校验值

除“包装后的 DEK”外，另有：

```
dekCheck = AES-GCM(DEK, "vault-dek-check-v1", AAD="vault-dek-check-v1")
```

用于指纹路径解出 DEK 后确认密钥正确（主密码路径由 GCM 认证天然保证）。
校验失败则拒绝解锁，避免使用错误 DEK 造成误解密。

## 5. 导出文件加密

导出使用与密码库完全独立的密钥体系：

```
备份密码 ──PBKDF2-HMAC-SHA256(210000, 新随机盐)──▶ 导出密钥 (32B)
```

- 加密元数据写入文件（TXT 首行 / JSON 的 `encryption` 字段）。
- 备份密码留空时，应用要求再次输入主登录密码并校验，校验通过后以主密码作为
  备份密码；导出仍使用独立随机盐，因此不会复用密码库的 KEK。
- 非空备份密码目前至少 4 位。4 位密码空间很小，只能防误输入，无法抵抗离线
  爆破；建议使用应用内生成器产生 12 位以上随机密码。
- 包含随机 `check` 密文用于尽早发现错误备份密码。
- 字段信封：`{"enc":true,"v":1,"alg":"AES-256-GCM","n":...,"c":...}`。
- 字段 AAD：`vault-export-v1|<recordId>|<fieldKey>`，防止字段互换。
  自定义字段的 fieldKey 为 `cf.<customFieldId>`。
- 未加密字段以普通字符串/数组保存，导入时根据类型自动识别。
- 文件版本 `version` 当前为 1；遇到更高版本直接拒绝，保证向前兼容策略明确。

## 6. 指纹解锁

- Keystore 别名：`localvault_biometric_dek_v1`。
- 密钥规格：
  - AES-256-GCM，不可导出；
  - `setUserAuthenticationRequired(true)`；
  - API 30+：`setUserAuthenticationParameters(0, AUTH_BIOMETRIC_STRONG)`；
  - API 24-29：`setUserAuthenticationValidityDurationSeconds(-1)`（每次使用都
    需要认证，必须携带 CryptoObject）；
  - `setInvalidatedByBiometricEnrollment(true)`：新增/删除指纹后密钥失效；
  - `setRandomizedEncryptionRequired(true)`。
- 启用流程：用户已解锁 → 生成密钥 → 指纹认证 → 使用认证后的 Cipher 加密 DEK
  → 保存 iv + 密文到私有 SharedPreferences；启用时不需要再次输入主密码。
- 解锁流程：从 SharedPreferences 取 iv → 初始化解密 Cipher → 指纹认证 →
  使用认证后的 Cipher 解出 DEK → 校验 → 加载记录。
- 密钥失效（`KeyPermanentlyInvalidatedException` 等）或设备安全设置变化：
  自动关闭指纹、清除包装数据、提示使用主密码。
- 指纹失败/取消不会修改任何数据，也不影响主密码路径。
- 修改主密码后，主动重建 Keystore 密钥并重新包装 DEK。

## 7. 密钥与明文生命周期

| 数据 | 处理 |
|---|---|
| 主密码 | 仅存在于输入框与本轮 KDF 的 `char[]`；派生后主动清零 `char[]` |
| KEK | 派生后仅用于包装/解包，`finally` 中清零 |
| DEK | 会话期间驻留内存；锁定时 `Arrays.fill(0)`；指纹路径仅在解包瞬间存在 |
| 记录明文 | 解密后写入缓存（Java String）；锁定时清空缓存 |
| 数据库明文 | 仅在加密前短暂存在于 `byte[]`，`finally` 清零 |
| 导出密钥 | 导出结束 `finally` 清零 char[]；密钥字节仅在本次导出内使用 |
| 导出主密码 | 留空备份密码时临时输入，仅用于本次 KDF 与导出，结束后清零 char[] |

说明：Java `String` 不可变，无法保证立即从内存消失；本应用不声称能防御
Root/内存取证。

## 8. 传输与系统集成

- Manifest 不声明 `INTERNET`，无任何网络库。
- `allowBackup=false`，`dataExtractionRules` 排除所有数据域。
- 默认 `FLAG_SECURE`，阻止截屏与最近任务预览（用户可关闭）。
- 复制敏感内容使用 `ClipDescription.EXTRA_IS_SENSITIVE`（Android 13+），
  到期仅当剪贴板内容未被修改时清空。
- Android 7 生物识别使用已废弃但可用的 `FingerprintManager`，
  API 28+ 使用系统 `BiometricPrompt`；不引入 AndroidX 以减少体积。
- 应用内无 `Log` 输出，无崩溃上报 SDK。

## 9. 数据库残留

- `PRAGMA secure_delete=ON`：删除/覆盖页面时清零内容。
- `PRAGMA journal_mode=DELETE`：避免 WAL 文件长期保留旧页。
- 记录整条加密，索引只包含 UUID 与时间戳。
- 仍无法保证闪存控制器层面的物理擦除；这是 SQLite 与闪存介质的固有限制。

## 10. 随机数

- 所有密钥、盐、nonce 使用 `java.security.SecureRandom`。
- 不硬编码任何密钥或 IV；默认密码模式用的是公开口令而不是密钥，见第 1 节。
- 测试验证同一密钥下连续 512 次加密 nonce 不重复。
