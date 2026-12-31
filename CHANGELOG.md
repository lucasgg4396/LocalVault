# Changelog

LocalVault 的版本更新记录，最新在前。版本遵循[语义化版本 SemVer](https://semver.org)。

## [1.2.1] - 2026-12-31

- 修复复制 / 新增记录未判重：保存前按主题 + 登录名判重，重复时在登录名下方红字提示；编辑仅在标识被改动时判重，历史重复记录仍可正常保存
- 修复密钥类输入框被当成密码输入、中文输入法被屏蔽：附加密钥、验证器密钥与恢复码改为普通文本输入
- 新增手动排序：长按操作条提供上移 / 下移，仅调整修改时间即可把指定账号挪出首屏，首条隐藏上移、末条隐藏下移
- 导出弹框备份密码框内嵌眼睛按钮，可切换明文查看，切到明文导出时随输入框一起隐藏
- English: LocalVault 1.2.1 blocks saving records whose topic and login name already exist, fixes Chinese input in key fields, adds manual up/down ordering from the long-press action strip, and adds an eye toggle inside the export password field.

## [1.2.0] - 2026-12-31

- 记录与字段重构：主题（topic）/ 登录名（loginName）统一命名，导入判重改为两者完全一致，导出文件名区分 vault-plain- 与 vault-enc-
- 主页长按操作：条目内嵌「删除 / 多选」操作条，支持切换条目、全选与批量删除，切换分类或搜索自动清空勾选
- 分类与标签改版：分类改为小圆角色块，标签改为暖橙胶囊并以圆点分隔，支持逐块编辑，自定义字段两行布局并带删除确认
- 界面细节：密码「生成」内嵌输入框、必填项改为输入框下方红字提示、导出默认改为 JSON、启动图标改为圆角渐变锁、移除列表快速滚动条
- 密码校验：特殊字符集新增「.」，校验白名单与生成器符号集同步扩展；本地签名脚本改 GBK + CRLF，修复乱码与命令错位
- English: LocalVault 1.2.0 rebuilds records around topic and login name, adds in-row long-press actions with multi-select batch delete, redesigns categories as rounded chips and tags as warm-orange pills with per-chip editing, polishes form spacing and required-field hints, defaults export to JSON, accepts a dot in passwords, and fixes the local signing script encoding.

## [1.1.0] - 2026-12-28

- 解锁性能：改为自研 PBKDF2 实现，迭代次数由 600,000 调整为 210,000，旧密码库首次解锁时自动迁移
- 界面改版：卡片式布局与紧凑列表，设置拆分二级页面并新增独立关于页
- 主页交互：顶栏动作改为平铺，标签筛选改为窄高侧栏弹窗
- 免密直进与交互安全：默认密码模式、自定义导出目录、指纹提示与防重复提交
- 剪贴板自动清理：独立设置页、显影开关与前台服务倒计时
- 导出修复：Android 10 以上写下载目录的 API 调用补充版本标注，CI lint 恢复通过
- 构建与发版：固定 build-tools 35.0.0，release 签名支持 java.home 兜底，新增本地签名脚本
- English: LocalVault 1.1.0 speeds up unlocking with an in-house PBKDF2 implementation and
  automatic migration of existing vaults, refreshes the UI with card layouts and secondary
  settings pages, adds clipboard auto-clear with a countdown, passwordless quick entry and a
  custom export directory, and fixes the Android 10 download-directory export to pass CI lint.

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
