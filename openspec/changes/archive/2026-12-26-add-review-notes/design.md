# Design

## Context

[Agentation](https://www.agentation.com/) 将编号反馈复制到任意工具。[Copy Selection Context](https://plugins.jetbrains.com/plugin/30262-copy-selection-context) 已提供批量收集与行号。[LLM Annotator](https://marketplace.visualstudio.com/items?itemName=ShivaniBaskar.vscode-annotate) 的 VS Code 页面描述了批注、原文变化检测及导出。独立实现 IDEA 中带意见的批量审查，不复用这些产品的实现。

## Goals / Non-Goals

用 Kotlin、Gradle 9.5.0、IntelliJ Platform Gradle Plugin 2.17.0 和 JDK 25，按本机 IU-263.7307.200 验收。不做跨项目共享、分支管理、三方合并或联网。

## Decisions

- 使用[原生 Action 分组](https://plugins.jetbrains.com/docs/intellij/grouping-action.html)。本机 SDK 的 intellij.platform.ide.impl.jar 中 idea/LangActions.xml 定义 Floating.CodeToolbar.Extensions，可直接注册选区动作。另提供 EditorPopupMenu 及快捷键。JBPopup 使用编辑器定位，捕获动作触发时的文本，按半开区间最后一个字符计算结束行。
- 普通编辑器只接受项目根下的本地文件。0.3 使用平台公开的 [DiffExtension](https://plugins.jetbrains.com/docs/intellij/intellij-platform-extension-point-list.html#intellij-platform-diff-xml) 绑定文本查看器。双栏与单侧按文档身份，统一视图用 SDK 263 的严格双向行号转换。统一视图的同一选区只接受单侧连续的源行，校验列偏移与原文。重算后重建可核对的标记，关闭时释放。
- 本地内容以实际 VirtualFile 为准。历史内容用平台 VCS 的版本元数据取得原始路径和版本号。首次添加时记录侧别和版本，旧记录保留兼容。历史批注只在相符的 Diff 中定位，关闭后仍可在侧栏复查复制。无来源的临时文本、二进制与三方合并不推测路径和行号。
- 将整文搜索移出 [UI 线程](https://plugins.jetbrains.com/docs/intellij/general-threading-rules.html) 的频繁操作，复用已验证的位置，按需排版选区。性能验收对照同一份大文件、同一操作路径，分辨插件工作与 IDEA 本身耗时。
- 用[项目工作区持久化](https://plugins.jetbrains.com/docs/intellij/persisting-state-of-components.html)保存固定内部 ID、原始偏移、行号、相对路径、原文与意见。运行时用编辑器范围标记跟踪修改，不将光标状态写入源码。重开时核对原文，避免对不确定的重复文本强行定位。原文变化时允许近似跳转且明确标识。
- [左侧工具窗口](https://plugins.jetbrains.com/docs/intellij/tool-windows.html)提供文件分组、多选、编辑和删除，导出按稳定顺序，使用动态长度的 Markdown 围栏，始终以原始快照为准。
- 0.2 延续现有工作区字段，从原始文件名推断围栏语言，使已有批注无需迁移。所有复制入口共享格式化函数，预览保存打开时的同一份文本。
- 参考 [Agentation](https://github.com/benjitaylor/agentation) 的就地操作方式，按后续试用反馈采用 IDEA 打开 HTML 时的右上角悬浮交互。SDK 263 的 OpenInBrowserFloatingToolbarProvider 使用 editorFloatingToolbarProvider 动态扩展点。注册独立 ActionGroup，共享平台布局、鼠标唤起、淡出和 Esc 行为，按选区及本文件批注控制动作可见性。
- 用相同的编号样式关联编辑器和文件分组列表。高亮只覆盖能核对的字符，点击编号就近展开原文与操作，保存保持当前布局。弹层自适应明暗主题，路径与范围放在输入框上方。侧栏和卡片的单条动作统一为编辑、复制、分隔、删除，保留文字提示和键盘操作。窄侧栏的原文区根据实际可用宽度和字体决定是否横向滚动。
- 表单和编号跟随 JBUI 主题。悬浮入口在同一原生 ActionGroup 中切换两个 CustomComponentAction，平台底色透明，组件用单层抗锯齿圆钮或胶囊，深浅主题分别调整石墨底色。用选区短线与彩色星芒识别入口，展开后图标带操作提示和无障碍名称。关闭保留选区与批注。通过编辑器颜色方案注册精确范围背景，让代码语法色保持可读。

- 参考 [Agentation Output](https://www.agentation.com/output) 试做过四档预览。按实机反馈简化为一个 Include code 开关，默认导出原文。关闭后省去选区和语言围栏，保留原始定位、意见、Diff 侧别、短版本号与定位状态。项目内记住选择，不影响本地复查。悬浮栏与抽屉共同使用当前 IDE 的主题色，区分激活、禁用和悬停。
- 根据侧栏宽度反馈，侧栏 Preview 使用 IDEA [DialogWrapper](https://plugins.jetbrains.com/docs/intellij/dialog-wrapper.html) 的非模态窗口，交由平台记住尺寸。悬浮预览继续在编辑器内按空间展开，展开后提供转窗口按钮。两者同一时间只显示一份，转移同一份 Markdown 和滚动内容，按可见字符位置重新定位，避免宽度改变导致跳段。独立窗口归项目所有，关闭编辑器不影响窗口。
- 窗口只使用系统标题栏，正文左右各留 6 个逻辑像素，使用随主题变化的低对比度细线和 8 像素圆角，滚动区跟随内沿裁切。保留正文内部缩进和滚动条空间。独立窗口与输入弹层的主操作都在右下角。独立预览只保留一条固定底栏，左侧 Clear All，中间计数，右侧 Include code 和 Copy All。确认按钮与清空入口错开。窄窗按控件实际宽度收短标签。悬浮抽屉继续在原位展开，空间不足时省去标题。
- 输入使用平台可调整大小的 JBPopup。最小尺寸保留输入、引用和提交区，拖动后多出的高度分配给反馈。切换引用时按引用区高度差调整弹层，不保存全局尺寸。
- 从编辑器返回独立窗口时重新核对当前锚点，只在位置状态有变化时重新格式化预览。源码快照和原始行号保持不变，输入时不重复格式化全部批注。
- 结合 [Collect UI 的 Inbox 示例](https://collectui.com/designs/inbox-ui-design-inspiration) 和真实截图复核，悬浮预览展开时复用原按钮行，向上展开时它在底边，向下时在顶边。保持预览按钮命中区域，外框只绘制一层，清空和复制分开放置。侧栏列表直接提供 Clear All、Preview 和 Copy All，窄栏按实际可用宽度折叠文字。
- 从列表点击 Clear All 只替换顶栏，不开预览。确认按钮避开原点击区，取消、Esc、隐藏侧栏或记录变化恢复原状态。在预览中使用各自的确认区。确认只清除刚核对的本项目批注，取消定位任务、释放所有文档标记与监听，保留输出偏好和内部 ID 进度。复制不触发清空。
- 参考 [Dropdown](https://collectui.com/designs/dropdown-ui-design-inspiration) 中按钮与内容同框展开的手法和 [AI Agents](https://collectui.com/designs/ai-agents-ui-design-inspiration) 的轻量状态提示。复用 Markdown 格式化时的段落边界，依据每段原始路径请求 IDEA 的语法着色，在后台解析选区，原文和复制内容不变。

- 按范围存储批注。旧数据默认对应选区，无选区时对整个文件添加，项目树对单一文件或目录添加。整文件和目录只保存相对路径、范围、意见与适用的 Diff 来源，不为其建立行锚点。目录通过平台 [VFS](https://plugins.jetbrains.com/docs/intellij/virtual-file-system.html) 核对身份并定位到 Project 树，不遍历子项。统一视图无选区时和共有行一样优先采用右侧，提交前展示侧别。

- 预览按格式化器给出的真实标题偏移放置单条删除按钮，只为视口中的标题创建控件。按钮不写入 Markdown。复用操作区确认编号和文件，保留原记录列表引用以拒绝过期确认。删除后按仍在阅读的编号和像素偏移恢复位置，当前条目已删除时优先定位下一条。
- 详情卡片按同一个编辑器中的编号切换。卡片与侧栏详情在右上角显示编辑、复制、删除。单条删除用 IDEA 垃圾桶，清空用带列表短线的垃圾桶和 Clear All 文字。侧栏区分同名文件，未核对的记录在右侧显示状态点，并在详情的位置行展示完整状态。
- 行号区保留透明内边距，依据行距调整徽标，用 IDE 的原生缩放适配字体变化。预览用可见标题的位置在原有空行上画分隔线，保留复制内容、选区偏移和滚动位置。
- 工作区 ID 继续唯一标识一条批注，定位、删除和重选只依赖 ID。显示序号在加载、新增和删除时按项目内顺序计算，单条和多选沿用该位置。只替换受影响的行号图标，保留已有选区锚点。悬浮栏单行布局为两位计数留出宽度。

## Risks / Trade-offs

- 工作区和系统剪贴板可含源码 → 只在用户复制时写入剪贴板，说明本机存放位置和保密边界。
- 工具栏依赖语言及用户设置 → 保留右键和快捷键。
- 移动、重命名、同文多处匹配 → 不自动跨文件猜测，保留原始证据并标明状态。

## 0.4.1

- 重开时区分已验证的移动与有歧义的替换。只保留轻量的本地上下文特征，旧数据可保守回退到原位复核。文档跟踪按需重试，并优先回应用户点击。
- 侧栏和编号卡片用原位确认防止误删，按路径保留分组状态。目录后缀只在必要时参与区分，反馈高度受可见空间约束。
- 复用同一个预览组件，合并位置通知，复制之前核实。以 100 条单行和 98 行选区对照测试大输出，避免长文本在每次宽度变化时重做全部换行。
- README 首屏用可循环的短演示说明从圈选到复制的用途，另附由隔离 IDEA 实例录制的完整流程。仅使用虚构文件和意见，共用一张短片封面和分享图。
