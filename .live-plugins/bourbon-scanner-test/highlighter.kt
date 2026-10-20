import com.intellij.openapi.editor.Editor
import com.intellij.openapi.editor.colors.EditorColorsManager
import com.intellij.openapi.editor.markup.EffectType
import com.intellij.openapi.editor.markup.HighlighterLayer
import com.intellij.openapi.editor.markup.HighlighterTargetArea
import com.intellij.openapi.editor.markup.TextAttributes
import com.intellij.openapi.fileEditor.FileDocumentManager
import com.intellij.openapi.util.TextRange
import com.intellij.ui.JBColor
import java.awt.Color
import java.awt.Font

// --- Core Renderer & Syntax Highlighter ---
fun renderBourbonTest(editor: Editor) {
    val document = editor.document
    val virtualFile = FileDocumentManager.getInstance().getFile(document) ?: return
    if (!isBourbonTestFile(virtualFile)) return

    val markupModel = editor.markupModel
    // Remove previous syntax highlights
    markupModel.allHighlighters.filter { it.getUserData(SYNTAX_HIGHLIGHTER_KEY) == true }.forEach {
        markupModel.removeHighlighter(it)
    }

    val lineCount = document.lineCount
    if (lineCount == 0) return
    val lines: List<String> = (0 until lineCount).map { i ->
        document.getText(TextRange(document.getLineStartOffset(i), document.getLineEndOffset(i)))
    }

    val isDark = EditorColorsManager.getInstance().isDarkEditor

    // Theme-compatible color palette
    val headerSepColor = if (isDark) Color(100, 160, 240) else Color(20, 90, 190)
    val titleColor = if (isDark) Color(245, 205, 115) else Color(170, 105, 0)
    val sepColor = if (isDark) Color(180, 130, 90) else Color(150, 80, 20)
    val errorColor = if (isDark) Color(255, 100, 100) else Color(210, 30, 30)
    val warningColor = if (isDark) Color(255, 185, 80) else Color(190, 110, 0)
    val noteColor = if (isDark) Color(100, 200, 255) else Color(0, 120, 210)
    val tokenTypeColor = if (isDark) Color(125, 200, 255) else Color(0, 90, 180)
    val lexemeColor = if (isDark) Color(150, 215, 150) else Color(30, 135, 30)
    val numberColor = if (isDark) Color(110, 200, 220) else Color(0, 120, 150)
    val commentColor = if (isDark) Color(130, 130, 130) else Color(120, 120, 120)
    val arrowColor = if (isDark) Color(220, 140, 220) else Color(150, 40, 150)

    val parsed = ParsedTestCase()
    var headerSepCount = 0
    var inExpectations = false
    var currentSourceLineNum = 0 // Bumped by each '---'
    var sourceLineCounter = 1

    var lastDiagLine = 1
    var lastDiagCol = 1
    var lastDiagLength = 1
    val activeDiagDocLines = mutableListOf<Int>()
    val sectionStartLines = mutableListOf<Int>()

    for (lineIdx in lines.indices) {
        val line = lines[lineIdx]
        val startOffset = document.getLineStartOffset(lineIdx)
        val endOffset = document.getLineEndOffset(lineIdx)

        // 1. Header separators (===)
        if (line.matches(Regex("^={3,}\\s*$"))) {
            headerSepCount++
            if (headerSepCount >= 2) parsed.headerEndLine = lineIdx
            val attr = TextAttributes(headerSepColor, null, null, null, Font.BOLD)
            val h = markupModel.addRangeHighlighter(
                startOffset,
                endOffset,
                HighlighterLayer.ADDITIONAL_SYNTAX,
                attr,
                HighlighterTargetArea.EXACT_RANGE
            )
            h.putUserData(SYNTAX_HIGHLIGHTER_KEY, true)
            continue
        }

        // 2. Header title (between first and second ===)
        if (headerSepCount == 1) {
            if (startOffset < endOffset) {
                if (parsed.title == null && line.trim().isNotEmpty()) {
                    parsed.title = line.trim()
                }
                val attr = TextAttributes(titleColor, null, null, null, Font.BOLD)
                val h = markupModel.addRangeHighlighter(
                    startOffset,
                    endOffset,
                    HighlighterLayer.ADDITIONAL_SYNTAX,
                    attr,
                    HighlighterTargetArea.EXACT_RANGE
                )
                h.putUserData(SYNTAX_HIGHLIGHTER_KEY, true)
            }
            continue
        }

        // 3. Separator (---)
        if (line.matches(Regex("^-{3,}\\s*$"))) {
            inExpectations = true
            currentSourceLineNum++ // Each '---' increments 1-based source line
            activeDiagDocLines.clear()
            if (lineIdx == 0 || !lines[lineIdx - 1].matches(Regex("^-{3,}\\s*$"))) {
                sectionStartLines.add(lineIdx)
            }

            val attr = TextAttributes(sepColor, null, null, EffectType.LINE_UNDERSCORE, Font.BOLD)
            val h = markupModel.addRangeHighlighter(
                startOffset,
                endOffset,
                HighlighterLayer.ADDITIONAL_SYNTAX,
                attr,
                HighlighterTargetArea.EXACT_RANGE
            )
            h.putUserData(SYNTAX_HIGHLIGHTER_KEY, true)
            continue
        }

        // 4. Source Section (between header and first ---)
        if (!inExpectations && headerSepCount >= 2) {
            parsed.sourceLines[sourceLineCounter] = SourceLineInfo(lineIdx, startOffset, line.length)
            sourceLineCounter++
            if (startOffset < endOffset) {
                val trimmed = line.trimStart()
                if (trimmed.startsWith("//")) {
                    val commentStart = startOffset + (line.length - trimmed.length)
                    val attr = TextAttributes(commentColor, null, null, null, Font.ITALIC)
                    val h = markupModel.addRangeHighlighter(
                        commentStart,
                        endOffset,
                        HighlighterLayer.ADDITIONAL_SYNTAX,
                        attr,
                        HighlighterTargetArea.EXACT_RANGE
                    )
                    h.putUserData(SYNTAX_HIGHLIGHTER_KEY, true)
                }
            }
            continue
        }

        if (startOffset >= endOffset) continue

        // 5. Assertions Section (after first ---)
        if (inExpectations) {
            // Line comment (#)
            if (line.trimStart().startsWith("#")) {
                val attr = TextAttributes(commentColor, null, null, null, Font.ITALIC)
                val h = markupModel.addRangeHighlighter(
                    startOffset,
                    endOffset,
                    HighlighterLayer.ADDITIONAL_SYNTAX,
                    attr,
                    HighlighterTargetArea.EXACT_RANGE
                )
                h.putUserData(SYNTAX_HIGHLIGHTER_KEY, true)
                continue
            }

            // Diagnostic errors / warnings / notes / findings
            val diagMatch = Regex("^\\s*(finding|error|warning|note|info)(\\[[A-Za-z0-9]+\\])?(:)(.*)$").find(line)
            if (diagMatch != null) {
                activeDiagDocLines.clear()
                activeDiagDocLines.add(lineIdx)

                val severityGroup = diagMatch.groups[1]!!
                val severity = severityGroup.value
                val sevColor = when (severity) {
                    "finding", "error" -> errorColor
                    "warning" -> warningColor
                    else -> noteColor
                }
                val sevStart = startOffset + severityGroup.range.first
                val sevEnd = startOffset + severityGroup.range.last + 1
                val sevAttr = TextAttributes(sevColor, null, null, null, Font.BOLD)
                val hSev = markupModel.addRangeHighlighter(
                    sevStart,
                    sevEnd,
                    HighlighterLayer.ADDITIONAL_SYNTAX,
                    sevAttr,
                    HighlighterTargetArea.EXACT_RANGE
                )
                hSev.putUserData(SYNTAX_HIGHLIGHTER_KEY, true)

                // Diagnostic Code [SYN0001]
                val codeGroup = diagMatch.groups[2]
                if (codeGroup != null) {
                    val cStart = startOffset + codeGroup.range.first
                    val cEnd = startOffset + codeGroup.range.last + 1
                    val cAttr = TextAttributes(arrowColor, null, null, null, Font.BOLD)
                    val rawCode = codeGroup.value.removeSurrounding("[", "]")
                    val matchedTitle = DIAGNOSTIC_CODES.firstOrNull { it.first == rawCode }?.second
                    val hCode = markupModel.addRangeHighlighter(
                        cStart,
                        cEnd,
                        HighlighterLayer.ADDITIONAL_SYNTAX,
                        cAttr,
                        HighlighterTargetArea.EXACT_RANGE
                    )
                    if (matchedTitle != null) {
                        hCode.errorStripeTooltip = "Diagnostic Code $rawCode: $matchedTitle"
                    }
                    hCode.putUserData(SYNTAX_HIGHLIGHTER_KEY, true)
                }

                // Diagnostic message
                val msgGroup = diagMatch.groups[4]
                if (msgGroup != null) {
                    val mStart = startOffset + msgGroup.range.first
                    val mEnd = startOffset + msgGroup.range.last + 1
                    val mAttr = TextAttributes(lexemeColor, null, null, null, Font.PLAIN)
                    val hMsg = markupModel.addRangeHighlighter(
                        mStart,
                        mEnd,
                        HighlighterLayer.ADDITIONAL_SYNTAX,
                        mAttr,
                        HighlighterTargetArea.EXACT_RANGE
                    )
                    hMsg.putUserData(SYNTAX_HIGHLIGHTER_KEY, true)
                }
                continue
            }

            // Diagnostic arrow link (--> filename:line:col)
            val arrowMatch = Regex("^\\s*(-->)\\s*([^:]+):([0-9]+):([0-9]+)").find(line)
            if (arrowMatch != null) {
                val arrowGroup = arrowMatch.groups[1]!!
                val aStart = startOffset + arrowGroup.range.first
                val aEnd = startOffset + arrowGroup.range.last + 1
                val aAttr = TextAttributes(arrowColor, null, null, null, Font.BOLD)
                val hArrow = markupModel.addRangeHighlighter(
                    aStart,
                    aEnd,
                    HighlighterLayer.ADDITIONAL_SYNTAX,
                    aAttr,
                    HighlighterTargetArea.EXACT_RANGE
                )
                hArrow.putUserData(SYNTAX_HIGHLIGHTER_KEY, true)

                val targetLine = arrowMatch.groups[3]!!.value.toIntOrNull() ?: 1
                val targetCol = arrowMatch.groups[4]!!.value.toIntOrNull() ?: 1
                lastDiagLine = targetLine
                lastDiagCol = targetCol
                lastDiagLength = 1

                activeDiagDocLines.add(lineIdx)
                for (docLine in activeDiagDocLines) {
                    parsed.diagnosticAssertions.removeAll { it.assertionDocLineIdx == docLine }
                    parsed.diagnosticAssertions.add(DiagnosticAssertion(docLine, lastDiagLine, lastDiagCol, lastDiagLength))
                }
                continue
            }

            // Diagnostic caret underline (^^^^)
            val caretIdx = line.indexOf('^')
            if (caretIdx != -1 && line.contains('|')) {
                val pipeIdx = line.indexOf('|')
                val lastCaret = line.lastIndexOf('^')

                // Primary span marker: '! |'
                val exclamationIdx = line.indexOf('!')
                if (exclamationIdx != -1 && exclamationIdx < pipeIdx) {
                    val exStart = startOffset + exclamationIdx
                    val exAttr = TextAttributes(errorColor, null, null, null, Font.BOLD)
                    val hEx = markupModel.addRangeHighlighter(
                        exStart,
                        exStart + 1,
                        HighlighterLayer.ADDITIONAL_SYNTAX,
                        exAttr,
                        HighlighterTargetArea.EXACT_RANGE
                    )
                    hEx.putUserData(SYNTAX_HIGHLIGHTER_KEY, true)
                }

                val caretStart = startOffset + caretIdx
                val caretEnd = startOffset + lastCaret + 1
                val attr = TextAttributes(errorColor, null, errorColor, EffectType.BOLD_LINE_UNDERSCORE, Font.BOLD)
                val h = markupModel.addRangeHighlighter(
                    caretStart,
                    caretEnd,
                    HighlighterLayer.WARNING,
                    attr,
                    HighlighterTargetArea.EXACT_RANGE
                )
                h.putUserData(SYNTAX_HIGHLIGHTER_KEY, true)

                // Message after carets
                if (lastCaret + 1 < line.length) {
                    val msgStart = startOffset + lastCaret + 1
                    val msgAttr = TextAttributes(lexemeColor, null, null, null, Font.ITALIC)
                    val hMsg = markupModel.addRangeHighlighter(
                        msgStart,
                        endOffset,
                        HighlighterLayer.ADDITIONAL_SYNTAX,
                        msgAttr,
                        HighlighterTargetArea.EXACT_RANGE
                    )
                    hMsg.putUserData(SYNTAX_HIGHLIGHTER_KEY, true)
                }

                // Gutter indent after '|' gives 1-based column in source line
                val colInSource = (caretIdx - pipeIdx - 1).coerceAtLeast(1)
                val lenInSource = (lastCaret - caretIdx + 1)
                lastDiagCol = colInSource
                lastDiagLength = lenInSource

                parsed.diagnosticAssertions.removeAll { it.assertionDocLineIdx == lineIdx }
                parsed.diagnosticAssertions.add(DiagnosticAssertion(lineIdx, lastDiagLine, lastDiagCol, lastDiagLength))
                // Also associate immediately preceding gutter line if it was code snippet (e.g. "  5 | ...")
                if (lineIdx > 0 && lines[lineIdx - 1].contains('|') && !lines[lineIdx - 1].contains('^')) {
                    parsed.diagnosticAssertions.removeAll { it.assertionDocLineIdx == lineIdx - 1 }
                    parsed.diagnosticAssertions.add(DiagnosticAssertion(lineIdx - 1, lastDiagLine, lastDiagCol, lastDiagLength))
                }
                continue
            }

            // Gutter lines (e.g. "  5 | ...")
            if (line.contains('|')) {
                val lineMatch = Regex("^\\s*([0-9]+)\\s*\\|").find(line)
                if (lineMatch != null) {
                    lastDiagLine = lineMatch.groups[1]!!.value.toIntOrNull() ?: lastDiagLine
                }
                continue
            }

            // Token assertion: TOKEN [<lexeme>] [<literal>] @ <col> [<start>..<end>]
            val tokenMatch =
                Regex("^\\s*([A-Z_][A-Z0-9_]*)(.*?)(@)\\s*([0-9]+)(?:\\s*\\[\\s*([0-9]+)\\s*(\\.\\.)\\s*([0-9]+)\\s*\\])?").find(
                    line
                )
            if (tokenMatch != null) {
                activeDiagDocLines.clear()

                val tokenTypeGroup = tokenMatch.groups[1]!!
                val tokenType = tokenTypeGroup.value
                val ttStart = startOffset + tokenTypeGroup.range.first
                val ttEnd = startOffset + tokenTypeGroup.range.last + 1
                val ttAttr = TextAttributes(tokenTypeColor, null, null, null, Font.BOLD)
                val hTT = markupModel.addRangeHighlighter(
                    ttStart,
                    ttEnd,
                    HighlighterLayer.ADDITIONAL_SYNTAX,
                    ttAttr,
                    HighlighterTargetArea.EXACT_RANGE
                )
                hTT.putUserData(SYNTAX_HIGHLIGHTER_KEY, true)

                // Check for explicit span [start..end]
                val explicitStart = tokenMatch.groups[5]?.value?.toIntOrNull()
                val explicitEnd = tokenMatch.groups[7]?.value?.toIntOrNull()
                var spanLength = if (explicitStart != null && explicitEnd != null) explicitEnd - explicitStart else -1

                // Parse lexeme & literal value between token type and '@'
                val betweenGroup = tokenMatch.groups[2]
                val betweenText = betweenGroup?.value ?: ""
                val trimmed = betweenText.trim()
                if (betweenGroup != null && trimmed.isNotEmpty()) {
                    val leadingSpaces = betweenText.indexOf(trimmed)
                    val relStart = betweenGroup.range.first + leadingSpaces

                    // Extract first token (handling quotes and escape sequences)
                    val (firstToken, rest) = when {
                        trimmed.startsWith("\"") || trimmed.startsWith("'") -> {
                            val quote = trimmed[0]
                            var closing = -1
                            var escaped = false
                            var i = 1
                            while (i < trimmed.length) {
                                val c = trimmed[i]
                                if (escaped) {
                                    escaped = false
                                } else if (c == '\\') {
                                    escaped = true
                                } else if (c == quote) {
                                    closing = i
                                    break
                                }
                                i++
                            }
                            if (closing != -1) trimmed.substring(0, closing + 1) to trimmed.substring(closing + 1)
                            else trimmed to ""
                        }
                        else -> {
                            val parts = trimmed.split(Regex("\\s+"), limit = 2)
                            parts[0] to (if (parts.size > 1) parts[1] else "")
                        }
                    }

                    if (spanLength == -1) {
                        spanLength = when {
                            firstToken.length >= 2 && (
                                (firstToken.startsWith("\"") && firstToken.endsWith("\"")) ||
                                (firstToken.startsWith("'") && firstToken.endsWith("'"))
                            ) -> firstToken.substring(1, firstToken.length - 1).length
                            else -> firstToken.length
                        }
                    }

                    // Highlight lexeme
                    val lStart = startOffset + relStart
                    val lEnd = lStart + firstToken.length
                    val hL = markupModel.addRangeHighlighter(
                        lStart,
                        lEnd,
                        HighlighterLayer.ADDITIONAL_SYNTAX,
                        TextAttributes(lexemeColor, null, null, null, Font.PLAIN),
                        HighlighterTargetArea.EXACT_RANGE
                    )
                    hL.putUserData(SYNTAX_HIGHLIGHTER_KEY, true)

                    // Highlight literal value if present
                    val trimmedRest = rest.trim()
                    if (trimmedRest.isNotEmpty()) {
                        val restLeading = rest.indexOf(trimmedRest)
                        val rStart = lEnd + restLeading
                        val rEnd = rStart + trimmedRest.length
                        val hR = markupModel.addRangeHighlighter(
                            rStart,
                            rEnd,
                            HighlighterLayer.ADDITIONAL_SYNTAX,
                            TextAttributes(numberColor, null, null, null, Font.ITALIC),
                            HighlighterTargetArea.EXACT_RANGE
                        )
                        hR.putUserData(SYNTAX_HIGHLIGHTER_KEY, true)
                    }
                } else {
                    if (spanLength == -1) {
                        spanLength = DEFAULT_LEXEMES[tokenType]?.length ?: 1
                    }
                }

                // @ operator
                val atGroup = tokenMatch.groups[3]!!
                val atStart = startOffset + atGroup.range.first
                val atEnd = startOffset + atGroup.range.last + 1
                val atAttr = TextAttributes(arrowColor, null, null, null, Font.BOLD)
                val hAt = markupModel.addRangeHighlighter(
                    atStart,
                    atEnd,
                    HighlighterLayer.ADDITIONAL_SYNTAX,
                    atAttr,
                    HighlighterTargetArea.EXACT_RANGE
                )
                hAt.putUserData(SYNTAX_HIGHLIGHTER_KEY, true)

                // Column number
                val colGroup = tokenMatch.groups[4]!!
                val column = colGroup.value.toIntOrNull() ?: 1
                val colStart = startOffset + colGroup.range.first
                val colEnd = startOffset + colGroup.range.last + 1
                val colAttr = TextAttributes(numberColor, null, null, null, Font.PLAIN)
                val hCol = markupModel.addRangeHighlighter(
                    colStart,
                    colEnd,
                    HighlighterLayer.ADDITIONAL_SYNTAX,
                    colAttr,
                    HighlighterTargetArea.EXACT_RANGE
                )
                hCol.putUserData(SYNTAX_HIGHLIGHTER_KEY, true)

                // Highlight [start..end] if present
                if (tokenMatch.groups[5] != null) {
                    val sGroup = tokenMatch.groups[5]!!
                    val eGroup = tokenMatch.groups[7]!!
                    val bStart = startOffset + sGroup.range.first - 1 // include '['
                    val bEnd = startOffset + eGroup.range.last + 2 // include ']'
                    val hB = markupModel.addRangeHighlighter(
                        bStart,
                        bEnd,
                        HighlighterLayer.ADDITIONAL_SYNTAX,
                        TextAttributes(arrowColor, null, null, null, Font.PLAIN),
                        HighlighterTargetArea.EXACT_RANGE
                    )
                    hB.putUserData(SYNTAX_HIGHLIGHTER_KEY, true)
                }

                // Record token assertion with EXACT span length
                parsed.tokenAssertions.add(TokenAssertion(lineIdx, currentSourceLineNum, column, spanLength))
            }
        }
    }

    // Attach Test Run Gutter Icons (line 0, line 1 / title, and each section separator '---')
    val vFile = FileDocumentManager.getInstance().getFile(document)
    val curProj = editor.project
    if (vFile != null && curProj != null && document.lineCount > 0) {
        val testTitle = (parsed.title ?: vFile.nameWithoutExtension).toString()
        val runLines = mutableSetOf<Int>()

        // Line 0 (top line of the file)
        runLines.add(0)

        // Line 1 (title line if present in header)
        if (parsed.headerEndLine >= 2 && document.lineCount > 1) {
            runLines.add(1)
        }

        // Section separators (---)
        for (secLine in sectionStartLines) {
            if (secLine < document.lineCount) {
                runLines.add(secLine)
            }
        }

        for (lineNum in runLines) {
            val runHighlighter = markupModel.addLineHighlighter(lineNum, HighlighterLayer.ADDITIONAL_SYNTAX, null)
            runHighlighter.gutterIconRenderer = BourbonTestRunGutterRenderer(curProj, vFile, testTitle, lineNum)
            runHighlighter.putUserData(SYNTAX_HIGHLIGHTER_KEY, true)
        }
    }

    editor.putUserData(PARSED_TEST_CASE_KEY, parsed)
    renderTestFailures(editor)
    renderParserDiagnostics(editor)
}

