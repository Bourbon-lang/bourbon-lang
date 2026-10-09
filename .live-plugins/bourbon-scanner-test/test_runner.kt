import com.intellij.execution.ProgramRunnerUtil
import com.intellij.execution.RunManager
import com.intellij.execution.executors.DefaultDebugExecutor
import com.intellij.execution.executors.DefaultRunExecutor
import com.intellij.icons.AllIcons
import com.intellij.openapi.actionSystem.ActionGroup
import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.actionSystem.DefaultActionGroup
import com.intellij.openapi.editor.markup.GutterIconRenderer
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.VirtualFile
import liveplugin.show
import org.jdom.Element
import javax.swing.Icon

// --- Bazel Test Runner & Gutter Run Action ---
fun runBazelTestForFile(project: Project, file: VirtualFile, debug: Boolean = false) {
    val runManager = RunManager.getInstance(project)
    val baseSettings = runManager.findConfigurationByName("//compiler/tests")
        ?: runManager.allSettings.firstOrNull { it.configuration.name.contains("test", ignoreCase = true) }
        ?: runManager.allSettings.firstOrNull()

    val projectDir = project.basePath ?: ""
    val relativePath = if (file.path.startsWith(projectDir)) {
        file.path.removePrefix(projectDir).removePrefix("/")
    } else {
        file.path
    }

    val executor = if (debug) DefaultDebugExecutor.getDebugExecutorInstance()
                   else DefaultRunExecutor.getRunExecutorInstance()

    if (baseSettings != null) {
        try {
            val configName = "Test ${file.nameWithoutExtension}"
            val existing = runManager.findConfigurationByName(configName)
            val settings = existing ?: runManager.createConfiguration(configName, baseSettings.factory).also {
                it.isTemporary = true
                runManager.addConfiguration(it)
            }

            val element = Element("configuration")
            baseSettings.configuration.writeExternal(element)

            val bspState = element.getChild("bsp-state")
            val handlerState = bspState?.getChild("handler-state")
            val extraParams = "--test_output=streamed --nocache_test_results --test_arg=--select-file --test_arg=$relativePath"

            if (handlerState != null) {
                val options = handlerState.getChildren("option").filterIsInstance<Element>()
                var option = options.firstOrNull { it.getAttributeValue("name") == "additionalBazelParams" }
                if (option == null) {
                    val newOpt = Element("option")
                    newOpt.setAttribute("name", "additionalBazelParams")
                    handlerState.addContent(newOpt)
                    option = newOpt
                }
                option.setAttribute("value", extraParams)
            } else {
                val options = element.getChildren("option").filterIsInstance<Element>()
                var option = options.firstOrNull { it.getAttributeValue("name") == "additionalBazelParams" }
                if (option == null) {
                    val newOpt = Element("option")
                    newOpt.setAttribute("name", "additionalBazelParams")
                    element.addContent(newOpt)
                    option = newOpt
                }
                option.setAttribute("value", extraParams)
            }

            settings.configuration.readExternal(element)
            runManager.selectedConfiguration = settings
            ProgramRunnerUtil.executeConfiguration(settings, executor)
            return
        } catch (_: Exception) {
            ProgramRunnerUtil.executeConfiguration(baseSettings, executor)
            return
        }
    }

    show("Could not find a Bazel run configuration (e.g. //compiler/tests) to run test.")
}

