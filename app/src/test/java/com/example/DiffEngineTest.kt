package com.example

import com.example.domain.DiffEngine
import com.example.model.PushMode
import com.example.model.RemoteTreeEntry
import com.example.model.ResolvedLocalFile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DiffEngineTest {

    private val local = listOf(
        ResolvedLocalFile(path = "new.txt", sizeBytes = 5, gitBlobSha = "sha_new"),
        ResolvedLocalFile(path = "changed.txt", sizeBytes = 10, gitBlobSha = "sha_changed_v2"),
        ResolvedLocalFile(path = "same.txt", sizeBytes = 8, gitBlobSha = "sha_same"),
    )

    private val remote = listOf(
        RemoteTreeEntry(path = "src", sha = "sha_tree", mode = "040000", type = "tree"),
        RemoteTreeEntry(path = "changed.txt", sha = "sha_changed_v1", type = "blob", size = 9),
        RemoteTreeEntry(path = "same.txt", sha = "SHA_SAME", type = "blob", size = 8),
        RemoteTreeEntry(path = "obsolete.txt", sha = "sha_old", type = "blob", size = 4),
    )

    @Test
    fun overlayMode_detectsAddedModifiedUnchanged_withoutDeletions() {
        val diff = DiffEngine.computeDiff(local, remote, mode = PushMode.OVERLAY)

        assertEquals(listOf("new.txt"), diff.added.map { it.path })
        assertEquals(listOf("changed.txt"), diff.modified.map { it.path })
        assertEquals(listOf("same.txt"), diff.unchanged.map { it.path })
        assertTrue(diff.deleted.isEmpty())
    }

    @Test
    fun mirrorMode_marksMissingRemoteBlobsDeleted_ignoringTrees() {
        val diff = DiffEngine.computeDiff(local, remote, mode = PushMode.MIRROR)

        assertEquals(listOf("new.txt"), diff.added.map { it.path })
        assertEquals(listOf("changed.txt"), diff.modified.map { it.path })
        assertEquals(listOf("same.txt"), diff.unchanged.map { it.path })
        assertEquals(listOf("obsolete.txt"), diff.deleted.map { it.path })
    }

    @Test
    fun mirrorMode_disablesDeletionsWhenRemoteTreeIsTruncated() {
        val diff = DiffEngine.computeDiff(
            localFiles = local,
            remoteTree = remote,
            mode = PushMode.MIRROR,
            isTruncated = true,
        )
        assertTrue(diff.deleted.isEmpty())
        assertTrue(diff.isTruncated)
    }

    @Test
    fun emptyRepo_addsAllLocalFiles() {
        val diff = DiffEngine.computeDiff(
            localFiles = local,
            remoteTree = emptyList(),
            mode = PushMode.MIRROR,
            isEmptyRepo = true,
        )
        assertEquals(listOf("changed.txt", "new.txt", "same.txt"), diff.added.map { it.path })
        assertTrue(diff.modified.isEmpty())
        assertTrue(diff.unchanged.isEmpty())
        assertTrue(diff.deleted.isEmpty())
    }
}