// --- Real-time Test Parser Diagnostics Highlighting (Red Wave Underline) ---
fun renderParserDiagnostics(editor: Editor) {
    val document = editor.document
    val virtualFile = FileDocumentManager.getInstance().getFile(document) ?: return
    if (!isBourbonTestFile(virtualFile)) return
    val curProj = editor.project ?: return

    val markupModel = editor.markupModel
    // Remove previous parser diagnostic highlighters
    markupModel.allHighlighters.filter { it.getUserData(PARSER_DIAGNOSTIC_HIGHLIGHTER_KEY) == true }.forEach {
        markupModel.removeHighlighter(it)
    }

    val parseResult = parseTestCaseWithDiagnostics(curProj, document.text, virtualFile.name)
    val diagnostics = parseResult.diagnostics
    if (diagnostics.isEmpty()) return

    val errorColor = JBColor(Color(215, 40, 40), Color(255, 100, 100))
    val warningColor = JBColor(Color(200, 120, 0), Color(255, 185, 80))

    for (diag in diagnostics) {
        val lineIdx = diag.line - 1
        if (lineIdx !in 0 until document.lineCount) continue

        val lineStart = document.getLineStartOffset(lineIdx)
        val lineEnd = document.getLineEndOffset(lineIdx)

        val colOffset = (diag.column - 1).coerceAtLeast(0)
        val startOffset = (lineStart + colOffset).coerceAtMost(lineEnd)
        val endOffset = (startOffset + diag.length.coerceAtLeast(1)).coerceAtMost(lineEnd)

        if (startOffset <= endOffset) {
            val isWarning = diag.severity.equals("WARNING", ignoreCase = true)
            val effectColor = if (isWarning) warningColor else errorColor
            val attr = TextAttributes(null, null, effectColor, EffectType.WAVE_UNDERSCORE, Font.PLAIN).apply {
                errorStripeColor = effectColor
            }

            val layer = if (isWarning) HighlighterLayer.WARNING else HighlighterLayer.ERROR
            val h = markupModel.addRangeHighlighter(
                startOffset,
                endOffset,
                layer,
                attr,
                HighlighterTargetArea.EXACT_RANGE
            )
            h.errorStripeTooltip = "[${diag.code}] ${diag.message}"
            h.putUserData(PARSER_DIAGNOSTIC_HIGHLIGHTER_KEY, true)
        }
    }
}


