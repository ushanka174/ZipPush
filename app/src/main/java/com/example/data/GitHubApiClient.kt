package com.example.data

import com.example.domain.PathUtils
import com.example.model.GitHubBranch
import com.example.model.GitHubError
import com.example.model.GitHubRepo
import com.example.model.GitHubUser
import com.example.model.RemoteBranchSnapshot
import com.example.model.RemoteTreeEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okio.BufferedSink
import android.util.Base64
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.util.concurrent.TimeUnit

data class TreeUpdateEntry(
    val path: String,
    val mode: String = "100644",
    val sha: String?, // null deletes the file in GitHub Git Data API
)

class GitHubApiClient(
    private val client: OkHttpClient = defaultOkHttpClient(),
) {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = false
    }

    suspend fun getAuthenticatedUser(token: String): GitHubUser = withContext(Dispatchers.IO) {
        val request = baseRequest(token, "$API_BASE/user").get().build()
        val body = executeForBody(request)
        val dto = json.decodeFromString<GitHubUserDto>(body)
        GitHubUser(login = dto.login, name = dto.name, avatarUrl = dto.avatarUrl)
    }

    suspend fun listRepositories(token: String): List<GitHubRepo> = withContext(Dispatchers.IO) {
        val repos = mutableListOf<GitHubRepo>()
        var nextUrl: String? = "$API_BASE/user/repos?per_page=100&sort=updated&affiliation=owner,collaborator,organization_member"
        var pageCount = 0
        while (nextUrl != null && pageCount < 5) {
            val request = baseRequest(token, nextUrl).get().build()
            client.newCall(request).execute().use { response ->
                val rawBody = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    throw mapHttpError(response, rawBody, branchContext = null)
                }
                val pageDtos = json.decodeFromString<List<GitHubRepoDto>>(rawBody)
                repos.addAll(
                    pageDtos.map { dto ->
                        GitHubRepo(
                            id = dto.id,
                            name = dto.name,
                            fullName = dto.fullName,
                            ownerLogin = dto.owner.login,
                            defaultBranch = dto.defaultBranch,
                            isPrivate = dto.private,
                            updatedAt = dto.updatedAt,
                            pushedAt = dto.pushedAt,
                            permissionsPush = dto.permissions?.push ?: true,
                        )
                    }
                )
                nextUrl = parseNextLink(response.header("Link"))
                pageCount++
            }
        }
        repos
    }

    suspend fun listBranches(token: String, owner: String, repo: String): List<GitHubBranch> =
        withContext(Dispatchers.IO) {
            val url = "$API_BASE/repos/${encodeSegment(owner)}/${encodeSegment(repo)}/branches?per_page=100"
            val request = baseRequest(token, url).get().build()
            val body = executeForBody(request)
            val dtos = json.decodeFromString<List<GitHubBranchDto>>(body)
            dtos.map { GitHubBranch(name = it.name, commitSha = it.commit.sha, isProtected = it.protected) }
        }

    suspend fun listCommits(
        token: String,
        owner: String,
        repo: String,
        branch: String,
        perPage: Int = 10,
    ): List<com.example.model.GitCommitLogEntry> = withContext(Dispatchers.IO) {
        val clamped = perPage.coerceIn(1, 50)
        val branchEnc = encodeSegment(branch)
        val url = "$API_BASE/repos/${encodeSegment(owner)}/${encodeSegment(repo)}/commits?sha=$branchEnc&per_page=$clamped"
        val body = try {
            executeForBody(baseRequest(token, url).get().build())
        } catch (_: GitHubError.EmptyRepo) {
            return@withContext emptyList()
        }
        val dtos = json.decodeFromString<List<GitHubCommitListItemDto>>(body)
        dtos.map { dto ->
            com.example.model.GitCommitLogEntry(
                sha = dto.sha,
                message = dto.commit.message.lineSequence().firstOrNull().orEmpty(),
                author = dto.commit.author?.name.orEmpty(),
                date = dto.commit.author?.date?.take(10).orEmpty(),
            )
        }
    }

    suspend fun createBranch(
        token: String,
        owner: String,
        repo: String,
        newBranchName: String,
        sourceCommitSha: String,
    ): GitHubBranch = withContext(Dispatchers.IO) {
        if (!PathUtils.isValidBranchName(newBranchName)) {
            throw GitHubError.Validation("Invalid branch name.")
        }
        val url = "$API_BASE/repos/${encodeSegment(owner)}/${encodeSegment(repo)}/git/refs"
        val payload = buildJsonObject {
            put("ref", "refs/heads/$newBranchName")
            put("sha", sourceCommitSha)
        }.toString()
        val request = baseRequest(token, url).post(payload.toRequestBody(JSON_MEDIA_TYPE)).build()
        val body = executeForBody(request)
        val dto = json.decodeFromString<GitHubRefDto>(body)
        GitHubBranch(name = newBranchName, commitSha = dto.refObject.sha, isProtected = false)
    }

    suspend fun fetchBranchSnapshot(
        token: String,
        owner: String,
        repo: String,
        branch: String,
    ): RemoteBranchSnapshot = withContext(Dispatchers.IO) {
        val ownerEnc = encodeSegment(owner)
        val repoEnc = encodeSegment(repo)
        val branchPath = PathUtils.encodeBranchRefPath(branch)

        val refUrl = "$API_BASE/repos/$ownerEnc/$repoEnc/git/ref/heads/$branchPath"
        val headCommitSha = try {
            val body = executeForBody(baseRequest(token, refUrl).get().build())
            json.decodeFromString<GitHubRefDto>(body).refObject.sha
        } catch (e: GitHubError.EmptyRepo) {
            return@withContext RemoteBranchSnapshot(
                branchName = branch,
                commitSha = null,
                baseTreeSha = null,
                entries = emptyList(),
                isEmptyRepo = true,
                isTruncated = false,
            )
        } catch (e: GitHubError.NotFound) {
            // Check if the repository itself has no commits yet
            val branches = try {
                listBranches(token, owner, repo)
            } catch (_: Exception) {
                emptyList()
            }
            if (branches.isEmpty()) {
                return@withContext RemoteBranchSnapshot(
                    branchName = branch,
                    commitSha = null,
                    baseTreeSha = null,
                    entries = emptyList(),
                    isEmptyRepo = true,
                    isTruncated = false,
                )
            }
            throw e
        }

        val commitUrl = "$API_BASE/repos/$ownerEnc/$repoEnc/git/commits/$headCommitSha"
        val commitBody = executeForBody(baseRequest(token, commitUrl).get().build())
        val baseTreeSha = json.decodeFromString<GitHubCommitDto>(commitBody).tree.sha

        val treeUrl = "$API_BASE/repos/$ownerEnc/$repoEnc/git/trees/$baseTreeSha?recursive=1"
        val treeBody = executeForBody(baseRequest(token, treeUrl).get().build())
        val treeDto = json.decodeFromString<GitHubTreeDto>(treeBody)

        val entries = treeDto.tree.map { item ->
            RemoteTreeEntry(
                path = item.path,
                sha = item.sha,
                mode = item.mode,
                type = item.type,
                size = item.size,
            )
        }

        RemoteBranchSnapshot(
            branchName = branch,
            commitSha = headCommitSha,
            baseTreeSha = baseTreeSha,
            entries = entries,
            isEmptyRepo = false,
            isTruncated = treeDto.truncated,
        )
    }

    /**
     * Streams a staged binary or text file directly as JSON `{"content":"<base64>","encoding":"base64"}`
     * without materializing the entire base64 string in heap memory.
     */
    suspend fun createBlobFromFile(
        token: String,
        owner: String,
        repo: String,
        file: File,
    ): String = withContext(Dispatchers.IO) {
        val url = "$API_BASE/repos/${encodeSegment(owner)}/${encodeSegment(repo)}/git/blobs"
        val streamingBody = object : RequestBody() {
            override fun contentType() = JSON_MEDIA_TYPE
            override fun isOneShot() = false
            override fun writeTo(sink: BufferedSink) {
                sink.writeUtf8("{\"encoding\":\"base64\",\"content\":\"")
                FileInputStream(file).use { input ->
                    // Chunk size MUST be a multiple of 3 bytes so intermediate Base64 chunks have no '=' padding!
                    val rawBuffer = ByteArray(3 * 4096) // 12 KB
                    while (true) {
                        var filled = 0
                        while (filled < rawBuffer.size) {
                            val read = input.read(rawBuffer, filled, rawBuffer.size - filled)
                            if (read <= 0) break
                            filled += read
                        }
                        if (filled <= 0) break
                        val encoded = Base64.encodeToString(rawBuffer, 0, filled, Base64.NO_WRAP)
                        sink.writeUtf8(encoded)
                    }
                }
                sink.writeUtf8("\"}")
            }
        }
        val request = baseRequest(token, url).post(streamingBody).build()
        val body = executeForBody(request)
        json.decodeFromString<GitHubBlobResponseDto>(body).sha
    }

    /**
     * Downloads raw blob bytes from GitHub up to [maxBytes] (default 2 MB for text editing).
     * Throws [GitHubError.Validation] if the remote blob exceeds [maxBytes].
     */
    suspend fun fetchBlobBytes(
        token: String,
        owner: String,
        repo: String,
        blobSha: String,
        maxBytes: Long = 2L * 1024L * 1024L,
    ): ByteArray = withContext(Dispatchers.IO) {
        val url = "$API_BASE/repos/${encodeSegment(owner)}/${encodeSegment(repo)}/git/blobs/${encodeSegment(blobSha)}"
        val request = baseRequest(token, url)
            .header("Accept", "application/vnd.github.raw+json")
            .get()
            .build()
        try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    val errBody = response.body?.string().orEmpty()
                    throw mapHttpError(response, errBody, branchContext = null)
                }
                val contentLength = response.body?.contentLength() ?: -1L
                if (contentLength > maxBytes) {
                    throw GitHubError.Validation("File is too large to edit on device.")
                }
                val stream = response.body?.byteStream() ?: return@withContext ByteArray(0)
                val out = java.io.ByteArrayOutputStream()
                val buf = ByteArray(16 * 1024)
                var total = 0L
                while (true) {
                    val read = stream.read(buf)
                    if (read <= 0) break
                    total += read
                    if (total > maxBytes) {
                        throw GitHubError.Validation("File is too large to edit on device.")
                    }
                    out.write(buf, 0, read)
                }
                out.toByteArray()
            }
        } catch (e: GitHubError) {
            throw e
        } catch (e: IOException) {
            throw GitHubError.Network(e.message ?: "Network request failed.")
        }
    }

    /**
     * Uploads an in-memory edited/created file byte array as a Git blob via base64 encoding.
     */
    suspend fun createBlobFromBytes(
        token: String,
        owner: String,
        repo: String,
        bytes: ByteArray,
    ): String = withContext(Dispatchers.IO) {
        val url = "$API_BASE/repos/${encodeSegment(owner)}/${encodeSegment(repo)}/git/blobs"
        val encoded = Base64.encodeToString(bytes, Base64.NO_WRAP)
        val payload = buildJsonObject {
            put("encoding", "base64")
            put("content", encoded)
        }.toString()
        val request = baseRequest(token, url).post(payload.toRequestBody(JSON_MEDIA_TYPE)).build()
        val body = executeForBody(request)
        json.decodeFromString<GitHubBlobResponseDto>(body).sha
    }

    suspend fun createTree(
        token: String,
        owner: String,
        repo: String,
        baseTreeSha: String?,
        entries: List<TreeUpdateEntry>,
    ): String = withContext(Dispatchers.IO) {
        val url = "$API_BASE/repos/${encodeSegment(owner)}/${encodeSegment(repo)}/git/trees"
        val payload = buildJsonObject {
            if (baseTreeSha != null) {
                put("base_tree", baseTreeSha)
            }
            putJsonArray("tree") {
                for (entry in entries) {
                    addJsonObject {
                        put("path", entry.path)
                        put("mode", entry.mode)
                        put("type", "blob")
                        // Explicitly emit JSON null for deletions in Mirror mode!
                        put("sha", entry.sha)
                    }
                }
            }
        }.toString()
        val request = baseRequest(token, url).post(payload.toRequestBody(JSON_MEDIA_TYPE)).build()
        val body = executeForBody(request)
        json.decodeFromString<GitHubTreeDto>(body).sha
    }

    suspend fun createCommit(
        token: String,
        owner: String,
        repo: String,
        message: String,
        treeSha: String,
        parentCommitSha: String?,
    ): GitHubCommitDto = withContext(Dispatchers.IO) {
        val url = "$API_BASE/repos/${encodeSegment(owner)}/${encodeSegment(repo)}/git/commits"
        val payload = buildJsonObject {
            put("message", message)
            put("tree", treeSha)
            putJsonArray("parents") {
                if (parentCommitSha != null) {
                    add(parentCommitSha)
                }
            }
        }.toString()
        val request = baseRequest(token, url).post(payload.toRequestBody(JSON_MEDIA_TYPE)).build()
        val body = executeForBody(request)
        json.decodeFromString<GitHubCommitDto>(body)
    }

    suspend fun updateBranchRef(
        token: String,
        owner: String,
        repo: String,
        branch: String,
        newCommitSha: String,
        isNewInitialRef: Boolean,
    ) = withContext(Dispatchers.IO) {
        val ownerEnc = encodeSegment(owner)
        val repoEnc = encodeSegment(repo)
        if (isNewInitialRef) {
            val url = "$API_BASE/repos/$ownerEnc/$repoEnc/git/refs"
            val payload = buildJsonObject {
                put("ref", "refs/heads/$branch")
                put("sha", newCommitSha)
            }.toString()
            executeForBody(
                baseRequest(token, url).post(payload.toRequestBody(JSON_MEDIA_TYPE)).build(),
                branchContext = branch,
            )
        } else {
            val branchPath = PathUtils.encodeBranchRefPath(branch)
            val url = "$API_BASE/repos/$ownerEnc/$repoEnc/git/refs/heads/$branchPath"
            val payload = buildJsonObject {
                put("sha", newCommitSha)
                put("force", false)
            }.toString()
            executeForBody(
                baseRequest(token, url).patch(payload.toRequestBody(JSON_MEDIA_TYPE)).build(),
                branchContext = branch,
            )
        }
    }

    private fun baseRequest(token: String, url: String): Request.Builder {
        require(url.startsWith("https://api.github.com/")) {
            "Refusing to send GitHub token to non-GitHub host."
        }
        return Request.Builder()
            .url(url)
            .header("Accept", "application/vnd.github+json")
            .header("X-GitHub-Api-Version", "2022-11-28")
            .header("Authorization", "Bearer $token")
            .header("User-Agent", "ZipPush-Android/1.0")
    }

    private fun executeForBody(request: Request, branchContext: String? = null): String {
        return try {
            client.newCall(request).execute().use { response ->
                val rawBody = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    throw mapHttpError(response, rawBody, branchContext)
                }
                rawBody
            }
        } catch (e: GitHubError) {
            throw e
        } catch (e: IOException) {
            throw GitHubError.Network(e.message ?: "Network request failed.")
        }
    }

    private fun mapHttpError(response: Response, rawBody: String, branchContext: String?): GitHubError {
        val code = response.code
        val apiMessage = try {
            json.decodeFromString<GitHubErrorBodyDto>(rawBody).message
        } catch (_: Exception) {
            null
        }?.takeIf { it.isNotBlank() }

        val remaining = response.header("X-RateLimit-Remaining")
        val resetEpoch = response.header("X-RateLimit-Reset")?.toLongOrNull()

        return when {
            code == 401 -> GitHubError.Unauthorized(apiMessage ?: "Invalid or expired token.")
            code == 429 || (code == 403 && remaining == "0") -> GitHubError.RateLimited(resetEpoch)
            code == 403 && apiMessage?.contains("rate limit", ignoreCase = true) == true -> {
                GitHubError.RateLimited(resetEpoch)
            }
            code == 403 -> GitHubError.Forbidden(apiMessage ?: "Token lacks permission for this action.")
            code == 409 && apiMessage?.contains("empty", ignoreCase = true) == true -> {
                GitHubError.EmptyRepo(apiMessage)
            }
            code == 409 && branchContext != null -> GitHubError.ConflictNonFastForward(branchContext)
            code == 422 && branchContext != null &&
                (apiMessage?.contains("fast forward", ignoreCase = true) == true ||
                    apiMessage?.contains("Update is not a fast forward", ignoreCase = true) == true) -> {
                GitHubError.ConflictNonFastForward(branchContext)
            }
            code == 404 -> GitHubError.NotFound(apiMessage ?: "Repository or branch not found.")
            code == 422 -> GitHubError.Validation(apiMessage ?: "Request rejected by GitHub.")
            else -> GitHubError.HttpError(code, apiMessage ?: response.message.ifBlank { "Unexpected error" })
        }
    }

    private fun parseNextLink(linkHeader: String?): String? {
        if (linkHeader.isNullOrBlank()) return null
        for (part in linkHeader.split(',')) {
            val segments = part.split(';').map { it.trim() }
            if (segments.any { it == "rel=\"next\"" }) {
                val url = segments.firstOrNull()?.removePrefix("<")?.removeSuffix(">")
                if (url != null && url.startsWith("https://api.github.com/")) {
                    return url
                }
            }
        }
        return null
    }

    private fun encodeSegment(value: String): String {
        return java.net.URLEncoder.encode(value, "UTF-8").replace("+", "%20")
    }

    companion object {
        private const val API_BASE = "https://api.github.com"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        fun defaultOkHttpClient(): OkHttpClient {
            return OkHttpClient.Builder()
                .connectTimeout(20, TimeUnit.SECONDS)
                .readTimeout(60, TimeUnit.SECONDS)
                .writeTimeout(120, TimeUnit.SECONDS)
                .followRedirects(false)
                .followSslRedirects(false)
                .build()
        }
    }
}
