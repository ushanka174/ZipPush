package com.example.model

enum class CliLineKind {
    COMMAND,
    OUTPUT,
    SUCCESS,
    WARNING,
    ERROR,
    MUTED,
}

data class CliOutputLine(
    val id: Long,
    val text: String,
    val kind: CliLineKind,
)

data class GitCommitLogEntry(
    val sha: String,
    val message: String,
    val author: String,
    val date: String,
)