// --- Test Failure Highlighting (Orange Wave Underline) ---
fun renderTestFailures(editor: Editor) {
    val document = editor.document
    val virtualFile = FileDocumentManager.getInstance().getFile(document) ?: return
    if (!isBourbonTestFile(virtualFile)) return

    val markupModel = editor.markupModel
    // Remove previous failure highlighters
    markupModel.allHighlighters.filter { it.getUserData(FAILURE_HIGHLIGHTER_KEY) == true }.forEach {
        markupModel.removeHighlighter(it)
    }

    val failures = ACTIVE_TEST_FAILURES.entries
        .filter { it.key == virtualFile.path || virtualFile.path.endsWith(it.key) || it.key.endsWith(virtualFile.name) }
        .flatMap { it.value }

    if (failures.isEmpty()) return

    // JUnit-style orange wave underline
    val orangeColor = JBColor(Color(235, 130, 0), Color(245, 155, 30))
    val attr = TextAttributes(null, null, orangeColor, EffectType.WAVE_UNDERSCORE, Font.PLAIN).apply {
        errorStripeColor = orangeColor
    }

    for (failure in failures) {
        val lineIdx = failure.lineNum - 1
        if (lineIdx in 0 until document.lineCount) {
            val startOffset = document.getLineStartOffset(lineIdx)
            val endOffset = document.getLineEndOffset(lineIdx)
            if (startOffset <= endOffset) {
                val h = markupModel.addRangeHighlighter(
                    startOffset,
                    endOffset,
                    HighlighterLayer.WARNING + 1,
                    attr,
                    HighlighterTargetArea.EXACT_RANGE
                )
                h.errorStripeTooltip = failure.message
                h.gutterIconRenderer = BourbonTestFailureGutterRenderer(failure)
                h.putUserData(FAILURE_HIGHLIGHTER_KEY, true)
            }
        }
    }
}

