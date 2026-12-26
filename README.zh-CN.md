<h1 align="center">
  <a href="https://github.com/liuzhihang/agent-notes"><picture>
    <source media="(prefers-color-scheme: dark)" srcset="src/main/resources/META-INF/pluginIcon_dark.svg">
    <img src="src/main/resources/META-INF/pluginIcon.svg" width="56" height="56" align="absmiddle" alt="">
  </picture> Agent Notes</a>
</h1>

<p align="center">在 IntelliJ IDEA 里写批注，把代码、行号和意见一起复制成 Markdown，交给编程助手。</p>

<p align="center">
  <a href="README.md"><img alt="English README" src="https://img.shields.io/badge/English-455468?style=flat-square"></a>
  <a href="README.zh-CN.md"><img alt="简体中文 README" src="https://img.shields.io/badge/%E7%AE%80%E4%BD%93%E4%B8%AD%E6%96%87-455468?style=flat-square"></a>
  <a href="https://x.com/liuzhihangs"><img alt="X · @liuzhihangs" src="https://img.shields.io/badge/%40liuzhihangs-24292F?style=flat-square&amp;logo=x&amp;logoColor=white"></a>
  <a href="CHANGELOG.md"><img alt="Agent Notes 0.4.2" src="https://img.shields.io/badge/version-0.4.2-7054DB?style=flat-square"></a>
  <a href="LICENSE"><img alt="MIT License" src="https://img.shields.io/badge/license-MIT-755338?style=flat-square"></a>
</p>

<p align="center">
  <a href="docs/media/agent-notes-demo.mp4"><img src="docs/media/agent-notes-demo.gif" alt="在 Shipping.kt 中标注运费规则，预览两条批注并粘贴到模拟的 Codex 工作区"></a>
</p>

<p align="center">
  <a href="docs/media/agent-notes-demo.mp4">交互示意（0:22）</a> &emsp;
  <a href="docs/media/agent-notes-walkthrough.mp4">IDEA&nbsp;实机录屏（2:08）</a> &emsp;
  <a href="docs/media/agent-notes-mobile.mp4">MP4&nbsp;竖版</a> &emsp;
  <a href="docs/media/README.zh-CN.md">章节与封面</a>
</p>

短片中的 `total > 99` 漏掉了恰好 99 元的订单。选中条件写下“满 99 元也应免运费”，连同运费配置的建议一起复制。结尾演示了在模拟的 Codex 工作区里粘贴两条批注，再手动补一句测试要求。完整录屏还演示整文件、目录、原生 Diff 和真实的本地粘贴。

## 安装与试用

需要 IntelliJ IDEA 构建号 `263.7307.200` 或更高版本，以及自带的版本控制模块。0.4.2 已在 `IU-263.7307.200` 上验证。

