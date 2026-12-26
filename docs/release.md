# Agent Notes 本地发布清单

本页用于准备可试用的安装包。当前版本 0.4.1，插件 ID 为 `com.liuzhihang.agentnotes`。没有自动上传、签名或发布步骤。

## 构建和核对

1. 对照 [功能规格](../openspec/specs/review-notes/spec.md)、[更新记录](../CHANGELOG.md)、[README](../README.md) 和 `src/main/resources/META-INF/plugin.xml`，核对版本、插件 ID、依赖、最低平台构建、说明和明暗图标。构建时从 `gradle.properties` 写入版本。
2. 使用 JDK 25 和 Gradle Wrapper 在项目根执行以下命令。首次解析依赖需要可用的本地缓存或构建仓库。

```sh
OPENSPEC_TELEMETRY=0 openspec validate --all --strict
./gradlew test buildPlugin verifyPluginStructure
unzip -t build/distributions/agent-notes-0.4.1.zip
shasum -a 256 build/distributions/agent-notes-0.4.1.zip
```

3. 对目标 ZIP 和实际支持的 IDE 分别执行 Plugin Verifier。下面的环境变量指向本机已有的验证工具和解包后的目标 SDK。兼容性判断须检查报告中的结论和每条 API 提示。

```sh
java -Dplugin.verifier.home.dir="$PWD/.local/verifier" -jar "$VERIFIER_CLI" \
  check-plugin build/distributions/agent-notes-0.4.1.zip "$IDE_SDK" \
  -offline -verification-reports-dir "$PWD/build/reports/verifier-041"
```

4. 检查 ZIP 内的产品 JAR 与描述文件，核对 `META-INF/LICENSE` 与仓库的 [MIT 许可](../LICENSE) 内容一致，确认没有测试驱动、示例项目、批注、凭证、录屏或其他开发数据。按 [实机验证规则](../.agents/rules/verification.md) 执行回归。将系统、IDE、安装包摘要、已测入口和未覆盖范围记入 [本版验收](../openspec/changes/archive/2026-12-26-add-review-notes/verification-0.4.1.md)。

### 本次兼容性范围

本机使用 Plugin Verifier 1.411 检查 IU-263.7307.200，结论为 `Compatible`，另有 6 处实验性 API 引用。它们来自 `FileEditorOpenRequest.withFocus` 及异步 `openFile`、`openTextEditor` 的调用。升级平台时重点复验侧栏打开文件、等待定位和焦点行为。最低构建声明不代表所有更高版本均已验证。

## 已授权的沙箱升级与回退

- 识别目标实例的配置目录、独立插件目录、项目路径和进程。确认与日常 IDE 隔离。不要删除或重建项目，保留工作区、配置、系统目录与其他插件。
- 先做私有备份。正常保存并退出目标实例，等锁释放后再次备份项目的 `.idea/workspace.xml` 和原插件目录。以退出后落盘数据为准，记录有序批注、稳定 ID、下一 ID、输出偏好与源文件摘要。不要将明文批注写进报告。
- 仅替换已关闭实例的 `plugins/agent-notes`。用原配置重开同一项目，对比实际加载版本、JAR、工作区数据、项目文件和本次启动日志。
- 需要回退时先单独备份升级后的最新工作区并正常退出。恢复旧插件目录，先沿用最新工作区核对数据。覆盖用户工作区可能丢失新意见，必须另行核实并取得授权。

## 公开发布前

- 核实发布主体、许可与隐私说明、支持渠道、目标 IDE 和系统矩阵。逐项确认实验性 API 风险，在承诺支持的实际版本复验。
- 用合成数据检查分享封面、演示、下载文件和说明。决定发布渠道和签名方式，检查密钥来源，不把令牌放入项目。
- 获得发布授权后，合并发布 PR，在对应的主分支提交上打版本标签。将已验证的 ZIP 和 SHA-256 校验文件上传到 [GitHub Releases](https://github.com/liuzhihang/agent-notes/releases)，再下载校验。
- 首次提交 JetBrains Marketplace 时提供同一安装包、源码与许可链接。分别核实上传、审核和公开上架状态。

[JetBrains 插件标志规范](https://plugins.jetbrains.com/docs/intellij/plugin-icon-file.html) · [发布指南](https://plugins.jetbrains.com/docs/intellij/publishing-plugin.html)
