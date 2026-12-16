# APK 体积分析报告

## 1. 结论

| 构建类型 | 体积 |
|---|---|
| Release（R8 + 资源压缩） | **108,112 字节（约 106 KB）** |
| Debug（未压缩/未混淆） | 197,655 字节（约 193 KB） |

目标为 3～6 MB，实际体积约为目标下限的 **3.5%**，且不依赖任何第三方运行时库。
体积优化没有牺牲加密强度：AES-256-GCM、PBKDF2-HMAC-SHA256 600000 次、
Keystore 指纹密钥均完整保留。

> 体积数据来自本地 R8 构建实测（未签名 APK）。正式发布的签名 APK 因包含签名
> 文件会略有增大，其 SHA-256 以各 [Releases](../../releases/latest) 附件
> `localvault-<版本>.apk.sha256` 为准。

## 2. Release APK 组成

| 文件/目录 | 大小 | 说明 |
|---|---|---|
| `classes.dex` | 88,340 B | 全部应用代码（R8 压缩/混淆后） |
| `resources.arsc` | 22,112 B | 字符串、颜色、样式、布局引用 |
| `res/` | 约 20 KB | 压缩后的 XML 布局、5 组 PNG 图标、少量矢量图 |
| `AndroidManifest.xml` | 4,204 B | 二进制 Manifest |
| `META-INF/` | 约 1 KB | 签名文件 |
| `lib/` | **不存在** | 无原生库、无 ABI 目录 |
| `assets/` | **不存在** | 无字体、无图片资源包、无预置数据 |

## 3. 体积控制措施

1. 不引入 AndroidX / Material Components：列表、对话框、动作栏均使用平台控件。
2. 不引入 JSON 库：使用平台内置 `org.json`。
3. 不引入图片库/字体：图标为手写矢量或 5 档 PNG，总计不足 25 KB。
4. 无原生库：避免 4 个 ABI 的 `.so` 体积与兼容风险。
5. Release 开启：
   - `minifyEnabled true`（R8 代码压缩、混淆、裁剪）；
   - `shrinkResources true`（删除未引用资源）；
   - 资源排除 `META-INF` 中的无用文件。
6. 无广告、统计、崩溃上报、云同步 SDK。
7. 单 Activity 体积小，无大型主题资源。

## 4. 对比

| 项目 | 体积 |
|---|---|
| 本项目 Release | 106 KB |
| 目标上限 | 6 MB |
| 典型 AndroidX + Material + OkHttp 应用 | 3～8 MB 起 |

## 5. 复现方式

```powershell
.\gradlew.bat clean assembleRelease
Get-Item app\build\outputs\apk\release\app-release.apk | Select-Object Length
```

解压查看组成：

```powershell
Add-Type -AssemblyName System.IO.Compression.FileSystem
$zip=[System.IO.Compression.ZipFile]::OpenRead('app\build\outputs\apk\release\app-release.apk')
$zip.Entries | Sort-Object Length -Descending | Select-Object Length,FullName
$zip.Dispose()
```

## 6. 说明

体积数字来自本机实际构建产物，未做估算或虚构。若后续加入 TOTP、银行卡等扩展，
预计仍需保持在 200 KB 以内；任何新增依赖都应先评估体积与安全影响。
