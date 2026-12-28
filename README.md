<h1 align="center">
  <a href="https://github.com/liuzhihang/agent-notes"><picture>
    <source media="(prefers-color-scheme: dark)" srcset="src/main/resources/META-INF/pluginIcon_dark.svg">
    <img src="src/main/resources/META-INF/pluginIcon.svg" width="56" height="56" align="absmiddle" alt="">
  </picture> Agent Notes</a>
</h1>

<p align="center">Turn IntelliJ IDEA review notes into Markdown for your coding agent.</p>

<p align="center">
  <a href="README.md"><img alt="English README" src="https://img.shields.io/badge/English-455468?style=flat-square"></a>
  <a href="README.zh-CN.md"><img alt="简体中文 README" src="https://img.shields.io/badge/%E7%AE%80%E4%BD%93%E4%B8%AD%E6%96%87-455468?style=flat-square"></a>
  <a href="https://x.com/liuzhihangs"><img alt="X · @liuzhihangs" src="https://img.shields.io/badge/%40liuzhihangs-24292F?style=flat-square&amp;logo=x&amp;logoColor=white"></a>
  <a href="CHANGELOG.md"><img alt="Agent Notes 0.4.2" src="https://img.shields.io/badge/version-0.4.2-7054DB?style=flat-square"></a>
  <a href="LICENSE"><img alt="MIT License" src="https://img.shields.io/badge/license-MIT-755338?style=flat-square"></a>
</p>

<p align="center">
  <a href="docs/media/agent-notes-demo-en.mp4"><img src="docs/media/agent-notes-demo-en.webp" width="960" height="600" alt="Annotate a shipping rule in Shipping.kt, preview two notes, and paste them into a simulated Codex workspace"></a>
</p>

<p align="center">
  <a href="docs/media/agent-notes-demo-en.mp4">English demo (0:22)</a> &emsp;
  <a href="docs/media/agent-notes-walkthrough.mp4">Full IDEA recording (2:08, Chinese)</a> &emsp;
  <a href="docs/media/README.md">Mobile video and chapters</a>
</p>

## Quick start

[Download Agent Notes 0.4.2](https://github.com/liuzhihang/agent-notes/releases/download/v0.4.2/agent-notes-0.4.2.zip). In IntelliJ IDEA, open **Settings → Plugins → ⚙ → Install Plugin from Disk** and select the ZIP. Requires build `263.7307.200` or later with the bundled version control module.

1. Select code and click **Add Agent Note** on the floating toolbar. In a diff, right-click the selection. Write your feedback and click **Add**. For a whole file or folder, right-click it in the Project view.
2. Open **Review Notes → Preview**. Turn off **Include code** to omit snippets while keeping file paths, line numbers, and feedback.
3. **Copy & Clear** copies all project notes and clears them immediately on success, without a confirmation prompt. If you plan to toggle **Include code** and copy again, choose **Copy Only** from the [dropdown](docs/media/agent-notes-copy-options.png) the first time. It keeps your notes, just like **Copy All** in the older Chinese videos.
4. Paste into Codex, Claude, or another coding agent. For the demo, try “Add a test for free shipping on an order of exactly ¥99.”

Notes stay in your [local workspace](docs/guide.md#locations-and-privacy). Agent Notes never edits your source or sends your notes. Open **Help → Agent Notes** for a guided example and release notes.

[User guide](docs/guide.md) · [Markdown example](docs/guide.md#what-gets-copied) · [Build from source](docs/guide.md#build-from-source) · [Changelog](CHANGELOG.md) · [MIT License](LICENSE)
