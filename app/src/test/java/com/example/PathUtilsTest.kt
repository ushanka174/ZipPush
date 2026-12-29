package com.example

import com.example.domain.PathUtils
import com.example.model.LocalFileEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PathUtilsTest {

    @Test
    fun normalizeRelativePath_cleansSlashesAndDots() {
        assertEquals("src/main.kt", PathUtils.normalizeRelativePath("./src\\main.kt"))
        assertEquals("index.html", PathUtils.normalizeRelativePath("index.html"))
        assertEquals("a/b/c.txt", PathUtils.normalizeRelativePath("a//b/./c.txt"))
    }

    @Test
    fun normalizeRelativePath_rejectsTraversalAbsoluteAndDirectories() {
        assertNull(PathUtils.normalizeRelativePath("../secret.txt"))
        assertNull(PathUtils.normalizeRelativePath("src/../../evil.sh"))
        assertNull(PathUtils.normalizeRelativePath("/etc/passwd"))
        assertNull(PathUtils.normalizeRelativePath("C:\\Windows\\System32\\a"))
        assertNull(PathUtils.normalizeRelativePath("folder/"))
        assertNull(PathUtils.normalizeRelativePath("bad\u0000name.txt"))
        assertNull(PathUtils.normalizeRelativePath(""))
    }

    @Test
    fun shouldIgnorePath_filtersStandardMetadataAndDependencies() {
        assertTrue(PathUtils.shouldIgnorePath(".git/HEAD"))
        assertTrue(PathUtils.shouldIgnorePath("project/.git/config"))
        assertTrue(PathUtils.shouldIgnorePath("node_modules/pkg/index.js"))
        assertTrue(PathUtils.shouldIgnorePath("app/node_modules/react/index.js"))
        assertTrue(PathUtils.shouldIgnorePath(".DS_Store"))
        assertTrue(PathUtils.shouldIgnorePath("project/assets/.DS_Store"))
        assertTrue(PathUtils.shouldIgnorePath("__MACOSX/project/._index.html"))

        assertFalse(PathUtils.shouldIgnorePath("index.html"))
        assertFalse(PathUtils.shouldIgnorePath(".github/workflows/ci.yml"))
        assertFalse(PathUtils.shouldIgnorePath(".gitignore"))
        assertFalse(PathUtils.shouldIgnorePath("src/node_modules_note.md"))
    }

    @Test
    fun detectSingleRootFolder_detectsWrappingDirectory() {
        val paths = listOf(
            "project-main/index.html",
            "project-main/src/app.js",
            "project-main/assets/logo.png",
        )
        assertEquals("project-main", PathUtils.detectSingleRootFolder(paths))
    }

    @Test
    fun detectSingleRootFolder_returnsNullForRootFilesOrMultipleRoots() {
        assertNull(PathUtils.detectSingleRootFolder(emptyList()))
        assertNull(PathUtils.detectSingleRootFolder(listOf("README.md", "src/app.kt")))
        assertNull(PathUtils.detectSingleRootFolder(listOf("a/file1.txt", "b/file2.txt")))
        assertNull(PathUtils.detectSingleRootFolder(listOf("only-root-file.txt")))
    }

    @Test
    fun resolveLocalFiles_stripsRootOnlyWhenEnabled() {
        val raw = listOf(
            LocalFileEntry(rawPath = "zip-root/src/App.kt", sizeBytes = 10, gitBlobSha = "aaa"),
            LocalFileEntry(rawPath = "zip-root/README.md", sizeBytes = 20, gitBlobSha = "bbb"),
        )

        val stripped = PathUtils.resolveLocalFiles(raw, detectedRootFolder = "zip-root", stripRoot = true)
        assertEquals(listOf("README.md", "src/App.kt"), stripped.map { it.path })

        val kept = PathUtils.resolveLocalFiles(raw, detectedRootFolder = "zip-root", stripRoot = false)
        assertEquals(listOf("zip-root/README.md", "zip-root/src/App.kt"), kept.map { it.path })
    }

    @Test
    fun branchValidationAndSafeUrls() {
        assertTrue(PathUtils.isValidBranchName("main"))
        assertTrue(PathUtils.isValidBranchName("feat/zip-push-1"))
        assertFalse(PathUtils.isValidBranchName("bad branch"))
        assertFalse(PathUtils.isValidBranchName("a..b"))
        assertFalse(PathUtils.isValidBranchName("/leading"))
        assertFalse(PathUtils.isValidBranchName("trailing.lock"))

        assertTrue(PathUtils.isSafeGitHubHttpsUrl("https://github.com/octocat/hello-world/commit/abc123"))
        assertFalse(PathUtils.isSafeGitHubHttpsUrl("http://github.com/octocat/hello-world/commit/abc123"))
        assertFalse(PathUtils.isSafeGitHubHttpsUrl("javascript:alert(1)"))
        assertFalse(PathUtils.isSafeGitHubHttpsUrl("https://evil.example/commit/abc123"))
    }
}
