# 参与贡献

感谢关注 LocalVault。欢迎提交 Issue 与 Pull Request。

## 报告问题

- **安全漏洞不要公开提交**，请按 [SECURITY.md](SECURITY.md) 私下报告。
- 其他问题请注明：设备型号、Android 版本、应用版本、复现步骤与预期结果。
- 分享日志、导出文件或截图前，先移除其中的私人数据。
- 报告导入/导出问题时，附上可复现的最小文件（可用虚构数据）。

## 提交改动

环境要求：

- JDK 17
- Android SDK Platform 35、Build-Tools 35.0.0（Gradle wrapper 已随仓库提供，版本 8.14.5）

本地验证（推送前请在本地全部跑通）：

```powershell
.\gradlew.bat testDebugUnitTest          # JVM 单元测试
.\gradlew.bat lintDebug                  # Android Lint，0 error
.\gradlew.bat assembleDebug              # Debug 构建
```

约定：

- 设备测试优先使用已连接的真机；只有检测不到真机时才使用模拟器。
- 每个 PR 聚焦一项改动；用户可感知的变化请写入 [CHANGELOG.md](CHANGELOG.md)。
- 项目刻意保持**零第三方运行时依赖**与**无网络权限**：请勿引入任何需要
  `INTERNET` 权限或第三方运行时库的功能；确需引入依赖时，说明用途并同步更新
  [docs/DEPENDENCIES.md](docs/DEPENDENCIES.md) 与 [docs/APK_SIZE.md](docs/APK_SIZE.md)。
- 修改加密或存储逻辑时，请同步补充单元测试，并说明对旧版本数据文件的兼容性。
- 版本发布由维护者执行，流程见 [README](README.md) 的“发布流程”一节；
  请勿在功能提交中修改 `versionName` / `versionCode`。

## 许可

提交即表示同意将你的贡献以项目的 [MIT License](LICENSE) 授权发布。
