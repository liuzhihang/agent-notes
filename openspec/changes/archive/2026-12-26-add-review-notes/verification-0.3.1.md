# Agent Notes 0.3.1 侧栏与升级验收

2026-12-26，macOS ARM64，IntelliJ IDEA IU-263.7307.200。安装包 `build/distributions/agent-notes-0.3.1-SNAPSHOT.zip` 的 SHA-256 为 `7e80dea83d0baefdc5c8fa39dbf9c8951c9b0ff10bb0d98840e39866233c00eb`。本轮补充[原有 0.3 验收](verification-0.3.md)。

## 侧栏列表

- 在隔离项目 Autotest 用编辑器右键添加一条整文件批注和一条选区批注。在 Review Notes 列表选中一条，点击顶栏的 Clear All，侧栏展示项目内两条记录，确认区提示清空 2 条。此时顶栏隐藏重复入口，确认和取消按钮位于原命中区下方。
- 在 390 像素宽的亮色与暗色侧栏检查正常排版，222 像素宽时保留 Copy All 文字，146 像素宽时三个操作均可见且带提示。146 像素下也能到达确认和取消按钮。Esc 取消确认，再按一次收起预览，记录不变。
- Cancel 返回的 Markdown 和从 Preview 进入时的文本逐字节相同，均为 229 字节。重新启动后两条记录都在。只选中第二条，从顶栏点击 Clear All 并确认，树和编辑器标记均归零。再次启动仍为空。8 个样例源码文件校验值均未变。
- 测试通过独立 QA 插件向实际 IDEA Swing 控件发送鼠标和键盘事件。侧栏截图和运行记录仅包含隔离样例。

## Delta 升级

旧版正在运行时，磁盘最初只记录 2 条。先备份，再让该沙箱保存项目，从工作区确认 5 条。保存后与正常退出后分别留存本地副本。验证新版和实际安装的 JAR 内容一致，比较升级前后的 AgentNotes 状态树，包含所有固定 ID、路径、位置、原文、意见、顺序和输出偏好，完全一致。项目源文件内容也一致。

在 Delta 打开列表，核对 5 组共 10 个树节点。点击顶栏 Clear All 出现 5 条的确认，选择 Cancel 后预览从 #1 开始，返回列表仍有 10 个树节点。所有实际清空都在 Autotest 完成。最后停用此沙箱的 QA 辅助插件并正常启动，日志显示已加载 Agent Notes 0.3.1-SNAPSHOT。未改动日常 IDEA。

## 构建与边界

离线运行 Gradle test、buildPlugin 和 verifyPluginStructure，39 项测试通过。Plugin Verifier 1.411 的结论为 Compatible，仍有 6 处实验性 API 引用。原有 0.1、0.2、0.3 安装包未变。此次只回归了新入口及本地升级，未再跑全量 Diff 和性能矩阵，未在 Windows、Linux 上验证。
