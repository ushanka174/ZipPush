package com.example

import com.example.domain.GitBlobHasher
import com.example.domain.RepoTreeState
import com.example.model.BrowserNode
import com.example.model.RemoteTreeEntry
import com.example.model.RepoChangeKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RepoTreeEditorTest {

    private fun sampleState(): RepoTreeState {
        val readmeBytes = "# Hello\n".toByteArray(Charsets.UTF_8)
        val appBytes = "fun main() {}\n".toByteArray(Charsets.UTF_8)
        val utilBytes = "object Util\n".toByteArray(Charsets.UTF_8)
        return RepoTreeState.fromRemoteEntries(
            listOf(
                RemoteTreeEntry(path = "src", sha = "tree_src", mode = "040000", type = "tree"),
                RemoteTreeEntry(path = "README.md", sha = GitBlobHasher.hashBytes(readmeBytes), size = readmeBytes.size.toLong()),
                RemoteTreeEntry(path = "src/App.kt", sha = GitBlobHasher.hashBytes(appBytes), size = appBytes.size.toLong()),
                RemoteTreeEntry(path = "src/util/Util.kt", sha = GitBlobHasher.hashBytes(utilBytes), size = utilBytes.size.toLong()),
            )
        )
    }

    @Test
    fun listFolder_groupsImmediateFoldersAndFiles() {
        val nodes = sampleState().listFolder("")
        assertEquals(2, nodes.size)
        val folder = nodes[0] as BrowserNode.Folder
        assertEquals("src", folder.name)
        assertEquals(2, folder.fileCount)
        val file = nodes[1] as BrowserNode.FileNode
        assertEquals("README.md", file.name)
    }

    @Test
    fun createFileAndFolder_andRejectInvalidOrDuplicatePaths() {
        val initial = sampleState()
        val (withFolder, folderPath) = initial.createFolder("docs").getOrThrow()
        assertEquals("docs", folderPath)
        assertTrue(withFolder.hasFolder("docs"))

        val (withFile, filePath) = withFolder.createFile("docs/guide.md", "hi".toByteArray()).getOrThrow()
        assertEquals("docs/guide.md", filePath)
        assertFalse(filePath in withFile.emptyFolders)

        val changes = withFile.computeChanges()
        assertEquals(1, changes.size)
        assertEquals(RepoChangeKind.ADDED, changes.first().kind)
        assertEquals("docs/guide.md", changes.first().path)

        assertTrue(withFile.createFile("../evil.txt").isFailure)
        assertTrue(withFile.createFile(".git/config").isFailure)
        assertTrue(withFile.createFile("README.md").isFailure)
        assertTrue(withFile.createFile("README.md/nested.txt").isFailure)
    }

    @Test
    fun renameFile_preservesOriginShaWithNoUpload() {
        val (renamed, newPath) = sampleState().renameFile("README.md", "docs/README.md").getOrThrow()
        assertEquals("docs/README.md", newPath)

        val changes = renamed.computeChanges()
        assertEquals(1, changes.size)
        val item = changes.first()
        assertEquals(RepoChangeKind.RENAMED, item.kind)
        assertEquals("README.md", item.previousPath)
        assertEquals("docs/README.md", item.path)
        assertNull(item.uploadBytes)
        assertEquals(
            GitBlobHasher.hashUtf8("# Hello\n"),
            item.reuseSha,
        )
    }

    @Test
    fun renameFolder_movesAllNestedFilesAndBlocksMovingIntoSelf() {
        val initial = sampleState()
        assertTrue(initial.renameFolder("src", "src/nested").isFailure)

        val (moved, newFolder) = initial.renameFolder("src", "app").getOrThrow()
        assertEquals("app", newFolder)
        assertTrue("app/App.kt" in moved.files)
        assertTrue("app/util/Util.kt" in moved.files)
        assertFalse("src/App.kt" in moved.files)

        val changes = moved.computeChanges()
        assertEquals(2, changes.size)
        assertTrue(changes.all { it.kind == RepoChangeKind.RENAMED && it.uploadBytes == null })
    }

    @Test
    fun saveFileContent_detectsRevertToOriginalShaAsNoOp() {
        val initial = sampleState()
        val edited = initial.saveFileContent("README.md", "# Changed\n".toByteArray()).getOrThrow()
        assertEquals(1, edited.computeChanges().size)
        assertEquals(RepoChangeKind.MODIFIED, edited.computeChanges().first().kind)

        val reverted = edited.saveFileContent("README.md", "# Hello\n".toByteArray()).getOrThrow()
        assertTrue(reverted.computeChanges().isEmpty())
    }

    @Test
    fun deleteFolderAndRevertChange() {
        val initial = sampleState()
        val deleted = initial.deleteFolder("src")
        val changes = deleted.computeChanges()
        assertEquals(2, changes.size)
        assertTrue(changes.all { it.kind == RepoChangeKind.DELETED })

        val restoredOne = deleted.revertChange(changes.first { it.path == "src/App.kt" })
        assertEquals(1, restoredOne.computeChanges().size)
        assertEquals("src/util/Util.kt", restoredOne.computeChanges().first().path)
    }

    @Test
    fun isLikelyBinary_detectsNullBytes() {
        assertFalse(RepoTreeState.isLikelyBinary("hello world\n".toByteArray()))
        assertTrue(RepoTreeState.isLikelyBinary(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x00, 0x0D)))
    }
}
