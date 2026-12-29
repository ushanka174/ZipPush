package com.example.domain

import com.example.model.LocalFileEntry
import com.example.model.ResolvedLocalFile
import java.util.Locale

object PathUtils {

    private val IGNORED_DIR_SEGMENTS = setOf(".git", "node_modules", "__MACOSX")
    private val IGNORED_FILE_NAMES = setOf(".DS_Store")

    /**
     * Normalizes a relative archive or SAF path into a clean POSIX Git path.
     * Returns null for empty paths, directory entries, absolute paths, or path traversal attempts.
     */
    fun normalizeRelativePath(raw: String): String? {
        if (raw.isBlank()) return null
        if (raw.indexOf('\u0000') >= 0) return null

        val slashesNormalized = raw.replace('\\', '/')
        if (slashesNormalized.startsWith("/") || slashesNormalized.endsWith("/")) return null
        // Reject Windows drive letter prefixes like C:/foo
        if (slashesNormalized.length >= 2 && slashesNormalized[1] == ':' && slashesNormalized[0].isLetter()) {
            return null
        }

        val segments = slashesNormalized.split('/')
        val clean = mutableListOf<String>()
        for (segment in segments) {
            when {
                segment.isEmpty() || segment == "." -> continue
                segment == ".." -> return null
                else -> clean.add(segment)
            }
        }
        return if (clean.isEmpty()) null else clean.joinToString("/")
    }

    /**
     * Returns true if the normalized path matches ZipPush auto-ignore rules:
     * `.git/`, `node_modules/`, `.DS_Store`, or `__MACOSX/`.
     */
    fun shouldIgnorePath(normalizedPath: String): Boolean {
        val segments = normalizedPath.split('/')
        if (segments.isEmpty()) return true
        // Any parent or current segment matching ignored directories
        for (segment in segments) {
            if (segment in IGNORED_DIR_SEGMENTS) return true
        }
        val fileName = segments.last()
        return fileName in IGNORED_FILE_NAMES
    }

    /**
     * Detects whether every non-ignored file sits inside the exact same single top-level folder
     * (e.g., `project-main/index.html` and `project-main/src/app.js` -> `"project-main"`).
     * Returns null if there are files at the root level, multiple top-level folders, or no files.
     */
    fun detectSingleRootFolder(normalizedPaths: Collection<String>): String? {
        if (normalizedPaths.isEmpty()) return null
        var candidate: String? = null
        for (path in normalizedPaths) {
            val slashIdx = path.indexOf('/')
            if (slashIdx <= 0) {
                // File exists directly at root level -> no wrapping root folder
                return null
            }
            val top = path.substring(0, slashIdx)
            if (candidate == null) {
                candidate = top
            } else if (candidate != top) {
                return null
            }
        }
        return candidate
    }

    /**
     * Strips the given root folder prefix if present and safe.
     */
    fun stripRootFolder(normalizedPath: String, rootFolder: String?): String {
        if (rootFolder.isNullOrEmpty()) return normalizedPath
        val prefix = "$rootFolder/"
        return if (normalizedPath.startsWith(prefix) && normalizedPath.length > prefix.length) {
            normalizedPath.removePrefix(prefix)
        } else {
            normalizedPath
        }
    }

    /**
     * Resolves staged entries by optionally stripping the detected single wrapping root folder.
     * Deduplicates by resolved path (last entry wins if duplicate exists).
     */
    fun resolveLocalFiles(
        rawFiles: List<LocalFileEntry>,
        detectedRootFolder: String?,
        stripRoot: Boolean,
    ): List<ResolvedLocalFile> {
        val activeRoot = if (stripRoot) detectedRootFolder else null
        val byPath = linkedMapOf<String, ResolvedLocalFile>()
        for (entry in rawFiles) {
            val resolvedPath = stripRootFolder(entry.rawPath, activeRoot)
            byPath[resolvedPath] = ResolvedLocalFile(
                path = resolvedPath,
                sizeBytes = entry.sizeBytes,
                gitBlobSha = entry.gitBlobSha,
                stagedFilePath = entry.stagedFilePath,
                gitMode = entry.gitMode,
            )
        }
        return byPath.values.sortedBy { it.path }
    }

    /**
     * Basic Git ref branch name validation per git-check-ref-format rules.
     */
    fun isValidBranchName(name: String): Boolean {
        if (name.isBlank()) return false
        if (name.startsWith("/") || name.endsWith("/") || name.endsWith(".") || name.endsWith(".lock")) {
            return false
        }
        if (name.startsWith(".")) return false
        if (name.contains("..") || name.contains("//") || name.contains("@{")) return false
        if (name.any { it.isWhitespace() || it.code < 32 || it.code == 127 || it in "~^:?*[\\" }) {
            return false
        }
        return name != "@"
    }

    /**
     * URL-encodes each segment of a branch ref path while preserving '/' for branch names like `feat/ui`.
     */
    fun encodeBranchRefPath(branch: String): String {
        return branch.split('/').joinToString("/") { segment ->
            java.net.URLEncoder.encode(segment, "UTF-8").replace("+", "%20")
        }
    }

    /**
     * Ensures external commit URLs only open safe HTTPS GitHub links.
     */
    fun isSafeGitHubHttpsUrl(url: String): Boolean {
        val lower = url.lowercase(Locale.US)
        return lower.startsWith("https://github.com/") && !lower.contains('\n') && !lower.contains('\r')
    }

    /**
     * Formats byte size cleanly for utility display (e.g. `420 B`, `14.2 KB`, `2.4 MB`).
     */
    fun formatBytes(bytes: Long): String {
        return when {
            bytes < 1024L -> "$bytes B"
            bytes < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
            bytes < 1024L * 1024L * 1024L -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
            else -> String.format(Locale.US, "%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0))
        }
    }
}
