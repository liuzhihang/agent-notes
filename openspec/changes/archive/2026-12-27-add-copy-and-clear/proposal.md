# Proposal

## Why

一轮审查结束时，用户常常要先导出再清空所有批注。把这两个动作合在一起，同时让需要保留批注的人仍能只复制。

## What Changes

- **BREAKING** 将复制全部的主操作改为 Copy & Clear。单击直接复制当前项目全部批注，写入成功并回读一致后才清空。
- 下拉菜单提供 Copy Only，不切换下次默认动作。单条、多选复制和独立的 Clear All 保持原行为。
- 普通编辑器、原生 Diff、Review Notes 侧栏和独立预览遵循同一规则。导出过期、剪贴板失败均不能误删批注。

## Capabilities

### New Capabilities

无。

### Modified Capabilities

- `review-notes` 调整全量导出、预览入口和写入保护。

## Impact

涉及项目批注服务、剪贴板、侧栏和预览界面、悬浮工具栏、测试与使用说明。不改存储格式、Markdown 格式、已送审的 0.4.1 或用户沙箱。
