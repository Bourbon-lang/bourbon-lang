import com.intellij.openapi.editor.Editor
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.TextRange
import java.io.File
import java.net.URLClassLoader

// --- Scanner Integration & Auto-Resolution ---
fun scanSourceLine(project: Project, sourceText: String): List<ScannedToken> {
    val basePath = project.basePath ?: ""
    val jarFile = File("$basePath/bazel-bin/compiler/core/libcore.jar")
    if (jarFile.exists()) {
        try {
            val classLoader = URLClassLoader(arrayOf(jarFile.toURI().toURL()), BourbonScannerTestCaseFileType::class.java.classLoader)
            val sourceClass = classLoader.loadClass("org.bourbon.compiler.Source")
            val scannerClass = classLoader.loadClass("org.bourbon.compiler.Scanner")

            val namedMethod = sourceClass.getMethod("named", String::class.java)
            val namedObj = namedMethod.invoke(null, "inline.bourbon.txt")
            val ofMethod = namedObj.javaClass.getMethod("of", CharSequence::class.java)
            val sourceObj = ofMethod.invoke(namedObj, sourceText)

            val scanTokensMethod = scannerClass.getMethod("scanTokens", sourceClass)
            val tokens = scanTokensMethod.invoke(null, sourceObj) as List<*>

            val result = mutableListOf<ScannedToken>()
            for (tok in tokens) {
                if (tok == null) continue
                val typeObj = tok.javaClass.getMethod("type").invoke(tok)
                val typeName = typeObj.javaClass.getMethod("name").invoke(typeObj) as String
                if (typeName == "EOF") continue
                val lexeme = tok.javaClass.getMethod("lexeme").invoke(tok) as String
                val literal = tok.javaClass.getMethod("literal").invoke(tok)?.toString()
                val col = tok.javaClass.getMethod("column").invoke(tok) as Int
                val len = tok.javaClass.getMethod("length").invoke(tok) as Int
                val isDefault = DEFAULT_LEXEMES[typeName] == lexeme
                result.add(ScannedToken(typeName, lexeme, literal, col, len, isDefault))
            }
            return result
        } catch (_: Throwable) {
        }
    }
    return fallbackScan(sourceText)
}

fun fallbackScan(sourceText: String): List<ScannedToken> {
    val tokens = mutableListOf<ScannedToken>()
    var i = 0
    while (i < sourceText.length) {
        val c = sourceText[i]
        if (c.isWhitespace()) {
            i++
            continue
        }
        val col = i + 1
        val remaining = sourceText.substring(i)
        val matchedOp = DEFAULT_LEXEMES.entries.filter { remaining.startsWith(it.value) }
            .maxByOrNull { it.value.length }
        if (matchedOp != null) {
            tokens.add(ScannedToken(matchedOp.key, matchedOp.value, null, col, matchedOp.value.length, true))
            i += matchedOp.value.length
            continue
        }
        val wordMatch = Regex("^([A-Za-z0-9_#$]+)").find(remaining)
        if (wordMatch != null) {
            val lexeme = wordMatch.value
            val type = if (lexeme.startsWith("$") || lexeme.startsWith("#") || lexeme[0].isDigit()) "NUMBER" else "IDENTIFIER"
            tokens.add(ScannedToken(type, lexeme, null, col, lexeme.length, false))
            i += lexeme.length
            continue
        }
        i++
    }
    return tokens
}

fun getExpectedTokenContext(editor: Editor): ExpectedTokenContext? {
    val currentProject = editor.project ?: return null
    val doc = editor.document
    val parsed = editor.getUserData(PARSED_TEST_CASE_KEY) ?: return null
    val caretOffset = editor.caretModel.offset
    val currentLineIdx = doc.getLineNumber(caretOffset)

    var separatorCount = 0
    var headerSepCount = 0
    var inExpectations = false
    var lastSepLineIdx = -1

    for (i in 0..currentLineIdx) {
        val l = doc.getText(TextRange(doc.getLineStartOffset(i), doc.getLineEndOffset(i)))
        if (l.matches(Regex("^={3,}\\s*$"))) {
            headerSepCount++
        } else if (l.matches(Regex("^-{3,}\\s*$"))) {
            inExpectations = true
            separatorCount++
            lastSepLineIdx = i
        }
    }

    if (!inExpectations || separatorCount == 0) return null

    val currentLineText = doc.getText(TextRange(doc.getLineStartOffset(currentLineIdx), doc.getLineEndOffset(currentLineIdx))).toString()
    if (currentLineText.matches(Regex("^-{3,}\\s*$"))) return null

    val sourceLineInfo = parsed.sourceLines[separatorCount] ?: return null
    val sourceDocLine = sourceLineInfo.docLineIdx
    val sourceText = doc.getText(TextRange(doc.getLineStartOffset(sourceDocLine), doc.getLineEndOffset(sourceDocLine))).toString()

    val allTokens = scanSourceLine(currentProject, sourceText)

    var precedingCount = 0
    for (i in (lastSepLineIdx + 1) until currentLineIdx) {
        val l = doc.getText(TextRange(doc.getLineStartOffset(i), doc.getLineEndOffset(i))).toString()
        if (Regex("^\\s*([A-Z_][A-Z0-9_]*).*?@").containsMatchIn(l)) {
            precedingCount++
        }
    }

    val expectedToken = if (precedingCount in allTokens.indices) allTokens[precedingCount] else null

    return ExpectedTokenContext(
        currentSourceLineNum = separatorCount,
        sourceText = sourceText,
        allTokens = allTokens,
        tokenIndex = precedingCount,
        expectedToken = expectedToken,
        lineText = currentLineText,
        lineIdx = currentLineIdx
    )
}

