import com.intellij.codeInsight.lookup.LookupElement
import com.intellij.codeInsight.lookup.LookupElementBuilder
import com.intellij.codeInsight.lookup.LookupManager
import com.intellij.icons.AllIcons
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.util.TextRange
import javax.swing.Icon

// --- Autocomplete (Ctrl + Space) ---
fun createLookup(text: String, tail: String? = null, typeText: String? = null, icon: Icon? = null, bold: Boolean = false): LookupElementBuilder {
    val createMethod = LookupElementBuilder::class.java.methods.first { it.name == "create" && it.parameterCount == 1 }
    var builder = createMethod.invoke(null, text) as LookupElementBuilder
    if (tail != null) {
        val m = LookupElementBuilder::class.java.getMethod("withTailText", java.lang.String::class.java, Boolean::class.javaPrimitiveType)
        builder = m.invoke(builder, tail, true) as LookupElementBuilder
    }
    if (typeText != null) {
        val m = LookupElementBuilder::class.java.getMethod("withTypeText", java.lang.String::class.java, Boolean::class.javaPrimitiveType)
        builder = m.invoke(builder, typeText, true) as LookupElementBuilder
    }
    if (icon != null) builder = builder.withIcon(icon)
    if (bold) builder = builder.bold()
    return builder
}

fun showBourbonAutocomplete(editor: Editor): Boolean {
    val currentProject = editor.project ?: return false
    val doc = editor.document
    val ctx = getExpectedTokenContext(editor) ?: return false
    val caretOffset = editor.caretModel.offset
    val lineStart = doc.getLineStartOffset(ctx.lineIdx)
    val prefix = doc.getText(TextRange(lineStart, caretOffset)).toString()
    val trimmedPrefix = prefix.trimStart()

    val expected = ctx.expectedToken
    val items = mutableListOf<LookupElement>()

    // Check if user is typing a diagnostic assertion (e.g. "error[SYN...", "finding[...", or after "[")
    val diagPrefixMatch = Regex("^\\s*(finding|error|warning|note|info)?\\[([A-Za-z0-9]*)").find(prefix)
    if (diagPrefixMatch != null) {
        for ((codeId, title) in DIAGNOSTIC_CODES) {
            items.add(
                createLookup(
                    codeId,
                    " ($title)",
                    "Diagnostic Code",
                    AllIcons.General.BalloonWarning,
                    true
                )
            )
        }
        if (items.isNotEmpty()) {
            LookupManager.getInstance(currentProject).showLookup(editor, *items.toTypedArray())
            return true
        }
    }


    if (!trimmedPrefix.contains(' ') && !trimmedPrefix.contains('\t')) {
        if (expected != null) {
            val tail = if (!expected.isDefault && expected.literal != null) " ${expected.lexeme} ${expected.literal} @ ${expected.column}"
                       else if (!expected.isDefault) " ${expected.lexeme} @ ${expected.column}"
                       else " @ ${expected.column}"
            items.add(
                createLookup(expected.type, " (expected: $tail)", "Scanner Token", AllIcons.Nodes.Field, true)
            )
        }
        for (tt in TOKEN_TYPES) {
            if (expected != null && tt == expected.type) continue
            val defLex = DEFAULT_LEXEMES[tt]
            val tail = if (defLex != null) " '$defLex'" else null
            items.add(
                createLookup(tt, tail, null, AllIcons.Nodes.Constant)
            )
        }
    } else {
        val parts = trimmedPrefix.split(Regex("\\s+"))
        val endsWithSpace = prefix.endsWith(" ") || prefix.endsWith("\t")

        if (expected != null) {
            if (parts.size == 1 && endsWithSpace) {
                if (!expected.isDefault) {
                    items.add(
                        createLookup(expected.lexeme, " (expected lexeme)", null, AllIcons.Nodes.Variable, true)
                    )
                } else {
                    items.add(
                        createLookup("@", " (operator separator)", null, AllIcons.Actions.Forward, true)
                    )
                }
            } else if (parts.size == 2 && endsWithSpace) {
                if (expected.literal != null) {
                    items.add(
                        createLookup(expected.literal, " (expected literal value)", null, AllIcons.Nodes.Property, true)
                    )
                }
                items.add(
                    createLookup("@", " (at position)", null, AllIcons.Actions.Forward, true)
                )
            } else if (parts.size == 3 && endsWithSpace && parts[2] != "@") {
                items.add(
                    createLookup("@", " (at position)", null, AllIcons.Actions.Forward, true)
                )
            } else if (trimmedPrefix.endsWith("@") || trimmedPrefix.endsWith("@ ") || (parts.contains("@") && endsWithSpace)) {
                items.add(
                    createLookup(expected.column.toString(), " (column in line)", "col ${expected.column}", AllIcons.Nodes.Property, true)
                )
            }
        }
    }

    if (items.isEmpty()) return false

    LookupManager.getInstance(currentProject).showLookup(editor, *items.toTypedArray())
    return true
}
