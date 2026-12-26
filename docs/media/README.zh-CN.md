# IDEA 里圈代码，一键复制审查意见

[English](README.md) · [简体中文](README.zh-CN.md)

订单刚好 99 元，为什么还要付 8 元运费？在 IDEA 里选中 `total > 99`，给这个边界条件留条批注。加上前面那条“从配置读取运费”，Agent Notes 会把两处代码、文件路径、行号和意见一起复制成 Markdown。粘贴到常用的代码助手，再请它补一个边界测试。

## 演示素材

| 场景 | 视频 | 封面与分享图 |
| --- | --- | --- |
| README 或宽屏文章 | [横版 MP4](agent-notes-demo.mp4) · 22 秒 · 1440 × 900，另有 [循环 GIF](agent-notes-demo.gif) | [横版 PNG](agent-notes-cover.png) |
| 手机图文和视频 | [竖版 MP4](agent-notes-mobile.mp4) · 22 秒 · 1080 × 1440 | [竖版 PNG](agent-notes-mobile-cover.png) |
| 看完整操作 | [IDEA 实机录屏](agent-notes-walkthrough.mp4) · 1920 × 1080 | [横版 PNG](agent-notes-cover.png) |

视频展示的是 0.4.1。[0.4.2 的预览窗口](agent-notes-copy-options.png)里，**Copy & Clear** 复制成功后会立即清空批注。想保留批注，请点旁边的箭头，选择 **Copy Only**。

两支短片均为原创交互示意。先在选区浮栏点 **Add Agent Note** 写下第二条意见，再从右上角预览、复制。结尾切到模拟的 Codex 工作区，右键选择 **Paste**，两条批注一次贴入。输入框随内容展开，滚到第二条后再键入“按这两条意见修改，补上 99 元的边界测试。”这句话由使用者补充，插件只复制批注。

你也可以手动粘贴到 ChatGPT、Antigravity、Claude 或 DeepSeek Harness。画面停在草稿，没有连接应用、发送意见或执行命令。横版保留项目侧栏，竖版收起侧栏。每种画幅的视频封面和分享卡片使用同一张图。视频均为无声 H.264。

[![Agent Notes 桌面演示封面](agent-notes-cover.png)](agent-notes-demo.mp4)

## 完整录屏

[播放使用演示](agent-notes-walkthrough.mp4) · 2 分 08 秒 · IntelliJ IDEA IU-263.7307.200 · Agent Notes 0.4.1

在独立 IDEA 中操作虚构的配送项目，使用真实插件与内置 Compare Files。自动化驱动操作编辑器和控件，录制 IDEA 的窗口内容，叠加章节、操作光标和点击提示。演示将结果粘贴到本地 Markdown 文件，没有发送给外部工具。

MP4 内含 17 个章节。按下面的时间可以直接找到主要操作。

| 时间 | 操作 |
| --- | --- |
| 00:00 | 选中 Kotlin 代码，点选区浮栏的 Add Agent Note |
| 00:10 | 点行号旁的编号复查和编辑 |
| 00:13 | 拖动右下角放大输入区，保留草稿 |
| 00:18 | 选中多行，展开原文并指出边界问题 |
| 00:29 | 取消选区，在右上角操作栏添加整文件意见 |
| 00:35 | 在项目树中给目录写意见 |
| 00:44 | 用 Compare Files 打开 IDEA 原生双栏 Diff |
| 00:54 | 右键左侧选区，批注旧规则 |
| 01:03 | 右键右侧选区，批注新规则 |
| 01:11 | 切到统一视图，打开预览抽屉 |
| 01:17 | 把抽屉转成独立窗口 |
| 01:25 | 删除其中一条，核对编号前移 |
| 01:30 | 关闭 Include code，只带位置与意见 |
| 01:34 | 重新包含代码，复制全部 Markdown |
| 01:44 | 粘贴到本地 Markdown 文件，检查 5 条意见 |
| 01:52 | 在 Review Notes 定位代码，直接打开独立预览 |
| 02:02 | 确认复制后仍能复查，试用清空并取消 |

## 实机配图

[统一 Diff 和预览抽屉](agent-notes-diff.png) · [独立预览的正文与底栏](agent-notes-preview.png)

![独立窗口中的原文、反馈和目录批注](agent-notes-preview.png)

[返回使用说明](../../README.zh-CN.md)
