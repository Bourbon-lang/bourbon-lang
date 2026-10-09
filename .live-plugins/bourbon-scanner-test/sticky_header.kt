import com.intellij.openapi.editor.Editor
import com.intellij.openapi.editor.LogicalPosition
import com.intellij.openapi.editor.ScrollType
import com.intellij.openapi.editor.colors.EditorColorsManager
import com.intellij.openapi.editor.colors.EditorFontType
import com.intellij.openapi.editor.ex.EditorEx
import com.intellij.openapi.util.TextRange
import com.intellij.openapi.util.text.StringUtil
import com.intellij.ui.JBColor
import com.intellij.util.ui.JBUI
import java.awt.BorderLayout
import java.awt.Cursor
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import javax.swing.JLabel
import javax.swing.JPanel

// --- Sticky Source Header Component ---
class StickySourceHeaderPanel(val editor: Editor) : JPanel(BorderLayout()) {
    val label = JLabel()
    var targetDocOffset: Int = 0

    init {
        isOpaque = true
        cursor = Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)
        border = JBUI.Borders.compound(
            JBUI.Borders.customLine(JBColor.border(), 0, 0, 1, 0),
            JBUI.Borders.empty(4, 10, 4, 10)
        )
        add(label, BorderLayout.CENTER)

        addMouseListener(object : MouseAdapter() {
            override fun mouseClicked(e: MouseEvent) {
                editor.caretModel.moveToOffset(targetDocOffset)
                editor.scrollingModel.scrollToCaret(ScrollType.CENTER)
                editor.contentComponent.requestFocusInWindow()
            }
        })
    }

    fun update(
        sourceLineNum: Int,
        sourceText: String,
        startCol: Int,
        spanLen: Int,
        isError: Boolean,
        targetOffset: Int
    ) {
        this.targetDocOffset = targetOffset
        val colorsScheme = editor.colorsScheme
        background = colorsScheme.defaultBackground

        val isDark = EditorColorsManager.getInstance().isDarkEditor
        val font = colorsScheme.getFont(EditorFontType.PLAIN)
        label.font = font

        val highlightBg = if (isError) {
            if (isDark) "#642828" else "#ffd2d2"
        } else {
            if (isDark) "#285082" else "#c3e1ff"
        }
        val highlightBorder = if (isError) {
            if (isDark) "#f05050" else "#c82828"
        } else {
            if (isDark) "#64a0f0" else "#286ec8"
        }
        val textColorHex = if (isDark) "#dcdcdc" else "#202020"
        val metaColorHex = if (isDark) "#888888" else "#666666"

        val sIdx = (startCol - 1).coerceIn(0, sourceText.length)
        val eIdx = (sIdx + spanLen).coerceIn(sIdx, sourceText.length)

        val before = StringUtil.escapeXmlEntities(sourceText.substring(0, sIdx))
        val matched = StringUtil.escapeXmlEntities(sourceText.substring(sIdx, eIdx))
        val after = StringUtil.escapeXmlEntities(sourceText.substring(eIdx))

        val iconHtml = if (isError) "&#x26A0;" else "&#x1F4CD;"
        val html = "<html><body style='font-family: ${font.family}; font-size: ${font.size}pt; color: $textColorHex;'>" +
                   "<span style='color: $metaColorHex; font-weight: bold;'>$iconHtml Line $sourceLineNum: </span>" +
                   "<span>$before</span>" +
                   "<span style='background-color: $highlightBg; border: 1px solid $highlightBorder; padding: 1px 3px; font-weight: bold;'>$matched</span>" +
                   "<span>$after</span>" +
                   "</body></html>"

        label.text = html
        toolTipText = "Click to jump to line $sourceLineNum in source"
        revalidate()
        repaint()
    }
}

fun isSourceLineScrolledOffScreen(editor: Editor, docLineIdx: Int): Boolean {
    val visibleArea = editor.scrollingModel.visibleArea
    if (visibleArea.height <= 0) return false
    val lineTopY = editor.logicalPositionToXY(LogicalPosition(docLineIdx, 0)).y
    val lineBottomY = lineTopY + editor.lineHeight
    return lineBottomY <= visibleArea.y || lineTopY >= (visibleArea.y + visibleArea.height)
}

fun showStickySourceHeader(
    editor: Editor,
    sourceLineNum: Int,
    sourceText: String,
    startCol: Int,
    spanLen: Int,
    isError: Boolean,
    targetOffset: Int
) {
    val editorEx = editor as? EditorEx ?: return
    var panel = editor.getUserData(STICKY_PANEL_KEY)
    if (panel == null) {
        panel = StickySourceHeaderPanel(editor)
        editor.putUserData(STICKY_PANEL_KEY, panel)
    }
    panel.update(sourceLineNum, sourceText, startCol, spanLen, isError, targetOffset)
    if (editorEx.headerComponent !== panel) {
        editorEx.headerComponent = panel
    }
}

fun hideStickySourceHeader(editor: Editor) {
    val editorEx = editor as? EditorEx ?: return
    val panel = editor.getUserData(STICKY_PANEL_KEY)
    if (panel != null && editorEx.headerComponent === panel) {
        editorEx.headerComponent = null
    }
}

fun updateStickyHeaderVisibility(editor: Editor) {
    val parsed = editor.getUserData(PARSED_TEST_CASE_KEY)
    if (parsed == null) {
        hideStickySourceHeader(editor)
        return
    }
    val caretOffset = editor.caretModel.offset
    val caretLine = editor.document.getLineNumber(caretOffset)

    val tokenAssertion = parsed.tokenAssertions.firstOrNull { it.assertionDocLineIdx == caretLine }
    if (tokenAssertion != null) {
        val sourceLineInfo = parsed.sourceLines[tokenAssertion.sourceLineNum]
        if (sourceLineInfo == null) {
            hideStickySourceHeader(editor)
            return
        }
        if (isSourceLineScrolledOffScreen(editor, sourceLineInfo.docLineIdx)) {
            val col = tokenAssertion.column
            val spanLength = tokenAssertion.spanLength.coerceAtLeast(1)
            val targetStart = sourceLineInfo.startOffset + (col - 1)
            val sourceText = editor.document.getText(TextRange(sourceLineInfo.startOffset, sourceLineInfo.startOffset + sourceLineInfo.length)).toString()
            showStickySourceHeader(editor, tokenAssertion.sourceLineNum, sourceText, col, spanLength, false, targetStart)
        } else {
            hideStickySourceHeader(editor)
        }
        return
    }

    val diagAssertion = parsed.diagnosticAssertions.firstOrNull { it.assertionDocLineIdx == caretLine }
    if (diagAssertion != null) {
        val sourceLineInfo = parsed.sourceLines[diagAssertion.sourceLineNum]
        if (sourceLineInfo == null) {
            hideStickySourceHeader(editor)
            return
        }
        if (isSourceLineScrolledOffScreen(editor, sourceLineInfo.docLineIdx)) {
            val targetStart = sourceLineInfo.startOffset + (diagAssertion.column - 1)
            val sourceText = editor.document.getText(TextRange(sourceLineInfo.startOffset, sourceLineInfo.startOffset + sourceLineInfo.length)).toString()
            showStickySourceHeader(editor, diagAssertion.sourceLineNum, sourceText, diagAssertion.column, diagAssertion.length, true, targetStart)
        } else {
            hideStickySourceHeader(editor)
        }
        return
    }

    hideStickySourceHeader(editor)
}