1. [下载 Agent Notes 0.4.2 安装包](https://github.com/liuzhihang/agent-notes/releases/download/v0.4.2/agent-notes-0.4.2.zip)，也可以[从源码构建](#从源码构建)。打开 **Settings → Plugins → ⚙ → Install Plugin from Disk**，选择 ZIP，无需解压。按 IDEA 提示完成安装。
2. 在 Java 或 Kotlin 编辑器里拖选一段代码，点选区旁工具栏的 **Add Agent Note**（三条短线带加号），写下意见并点 **Add**。浮栏没出现时，可以右键选区添加。
3. 点编辑器右上角的星芒按钮，选 **Preview all notes** 查看 Markdown。点 **Copy & Clear** 复制全部批注，成功后立即清空当前项目的批注。需要保留时，点按钮旁的箭头，选 **Copy Only**。
4. 在你常用的代码助手或团队评审记录里粘贴，再补一句“按这两条意见修改，补上 99 元的边界测试。”检查内容后自行发送。Codex、ChatGPT、Antigravity、Claude、DeepSeek Harness 和终端里运行的代码助手都可以作为粘贴去向。

**批注只保存在当前项目的本机工作区。** 添加批注不会改动源码。插件无需账号，也不会联网发送批注。粘贴到哪里、何时发送都由你决定。

### 在 IDE 中查看使用介绍

首次使用时，Agent Notes 会在编辑器标签页打开[入门介绍](docs/media/agent-notes-welcome-zh.png)。试着切换示例里的 **Include code**，就能看到 Markdown 的变化。示例用的是虚构代码，不会改动你的批注或导出设置。

升级后，点通知里的 **查看更新** 阅读[本版变化](docs/media/agent-notes-updates-zh.png)。两页底部都可以关闭后续提醒。随时从 **帮助 → Agent Notes** 重新打开介绍。从 0.4.1 升级时，如果第一个打开的项目没有旧版使用记录，可能会看到入门页。

## 复制出来的 Markdown

这是短片中的第二条批注。

````markdown
### #2 `src/Shipping.kt:L15-L16`

```kotlin
if (total > 99)
        return 0
```

**Feedback**

满 99 元也应免运费。
````

默认勾选 **Include code**，在反馈之前显示带语言标记的原始选区。关闭后保留编号、路径、选区行号、适用的 Diff 来源、状态和反馈。每个项目独立记住选择。整文件和目录批注只引用目标路径与范围，不会复制整个文件或目录的内容。

预览显示可直接复制的 Markdown 源文。选区按原始文件名匹配 IDEA 的语法高亮，跟随当前配色，未知类型使用 `text`。原文包含反引号时，外层围栏会相应加长。超长内容可横向滚动，大段文本即使只对部分内容着色，仍能完整查看和复制。

## 添加和查看批注

| 要批注的内容 | 从哪里添加 | 保存什么 |
| --- | --- | --- |
| 一段代码或文字 | 拖选后在选区浮栏点 **Add Agent Note**。在 Diff 中可右键选区使用同名操作 | 相对路径、原始行号、精确选区与意见 |
| 整个文件 | 不选文字，点加号或右键 **Add File Note**。项目树右键文件也可以 | 相对路径、Whole file 与意见，空文件也可用 |
| 一个目录或包 | 在 Project 树中右键单个目录，选 **Add Directory Note** | 相对路径、Directory 与意见，不遍历子目录 |

IDEA 的选区浮栏随语言、编辑器类型和设置而变化。如果没有浮栏，右键选区，或按 macOS 的 `⌥⇧⌘G`、其他系统的 `Ctrl+Alt+Shift+G`。右上角星芒按钮展开的是项目操作栏，也可从这里点加号。是否选中文字决定批注范围。

先核对文件与范围，点 **Original selection** 旁的箭头展开原文。意见较长时，拖动批注框的边缘或右下角放大输入区。切换原文会保留草稿和放大的输入区，下一次新建仍从小尺寸开始。点 **Add** 或按 `⌘Enter` / `Ctrl+Enter` 保存，`Esc` 取消。添加不会强制打开侧栏。

点击行号旁的编号，重新选中对应片段。卡片右上角依次是编辑、复制单条和删除。再点同一编号、点外部或按 `Esc` 即可收起。点悬浮栏的列表图标打开 **Review Notes**，点条目可以定位到选区、文件或目录。整文件和目录批注不占用行号区。

## 预览、复制与删除

- **编辑器或 Diff**　点工具栏的 **Preview all notes**，抽屉会按可用空间向上或向下展开。再点一次或按 `Esc` 收起。点 **Open preview in window**（↗）转到独立窗口，保留文字选择和导出设置。关闭窗口后不会重新展开抽屉。
- **Review Notes 侧栏**　点 **Preview** 打开[独立预览窗口](docs/media/agent-notes-preview.png)，可以调整窗口大小，也可以继续编辑代码。滚动时底栏固定，左侧是 **Clear All**，中间是数量，右侧是 **Include code** 和复制按钮。窗口会记住大小，同一项目再次点预览会回到已有窗口。

视频展示的是 **0.4.1**，点 **Copy All** 后保留批注。**0.4.2** 的[主按钮](docs/media/agent-notes-copy-options.png)复制成功后立即清空，不再二次确认。以下两种全量复制方式都包含当前项目的所有批注，不受侧栏选中范围影响。

| 操作 | 入口 |
| --- | --- |
| 复制一条 | 点编号卡片或侧栏详情里的复制图标。 |
| 复制多条 | 在 **Review Notes** 中按住 `Cmd` / `Ctrl` 或 `Shift` 多选，点底部的 **Copy (数量)**。 |
| 复制并结束本轮审查 | 点 **Copy & Clear** 或工具栏的复制图标。复制成功后立即清空。 |
| 复制全部，继续审查 | 点复制按钮旁的箭头，选 **Copy Only**。立即复制并保留批注。下次主按钮仍是 **Copy & Clear**。 |
| 删除一条 | 点预览标题右侧、编号卡片或侧栏详情里的垃圾桶，核对目标后点 **Delete**。 |
| 清空项目批注 | 点 **Review Notes** 顶部、抽屉或独立预览里的 **Clear All**。窄栏里是带列表短线的垃圾桶图标。核对数量后点 **Clear**，会清除当前项目的全部批注和标记，包括未选中的条目。 |

单独执行 **Delete** 或 **Clear All** 时，可以点 **Cancel** 或按 `Esc` 取消。添加、编辑或删除批注后，预览同步更新。删除一条后仍可继续预览，删完最后一条则收起。

项目内的批注按添加顺序从 1 连续编号。删掉一条后，其后的编号自动前移，侧栏、行号区、预览和新复制的文本同步更新。单独或部分复制沿用项目编号。之前复制的文本保持原样。清空后保留导出偏好，下次添加从 #1 开始。

**Copy & Clear** 会检查剪贴板回读文本是否与导出内容一致，并核对批注、位置状态和 **Include code** 开关是否有变化。任何一项检查失败都会保留批注。单条复制和多选复制也会保留批注。

## 在 Diff 中使用

在 Project 文件树里选中两个项目内文件，右键选择 **Compare Files**，即可在 IDEA 的对比标签页中试用。也支持能提供文件来源的版本对比。悬浮按钮跟随正在操作的一栏，窄栏或顶部有选区时会向下避让。蓝色编号和细下划线标出已保存的批注，原生增删颜色和合并操作保留。

- **双栏**按实际选中的左侧或右侧文件记录路径。单侧新增或删除文件同样记录对应的一侧。无选区时添加该侧的整文件意见。
- **统一视图**按源文件行号记录。无选区时优先引用右侧文件，输入框会显示目标路径和侧别。删除行属于左侧，新增行属于右侧，共同行优先取右侧。混合了两侧或无法连续映射的选区请分开批注。
- **历史版本**会保留原路径、侧别和版本。点击列表优先在已打开的匹配 Diff 中定位。关闭后仍可复查和复制原文，需打开相同内容的版本对比才能重新定位。工作区文件可直接在普通编辑器中定位。
- 例如在统一视图的屏幕第 10 行引用右侧源文件第 8 行，导出标题为 `### #5` 后接 `docs/review.md:L8` 和 `· Diff Right`。可用的历史版本号也会写在标题中。

![IDEA 统一 Diff 中的行号标记和 Agent Notes 预览抽屉](docs/media/agent-notes-diff.png)

## 位置和隐私

只接收项目根目录内可核实的一处选区、单个文件或目录。无来源的临时文本、二进制对比、三方合并、多光标、库文件和跨项目汇总不在支持范围内。

文件路径相对于项目根目录。按实际选中的字符计算从 1 开始的行号，选到下一行行首不会多算一行。保存的是当时文档中的选区，含空白和未保存的编辑。反馈保留缩进、换行和 Markdown 格式，不能全为空白。

<details>
<summary>代码改动后，批注会怎样？</summary>

文档行号变化时，打开的窗口和抽屉会更新位置提示，原始选区保持不变。导出始终保留原位置与最新意见。

| 状态 | 含义 |
| --- | --- |
| `Moved to` | 选区的起止行号发生了变化。 |
| `Changed or ambiguous` | 选区已改写或匹配不唯一。跳转只靠近原始行，不选中可疑片段。 |
| `Not checked` | 列表右侧的小圆点表示尚未核对。点击批注打开文件后再核对。 |
| `File unavailable` 或 `Directory unavailable` | 找不到目标。移动或重命名文件不会自动迁移批注。 |

重开项目时会检查文档和附近代码。无法区分的重复片段需要原始文档一致，缺少定位信息的旧批注只在原位置核实。恢复原文后可再次点该条重试。

</details>

为核对位置，新批注会在本机保存文档与邻近内容的摘要，摘要不会写入导出文本。选区与意见以明文保存在 IDEA 的项目工作区状态中，目录项目通常是 `.idea/workspace.xml`。不要提交或外发工作区文件。系统剪贴板和剪贴板历史可能保留已复制内容。介绍页会在 IDE 中保存已介绍的版本和更新提醒偏好。只有点击 **使用指南** 时才会打开 GitHub。

## 从源码构建

使用 JDK 25，Gradle Wrapper 9.5.0，Kotlin 2.4.10，IntelliJ Platform Gradle Plugin 2.17.0。最低平台构建为 `263.7307.200`。

```sh
./gradlew test buildPlugin verifyPluginStructure
```

安装包位于 `build/distributions/agent-notes-0.4.2.zip`。运行 `./gradlew runIde` 可以在开发沙箱中试用。升级使用相同的插件 ID 和项目工作区。保留旧的项目配置即可继续查看已有批注。

### 项目文档

[更新记录](CHANGELOG.md) · [本地发布清单](docs/release.md) · [开发约定](AGENTS.md) · [功能规格](openspec/specs/review-notes/spec.md) · [0.4.2 复制验收](openspec/changes/archive/2026-12-27-add-copy-and-clear/verification.md) · [介绍页验收](openspec/changes/archive/2026-12-27-add-welcome-and-updates/verification.md) · [0.4.1 验收](openspec/changes/archive/2026-12-26-add-review-notes/verification-0.4.1.md) · [0.4 验收](openspec/changes/archive/2026-12-26-add-review-notes/verification-0.4.md)

## 开源协议

Agent Notes 采用 [MIT 许可证](LICENSE)。
