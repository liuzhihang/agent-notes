# 本地验收记录

2026-12-25，在 macOS ARM64 上使用 IDEA IU-263.7307.200 与 JBR 25.0.4.1。仅使用测试目录内的独立配置、系统目录、插件目录、日志与虚构项目。IDE 进程禁止外网访问。未修改常用 IDEA 安装，未发布。

## 构建与包

- `./gradlew --offline test buildPlugin verifyPluginStructure` 通过。JUnit 4 共 10 项，覆盖行边界、空白、Unicode、动态围栏、子集、路径、重复文本与 IDEA XML 序列化往返。测试结果在 `build/test-results/test/`。
- 安装包为 `build/distributions/agent-notes-0.1.0-SNAPSHOT.zip`，SHA-256 为 `7b9737913433657d5ba1d4d175945d4c33350e8c16731fb6ab4ca34f7a88ac48`。从 ZIP 解压至沙箱后再次比对 JAR，未打包验收辅助插件或测试类。
- JetBrains Plugin Verifier 1.411 离线检查该 ZIP，结论为 Compatible。无内部 API、弃用 API 或兼容性错误。5 处 Experimental 提示均来自同一处非阻塞打开编辑器的公开 API（FileEditorOpenRequest 与 FileEditorManager.openTextEditor）。跨平台版本升级前要重新验证。报告位于 `build/reports/compatibility/IU-263.7307.200/`。

## 原生 UI 验收

在真实 IDEA 图形进程内使用独立的测试辅助插件，在 Swing 事件线程向编辑器派发鼠标事件、触发真实菜单项和按钮、设置输入框文本与树的多选范围，并读取实际树节点、编辑器选区、行号栏标记和系统剪贴板。没有直接调用 Agent Notes 的业务方法伪造结果。两次启动 Alpha 和一次启动 Beta 均已退出。先前的探测阶段还检查了空选区和扩展组。剪贴板已恢复。

| 步骤 | 实际结果 |
| --- | --- |
| 选中 src/demo.json 第 3 行第 3 列至第 5 行第 1 列，右键 Add Agent Note | Write a note 附近弹出，空白时 + Add 禁用。保存得到 L3-L4，精确保留首行部分内容、缩进和最后一个换行 |
| 两个文件共 3 条，编辑第二条意见 | 左侧按文件分组，编号为 1、3 和 2。两个测试文件与添加前 SHA-256 一致。点击文件下的条目可跨文件选中原文，点击行号栏 2 可反向选中批注 |
| 复制单条、跨文件多选及全部 | 从系统剪贴板读回编号 1、1 和 2、1 到 3。路径均为相对路径，含中文多行意见和原文。复制后仍有全部记录 |
| 改名 policy.json 并还原 | 改名时旧标记移除，状态为 File unavailable，仍可复制快照。还原路径后标记恢复 |
| 删除 3，在 demo.json 头部插入空行 | 3 及其标记移除。1 的原始 L3-L4 保持不变，定位选区从偏移 [27,58) 移至 [28,59)，显示 Moved to L4-L5 |
| 完全退出并重启 IDEA | Alpha 恢复 1、2，已编辑意见和编号不变，3 未复现。两条均能定位，移动后的复制内容与重启前逐字节一致 |
| 把 8000 改为 9000 再定位 | 显示 Changed or ambiguous，仅跳到原行，无错误选区。复制文本含 8000，不含 9000 |
| Beta 打开同名文件 | 0 条、无标记、复制按钮禁用。项目外文件、空选区和双光标情形的右键菜单均未出现添加动作 |

本次本地证据在 `build/reports/agent-notes/`。可看 `checks.txt`、`Alpha.out`、`Beta.out`、`note-final.png`、`review.png`、`after-restart.png` 及 `verified-*.md`。这些构建产物会在 clean 时删除。

## 已修复与未测范围

- 最初未加字段标注的不可变状态反序列化为空。用平台 XmlSerializer 复现，添加字段标注后单测和退出重开均通过。另修复了重复片段误挂、改名后旧标记残留。重复片段在重新打开且文件内容变化时保守处理。
- 确认 Floating.CodeToolbar.Extensions、EditorPopupMenu 注册及 macOS 默认键位 ⌥⇧⌘G。沙箱无键盘焦点，未能验证悬停自动显示、浮动按钮点击、实际键盘提交、Esc 或输入法。右键入口和弹层按钮均经过原生 UI 验收。[IDEA 文档](https://www.jetbrains.com/help/idea/working-with-source-code.html)说明悬停工具栏依赖语言和设置。
- 仅普通编辑器。没有实现或运行 Diff 批注。未验证 Windows、Linux、其他 IDEA 构建或真实第三方应用粘贴。未在大文件上做性能测量。
- 沙箱中 JetBrains OS Integration 的后台启动出现错误，早期的测试辅助程序还遇到线程与动作组诊断。辅助程序调整后重新验收。日志中未发现归因到 Agent Notes 的严重错误。
