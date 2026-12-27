# Agent Notes user guide

[Quick start](../README.md#quick-start) · [简体中文](guide.zh-CN.md) · [Full walkthrough and chapters](media/README.md#full-walkthrough)

[Add notes](#add-and-revisit-notes) · [Copy and delete](#preview-and-manage-notes) · [Diffs](#review-a-diff) · [Locations and privacy](#locations-and-privacy) · [Build](#build-from-source)

## Getting started in the IDE

Agent Notes 0.4.2 was tested on IntelliJ IDEA `IU-263.7307.200`. [Installation instructions](../README.md#quick-start) cover the prebuilt ZIP.

On first use, Agent Notes opens a [getting started guide](media/agent-notes-welcome.png) in an editor tab. Toggle **Include code** in the example to see how the Markdown changes. The sample uses fictional code and leaves your notes and export settings alone.

After an update, click **What's New** in the notification to read the [update notes](media/agent-notes-updates.png). You can turn future reminders off at the bottom of either page. **Help → Agent Notes** reopens the guide at any time. When upgrading from 0.4.1, you may see the guide if your first project has no record of previous use.

## What gets copied

In the demo, `total > 99` leaves a shipping fee on orders of exactly ¥99. Here is the second note, translated into English.

````markdown
### #2 `src/Shipping.kt:L15-L16`

```kotlin
if (total > 99)
        return 0
```

**Feedback**

Orders of exactly ¥99 should ship free too.
````

**Include code** is on by default. Turn it off to omit the snippet. The Markdown still includes the note number, project-relative path, line range, feedback, and any diff or location details. Each project remembers your choice. Notes on entire files and directories include the path and scope without copying the contents.

The preview shows the Markdown source. Code blocks use the original file’s language and your IDE color scheme. Unknown file types use `text`. If the selection contains backticks, Agent Notes lengthens the outer fence. Large previews can scroll horizontally and may limit highlighting, but the full text remains available to copy.

## Add and revisit notes

| Target | How to add a note | What the note captures |
| --- | --- | --- |
| Selected code or text | Click **Add Agent Note** beside the selection or in its context menu. In a diff, right-click the selection. | Project-relative path, original line range, exact selection, and feedback |
| Whole file | With no text selected, click **+** in the editor toolbar or choose **Add File Note** from the context menu. You can also right-click a file in the Project view. | Path, `Whole file`, and feedback. Empty files work too. |
| Directory or package | Right-click one directory in the Project view and choose **Add Directory Note**. | Path, `Directory`, and feedback. Subdirectories are never scanned. |

The selection toolbar depends on the language, editor, and IDE settings. You can also press `⌥⇧⌘G` on macOS or `Ctrl+Alt+Shift+G` on other systems. On the floating toolbar, **+** annotates the selection if there is one, or the whole file if there isn’t.

Expand **Original selection** to check the code. Drag an edge or the bottom-right corner to make room for a longer comment. Expanding or collapsing the code preserves your draft and the input height. Each new note starts at the compact size. Click **Add** or press `⌘Enter` / `Ctrl+Enter` to save without opening the sidebar. Press `Esc` to cancel.

Click a numbered marker in the gutter to reselect the code and open its note. The card has actions to edit, copy, and delete. Click the number again, click outside, or press `Esc` to dismiss it. Open **Review Notes** with the list icon to jump to a selection, file, or directory. Whole-file and directory notes have no gutter markers.

## Preview and manage notes

- **In the editor or a diff**, click **Preview all notes** to expand a drawer above or below the toolbar. Click again or press `Esc` to collapse it. **Open preview in window** (↗) keeps your text selection and code setting. Closing the window leaves the drawer closed.
- **In Review Notes**, click **Preview** to open a [resizable window](media/agent-notes-preview.png) and keep editing alongside it. The project reuses the window and remembers its size. As you scroll, the footer keeps **Clear All** on the left, counts in the center, and **Include code** and the copy button on the right.

The videos show **0.4.1**, where **Copy All** keeps your notes. In **0.4.2**, the [main copy button](media/agent-notes-copy-options.png) clears the notes after copying, without a confirmation. Both choices apply to every note in this project, regardless of the sidebar selection.

| Action | Where to find it |
| --- | --- |
| Copy one note | Use the copy icon on its card or in the details pane. |
| Copy several | Select notes with `Cmd` / `Ctrl` or `Shift` in **Review Notes**, then click **Copy (n)**. |
| Copy all and finish a review | Click **Copy & Clear** or the toolbar’s copy icon. A successful copy clears the notes immediately. |
| Copy all and keep reviewing | Open the arrow beside the copy button and choose **Copy Only**. This copies immediately and leaves **Copy & Clear** as the main action. |
| Delete one | Click the trash icon next to a preview heading, on the card, or in the details pane. Check the target and click **Delete**. |
| Clear all notes | Click **Clear All** in the **Review Notes** header or either preview. In a narrow panel, look for the trash icon with lines. Check the total and click **Clear**. This removes all notes in the project, regardless of selection. |

For **Delete** and **Clear All**, click **Cancel** or press `Esc` to keep your notes. The preview updates as you edit or remove notes and closes when none remain. Deleting a note renumbers later notes in creation order. Copying a subset preserves those numbers. Clearing all notes resets numbering to #1 and keeps the export setting.

**Copy & Clear** checks that the text read back from the clipboard matches the export and that the notes, locations, and **Include code** setting are unchanged. If a check fails, the notes stay in the project. Copying one note or a selection always keeps the notes.

## Review a diff

Select two project files in the Project view and choose **Compare Files**. Agent Notes runs in IntelliJ IDEA’s own diff viewer. Its toolbar follows the active pane and moves out of the way of selections near the top. Blue markers and thin underlines leave the IDE’s change colors and merge controls visible.

- **Side by side.** A note belongs to the selected side, including for added or deleted files. With no selection, the note covers the file on the active side.
- **Unified.** Removed lines belong to the left file, added lines to the right. Shared lines and whole-file notes use the right file when available. Split a selection that crosses sides or maps to noncontiguous source lines. If screen line 10 maps to line 8 on the right, the heading uses `docs/review.md:L8` and `Diff Right`.
- **History.** When the IDE provides the source, the note keeps the path, side, and revision. Open the same comparison to jump to a historical selection. You can still read or copy its snapshot after closing the diff. A working-tree selection can open directly in the editor.

![Numbered notes and the Markdown preview drawer in IntelliJ IDEA’s unified diff viewer](media/agent-notes-diff.png)

## Locations and privacy

Agent Notes accepts one selection, file, or directory with a known source inside the project root. Scratch text without a source, binary diffs, three-way merges, multiple carets, library files, and cross-project exports are unsupported.

Paths are relative to the project root. Line numbers start at 1 and cover only the selected characters. A selection ending at the start of the next line excludes that line. The snapshot includes whitespace and unsaved edits. Feedback preserves indentation, line breaks, and Markdown. Blank comments cannot be saved.

<details>
<summary>What happens when the source changes?</summary>

The original path, range, and snapshot stay with the note. The drawer and window update location hints as you edit. The export keeps the original location and your latest feedback.

| Status | Meaning |
| --- | --- |
| `Moved to` | The selection now starts or ends on a different line. |
| `Changed or ambiguous` | The text changed or more than one match is possible. Navigation goes near the original line without selecting a guess. |
| `Not checked` | A dot marks the note in the list. Open it to check its location. |
| `File unavailable` or `Directory unavailable` | The target cannot be found. Moving or renaming a file does not transfer its notes. |

After reopening a project, Agent Notes checks the document and nearby text. If repeated snippets are indistinguishable, the entire document must match the original. Older notes without location data can only be verified at their original position. If you restore the text, click the note to check again.

</details>

Selections and comments are stored as plain text in the IDE’s project workspace, usually `.idea/workspace.xml`. Keep that file out of version control and avoid sharing it. The hashes used to check the document and nearby text stay local and never appear in the Markdown. Your system clipboard and clipboard history may retain copied text. The guide stores the last version shown and your notification preference in the IDE. The **User guide** link opens GitHub only when you click it.

## Build from source

Use JDK 25 and the included Gradle 9.5.0 wrapper. The build uses Kotlin 2.4.10 and IntelliJ Platform Gradle Plugin 2.17.0.

```sh
./gradlew test buildPlugin verifyPluginStructure
```

The ZIP is `build/distributions/agent-notes-0.4.2.zip`. Run `./gradlew runIde` to try the plugin in a development IDE. Upgrades use the same plugin ID. Keep the existing project workspace to retain your notes.

### Project documentation (Simplified Chinese)

[Changelog](../CHANGELOG.md) · [Release checklist](release.md) · [Development guidelines](../AGENTS.md) · [Specification](../openspec/specs/review-notes/spec.md) · [0.4.2 copy checks](../openspec/changes/archive/2026-12-27-add-copy-and-clear/verification.md) · [Guide checks](../openspec/changes/archive/2026-12-27-add-welcome-and-updates/verification.md) · [0.4.1 verification](../openspec/changes/archive/2026-12-26-add-review-notes/verification-0.4.1.md) · [0.4 verification](../openspec/changes/archive/2026-12-26-add-review-notes/verification-0.4.md)
