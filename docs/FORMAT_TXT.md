# TXT 格式规范（JSON Lines）

- 编码：UTF-8（无 BOM 也可；导入会容忍 BOM）。
- 扩展名：`.txt`。
- 结构：首行为元数据，其后**每行一条完整记录**。空行跳过。
- 文件末尾是否带换行均可。
- 单文件导入上限：64 MB。

## 1. 元数据行

第一行非空行必须是：

```json
{"__vault_meta":true,"format":"vault-txt","version":1,"createdAt":1796900000000}
```

含加密字段时追加：

```json
{"__vault_meta":true,"format":"vault-txt","version":1,"createdAt":1796900000000,
 "encryption":{
   "alg":"AES-256-GCM","v":1,
   "kdf":{"alg":"PBKDF2-HMAC-SHA256","i":600000,"s":"<base64 salt>"},
   "check":{"n":"<base64 nonce>","c":"<base64 ciphertext>"}
 }}
```

- `s`：16 字节随机盐的 Base64。
- `check`：用导出密钥加密常量 `vault-export-check-v1` 的结果，
  AAD 为 `vault-export-check-v1`，用于提前校验备份密码。
- 导入时若缺少元数据但存在加密信封，则拒绝导入。
- 无加密字段的明文文件也写元数据行，便于版本识别。

## 2. 记录行

```json
{"id":"uuid","name":"Google","app":"Google","website":"https://google.com",
 "username":"user@gmail.com","password":"123456","phone":"13800000000",
 "email":"user@gmail.com","recoveryEmail":"backup@gmail.com",
 "recoveryPhone":"","securityQuestion":"","securityAnswer":"",
 "notes":"主账号","tags":["工作","重要"],
 "customFields":[{"id":"cf-uuid","name":"工单号","type":"text","value":"OPS-1"}],
 "createdAt":1796900000000,"updatedAt":1796900000000}
```

字段说明：

| 字段 | 类型 | 说明 | 默认导出加密 |
|---|---|---|---|
| `id` | string | 记录 UUID；缺失时导入生成 | 否 |
| `name` | string | 名称 | 否 |
| `category` | string | 分类 | 否 |
| `app` | string | 应用名 | 否 |
| `website` | string | 网站 | 否 |
| `username` | string | 用户名 | 否 |
| `password` | string | 密码 | **是** |
| `phone` | string | 手机号，可多值（逗号/换行） | **是** |
| `email` | string | 邮箱，可多值 | **是** |
| `recoveryEmail` | string | 辅助邮箱 | **是** |
| `recoveryPhone` | string | 辅助手机号 | **是** |
| `securityQuestion` | string | 安全问题 | **是** |
| `securityAnswer` | string | 安全问题答案 | **是** |
| `notes` | string | 备注（可多行，用 `\n`） | **是** |
| `tags` | array 或加密信封 | 标签数组 | 否 |
| `customFields` | array | 自定义字段 | 按字段设置 |
| `createdAt` / `updatedAt` | number | 毫秒时间戳 | 否 |

空字段可以省略。`customFields` 元素：

```json
{"id":"cf-uuid","name":"字段名","type":"text","value":"值"}
```

`type` 取值：`text`、`password`、`url`、`email`、`phone`、`multiline`。
`password` 类型的自定义字段不参与搜索。

## 3. 加密字段信封

被加密的字段值替换为：

```json
{"enc":true,"v":1,"alg":"AES-256-GCM","n":"<base64 nonce>","c":"<base64 ciphertext>"}
```

- AAD：`vault-export-v1|<recordId>|<fieldKey>`。
- `fieldKey` 为字段名；自定义字段为 `cf.<customFieldId>`。
- `tags` 加密时，信封的明文是 JSON 数组字符串。
- 未被加密的字段保持普通字符串/数组，导入时按类型识别。

## 4. 导入规则

1. 逐行解析；非法 JSON 行记录错误，继续处理其他行。
2. 识别元数据行并检查 `version`；高于当前支持版本则整体拒绝。
3. 若存在加密信封：
   - 必须提供备份密码；
   - 使用元数据中的 KDF 参数派生密钥并校验 `check`；
   - 密码错误或任一字段认证失败：该记录不导入，计入错误数。
4. 解密失败不会产生“部分字段”的记录。
5. 记录 `id` 缺失或超长时生成新 UUID；若该记录含加密字段，加密字段使用
   文件中的 `id` 作为 AAD，因此缺失 `id` 会导致解密失败（导出文件始终带 `id`）。
6. 导入前展示预览：总记录数、可导入数、错误数、重复数。
7. 冲突策略：全部新增 / 跳过重复 / 覆盖 / 合并 / 逐条询问，默认“跳过重复”。

## 5. 示例

### 5.1 明文

```
{"__vault_meta":true,"format":"vault-txt","version":1,"createdAt":1796900000000}
{"id":"0b9d...","name":"Google","username":"user@gmail.com","password":"123456"}
```

### 5.2 部分字段加密

```
{"__vault_meta":true,"format":"vault-txt","version":1,"createdAt":1796900000000,
 "encryption":{"alg":"AES-256-GCM","v":1,
 "kdf":{"alg":"PBKDF2-HMAC-SHA256","i":600000,"s":"..."},
 "check":{"n":"...","c":"..."}}}
{"id":"0b9d...","name":"Google","username":"user@gmail.com",
 "password":{"enc":true,"v":1,"alg":"AES-256-GCM","n":"...","c":"..."}}
```

## 6. 版本策略

- 当前 `version=1`。
- 只做向后兼容的字段新增；删除/改义字段必须提升版本号。
- 导入遇到更高版本直接拒绝，不尝试猜测。
- 低版本文件永远保持可导入。
