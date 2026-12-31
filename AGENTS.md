# AGENTS.md

仓库级 AI 约定，随仓库提交，供所有协作者与 AI 工具遵守。

## 一、Push 前检查

用户说「push 前检查」「跑一下 CI」等类似表述时，AI 必须**在本地实际执行**下面三条命令（与 [.github/workflows/ci.yml](.github/workflows/ci.yml) 一致），不能只做静态审查：

```powershell
.\gradlew.bat testDebugUnitTest --no-daemon --console=plain
.\gradlew.bat lintDebug --no-daemon --console=plain
.\gradlew.bat assembleDebug --no-daemon --console=plain
```

前提：本机已有 JDK 17、Android SDK Platform 35 与 Build-Tools 35.0.0；Gradle wrapper 随仓库提供，不要升级。

判定与反馈：

- 三条全部 `BUILD SUCCESSFUL` 才算通过；任一条失败，把首个失败错误的原文反馈给用户并给出修复方案。
- `lint { abortOnError true }`，任何 lint error 都会中断构建；warning 不阻断，无需处理。

禁止用这些手段「过检查」：改 `abortOnError false`、新增 `lint-baseline.xml`、删除或跳过测试、降低 `minSdk`。

已知坑：

- **NewApi 不跨方法推断**：调用方已用 `Build.VERSION.SDK_INT` 判断后再调用高版本 API，Lint 仍会报错，需在高版本方法上标注 `@TargetApi`（或 `@RequiresApi`），不要为消警告改业务逻辑。示例见 `ImportExportActivity.writeToDownloads`。
- 本地不跑 `lintDebug` 就推送，很容易出现「本地能编译、CI 红」。
- AI 看不到 GitHub Actions 云端日志，只能依据用户贴出的日志或 `gh run view --log-failed` 排查。

## 二、发布流程

用户提出「发版 / 发布新版本」时，AI 按下列步骤执行，**每一步都要交互确认**：

1. **询问并建议版本号**：读取 `app/build.gradle` 当前的 `versionName` / `versionCode` 与 `v*` tag 历史，给出建议（有功能改动升 minor，纯修复升 patch；`versionCode` 必须大于历史所有 tag）。
2. **等用户确认版本号**，再改 `app/build.gradle`，并在 [CHANGELOG.md](CHANGELOG.md) 顶部新增同版本的**非空**条目。
3. **征得同意后执行 Git 操作**：提交（说明用 `Release x.y.z`）→ 推送 `main` → `git tag -a vX.Y.Z -m "Release X.Y.Z"` → 推送该 tag。
4. 告知用户：到 GitHub Actions 手动运行 **Prepare release draft**，填 tag（发布说明可留空，留空即直接使用 CHANGELOG 对应条目；手填时单行内用 `\n` 表示换行），检查草稿后 Publish。

硬性约束：

- tag 必须严格等于 `v` + `versionName`，且指向 `main` 上的提交；该 tag 不能已有同名 Release 或草稿。
- Release 说明格式：中文 3–5 条 bullet → 空行 → 英文 3–5 条 bullet，不带标题（`scripts/release.py check-body` 会严格校验）；该输入已改为可留空，留空时不校验此格式，说明直接取自 CHANGELOG 对应条目。
- 未经用户确认，不要自行 commit、push 或打 tag。

## 三、提交约束

- 功能提交不要修改 `versionName` / `versionCode`。
- 保持零第三方运行时依赖、无 `INTERNET` 权限。
- `gradlew` 在 Git 中必须保持 `100755`，否则云端 `./gradlew` 无法执行。
- `local.properties`、`*.keystore`、`*.jks`、`*.apk` 已被 `.gitignore` 忽略，禁止强制加入提交。
