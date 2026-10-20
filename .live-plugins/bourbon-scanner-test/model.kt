import com.intellij.icons.AllIcons
import com.intellij.openapi.fileTypes.LanguageFileType
import com.intellij.openapi.fileTypes.PlainTextLanguage
import com.intellij.openapi.util.Key
import com.intellij.openapi.vfs.VirtualFile
import javax.swing.Icon

// --- Data Structures for Scanner Output ---
data class ScannedToken(
    val type: String,
    val lexeme: String,
    val literal: String?,
    val column: Int,
    val length: Int,
    val isDefault: Boolean
)

data class ExpectedTokenContext(
    val currentSourceLineNum: Int,
    val sourceText: String,
    val allTokens: List<ScannedToken>,
    val tokenIndex: Int,
    val expectedToken: ScannedToken?,
    val lineText: String,
    val lineIdx: Int
)

// --- Keys for Markup & Sticky View Management ---
val SYNTAX_HIGHLIGHTER_KEY = Key.create<Boolean>("BOURBON_SYNTAX_HIGHLIGHTER")
val SEMANTIC_SPAN_HIGHLIGHTER_KEY = Key.create<Boolean>("BOURBON_SEMANTIC_SPAN_HIGHLIGHTER")
val STICKY_PANEL_KEY = Key.create<StickySourceHeaderPanel>("BOURBON_STICKY_SOURCE_PANEL")
val PARSED_TEST_CASE_KEY = Key.create<ParsedTestCase>("BOURBON_PARSED_TEST_CASE")
val FAILURE_HIGHLIGHTER_KEY = Key.create<Boolean>("BOURBON_FAILURE_HIGHLIGHTER")
val PARSER_DIAGNOSTIC_HIGHLIGHTER_KEY = Key.create<Boolean>("BOURBON_PARSER_DIAGNOSTIC_HIGHLIGHTER")


// --- Test Failure & Run State Tracking ---
data class TestFailureInfo(
    val filePath: String,
    val lineNum: Int,
    val message: String
)

enum class TestRunState {
    NOT_RUN,
    RUNNING,
    PASSED,
    FAILED
}

val ACTIVE_TEST_FAILURES = java.util.concurrent.ConcurrentHashMap<String, MutableList<TestFailureInfo>>()
val FILE_TEST_STATE = java.util.concurrent.ConcurrentHashMap<String, TestRunState>()

fun getTestStateForFile(filePath: String): TestRunState {
    return FILE_TEST_STATE.entries
        .firstOrNull { it.key == filePath || filePath.endsWith(it.key) || it.key.endsWith(filePath) }
        ?.value ?: TestRunState.NOT_RUN
}

fun setTestStateForFile(filePath: String, state: TestRunState) {
    FILE_TEST_STATE[filePath] = state
}

fun clearTestFailuresForFile(filePath: String) {
    ACTIVE_TEST_FAILURES.keys.filter { it == filePath || filePath.endsWith(it) || it.endsWith(filePath) }.forEach {
        ACTIVE_TEST_FAILURES.remove(it)
    }
    FILE_TEST_STATE.keys.filter { it == filePath || filePath.endsWith(it) || it.endsWith(filePath) }.forEach {
        FILE_TEST_STATE.remove(it)
    }
}

fun recordTestFailure(filePath: String, lineNum: Int, message: String) {
    val list = ACTIVE_TEST_FAILURES.computeIfAbsent(filePath) { mutableListOf() }
    if (list.none { it.lineNum == lineNum }) {
        list.add(TestFailureInfo(filePath, lineNum, message))
    }
    setTestStateForFile(filePath, TestRunState.FAILED)
}

// --- Token Types & Diagnostic Codes Catalog ---
val TOKEN_TYPES: List<String> by lazy {
    try {
        val tokenTypeClass = Class.forName("org.bourbon.compiler.TokenType")
        val valuesMethod = tokenTypeClass.getMethod("values")
        val enums = valuesMethod.invoke(null) as Array<*>
        enums.map { (it as Enum<*>).name }
    } catch (_: Throwable) {
        listOf(
            "LEFT_BRACE", "RIGHT_BRACE",
            "LEFT_PAREN", "RIGHT_PAREN",
            "LEFT_BRACKET", "RIGHT_BRACKET",
            "COMMA", "COLON", "SEMICOLON", "BACKTICK", "CARET",
            "DOT", "DOT_DOT", "TRIPLE_DOT",
            "QUESTION", "QUESTION_DOT",
            "EQUAL", "EQUAL_EQUAL",
            "TRIPLE_EQUAL", "FAT_ARROW",
            "PLUS", "PLUS_PLUS", "PLUS_EQUAL",
            "MINUS", "MINUS_MINUS", "MINUS_EQUAL", "THIN_ARROW",
            "STAR", "STAR_STAR", "STAR_DOT", "STAR_EQUAL",
            "BANG", "BANG_EQUAL", "BANG_EQUAL_EQUAL",
            "TILDE", "TILDE_EQUAL",
            "PIPE", "PIPE_PIPE", "PIPE_EQUAL", "PIPE_PIPE_EQUAL",
            "LESS", "LESS_EQUAL", "LESS_EQUAL_GREATER",
            "GREATER", "GREATER_EQUAL",
            "SLASH", "SLASH_EQUAL",
            "PERCENT", "PERCENT_EQUAL",
            "AMPERSAND", "AMPERSAND_AMPERSAND", "AMPERSAND_EQUAL", "AMPERSAND_AMPERSAND_EQUAL",
            "IDENTIFIER", "CHARACTER", "STRING", "NUMBER", "TRUE", "FALSE", "NULL",
            "EOF", "ERROR"
        )
    }
}