// --- Test Case Parser with Advisory Effect Diagnostic Collection ---
data class ParserDiagnosticInfo(
    val code: String,
    val severity: String,
    val message: String,
    val line: Int,
    val column: Int,
    val length: Int
)

data class ParseResult(
    val testCase: Any?,
    val diagnostics: List<ParserDiagnosticInfo>
)

fun parseTestCaseWithDiagnostics(project: Project, documentText: String, fileName: String): ParseResult {
    val basePath = project.basePath ?: ""
    val coreJar = File("$basePath/bazel-bin/compiler/core/libcore.jar")
    val testEngineJar = File("$basePath/bazel-bin/compiler/test-engine/libtest_engine.jar")

    if (!coreJar.exists() || !testEngineJar.exists()) {
        return ParseResult(null, emptyList())
    }

    try {
        val classLoader = URLClassLoader(
            arrayOf(coreJar.toURI().toURL(), testEngineJar.toURI().toURL()),
            BourbonScannerTestCaseFileType::class.java.classLoader
        )

        val sourceClass = classLoader.loadClass("org.bourbon.compiler.Source")
        val namedMethod = sourceClass.getMethod("named", String::class.java)
        val namedObj = namedMethod.invoke(null, fileName)
        val ofMethod = namedObj.javaClass.getMethod("of", CharSequence::class.java)
        val sourceObj = ofMethod.invoke(namedObj, documentText)

        val parserClass = classLoader.loadClass("org.bourbon.compiler.testengine.scanner.ScannerTestCaseParser")
        val parserConstructor = parserClass.getConstructor(sourceClass)
        val parserInstance = parserConstructor.newInstance(sourceObj)

        val effectsClass = classLoader.loadClass("org.bourbon.compiler.effects.Effects")
        val advisoryClass = classLoader.loadClass("org.bourbon.compiler.advisory.Advisory")
        val handlerInterface = classLoader.loadClass("org.bourbon.compiler.advisory.Advisory\$Handler")

        val diagnostics = mutableListOf<ParserDiagnosticInfo>()

        // Create dynamic proxy for Advisory.Handler
        val handlerProxy = java.lang.reflect.Proxy.newProxyInstance(
            classLoader,
            arrayOf(handlerInterface)
        ) { _, method, args ->
            if (method.name == "submit" && args != null && args.isNotEmpty()) {
                val advisory = args[0]
                try {
                    val codeObj = advisory.javaClass.getMethod("code").invoke(advisory)
                    val codeId = codeObj.javaClass.getMethod("id").invoke(codeObj) as String
                    val sevObj = advisory.javaClass.getMethod("severity").invoke(advisory)
                    val sevName = sevObj.toString()
                    val msg = advisory.javaClass.getMethod("message").invoke(advisory) as String

                    val annotations = advisory.javaClass.getMethod("annotations").invoke(advisory) as List<*>
                    for (ann in annotations) {
                        if (ann == null) continue
                        val span = ann.javaClass.getMethod("span").invoke(ann)
                        if (span != null) {
                            val line = span.javaClass.getMethod("line").invoke(span) as Int
                            val col = span.javaClass.getMethod("column").invoke(span) as Int
                            val len = span.javaClass.getMethod("length").invoke(span) as Int
                            diagnostics.add(ParserDiagnosticInfo(codeId, sevName, msg, line, col, len))
                        }
                    }
                } catch (_: Throwable) {
                }
            }
            null
        }

        // Run parser within Effects.handle(...).with(Advisory.Handler.class, handlerProxy).call()
        val parseCallable = java.util.concurrent.Callable {
            parserClass.getMethod("parseTestCase").invoke(parserInstance)
        }
        val handleMethod = effectsClass.getMethod("handle", java.util.concurrent.Callable::class.java)
        val runner = handleMethod.invoke(null, parseCallable)
        val withMethod = runner.javaClass.getMethod("with", Class::class.java, Object::class.java)
        val configuredRunner = withMethod.invoke(runner, handlerInterface, handlerProxy)
        val callMethod = configuredRunner.javaClass.getMethod("call")

        val testCase = try {
            callMethod.invoke(configuredRunner)
        } catch (e: java.lang.reflect.InvocationTargetException) {
            null
        } catch (_: Throwable) {
            null
        }

        return ParseResult(testCase, diagnostics)
    } catch (_: Throwable) {
        return ParseResult(null, emptyList())
    }
}

