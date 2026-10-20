// depends-on-plugin LivePlugin
// depends-on-library $PROJECT_DIR/bazel-bin/compiler/core/libcore.jar
// depends-on-library $PROJECT_DIR/bazel-bin/compiler/test-engine/libtest_engine.jar

import com.intellij.codeInsight.intention.IntentionManager
import com.intellij.execution.ExecutionListener
import com.intellij.execution.ExecutionManager
import com.intellij.execution.process.ProcessHandler
import com.intellij.execution.runners.ExecutionEnvironment
import com.intellij.util.messages.Topic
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
import com.intellij.openapi.editor.event.VisibleAreaEvent
import com.intellij.openapi.editor.event.VisibleAreaListener
import com.intellij.openapi.fileEditor.FileDocumentManager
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
            val vFile = FileDocumentManager.getInstance().getFile(document)
            if (vFile != null && isBourbonTestFile(vFile)) {
                clearTestFailuresForFile(vFile.path)
                setTestStateForFile(vFile.path, TestRunState.NOT_RUN)
            }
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

    // 6. Visible Area / Scroll Listener (updates sticky header when source line scrolls in/out of view)
    editorFactory.eventMulticaster.addVisibleAreaListener(object : VisibleAreaListener {
        override fun visibleAreaChanged(event: VisibleAreaEvent) {
            val editor = event.editor
            if (editor.project == currentProject && isBourbonTestFile(FileDocumentManager.getInstance().getFile(editor.document))) {
                updateStickyHeaderVisibility(editor)
            }
        }
    }, pluginDisposable)

    // 7. Bazel Test Execution Listener (Option B: highlight test failure spans with orange wave underlines)
    try {
        val listenerClass = Class.forName("com.intellij.execution.testframework.sm.runner.SMTRunnerEventsListener")
        val topicField = listenerClass.getField("TEST_STATUS")
        @Suppress("UNCHECKED_CAST")
        val topic = topicField.get(null) as Topic<Any>

        val proxy = java.lang.reflect.Proxy.newProxyInstance(
            listenerClass.classLoader,
            arrayOf(listenerClass)
        ) { _, method, args ->
            when (method.name) {
                "onTestStarted" -> {
                    val test = args?.getOrNull(0) ?: return@newProxyInstance null
                    val loc = parseTestLocation(test)
                    if (loc != null) {
                        clearTestFailuresForFile(loc.first)
                        setTestStateForFile(loc.first, TestRunState.RUNNING)
                    }
                }
                "onTestFailed" -> {
                    val test = args?.getOrNull(0) ?: return@newProxyInstance null
                    val loc = parseTestLocation(test)
                    if (loc != null) {
                        val errMsg = try {
                            test.javaClass.getMethod("getErrorMessage").invoke(test) as? String
                        } catch (_: Throwable) { null }
                        val name = try {
                            test.javaClass.getMethod("getName").invoke(test) as? String
                        } catch (_: Throwable) { null }
                        val msg = errMsg ?: name ?: "Test assertion failed"
                        recordTestFailure(loc.first, loc.second, msg)
                        setTestStateForFile(loc.first, TestRunState.FAILED)
                    }
                }
                "onTestingFinished" -> {
                    ApplicationManager.getApplication().invokeLater {
                        val openEditors = FileEditorManager.getInstance(currentProject).allEditors
                        for (fileEditor in openEditors) {
                            val textEditor = fileEditor as? TextEditor ?: continue
                            val vFile = FileDocumentManager.getInstance().getFile(textEditor.editor.document)
                            if (vFile != null && isBourbonTestFile(vFile)) {
                                val state = getTestStateForFile(vFile.path)
                                if (state != TestRunState.FAILED) {
                                    setTestStateForFile(vFile.path, TestRunState.PASSED)
                                }
                                renderBourbonTest(textEditor.editor)
                                renderTestFailures(textEditor.editor)
                            }
                        }
                    }
                }
                "equals" -> false
                "hashCode" -> 0
                "toString" -> "BourbonSMTRunnerEventsListenerProxy"
                else -> null
            }
        }

        val busConnection = currentProject.messageBus.connect(pluginDisposable)
        busConnection.subscribe(topic, proxy)
    } catch (_: Throwable) {
    }

    // ExecutionListener fallback: update file pass/fail state when Bazel process terminates
    val execBusConnection = currentProject.messageBus.connect(pluginDisposable)
    execBusConnection.subscribe(ExecutionManager.EXECUTION_TOPIC, object : ExecutionListener {
        override fun processTerminated(executorId: String, env: ExecutionEnvironment, handler: ProcessHandler, exitCode: Int) {
            ApplicationManager.getApplication().invokeLater {
                val openEditors = FileEditorManager.getInstance(currentProject).allEditors
                for (fileEditor in openEditors) {
                    val textEditor = fileEditor as? TextEditor ?: continue
                    val vFile = FileDocumentManager.getInstance().getFile(textEditor.editor.document)
                    if (vFile != null && isBourbonTestFile(vFile)) {
                        val state = getTestStateForFile(vFile.path)
                        if (exitCode == 0 && state != TestRunState.FAILED) {
                            setTestStateForFile(vFile.path, TestRunState.PASSED)
                        } else if (exitCode != 0 && state != TestRunState.FAILED) {
                            setTestStateForFile(vFile.path, TestRunState.FAILED)
                        }
                        renderBourbonTest(textEditor.editor)
                        renderTestFailures(textEditor.editor)
                    }
                }
            }
        }
    })

    // 8. QuickFix Intentions (Alt + Enter)
    val completeTokenAction = BourbonTokenIntentionAction()
    val generateAllTokensAction = BourbonGenerateAllTokensIntentionAction()
    val intentionManager = IntentionManager.getInstance()
    intentionManager.addAction(completeTokenAction)
    intentionManager.addAction(generateAllTokensAction)
    Disposer.register(pluginDisposable) {
        intentionManager.unregisterIntention(completeTokenAction)
        intentionManager.unregisterIntention(generateAllTokensAction)
    }

    // 9. Autocomplete Action (Ctrl + Space)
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

    // 10. Cleanup sticky headers and failure markers on plugin unload
    Disposer.register(pluginDisposable) {
        for (ed in editorFactory.allEditors) {
            hideStickySourceHeader(ed)
            markupModel.allHighlighters.filter {
                it.getUserData(FAILURE_HIGHLIGHTER_KEY) == true ||
                it.getUserData(PARSER_DIAGNOSTIC_HIGHLIGHTER_KEY) == true
            }.forEach {
                markupModel.removeHighlighter(it)
            }
        }
        ACTIVE_TEST_FAILURES.clear()
    }

    show("Bourbon Scanner Test Plugin active with Autocomplete, QuickFixes & Sticky Source View!")
}

init()
