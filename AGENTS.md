# Agent Notes 协作约定

这个项目是基于 Kotlin 和 IntelliJ Platform 的本地代码审查插件。日常入口是编辑器和原生 Diff 的 **Add Agent Note**、Project 树与 **Review Notes**。用户自行把汇总的 Markdown 复制到其他工具。

## 开始前

1. 确认当前位于本项目，先查看已有变更和适用规格。保护用户文件、批注、未提交改动和正在运行的沙箱。
2. 行为变更从[批注规格](openspec/specs/review-notes/spec.md)、[介绍页规格](openspec/specs/plugin-guide/spec.md)和当前变更的任务开始。0.4.2 可查[复制记录](openspec/changes/archive/2026-12-27-add-copy-and-clear/tasks.md)和[介绍页记录](openspec/changes/archive/2026-12-27-add-welcome-and-updates/tasks.md)。先补场景和可观察的检查项，再改实现。单纯文字修改按需校对链接与实际界面。
3. 按影响面阅读 [插件约束](.agents/rules/plugin.md) 和 [验证规则](.agents/rules/verification.md)。只改目标需要的文件，保持现有 Kotlin 风格。以中文说明影响和未验证项，保留已有英文操作名，介绍页与更新提示同时维护中英文。

## 完成前

- 使用 Gradle Wrapper 和 JDK 25 运行相关检查。版本、最低平台和依赖以 `gradle.properties`、`build.gradle` 为准。安装包为 `build/distributions/agent-notes-<版本>.zip`。
- 写清触发入口、使用的 IDE 构建号、结果和限制。实际交互需在独立 IDE 中复验。检查功能规格、任务、README、版本与变更说明是否一致。
- 生成文件、临时数据、IDE 配置和验证证据留在 `build/` 或 `.local/`。对外演示只使用合成数据。不得把工作区文件、密钥、日志、测试插件或用户剪贴板内容放进安装包和演示。
- 升级个人沙箱须先获明确授权，并按 [本地发布清单](docs/release.md) 备份、核对和保留回滚路径。提交、推送、签名、上传或发布均按当次用户授权执行。
