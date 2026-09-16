import com.intellij.codeInsight.intention.IntentionAction
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.openapi.project.Project
import com.intellij.openapi.project.ProjectManager
import com.intellij.psi.PsiFile

// --- QuickFix Intentions (Alt + Enter) ---
class BourbonTokenIntentionAction : IntentionAction {
    override fun getText(): String {
        val currentProject = ProjectManager.getInstance().openProjects.firstOrNull() ?: return "Complete token assertion from scanner"
        val editor = FileEditorManager.getInstance(currentProject).selectedTextEditor
        val ctx = if (editor != null) getExpectedTokenContext(editor) else null
        val tok = ctx?.expectedToken
        return if (tok != null) "Complete token assertion '${formatTokenAssertion(tok)}'"
               else "Complete token assertion from scanner"
    }

    override fun getFamilyName(): String = "Bourbon Scanner Test"

    override fun isAvailable(project: Project, editor: Editor?, file: PsiFile?): Boolean {
        if (editor == null || file == null) return false
        val vFile = file.virtualFile ?: return false
        if (!isBourbonTestFile(vFile)) return false
        val ctx = getExpectedTokenContext(editor) ?: return false
        return ctx.expectedToken != null
    }

    override fun invoke(project: Project, editor: Editor?, file: PsiFile?) {
        if (editor == null) return
        val ctx = getExpectedTokenContext(editor) ?: return
        val tok = ctx.expectedToken ?: return
        val doc = editor.document
        val lineStart = doc.getLineStartOffset(ctx.lineIdx)
        val lineEnd = doc.getLineEndOffset(ctx.lineIdx)
        val replacement = formatTokenAssertion(tok)
        doc.replaceString(lineStart, lineEnd, replacement as CharSequence)
        editor.caretModel.moveToOffset(lineStart + replacement.length)
    }

    override fun startInWriteAction(): Boolean = true
}

class BourbonGenerateAllTokensIntentionAction : IntentionAction {
    override fun getText(): String = "Generate all remaining token assertions for line"
    override fun getFamilyName(): String = "Bourbon Scanner Test"

    override fun isAvailable(project: Project, editor: Editor?, file: PsiFile?): Boolean {
        if (editor == null || file == null) return false
        val vFile = file.virtualFile ?: return false
        if (!isBourbonTestFile(vFile)) return false
        val ctx = getExpectedTokenContext(editor) ?: return false
        return ctx.allTokens.size > ctx.tokenIndex
    }

    override fun invoke(project: Project, editor: Editor?, file: PsiFile?) {
        if (editor == null) return
        val ctx = getExpectedTokenContext(editor) ?: return
        val remaining = ctx.allTokens.drop(ctx.tokenIndex)
        if (remaining.isEmpty()) return
        val lines = remaining.joinToString("\n") { formatTokenAssertion(it) }
        val doc = editor.document
        val lineStart = doc.getLineStartOffset(ctx.lineIdx)
        val lineEnd = doc.getLineEndOffset(ctx.lineIdx)
        doc.replaceString(lineStart, lineEnd, lines as CharSequence)
        editor.caretModel.moveToOffset(lineStart + lines.length)
    }

    override fun startInWriteAction(): Boolean = true
}
