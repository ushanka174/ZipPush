package com.example.model

enum class RepoChangeKind {
    ADDED,
    MODIFIED,
    RENAMED,
    DELETED,
}

data class VirtualFile(
    val originPath: String?,
    val originSha: String?,
    val mode: String = "100644",
    val editedBytes: ByteArray? = null,
    val sizeBytes: Long? = null,
) {
    val isNew: Boolean get() = originPath == null
    val isContentEdited: Boolean get() = editedBytes != null

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is VirtualFile) return false
        return originPath == other.originPath &&
            originSha == other.originSha &&
            mode == other.mode &&
            editedBytes.contentEquals(other.editedBytes) &&
            sizeBytes == other.sizeBytes
    }

    override fun hashCode(): Int {
        var result = originPath?.hashCode() ?: 0
        result = 31 * result + (originSha?.hashCode() ?: 0)
        result = 31 * result + mode.hashCode()
        result = 31 * result + (editedBytes?.contentHashCode() ?: 0)
        result = 31 * result + (sizeBytes?.hashCode() ?: 0)
        return result
    }
}

sealed interface BrowserNode {
    val name: String
    val fullPath: String
    val isModified: Boolean

    data class Folder(
        override val name: String,
        override val fullPath: String,
        val fileCount: Int,
        override val isModified: Boolean,
        val isEmpty: Boolean,
    ) : BrowserNode

    data class FileNode(
        override val name: String,
        override val fullPath: String,
        val sizeBytes: Long?,
        val isNew: Boolean,
        val isRenamed: Boolean,
        override val isModified: Boolean,
    ) : BrowserNode
}

data class RepoChangeItem(
    val kind: RepoChangeKind,
    val path: String,
    val previousPath: String? = null,
    val mode: String = "100644",
    val reuseSha: String? = null,
    val uploadBytes: ByteArray? = null,
    val sizeBytes: Long? = null,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is RepoChangeItem) return false
        return kind == other.kind &&
            path == other.path &&
            previousPath == other.previousPath &&
            mode == other.mode &&
            reuseSha == other.reuseSha &&
            uploadBytes.contentEquals(other.uploadBytes) &&
            sizeBytes == other.sizeBytes
    }

    override fun hashCode(): Int {
        var result = kind.hashCode()
        result = 31 * result + path.hashCode()
        result = 31 * result + (previousPath?.hashCode() ?: 0)
        result = 31 * result + mode.hashCode()
        result = 31 * result + (reuseSha?.hashCode() ?: 0)
        result = 31 * result + (uploadBytes?.contentHashCode() ?: 0)
        result = 31 * result + (sizeBytes?.hashCode() ?: 0)
        return result
    }
}

sealed interface FileEditorLoadState {
    data object Idle : FileEditorLoadState
    data object Loading : FileEditorLoadState
    data class TextReady(
        val path: String,
        val originalText: String,
        val draftText: String,
        val byteCount: Long,
    ) : FileEditorLoadState {
        val isDirty: Boolean get() = draftText != originalText
    }
    data class BinaryOrTooLarge(
        val path: String,
        val reason: String,
        val sizeBytes: Long?,
    ) : FileEditorLoadState
    data class Error(val path: String, val message: String) : FileEditorLoadState
}
