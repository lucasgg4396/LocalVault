# JSON 格式规范

- 编码：UTF-8。
- 扩展名：`.json`。
- 单个 JSON 对象，包含元信息与 `records` 数组。
- 单文件导入上限：64 MB。

## 1. 顶层结构

```json
{
  "format": "vault",
  "version": 1,
  "createdAt": 1796900000000,
  "encryption": { "...": "可选，仅加密导出时出现" },
  "records": [ { "...": "记录对象" } ]
}
```

| 键 | 类型 | 说明 |
|---|---|---|
| `format` | string | 固定 `"vault"` |
| `version` | number | 当前为 `1`，高于支持版本直接拒绝 |
| `createdAt` | number | 导出时间（毫秒） |
| `encryption` | object | 加密元数据，明文导出时省略 |
| `records` | array | 记录数组 |

## 2. 加密元数据

```json
{
  "alg": "AES-256-GCM",
  "v": 1,
  "kdf": {
    "alg": "PBKDF2-HMAC-SHA256",
    "i": 210000,
    "s": "<base64 salt>"
  },
  "check": {
    "n": "<base64 nonce>",
    "c": "<base64 ciphertext>"
  }
}
```

- 备份密码与主密码无关，可单独设置。
- 应用内导出时若备份密码留空，会要求确认主登录密码并以主密码作为备份密码；
  文件格式与加密元数据不变。
- 非空备份密码目前至少 4 位；4 位密码强度不足，建议使用应用内生成器产生
  12 位以上随机密码。
- `check` 是常量 `vault-export-check-v1` 的 AES-GCM 密文，AAD 同常量。
- 导入时校验迭代次数范围（100000～5000000）与盐长度（8～64 字节），
  防止恶意参数造成资源耗尽。

## 3. 记录对象

字段与 [TXT 格式规范](FORMAT_TXT.md#2-记录行) 完全一致：

```json
{
  "id": "0b9d4b1c-...",
  "topic": "Google",
  "category": "邮箱",
  "app": "Gmail",
  "website": "https://google.com",
  "loginName": "user@gmail.com",
  "password": {"enc":true,"v":1,"alg":"AES-256-GCM","n":"...","c":"..."},
  "secret": {"enc":true,"v":1,"alg":"AES-256-GCM","n":"...","c":"..."},
  "phone": "13800000000",
  "email": {"enc":true,"v":1,"alg":"AES-256-GCM","n":"...","c":"..."},
  "twoFactor": {"enc":true,"v":1,"alg":"AES-256-GCM","n":"...","c":"..."},
  "twoFactorSecret": {"enc":true,"v":1,"alg":"AES-256-GCM","n":"...","c":"..."},
  "twoFactorRecovery": {"enc":true,"v":1,"alg":"AES-256-GCM","n":"...","c":"..."},
  "status": "normal",
  "registeredAt": "2020-05-01",
  "notes": {"enc":true,"v":1,"alg":"AES-256-GCM","n":"...","c":"..."},
  "tags": ["工作"],
  "customFields": [
    {"id":"cf-uuid","name":"工单号","type":"text","value":"OPS-1"}
  ],
  "createdAt": 1796900000000,
  "updatedAt": 1796900000000
}
```

- 每个字段可独立为明文或加密信封；字段含义与默认加密策略见
  [TXT 格式规范](FORMAT_TXT.md#2-记录行)。
- 为兼容旧文件，`recoveryPhone`、`securityQuestion`、`securityAnswer`、`tags`
  仍可导入导出；`status` 缺省按 `normal` 处理。
- 自定义字段可单独设置 `encryptOnExport`；启用后仅 `value` 被替换为信封：
  ```json
  {"id":"cf-uuid","name":"工单号","type":"text",
   "value":{"enc":true,"v":1,"alg":"AES-256-GCM","n":"...","c":"..."}}
  ```
- `tags` 若加密，信封明文为 JSON 数组字符串。
- 加密字段 AAD：`vault-export-v1|<recordId>|<fieldKey>`；
  自定义字段 `fieldKey=cf.<customFieldId>`。

## 4. 导入规则

1. 顶层必须是对象且包含 `records` 数组，否则按 TXT(JSONL) 尝试解析。
2. 检查 `version`；未支持版本直接拒绝。`format` 仅作标识，缺失或非 `vault`
   时仍按含 `records` 的 JSON 解析。
3. 若存在 `encryption`：
   - 要求输入备份密码；
   - 派生密钥并校验 `check`；
   - 逐字段解密，任何字段认证失败则该记录整体不导入。
4. 明文/部分加密/完全加密文件均可导入。
5. 导入预览与冲突处理与 TXT 相同（5 种策略，默认跳过重复）。
6. 写入使用单个数据库事务，任一条写入失败则整体回滚。

## 5. 兼容性

- 导入器接受我们自己导出的 JSON，也接受相同结构的纯明文 JSON。
- 仓库根目录的 `example-data.json` 是一份可直接导入的明文示例：8 条记录，覆盖全部
  字段、`normal`/`deleted` 两种状态与 6 种自定义字段类型。
- 未识别的字段会被忽略，便于未来扩展。
- 字段类型宽松：数字会按字符串读取（除 `createdAt`/`updatedAt`）。
- 旧版本文件在升级后仍可导入；必要时通过 `version` 增加迁移逻辑。
