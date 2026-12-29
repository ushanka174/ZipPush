package com.example.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class GitHubUserDto(
    val login: String,
    val name: String? = null,
    @SerialName("avatar_url") val avatarUrl: String? = null,
)

@Serializable
data class GitHubPermissionsDto(
    val push: Boolean = false,
)

@Serializable
data class GitHubOwnerDto(
    val login: String,
)

@Serializable
data class GitHubRepoDto(
    val id: Long,
    val name: String,
    @SerialName("full_name") val fullName: String,
    val owner: GitHubOwnerDto,
    @SerialName("default_branch") val defaultBranch: String = "main",
    val private: Boolean = false,
    @SerialName("updated_at") val updatedAt: String = "",
    @SerialName("pushed_at") val pushedAt: String? = null,
    val permissions: GitHubPermissionsDto? = null,
)

@Serializable
data class GitHubBranchCommitDto(
    val sha: String,
)

@Serializable
data class GitHubBranchDto(
    val name: String,
    val commit: GitHubBranchCommitDto,
    val protected: Boolean = false,
)

@Serializable
data class GitHubRefObjectDto(
    val sha: String,
    val type: String = "commit",
)

@Serializable
data class GitHubRefDto(
    val ref: String,
    @SerialName("object") val refObject: GitHubRefObjectDto,
)

@Serializable
data class GitHubCommitTreeRefDto(
    val sha: String,
)

@Serializable
data class GitHubCommitDto(
    val sha: String,
    val tree: GitHubCommitTreeRefDto,
    @SerialName("html_url") val htmlUrl: String? = null,
)

@Serializable
data class GitHubTreeItemDto(
    val path: String,
    val mode: String = "100644",
    val type: String = "blob",
    val sha: String,
    val size: Long? = null,
)

@Serializable
data class GitHubTreeDto(
    val sha: String,
    val truncated: Boolean = false,
    val tree: List<GitHubTreeItemDto> = emptyList(),
)

@Serializable
data class GitHubBlobResponseDto(
    val sha: String,
)

@Serializable
data class GitHubErrorBodyDto(
    val message: String? = null,
)

@Serializable
data class GitHubCommitAuthorDto(
    val name: String = "",
    val date: String = "",
)

@Serializable
data class GitHubCommitSummaryDto(
    val message: String = "",
    val author: GitHubCommitAuthorDto? = null,
)

@Serializable
data class GitHubCommitListItemDto(
    val sha: String,
    val commit: GitHubCommitSummaryDto,
)
