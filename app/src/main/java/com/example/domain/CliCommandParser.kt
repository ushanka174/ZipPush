package com.example.domain

/**
 * Pure Kotlin quote-aware command tokenizer for ZipPush's Git CLI mode.
 * Never invokes any OS shell or subprocess — parses tokens strictly in memory.
 */
object CliCommandParser {

    data class RedirectionCommand(
        val content: String,
        val targetPath: String,
        val append: Boolean,
    )

    /**
     * Splits a command line into arguments supporting single quotes, double quotes,
     * and backslash escapes inside double quotes or unquoted segments.
     * Returns failure on unclosed quotes.
     */
    fun tokenize(rawLine: String): Result<List<String>> {
        val tokens = mutableListOf<String>()
        val current = StringBuilder()
        var inSingle = false
        var inDouble = false
        var escaping = false
        var hasTokenContent = false

        for (ch in rawLine) {
            when {
                escaping -> {
                    current.append(ch)
                    hasTokenContent = true
                    escaping = false
                }
                ch == '\\' && !inSingle -> {
                    escaping = true
                }
                ch == '\'' && !inDouble -> {
                    inSingle = !inSingle
                    hasTokenContent = true
                }
                ch == '"' && !inSingle -> {
                    inDouble = !inDouble
                    hasTokenContent = true
                }
                ch.isWhitespace() && !inSingle && !inDouble -> {
                    if (hasTokenContent) {
                        tokens.add(current.toString())
                        current.setLength(0)
                        hasTokenContent = false
                    }
                }
                else -> {
                    current.append(ch)
                    hasTokenContent = true
                }
            }
        }

        if (escaping) {
            return Result.failure(IllegalArgumentException("Trailing backslash escape."))
        }
        if (inSingle || inDouble) {
            return Result.failure(IllegalArgumentException("Unclosed quote in command."))
        }
        if (hasTokenContent) {
            tokens.add(current.toString())
        }
        return Result.success(tokens)
    }

    /**
     * Parses `echo <text> > <file>` or `echo <text> >> <file>` outside quotes.
     * Returns null if [rawLine] is not an echo redirection command.
     */
    fun parseEchoRedirection(rawLine: String): RedirectionCommand? {
        val trimmed = rawLine.trim()
        if (!trimmed.startsWith("echo ")) return null

        var inSingle = false
        var inDouble = false
        var escaping = false
        var redirIndex = -1
        var isAppend = false

        var i = 5
        while (i < trimmed.length) {
            val ch = trimmed[i]
            when {
                escaping -> escaping = false
                ch == '\\' && !inSingle -> escaping = true
                ch == '\'' && !inDouble -> inSingle = !inSingle
                ch == '"' && !inSingle -> inDouble = !inDouble
                ch == '>' && !inSingle && !inDouble -> {
                    redirIndex = i
                    if (i + 1 < trimmed.length && trimmed[i + 1] == '>') {
                        isAppend = true
                    }
                    break
                }
            }
            i++
        }

        if (redirIndex < 0) return null

        val rawContent = trimmed.substring(5, redirIndex).trim()
        val targetRaw = trimmed.substring(redirIndex + if (isAppend) 2 else 1).trim()
        val targetTokens = tokenize(targetRaw).getOrNull()?.takeIf { it.size == 1 } ?: return null
        val contentTokens = tokenize(rawContent).getOrNull() ?: return null
        val unquotedContent = if (contentTokens.size == 1 && (rawContent.startsWith("\"") || rawContent.startsWith("'"))) {
            contentTokens.first()
        } else {
            contentTokens.joinToString(" ")
        }
        return RedirectionCommand(
            content = unquotedContent,
            targetPath = targetTokens.first(),
            append = isAppend,
        )
    }

    /**
     * Resolves a relative path against [currentFolder], supporting `.`, `..`, and leading `/`.
     * Returns null if traversal goes above repo root or path is invalid.
     */
    fun resolveRepoPath(currentFolder: String, inputPath: String): String? {
        val trimmed = inputPath.trim().replace('\\', '/')
        if (trimmed.isEmpty()) return currentFolder

        val baseSegments = if (trimmed.startsWith("/")) {
            mutableListOf()
        } else if (currentFolder.isEmpty()) {
            mutableListOf()
        } else {
            currentFolder.split('/').filter { it.isNotEmpty() }.toMutableList()
        }

        for (segment in trimmed.split('/')) {
            when {
                segment.isEmpty() || segment == "." -> continue
                segment == ".." -> {
                    if (baseSegments.isEmpty()) {
                        // Clamp at repo root for `cd ..` safety or reject
                        return null
                    }
                    baseSegments.removeAt(baseSegments.lastIndex)
                }
                else -> baseSegments.add(segment)
            }
        }
        return baseSegments.joinToString("/")
    }
}