val DIAGNOSTIC_CODES: List<Pair<String, String>> by lazy {
    try {
        val diagCodeClass = Class.forName("org.bourbon.compiler.diagnostic.code.DiagnosticCode")
        val compilerErrorCodesMethod = diagCodeClass.getMethod("compilerErrorCodes")
        val stream = compilerErrorCodesMethod.invoke(null) as java.util.stream.Stream<*>
        stream.map { code ->
            val id = code.javaClass.getMethod("id").invoke(code) as String
            val title = code.javaClass.getMethod("title").invoke(code) as String
            id to title
        }.toList()
    } catch (_: Throwable) {
        listOf(
            "SYN0001" to "Unexpected character",
            "SYN0002" to "Unbalanced multiline comment",
            "SYN0003" to "Failed to parse literal value"
        )
    }
}


// Default operator lexemes for calculating length when not explicitly written
val DEFAULT_LEXEMES = mapOf(
    "LEFT_BRACE" to "{", "RIGHT_BRACE" to "}",
    "LEFT_PAREN" to "(", "RIGHT_PAREN" to ")",
    "LEFT_BRACKET" to "[", "RIGHT_BRACKET" to "]",
    "COMMA" to ",", "COLON" to ":", "SEMICOLON" to ";", "BACKTICK" to "`", "CARET" to "^",
    "DOT" to ".", "DOT_DOT" to "..", "TRIPLE_DOT" to "...",
    "QUESTION" to "?", "QUESTION_DOT" to "?.",
    "EQUAL" to "=", "EQUAL_EQUAL" to "==", "TRIPLE_EQUAL" to "===", "FAT_ARROW" to "=>",
    "PLUS" to "+", "PLUS_PLUS" to "++", "PLUS_EQUAL" to "+=",
    "MINUS" to "-", "MINUS_MINUS" to "--", "MINUS_EQUAL" to "-=", "THIN_ARROW" to "->",
    "STAR" to "*", "STAR_STAR" to "**", "STAR_DOT" to "*.", "STAR_EQUAL" to "*=",
    "BANG" to "!", "BANG_EQUAL" to "!=", "BANG_EQUAL_EQUAL" to "!==",
    "TILDE" to "~", "TILDE_EQUAL" to "~=",
    "PIPE" to "|", "PIPE_PIPE" to "||", "PIPE_EQUAL" to "|=", "PIPE_PIPE_EQUAL" to "||=",
    "LESS" to "<", "LESS_EQUAL" to "<=", "LESS_EQUAL_GREATER" to "<=>",
    "GREATER" to ">", "GREATER_EQUAL" to ">=",
    "SLASH" to "/", "SLASH_EQUAL" to "/=",
    "PERCENT" to "%", "PERCENT_EQUAL" to "%=",
    "AMPERSAND" to "&", "AMPERSAND_AMPERSAND" to "&&", "AMPERSAND_EQUAL" to "&=", "AMPERSAND_AMPERSAND_EQUAL" to "&&="
)

// --- Custom Language & FileType ---
class BourbonScannerTestCaseFileType : LanguageFileType(PlainTextLanguage.INSTANCE) {
    override fun getName(): String = "Bourbon Scanner Test"
    override fun getDescription(): String = "Bourbon compiler scanner test specification"
    override fun getDefaultExtension(): String = "bourbon.txt"
    override fun getIcon(): Icon = AllIcons.FileTypes.Text

    companion object {
        val INSTANCE = BourbonScannerTestCaseFileType()
    }
}

fun isBourbonTestFile(file: VirtualFile?): Boolean {
    if (file == null) return false
    val name = file.name
    return name.endsWith(".bourbon.txt") || name.endsWith(".bourbon.txt.disabled")
}

// Data structures for model parsing
data class SourceLineInfo(val docLineIdx: Int, val startOffset: Int, val length: Int)

data class TokenAssertion(
    val assertionDocLineIdx: Int,
    val sourceLineNum: Int,
    val column: Int,
    val spanLength: Int
)

data class DiagnosticAssertion(
    val assertionDocLineIdx: Int,
    val sourceLineNum: Int,
    val column: Int,
    val length: Int
)

data class ParsedTestCase(
    var title: String? = null,
    var headerEndLine: Int = -1,
    val sourceLines: MutableMap<Int, SourceLineInfo> = mutableMapOf(), // 1-based source line -> doc line
    val tokenAssertions: MutableList<TokenAssertion> = mutableListOf(),
    val diagnosticAssertions: MutableList<DiagnosticAssertion> = mutableListOf()
)

fun formatTokenAssertion(token: ScannedToken): String {
    return if (token.isDefault) {
        "${token.type} @ ${token.column}"
    } else if (token.literal != null) {
        "${token.type} ${token.lexeme} ${token.literal} @ ${token.column}"
    } else {
        "${token.type} ${token.lexeme} @ ${token.column}"
    }
}
