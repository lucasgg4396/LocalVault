# Changelog

LocalVault 的版本更新记录，最新在前。版本遵循[语义化版本 SemVer](https://semver.org)。

## [1.0.0] - 2026-12-16

首个公开发布版本。

- 完全离线的本地加密密码管理器：无网络权限、无统计、无广告、无云同步
- 主密码解锁：PBKDF2-HMAC-SHA256（600,000 次）派生 KEK，AES-256-GCM 包装随机 DEK；主密码不写入磁盘
- 指纹解锁：Keystore auth-per-use 密钥保护 DEK，密钥失效自动回退主密码
- 记录管理：新增 / 编辑 / 删除 / 复制，字段覆盖主题、分类、APP / 网站、登录名、密码、密钥、
  手机号、邮箱、辅助邮箱、辅助手机号、两步验证器及密钥/恢复密钥、注册时间、状态、备注、
  标签与自定义字段
- 全字段内存搜索：中文、大小写不敏感、部分匹配、多关键词 AND；密码、密钥与两步验证密钥永不参与搜索
- 密码生成器（SecureRandom）、复制后自动清理剪贴板、自动锁定、防截屏（默认 FLAG_SECURE）
- TXT（JSON Lines）与 JSON 导入导出：字段级加密导出、独立备份密码、导入预览、
  5 种冲突处理策略、事务写入
- 外观设置（跟随系统 / 浅色 / 深色）与语言设置（跟随系统 / 简体中文 / English）全局切换
- English: First public release of LocalVault, a fully offline, open-source Android password
  manager with master-password and fingerprint unlock, field-level encrypted export, and
  no Internet permission.
