# Agent Notes demos

[English](README.md) · [简体中文](README.zh-CN.md)

Why does an order of exactly ¥99 still cost ¥8 to ship? The reviewer selects `total > 99` in IntelliJ IDEA and flags the boundary. A second concern is the hardcoded shipping fee. The reviewer copies both notes as Markdown and asks a coding agent to add a boundary test.

## Videos and covers

| Format | Video | Preview or cover |
| --- | --- | --- |
| Desktop (English) | [22-second demo](agent-notes-demo-en.mp4) · 1440 × 900 | [Animated WebP](agent-notes-demo-en.webp) |
| Desktop (Chinese) | [22-second demo](agent-notes-demo.mp4) · 1440 × 900 · [Looping GIF](agent-notes-demo.gif) | [Landscape PNG](agent-notes-cover.png) |
| Phone (Chinese) | [22-second demo](agent-notes-mobile.mp4) · 1080 × 1440 | [Portrait PNG](agent-notes-mobile-cover.png) |
| Full walkthrough (Chinese) | [IDEA recording](agent-notes-walkthrough.mp4) · 1920 × 1080 | [Landscape PNG](agent-notes-cover.png) |

In the English demo of 0.4.2, the reviewer chooses **Copy Only** to keep both notes, checks **Include code**, then clicks [**Copy & Clear**](agent-notes-copy-options.png) to copy the notes with code and clear them. The Chinese videos show 0.4.1, where **Copy All** keeps the notes.

The short videos are animations. Watch for **Add Agent Note** on the selection toolbar, then open the preview from the top-right corner. In a simulated Codex workspace, the reviewer right-clicks and chooses **Paste**. Both notes appear at once. The input expands and scrolls to the second note. The reviewer then types “Apply both fixes and add a test for an order of exactly ¥99.” Only the notes come from Agent Notes.

The animation ends with an unsent draft. You can paste the same Markdown into ChatGPT, Antigravity, Claude, DeepSeek Harness, or a coding agent in a terminal. The plugin never sends a message or runs a command.

The desktop demos keep the project sidebar visible. The phone version collapses it. The Chinese demos use the same covers as their share cards. All four MP4s are silent H.264 videos.

[![Preview of the Chinese desktop demo](agent-notes-cover.png)](agent-notes-demo.mp4)

## Full walkthrough

[Watch the IDEA recording](agent-notes-walkthrough.mp4) · 2 min 08 sec · IntelliJ IDEA IU-263.7307.200 · Agent Notes 0.4.1

This recording uses the plugin in an isolated IDE with a sample shipping project and IDEA’s built-in **Compare Files**. Automation drives the editor and controls. Chapter labels, a pointer, and click indicators guide you through the recording. The reviewer pastes the result into a local Markdown file.

The MP4 contains 17 chapters. Use these timestamps to follow the on-screen actions in English.

| Time | Action |
| --- | --- |
| 00:00 | Select Kotlin code and click **Add Agent Note** on the selection toolbar. |
| 00:10 | Click the numbered gutter marker to review and edit the note. |
| 00:13 | Drag the bottom-right corner to enlarge the input without losing the draft. |
| 00:18 | Select two lines, expand the original code, and flag the ¥99 boundary. |
| 00:29 | Clear the selection and add a whole-file note from the top-right toolbar. |
| 00:35 | Add a directory note from the Project view. |
| 00:44 | Open a side-by-side diff with **Compare Files**. |
| 00:54 | Right-click a selection on the left to annotate the old rule. |
| 01:03 | Right-click a selection on the right to annotate the new rule. |
| 01:11 | Switch to the unified diff and open the preview drawer. |
| 01:17 | Move the preview into its own window. |
| 01:25 | Delete one note and check the new numbers. |
| 01:30 | Turn off **Include code** to keep locations and feedback. |
| 01:34 | Turn code back on and copy all notes as Markdown. |
| 01:44 | Paste into a local Markdown file and check all five notes. |
| 01:52 | Navigate from **Review Notes** and open the standalone preview. |
| 02:02 | Check that copying kept the notes, then cancel **Clear All**. |

## Screenshots

[Unified diff and preview drawer](agent-notes-diff.png) · [Preview window and footer](agent-notes-preview.png)

![Selected code, feedback, and a directory note in the preview window](agent-notes-preview.png)

[Back to Agent Notes](../../README.md)
