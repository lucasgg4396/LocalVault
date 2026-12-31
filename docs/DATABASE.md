# 数据库结构

## 1. 概述

- 文件：`vault.db`（应用私有目录）
- 引擎：Android 原生 `SQLiteDatabase`
- 版本：`DB_VERSION = 1`
- 只存两种表：加密记录与密码库元数据
- 不建立任何敏感字段明文索引

## 2. 表结构

### 2.1 `vault_meta`

单行表（`id=1`）。

```sql
CREATE TABLE vault_meta (
  id INTEGER PRIMARY KEY CHECK (id = 1),
  format_version INTEGER NOT NULL,
  kdf_algorithm TEXT NOT NULL,
  kdf_iterations INTEGER NOT NULL,
  kdf_salt BLOB NOT NULL,
  encrypted_dek BLOB NOT NULL,
  dek_nonce BLOB NOT NULL,
  dek_check BLOB NOT NULL,
  dek_check_nonce BLOB NOT NULL,
  vault_uuid TEXT NOT NULL,
  created_at INTEGER NOT NULL
);
```

| 列 | 说明 |
|---|---|
| `format_version` | 数据库/记录格式版本，当前 1 |
| `kdf_algorithm` | 当前为 `PBKDF2-HMAC-SHA256` |
| `kdf_iterations` | PBKDF2 迭代次数（默认 210000；旧库首次解锁后迁移到该值） |
| `kdf_salt` | 16 字节盐 |
| `encrypted_dek` | 用 KEK 包装的 DEK（GCM 密文含 tag） |
| `dek_nonce` | 包装 DEK 时使用的 12 字节 nonce |
| `dek_check` / `dek_check_nonce` | 用 DEK 加密固定校验值的密文与 nonce |
| `vault_uuid` | 密码库 UUID，参与 DEK 包装的 AAD |
| `created_at` | 创建时间（毫秒） |

该表不含主密码、KEK 或任何明文敏感信息。

### 2.2 `records`

```sql
CREATE TABLE records (
  id TEXT PRIMARY KEY NOT NULL,
  payload BLOB NOT NULL,
  nonce BLOB NOT NULL,
  created_at INTEGER NOT NULL,
  updated_at INTEGER NOT NULL
);
CREATE INDEX idx_records_updated ON records(updated_at DESC);
```

| 列 | 说明 |
|---|---|
| `id` | 记录 UUID（明文，仅用于标识与 AAD） |
| `payload` | `VaultRecord` JSON 的 AES-256-GCM 密文 |
| `nonce` | 12 字节随机 nonce |
| `created_at` / `updated_at` | 时间戳，仅用于排序 |

`payload` 包含全部业务字段：主题、分类、APP、网站、登录名、密码、密钥、
关联手机号、邮箱、辅助邮箱/手机号、两步验证器/密钥/恢复密钥、账号注册时间、
状态、安全问题/答案、备注、标签、自定义字段。
分类与标签也在密文中，因此无法按分类做 SQL 查询，全部筛选在内存完成。

## 3. 加密与 AAD

- 记录 AAD：`vault-record-v1|<id>`。
- 若数据库中的 `id` 被篡改，GCM 认证失败，该记录被判为损坏。
- `vault_meta` 中包装 DEK 的 AAD：`vault-dek-v1|<vault_uuid>`。
- 解密失败绝不返回部分明文。

## 4. PRAGMA 与磁盘残留

数据库打开时（`onConfigure`）：

```sql
PRAGMA secure_delete=ON;      -- 删除/覆盖页面时清零
PRAGMA foreign_keys=ON;
PRAGMA journal_mode=DELETE;   -- 使用回滚日志，避免 WAL 长期保留旧页
```

说明：

- 这样可以降低已删除记录在数据库文件中的残留概率。
- 不能保证闪存控制器层面对历史块的物理擦除。
- 记录本身是密文，即使有旧页残留，在没有 DEK 的情况下也不可读。

## 5. 升级策略

- `onCreate` 创建 v1 结构。
- `onUpgrade` 预留按 `oldVersion` 逐级迁移的入口。
- 记录内部 JSON 通过 `RecordCodec` 增删可选字段，不需要改表结构。
- `status`、`registeredAt`、`secret`、`twoFactor*` 等新字段均为 JSON 可选字段，
  旧记录缺失时按空值或 `status=normal` 处理，无需数据库迁移。
- 破坏性变更必须提升 `DB_VERSION` 并编写迁移代码，不允许静默清库。

## 6. 完整性验证

设置页的“数据完整性验证”会：

1. 遍历 `records`；
2. 用当前 DEK 逐条解密并验证 GCM tag；
3. 不保留任何明文；
4. 返回失败记录 ID 列表。

解锁加载时也会收集损坏记录 ID；单条损坏不会阻止其他记录加载。

## 7. 备份与恢复

- 不依赖 Android Auto Backup（`allowBackup=false`，数据域全部排除）。
- 唯一备份途径是应用内 TXT/JSON 导出（可字段加密），导入时事务写入。
- 导出的文件不经过应用缓存目录，直接写入 SAF 选择的文档。
