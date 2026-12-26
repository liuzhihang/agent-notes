package com.liuzhihang.agentnotes

import com.intellij.ide.BrowserUtil
import com.intellij.openapi.components.service
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.IconLoader
import com.intellij.ui.components.ActionLink
import com.intellij.ui.components.JBCheckBox
import com.intellij.ui.components.JBScrollPane
import com.intellij.ui.components.JBTextArea
import com.intellij.ui.components.panels.VerticalLayout
import com.intellij.util.ui.JBUI
import java.awt.BorderLayout
import java.awt.Dimension
import java.util.TreeMap
import javax.swing.BorderFactory
import javax.swing.JButton
import javax.swing.JPanel
import javax.swing.JScrollPane
import javax.swing.JSeparator
import javax.swing.SwingConstants

internal class GuidePanel(private val project: Project, version: String, updates: Boolean) : JBScrollPane() {
    private val body = object : JPanel(VerticalLayout(0)) {
        // Let the viewport set the width, including in a split editor.
        override fun getPreferredSize(): Dimension = super.getPreferredSize().apply { width = 0 }
    }
    private val steps = JPanel(VerticalLayout(gap(18)))
    private val heading = label("").apply { font = JBUI.Fonts.label().biggerOn(8f).asBold() }
    private val switch = ActionLink()
    private val reminder = JBCheckBox(guideText("Notify me when Agent Notes is updated", "Agent Notes 更新时通知我"))
    private val versionLabel = label("v$version", NoteColors.muted)
    private var example: MarkdownArea? = null
    private var showingUpdates: Boolean? = null
    val openNotes = JButton(guideText("Open Review Notes", "打开 Review Notes")).apply {
        icon = IconLoader.getIcon("/icons/notes.svg", GuidePanel::class.java)
        addActionListener { if (!project.isDisposed) project.service<ReviewNotes>().showList() }
    }

    init {
        border = JBUI.Borders.empty()
        horizontalScrollBarPolicy = JScrollPane.HORIZONTAL_SCROLLBAR_NEVER
        setViewportView(body)
        var lastWidth = -1
        viewport.addChangeListener {
            val width = viewport.extentSize.width
            if (width != lastWidth) {
                lastWidth = width
                val side = maxOf(gap(18), (width - gap(680)) / 2)
                val top = if (width < gap(500)) gap(18) else gap(30)
                body.border = BorderFactory.createEmptyBorder(top, side, gap(20), side)
                versionLabel.isVisible = width >= gap(350)
            }
        }
        body.add(JPanel(BorderLayout(gap(12), 0)).apply {
            add(label("Agent Notes", bold = true).apply {
                font = JBUI.Fonts.label().biggerOn(3f).asBold()
                icon = IconLoader.getIcon("/META-INF/pluginIcon.svg", GuidePanel::class.java)
                iconTextGap = gap(10)
            }, BorderLayout.WEST)
            add(versionLabel)
            add(switch, BorderLayout.EAST)
        })
        switch.addActionListener { display(showingUpdates != true) }
        heading.border = JBUI.Borders.empty(24, 0, 20, 0)
        body.add(heading)
        body.add(steps)
        body.add(JPanel(BorderLayout(gap(18), 0)).apply {
            border = JBUI.Borders.empty(22, 0)
            add(openNotes, BorderLayout.WEST)
            add(JPanel(BorderLayout()).apply {
                add(ActionLink(guideText("User guide ↗", "使用指南 ↗")).apply {
                    addActionListener {
                        val path = guideText("#quick-start", "/blob/main/README.zh-CN.md")
                        BrowserUtil.browse("https://github.com/liuzhihang/agent-notes$path")
                    }
                }, BorderLayout.WEST)
            })
        })
        body.add(JSeparator())
        reminder.addActionListener { notifyUpdates = reminder.isSelected }
        body.add(reminder.apply { border = JBUI.Borders.emptyTop(12) })
        display(updates)
    }

    fun syncPreference() {
        reminder.isSelected = notifyUpdates
    }