// --- Stretch Goal: Interactive Semantic Span Highlighting & Sticky Header ---
fun updateSemanticSourceHighlight(editor: Editor) {
    val markupModel = editor.markupModel
    // Clear previous semantic highlights
    markupModel.allHighlighters.filter { it.getUserData(SEMANTIC_SPAN_HIGHLIGHTER_KEY) == true }.forEach {
        markupModel.removeHighlighter(it)
    }

    val parsed = editor.getUserData(PARSED_TEST_CASE_KEY)
    if (parsed == null) {
        hideStickySourceHeader(editor)
        return
    }
    val caretOffset = editor.caretModel.offset
    val caretLine = editor.document.getLineNumber(caretOffset)

    // Check if caret is on a token assertion
    val tokenAssertion = parsed.tokenAssertions.firstOrNull { it.assertionDocLineIdx == caretLine }
    if (tokenAssertion != null) {
        val sourceLineInfo = parsed.sourceLines[tokenAssertion.sourceLineNum]
        if (sourceLineInfo == null) {
            hideStickySourceHeader(editor)
            return
        }
        val col = tokenAssertion.column
        val spanLength = tokenAssertion.spanLength.coerceAtLeast(1)

        val targetStart = sourceLineInfo.startOffset + (col - 1)
        val targetEnd = (targetStart + spanLength).coerceAtMost(sourceLineInfo.startOffset + sourceLineInfo.length)

        if (targetStart in 0 until editor.document.textLength && targetStart < targetEnd) {
            val isDark = EditorColorsManager.getInstance().isDarkEditor
            val highlightBg = if (isDark) Color(40, 80, 130) else Color(195, 225, 255)
            val highlightBorder = if (isDark) Color(100, 160, 240) else Color(40, 110, 200)

            val attr = TextAttributes(null, highlightBg, highlightBorder, EffectType.BOXED, Font.BOLD)
            val h = markupModel.addRangeHighlighter(
                targetStart,
                targetEnd,
                HighlighterLayer.SELECTION - 1,
                attr,
                HighlighterTargetArea.EXACT_RANGE
            )
            h.putUserData(SEMANTIC_SPAN_HIGHLIGHTER_KEY, true)
        }

        updateStickyHeaderVisibility(editor)
        return
    }

    // Check if caret is on a diagnostic assertion
    val diagAssertion = parsed.diagnosticAssertions.firstOrNull { it.assertionDocLineIdx == caretLine }
    if (diagAssertion != null) {
        val sourceLineInfo = parsed.sourceLines[diagAssertion.sourceLineNum]
        if (sourceLineInfo == null) {
            hideStickySourceHeader(editor)
            return
        }
        val targetStart = sourceLineInfo.startOffset + (diagAssertion.column - 1)
        val targetEnd =
            (targetStart + diagAssertion.length).coerceAtMost(sourceLineInfo.startOffset + sourceLineInfo.length)

        if (targetStart in 0 until editor.document.textLength && targetStart < targetEnd) {
            val isDark = EditorColorsManager.getInstance().isDarkEditor
            val highlightBg = if (isDark) Color(100, 40, 40) else Color(255, 210, 210)
            val highlightBorder = if (isDark) Color(240, 80, 80) else Color(200, 40, 40)

            val attr = TextAttributes(null, highlightBg, highlightBorder, EffectType.ROUNDED_BOX, Font.BOLD)
            val h = markupModel.addRangeHighlighter(
                targetStart,
                targetEnd,
                HighlighterLayer.SELECTION - 1,
                attr,
                HighlighterTargetArea.EXACT_RANGE
            )
            h.putUserData(SEMANTIC_SPAN_HIGHLIGHTER_KEY, true)
        }

        updateStickyHeaderVisibility(editor)
        return
    }

    // Caret is not on an assertion line: hide sticky header
    hideStickySourceHeader(editor)
}
