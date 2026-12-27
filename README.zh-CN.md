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
  <a href="docs/media/agent-notes-demo.mp4"><picture>
    <source media="(prefers-reduced-motion: reduce)" srcset="docs/media/agent-notes-cover.png">
    <img src="docs/media/agent-notes-demo.gif" width="960" height="600" alt="在 Shipping.kt 中标注运费规则，预览两条批注并粘贴到模拟的 Codex 工作区">
  </picture></a>
</p>

<p align="center">
  <a href="docs/media/agent-notes-demo.mp4">演示（0:22）</a> &emsp;
  <a href="docs/media/agent-notes-walkthrough.mp4">完整录屏（2:08）</a> &emsp;
  <a href="docs/media/README.zh-CN.md">竖版视频与章节</a>
</p>

## 安装与试用

[下载 Agent Notes 0.4.2](https://github.com/liuzhihang/agent-notes/releases/download/v0.4.2/agent-notes-0.4.2.zip)。在 IntelliJ IDEA 的 **Settings → Plugins → ⚙ → Install Plugin from Disk** 中选择 ZIP，无需解压。需要构建号 `263.7307.200` 或更高版本及内置版本控制模块。

1. 选中代码，点浮栏上的 **Add Agent Note**。在 Diff 里可右键选区。写下意见后点 **Add**。要批注整个文件或目录，在项目树中右键即可。
2. 打开 **Review Notes → Preview** 预览 Markdown。取消勾选 **Include code** 可省略代码，保留路径、行号和意见。
3. **Copy & Clear** 会复制当前项目的全部批注，成功后立即清空。想保留批注，点[下拉箭头](docs/media/agent-notes-copy-options.png)选 **Copy Only**，也就是视频里的 **Copy All**。
4. 粘贴到 Codex、Claude 等编程助手。以视频为例，可以补一句“请加个测试，确认订单刚好满 99 元也免运费。”

批注保存在[本机工作区](docs/guide.zh-CN.md#位置和隐私)。插件不会改动源码或发送批注。打开 **帮助 → Agent Notes** 可查看入门示例和更新说明。

[使用指南](docs/guide.zh-CN.md) · [Markdown 示例](docs/guide.zh-CN.md#复制出来的-markdown) · [从源码构建](docs/guide.zh-CN.md#从源码构建) · [更新记录](CHANGELOG.md) · [MIT 许可证](LICENSE)
