// depends-on-plugin LivePlugin

import com.intellij.codeInsight.intention.IntentionManager
import com.intellij.openapi.actionSystem.ActionManager
import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.actionSystem.CommonDataKeys
import com.intellij.openapi.actionSystem.IdeActions
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.editor.EditorFactory
import com.intellij.openapi.editor.event.CaretEvent
import com.intellij.openapi.editor.event.CaretListener
import com.intellij.openapi.editor.event.DocumentEvent
import com.intellij.openapi.editor.event.DocumentListener
import com.intellij.openapi.editor.event.EditorFactoryEvent
import com.intellij.openapi.editor.event.EditorFactoryListener
import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.openapi.fileEditor.TextEditor
import com.intellij.openapi.fileTypes.FileTypeManager
import com.intellij.openapi.util.Disposer
import liveplugin.show

// --- Main Plugin Initialization ---
fun init() {
    val currentProject = project ?: return
    val fileTypeManager = FileTypeManager.getInstance()
    val fileType = fileTypeManager.findFileTypeByName("Bourbon Scanner Test") ?: BourbonScannerTestCaseFileType.INSTANCE

    // 1. Register custom FileType associations for bourbon scanner test cases
    ApplicationManager.getApplication().runWriteAction {
        try {
            fileTypeManager.associateExtension(fileType, "bourbon.txt")
            fileTypeManager.associatePattern(fileType, "*.bourbon.txt")
            fileTypeManager.associatePattern(fileType, "*.bourbon.txt.disabled")
        } catch (_: Throwable) {
        }
    }

    // Cleanup file type mappings on plugin reload / unload
    Disposer.register(pluginDisposable) {
        ApplicationManager.getApplication().runWriteAction {
            try {
                fileTypeManager.removeAssociatedExtension(fileType, "bourbon.txt")
            } catch (_: Throwable) {
            }
        }
    }

    // 2. Highlight all currently open editors
    val openEditors = FileEditorManager.getInstance(currentProject).allEditors
    for (fileEditor in openEditors) {
        val textEditor = fileEditor as? TextEditor ?: continue
        renderBourbonTest(textEditor.editor)
        updateSemanticSourceHighlight(textEditor.editor)
    }

    // 3. Editor Factory Listener (newly opened files)
    val editorFactory = EditorFactory.getInstance()
    editorFactory.addEditorFactoryListener(object : EditorFactoryListener {
        override fun editorCreated(event: EditorFactoryEvent) {
            val editor = event.editor
            if (editor.project == currentProject) {
                renderBourbonTest(editor)
            }
        }
    }, pluginDisposable)

    // 4. Document Listener (real-time re-rendering on edit)
    val documentListener = object : DocumentListener {
        override fun documentChanged(event: DocumentEvent) {
            val document = event.document
            val editors = FileEditorManager.getInstance(currentProject).allEditors
            for (fileEditor in editors) {
                val textEditor = fileEditor as? TextEditor ?: continue
                if (textEditor.editor.document == document) {
                    renderBourbonTest(textEditor.editor)
                    updateSemanticSourceHighlight(textEditor.editor)
                }
            }
        }
    }
    editorFactory.eventMulticaster.addDocumentListener(documentListener, pluginDisposable)

    // 5. Caret Listener (Stretch Goal: interactive semantic source span highlighting)
    editorFactory.eventMulticaster.addCaretListener(object : CaretListener {
        override fun caretPositionChanged(event: CaretEvent) {
            val editor = event.editor
            if (editor.project == currentProject) {
                updateSemanticSourceHighlight(editor)
            }
        }
    }, pluginDisposable)

    // 6. QuickFix Intentions (Alt + Enter)
    val completeTokenAction = BourbonTokenIntentionAction()
    val generateAllTokensAction = BourbonGenerateAllTokensIntentionAction()
    val intentionManager = IntentionManager.getInstance()
    intentionManager.addAction(completeTokenAction)
    intentionManager.addAction(generateAllTokensAction)
    Disposer.register(pluginDisposable) {
        intentionManager.unregisterIntention(completeTokenAction)
        intentionManager.unregisterIntention(generateAllTokensAction)
    }

    // 7. Autocomplete Action (Ctrl + Space)
    val actionManager = ActionManager.getInstance()
    val origCompletionAction = actionManager.getAction(IdeActions.ACTION_CODE_COMPLETION)
    if (origCompletionAction != null) {
        val customCompletionAction = object : AnAction() {
            override fun actionPerformed(e: AnActionEvent) {
                val ed = e.getData(CommonDataKeys.EDITOR)
                val vf = e.getData(CommonDataKeys.VIRTUAL_FILE)
                if (ed != null && isBourbonTestFile(vf)) {
                    val handled = showBourbonAutocomplete(ed)
                    if (handled) return
                }
                origCompletionAction.actionPerformed(e)
            }

            override fun update(e: AnActionEvent) {
                origCompletionAction.update(e)
            }

            override fun getActionUpdateThread(): ActionUpdateThread {
                return ActionUpdateThread.BGT
            }
        }
        customCompletionAction.copyFrom(origCompletionAction)
        actionManager.replaceAction(IdeActions.ACTION_CODE_COMPLETION, customCompletionAction)
        Disposer.register(pluginDisposable) {
            actionManager.replaceAction(IdeActions.ACTION_CODE_COMPLETION, origCompletionAction)
        }
    }

    // 8. Cleanup sticky headers on plugin unload
    Disposer.register(pluginDisposable) {
        for (ed in editorFactory.allEditors) {
            hideStickySourceHeader(ed)
        }
    }

    show("Bourbon Scanner Test Plugin active with Autocomplete, QuickFixes & Sticky Source View!")
}

init()
