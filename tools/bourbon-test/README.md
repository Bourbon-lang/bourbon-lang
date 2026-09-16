# Bourbon Scanner Test Case Syntax Highlighter

A TextMate bundle (`.tmbundle`) that provides syntax highlighting for Bourbon token scanner test case files (`*.bourbon.txt`).

It highlights headers, separators, comments, expected tokens, and diagnostic message assertions while keeping the actual source code block under test unhighlighted.

---

## Installation & Loading Guide

### 1. IntelliJ IDEA / PyCharm / WebStorm

IntelliJ IDEA supports native TextMate bundles out-of-the-box.

1. Open **Settings** (or **Preferences** on macOS) via `Cmd + ,` or `Ctrl + Alt + S`.
2. Go to **Editor** -> **TextMate Bundles**.
3. If not already added, click the **+** (Add) button and choose the path to this `bourbon-test` directory.
4. Ensure the checkbox next to **Bourbon Scanner Test Highlighter** is **checked (enabled)**.
5. Check file associations under **Editor** -> **File Types**:
   - If `*.bourbon.txt` is listed under **Auto-detect file type by content** or **Text**, remove it so IntelliJ doesn't force plain text.
   - Under **TextMate**, ensure `*.bourbon.txt` (and `*.bourbon.txt.disabled`) is present in the registered patterns.
6. Click **Apply** and **OK**.
7. Open any `*.bourbon.txt` scanner test case file to see it highlighted.

---

### 2. VS Code & Antigravity IDE

Since this directory contains `package.json`, it is a valid VS Code / Antigravity IDE extension out-of-the-box!

To install it locally:
1. Copy or symlink this entire `bourbon-test` directory to your editor's extensions folder:
   - **VS Code (macOS/Linux)**: `~/.vscode/extensions/BourbonTest.tmbundle`
   - **VS Code (Windows)**: `%USERPROFILE%\.vscode\extensions\BourbonTest.tmbundle`
   - **Antigravity IDE (macOS/Linux)**: `~/.antigravity-ide/extensions/BourbonTest.tmbundle`
   - **Antigravity IDE (Windows)**: `%USERPROFILE%\.antigravity-ide\extensions\BourbonTest.tmbundle`
2. Restart or reload your editor.

---

## Grammar Highlighting Details (IntelliJ-Compatible Scopes)

| Section | Regex Pattern/Logic | Highlighted Scope | IntelliJ Color Mapping |
| :--- | :--- | :--- | :--- |
| **Header Separator** | `^(={3,})\s*$` | `markup.heading.separator` | `HEADING` (Bold) |
| **Header Title** | Line between `===` boundaries | `entity.name.class.title` | `CLASS_NAME` (Cyan/Yellow) |
| **Source Section** | Lines before first `---` | *None (plain/unhighlighted)* | Default Editor Text |
| **Separators** | `^(-{3,})\s*$` | `keyword.operator.separator` | `OPERATION_SIGN` / `KEYWORD` |
| **Comments** | `^\s*(#.*)$` | `comment.line.number-sign` | `LINE_COMMENT` (Gray) |
| **Token Type** | `[A-Z_][A-Z0-9_]*` (before `@`) | `entity.name.class.token` | `CLASS_NAME` (Cyan/Yellow) |
| **Lexeme/Literal** | Value before `@` | `string.lexeme` | `STRING` (Green) |
| **At Sign** | `@` | `keyword.operator.at` | `OPERATION_SIGN` |
| **Column/Range** | Column number, offsets `[start..end]` | `constant.numeric` | `NUMBER` (Blue) |
| **Diagnostic Errors** | `error[CODE]: message` | `invalid` | `BAD_CHARACTER` (Red) |
| **Diagnostic Warnings** | `warning[CODE]: message` | `invalid.deprecated` | `DEPRECATED_ATTRIBUTES` |
| **Diagnostic Info/Notes** | `note/info[CODE]: message` | `markup.bold` | `BOLD` |
| **Diagnostic Code** | `[SYN0001]` | `constant.language.code` | `CONSTANT` (Purple) |
| **Diagnostic Arrow** | `-->` | `keyword.operator.arrow` | `OPERATION_SIGN` |
| **Diagnostic Gutter** | `\|` line column indicator | `keyword.operator.gutter` | `OPERATION_SIGN` |
| **Label caret mark** | `^^^` underline | `markup.underline` | `UNDERLINE` |