    fun display(updates: Boolean) {
        syncPreference()
        if (showingUpdates == updates) return
        showingUpdates = updates
        stopExample()
        steps.removeAll()
        if (updates) {
            switch.text = guideText("Getting Started", "快速入门")
            heading.text = guideText("What's new", "本次更新")
            step(COPY_AND_CLEAR, guideText(
                "The main copy button now copies all notes in this project and clears them immediately. There is no confirmation. If the copy fails, your notes stay in place.",
                "主按钮会复制当前项目的全部批注，成功后立即清空，无需再次确认。复制失败时保留批注。",
            ))
            step(COPY_ONLY, guideText(
                "To keep all notes, click the arrow beside the copy button and choose Copy Only. Copying one note or a selection of notes still keeps them.",
                "想保留全部批注，请点复制按钮旁的箭头，选择 Copy Only。复制单条或选中的多条批注仍会保留原记录。",
            ))
            step(guideText("Reopen this guide", "随时查看介绍"), guideText(
                "Choose Help → Agent Notes to revisit both pages. Turn off the reminder below to skip future update notifications.",
                "从帮助菜单打开 Agent Notes，可在入门和更新介绍之间切换。取消下方勾选即可关闭后续更新提醒。",
            ))
        } else {
            switch.text = guideText("What's New", "查看更新")
            heading.text = guideText("From review to Markdown", "把批注整理成 Markdown")
            step(guideText("Add a note", "添加批注"), guideText(
                "Choose Add Agent Note on the selection toolbar or right-click selected code in an editor or diff. For a whole file or folder, right-click it in the Project view.",
                "选中代码，点浮栏里的 Add Agent Note。也可在编辑器或 Diff 中右键选区，或在项目树中右键文件或目录。写下意见后点 Add。",
            ))
            step(guideText("Preview the Markdown", "预览 Markdown"), guideText(
                "Open Review Notes and click Preview. Include code adds the selected lines. File paths and line numbers stay in the output either way.",
                "在 Review Notes 中点击 Preview。勾选 Include code 可附带所选代码，关闭后仍会保留路径和选区行号。",
            ))
            step(guideText("Copy and paste", "复制后粘贴到代码助手"), guideText(
                "Copy & Clear copies all project notes and clears them immediately. To keep them, click the arrow and choose Copy Only. Paste the Markdown into your coding agent.",
                "Copy & Clear 复制成功后立即清空当前项目的全部批注。想保留批注，请点旁边的箭头，选择 Copy Only。",
            ))
            steps.add(markdownExample())
        }
        verticalScrollBar.value = 0
        body.revalidate()
        body.repaint()
    }

    fun stopExample() {
        example?.stop()
        example = null
    }

    private fun markdownExample() = JPanel(BorderLayout(0, gap(6))).apply {
        val code = JBCheckBox("Include code", true)
        add(JPanel(BorderLayout()).apply {
            add(label(guideText("Example output", "输出示例"), bold = true))
            add(code, BorderLayout.EAST)
        }, BorderLayout.NORTH)
        val notes = listOf(Note(1, "src/Shipping.kt", firstLine = 15, lastLine = 15, code = "if (total > 99) return 0",
            comment = guideText("Shipping should be free at exactly ¥99, too.", "满 99 元也应免运费，请补一个边界测试。")))
        val preview = project.service<GuideService>().examplePreview()
        example = preview
        add(JPanel(BorderLayout()).apply {
            border = JBUI.Borders.customLine(NoteColors.accent, 0, 2, 0, 0)
            add(preview)
        })
        fun render() {
            val parts = TreeMap<Int, OutputPart>()
            val text = formatNotes(notes, code.isSelected, { "" }) { start, part -> parts[start] = part }
            preview.fill(text, parts, notes)
            preview.caretPosition = 0
        }
        code.addActionListener { render() }
        render()
    }

    private fun step(title: String, description: String) {
        steps.add(JPanel(BorderLayout(gap(12), 0)).apply {
            add(label("").apply {
                icon = NumberIcon(steps.componentCount + 1, 21)
                verticalAlignment = SwingConstants.TOP
            }, BorderLayout.WEST)
            add(JPanel(BorderLayout(0, gap(5))).apply {
                add(label(title, bold = true), BorderLayout.NORTH)
                add(JBTextArea(description).apply {
                    isEditable = false
                    isFocusable = false
                    isOpaque = false
                    lineWrap = true
                    wrapStyleWord = true
                    font = JBUI.Fonts.label()
                    foreground = NoteColors.muted
                    border = JBUI.Borders.empty()
                })
            })
        })
    }
}
