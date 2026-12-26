# 更新记录

## [0.4.2](https://github.com/liuzhihang/agent-notes/releases/tag/v0.4.2) · 2026-12-27

- 全量复制默认使用 **Copy & Clear**。单击后复制当前项目的全部批注，成功后立即清空，无需再次确认。写入失败、回读不符或批注、位置状态、导出设置发生变化时保留批注。
- 点右侧箭头选择 **Copy Only**，直接复制并保留批注。单条、多选复制和独立的 **Clear All** 行为不变。
- 首次使用自动打开入门页，可切换示例的 **Include code** 查看导出效果。升级后点通知查看更新，也可从 **帮助 → Agent Notes** 重新打开两个页面。更新提醒可关闭。

## [0.4.1](https://github.com/liuzhihang/agent-notes/releases/tag/v0.4.1) · 2026-12-26

首次公开发布。支持在 IDEA 普通编辑器、原生 Diff 和项目树中添加批注，预览并复制为 Markdown。

- **编号**　按数字的可见轮廓居中，保持普通编辑器和 Diff 的行号区宽度与原有点击范围。
- **选区**　从 IDEA 选区浮栏添加批注时，收起浮栏，留出空间写下反馈。
- **定位**　重开普通文件或工作区 Diff 时，先检查原文和上下文。遇到同样的返回值出现在另一个方法中，保留快照并提示复核。恢复原文后可再次点击。打开带多条批注的文件时优先核实所点的那一条。
- **复查**　侧栏区分同名文件，为多行反馈分配可用空间。新增和编辑保留有效反馈的缩进和换行。编号卡片和侧栏均在原处确认单条删除，保留其余分组的折叠状态。
- **预览**　抽屉和独立窗口同步更新位置提示，复制前再次核对。长输出切换到横向滚动，保留完整 Markdown、语法着色预算和逐条删除入口。
- **布局**　独立预览使用细圆角边框和固定底栏，左下角清空，右下角复制全部。带列表短线的垃圾桶用于清空，普通垃圾桶用于删除单条。编号卡片和侧栏详情依次提供编辑、复制、删除。拖动批注框边缘或右下角可放大输入区，展开原文时保留手动调整的高度。
- **兼容**　继续使用已有插件 ID 和工作区。旧批注不会补录用户未选中的源代码，缺少定位依据时只检查原始偏移和行号。

## 0.4.0 · 本地预览

- 侧栏 **Preview** 打开可调整尺寸的独立非模态窗口，编辑器与 Diff 的抽屉可以转为独立窗口。
- **Review Notes** 顶部可清空本项目批注并就地确认，复制后保留批注。

[上一版验收](openspec/changes/archive/2026-12-26-add-review-notes/verification-0.4.md) · [0.3.1](openspec/changes/archive/2026-12-26-add-review-notes/verification-0.3.1.md) · [0.3](openspec/changes/archive/2026-12-26-add-review-notes/verification-0.3.md) · [0.2](openspec/changes/archive/2026-12-26-add-review-notes/verification-0.2.md) · [0.1](openspec/changes/archive/2026-12-26-add-review-notes/verification.md)
