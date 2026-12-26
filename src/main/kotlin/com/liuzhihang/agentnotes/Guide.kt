package com.liuzhihang.agentnotes

import com.intellij.DynamicBundle
import com.intellij.ide.util.PropertiesComponent
import com.intellij.notification.NotificationAction
import com.intellij.notification.NotificationGroupManager
import com.intellij.notification.NotificationType
import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.application.EDT
import com.intellij.openapi.components.Service
import com.intellij.openapi.components.service
import com.intellij.openapi.extensions.PluginAware
import com.intellij.openapi.extensions.PluginDescriptor
import com.intellij.openapi.fileEditor.FileEditor
import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.openapi.fileEditor.FileEditorPolicy
import com.intellij.openapi.fileEditor.FileEditorProvider
import com.intellij.openapi.fileEditor.FileEditorState
import com.intellij.openapi.fileTypes.PlainTextFileType
import com.intellij.openapi.project.DumbAware
import com.intellij.openapi.project.DumbAwareAction
import com.intellij.openapi.project.Project
import com.intellij.openapi.startup.ProjectActivity
import com.intellij.openapi.util.UserDataHolderBase
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.testFramework.LightVirtualFile
import com.intellij.util.text.VersionComparatorUtil
import java.beans.PropertyChangeListener
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private const val LAST_VERSION = "com.liuzhihang.agentnotes.lastVersion"
private const val UPDATE_PREF = "com.liuzhihang.agentnotes.notifyUpdates"
private const val NAME = "Agent Notes"
private val startup = Mutex()

internal var notifyUpdates: Boolean
    get() = PropertiesComponent.getInstance().getBoolean(UPDATE_PREF, true)
    set(value) = PropertiesComponent.getInstance().setValue(UPDATE_PREF, value, true)

internal enum class GuideVisit { WELCOME, UPDATE, SILENT, SKIP }

internal fun guideVisit(last: String?, current: String, notify: Boolean, legacy: Notebook?): GuideVisit {
    if (last != null && VersionComparatorUtil.compare(last, current) >= 0) return GuideVisit.SKIP
    // 0.4.1 had no version marker. Emptying a project keeps its next ID.
    if (last == null && legacy == Notebook()) return GuideVisit.WELCOME
    return if (notify) GuideVisit.UPDATE else GuideVisit.SILENT
}

internal fun guideText(en: String, zh: String) = if (DynamicBundle.getLocale().language == "zh") zh else en

class GuideStartup : ProjectActivity, PluginAware {
    private lateinit var descriptor: PluginDescriptor

    override fun setPluginDescriptor(pluginDescriptor: PluginDescriptor) {
        descriptor = pluginDescriptor
    }

    override suspend fun execute(project: Project) {
        val app = ApplicationManager.getApplication()
        if (app.isUnitTestMode || app.isHeadlessEnvironment || project.isDefault) return
        val version = descriptor.version ?: return
        withContext(Dispatchers.EDT) {
            // Opening a tab can suspend while another project finishes loading.
            startup.withLock {
                if (project.isDisposed) return@withLock
                val properties = PropertiesComponent.getInstance()
                val last = properties.getValue(LAST_VERSION)
                val legacy = if (last == null) project.service<ReviewNotes>().state else null
                when (guideVisit(last, version, notifyUpdates, legacy)) {
                    GuideVisit.SKIP -> return@withLock
                    GuideVisit.WELCOME -> if (!project.service<GuideService>().open(updates = false)) return@withLock
                    GuideVisit.UPDATE -> announce(project, version)
                    GuideVisit.SILENT -> Unit
                }
                properties.setValue(LAST_VERSION, version)
            }
        }
    }

    private fun announce(project: Project, version: String) {
        val message = guideText(
            "Copy &amp; Clear now clears notes immediately after copying. Choose Copy Only from the arrow to keep them.",
            "Copy &amp; Clear 复制成功后立即清空批注。要保留批注，请点旁边的箭头，选择 Copy Only。",
        )
        NotificationGroupManager.getInstance().getNotificationGroup(NAME)
            .createNotification("$NAME $version", message, NotificationType.INFORMATION)
            .addAction(NotificationAction.createSimpleExpiring(guideText("What's New", "查看更新")) {
                if (!project.isDisposed) project.service<GuideService>().show(updates = true)
            }).notify(project)
    }
}

class OpenGuideAction : DumbAwareAction() {
    override fun getActionUpdateThread() = ActionUpdateThread.BGT

    override fun update(e: AnActionEvent) {
        e.presentation.isEnabledAndVisible = e.project?.isDefault == false
    }

    override fun actionPerformed(e: AnActionEvent) {
        e.project?.service<GuideService>()?.show(updates = false)
    }
}

private class GuideFile : LightVirtualFile(NAME, PlainTextFileType.INSTANCE, "") {
    var updates = false

    init {
        isWritable = false
    }
}

@Service(Service.Level.PROJECT)
internal class GuideService(private val project: Project, private val scope: CoroutineScope) {
    private val file = GuideFile()

    fun examplePreview() = MarkdownArea(project, scope)

    fun show(updates: Boolean) {
        scope.launch(Dispatchers.EDT) { open(updates) }
    }

    suspend fun open(updates: Boolean): Boolean {
        if (project.isDisposed) return false
        file.updates = updates
        project.openNoteFile(file, focus = true)
        if (project.isDisposed) return false
        val editors = FileEditorManager.getInstance(project).getEditors(file).filterIsInstance<GuideEditor>()
        editors.forEach { it.view.display(file.updates) }
        return editors.isNotEmpty()
    }
}

class GuideEditorProvider : FileEditorProvider, DumbAware, PluginAware {
    private lateinit var descriptor: PluginDescriptor

    override fun setPluginDescriptor(pluginDescriptor: PluginDescriptor) {
        descriptor = pluginDescriptor
    }

    override fun accept(project: Project, file: VirtualFile) = file is GuideFile
    override fun getEditorTypeId() = "agent-notes-guide"
    override fun getPolicy() = FileEditorPolicy.HIDE_DEFAULT_EDITOR
    override fun createEditor(project: Project, file: VirtualFile): FileEditor =
        GuideEditor(project, file as GuideFile, descriptor.version.orEmpty())
}

private class GuideEditor(private val project: Project, private val source: GuideFile, version: String) :
    UserDataHolderBase(), FileEditor {
    val view = GuidePanel(project, version, source.updates)

    override fun getFile() = source
    override fun getComponent() = view
    override fun getPreferredFocusedComponent() = view.openNotes
    override fun getName() = NAME
    override fun selectNotify() = view.syncPreference()
    override fun isModified() = false
    override fun isValid() = source.isValid && !project.isDisposed
    override fun setState(state: FileEditorState) = Unit
    override fun addPropertyChangeListener(listener: PropertyChangeListener) = Unit
    override fun removePropertyChangeListener(listener: PropertyChangeListener) = Unit
    override fun dispose() = view.stopExample()
}