class BourbonTestRunGutterRenderer(
    private val project: Project,
    private val file: VirtualFile,
    private val testTitle: String,
    val lineIdx: Int = 0
) : GutterIconRenderer() {
    override fun getIcon(): Icon {
        val state = getTestStateForFile(file.path)
        val hasFailures = ACTIVE_TEST_FAILURES.entries
            .any { it.key == file.path || file.path.endsWith(it.key) || it.key.endsWith(file.name) }
        return when {
            hasFailures || state == TestRunState.FAILED -> AllIcons.RunConfigurations.TestState.Yellow2
            state == TestRunState.PASSED -> AllIcons.RunConfigurations.TestState.Green2
            else -> AllIcons.RunConfigurations.TestState.Run
        }
    }

    override fun getTooltipText(): String {
        val state = getTestStateForFile(file.path)
        val failures = ACTIVE_TEST_FAILURES.entries
            .filter { it.key == file.path || file.path.endsWith(it.key) || it.key.endsWith(file.name) }
            .flatMap { it.value }
        return when {
            failures.isNotEmpty() -> "Tests failed (${failures.size} failure(s)). Click to re-run '$testTitle'."
            state == TestRunState.PASSED -> "All tests passed. Click to re-run '$testTitle'."
            else -> "Run '$testTitle' with Bazel"
        }
    }

    override fun getAlignment(): GutterIconRenderer.Alignment = GutterIconRenderer.Alignment.RIGHT

    override fun isNavigateAction(): Boolean = true

    override fun getClickAction(): AnAction {
        val action = object : AnAction() {
            override fun actionPerformed(e: AnActionEvent) {
                runBazelTestForFile(project, file, false)
            }
        }
        action.templatePresentation.text = "Run '$testTitle'"
        action.templatePresentation.icon = AllIcons.Actions.Execute
        return action
    }

    override fun getPopupMenuActions(): ActionGroup {
        val group = DefaultActionGroup()
        val runAction = object : AnAction() {
            override fun actionPerformed(e: AnActionEvent) {
                runBazelTestForFile(project, file, false)
            }
        }
        runAction.templatePresentation.text = "Run '$testTitle'"
        runAction.templatePresentation.icon = AllIcons.Actions.Execute
        group.add(runAction)

        val debugAction = object : AnAction() {
            override fun actionPerformed(e: AnActionEvent) {
                runBazelTestForFile(project, file, true)
            }
        }
        debugAction.templatePresentation.text = "Debug '$testTitle'"
        debugAction.templatePresentation.icon = AllIcons.Actions.StartDebugger
        group.add(debugAction)

        return group
    }

    override fun equals(other: Any?): Boolean =
        other is BourbonTestRunGutterRenderer && other.file == file && other.lineIdx == lineIdx

    override fun hashCode(): Int = file.hashCode() * 31 + lineIdx
}

// --- Test Failure Gutter Renderer & Location Parser ---
class BourbonTestFailureGutterRenderer(
    val failure: TestFailureInfo
) : GutterIconRenderer() {
    override fun getIcon(): Icon = AllIcons.RunConfigurations.TestState.Yellow2

    override fun getTooltipText(): String = failure.message

    override fun getAlignment(): GutterIconRenderer.Alignment = GutterIconRenderer.Alignment.RIGHT

    override fun isNavigateAction(): Boolean = false

    override fun equals(other: Any?): Boolean = (other as? BourbonTestFailureGutterRenderer)?.failure == failure
    override fun hashCode(): Int = failure.hashCode()
}

fun parseTestLocation(test: Any): Pair<String, Int>? {
    val testClass = test.javaClass
    val url = try { testClass.getMethod("getLocationUrl").invoke(test) as? String } catch (_: Throwable) { null }
    if (!url.isNullOrBlank()) {
        val clean = url.removePrefix("file://").removePrefix("file:")
        val match = Regex("^(.*?):(\\d+)(?::(\\d+))?$").find(clean)
        if (match != null) {
            val path = match.groups[1]!!.value
            val line = match.groups[2]!!.value.toIntOrNull()
            if (line != null) return path to line
        }
    }

    val st = try { testClass.getMethod("getStacktrace").invoke(test) as? String } catch (_: Throwable) { null }
    if (!st.isNullOrBlank()) {
        val match = Regex("([A-Za-z0-9_.-]+\\.bourbon\\.txt):(\\d+)").find(st)
        if (match != null) {
            val fileName = match.groups[1]!!.value
            val line = match.groups[2]!!.value.toIntOrNull()
            if (line != null) return fileName to line
        }
    }

    val err = try { testClass.getMethod("getErrorMessage").invoke(test) as? String } catch (_: Throwable) { null }
    if (!err.isNullOrBlank()) {
        val match = Regex("([A-Za-z0-9_.-]+\\.bourbon\\.txt):(\\d+)").find(err)
        if (match != null) {
            val fileName = match.groups[1]!!.value
            val line = match.groups[2]!!.value.toIntOrNull()
            if (line != null) return fileName to line
        }
    }

    val name = try { testClass.getMethod("getName").invoke(test) as? String } catch (_: Throwable) { null }
    if (!name.isNullOrBlank()) {
        val match = Regex("([A-Za-z0-9_.-]+\\.bourbon\\.txt):(\\d+)").find(name)
        if (match != null) {
            val fileName = match.groups[1]!!.value
            val line = match.groups[2]!!.value.toIntOrNull()
            if (line != null) return fileName to line
        }
    }

    return null
}

