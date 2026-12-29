package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.GitHubApiClient
import com.example.data.PushRepository
import com.example.data.TokenStore
import com.example.domain.CliCommandParser
import com.example.domain.PathUtils
import com.example.domain.RepoTreeState
import com.example.model.BrowserNode
import com.example.model.CliLineKind
import com.example.model.CliOutputLine
import com.example.model.RepoChangeKind
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicLong

data class GitCliUiState(
    val lines: List<CliOutputLine> = emptyList(),
    val input: String = "",
    val history: List<String> = emptyList(),
    val historyCursor: Int = -1,
    val isRunning: Boolean = false,
)

class GitCliViewModel(application: Application) : AndroidViewModel(application) {

    private val tokenStore = TokenStore(application)
    private val apiClient = GitHubApiClient()
    private val pushRepository = PushRepository(apiClient)
    private val lineIdGen = AtomicLong(1L)

    private val _uiState = MutableStateFlow(GitCliUiState())
    val uiState: StateFlow<GitCliUiState> = _uiState.asStateFlow()

    private var initializedForTarget: String? = null

    fun ensureBanner(repoFullName: String, branch: String) {
        val target = "$repoFullName@$branch"
        if (initializedForTarget == target && _uiState.value.lines.isNotEmpty()) return
        initializedForTarget = target
        appendLines(
            listOf(
                line("ZipPush CLI — connected to $target (Git Data API)", CliLineKind.MUTED),
                line("Type 'help' for supported commands. No local clone required.", CliLineKind.MUTED),
            )
        )
    }

    fun onInputChange(value: String) {
        _uiState.update { it.copy(input = value, historyCursor = -1) }
    }

    fun historyUp() {
        _uiState.update { state ->
            if (state.history.isEmpty()) return@update state
            val nextCursor = if (state.historyCursor < 0) {
                state.history.lastIndex
            } else {
                (state.historyCursor - 1).coerceAtLeast(0)
            }
            state.copy(input = state.history[nextCursor], historyCursor = nextCursor)
        }
    }

    fun historyDown() {
        _uiState.update { state ->
            if (state.historyCursor < 0) return@update state
            val nextCursor = state.historyCursor + 1
            if (nextCursor >= state.history.size) {
                state.copy(input = "", historyCursor = -1)
            } else {
                state.copy(input = state.history[nextCursor], historyCursor = nextCursor)
            }
        }
    }

    fun clearOutput() {
        _uiState.update { it.copy(lines = emptyList()) }
    }

    fun runCommand(
        rawInput: String,
        repoEditor: RepoEditorViewModel,
        userLogin: String?,
        onBranchSelectedOnMain: (String) -> Unit,
        onRefreshMainSnapshot: () -> Unit,
    ) {
        val commandLine = rawInput.trim()
        if (commandLine.isEmpty()) return
        if (_uiState.value.isRunning) return

        val editorSnapshot = repoEditor.uiState.value
        val promptPath = if (editorSnapshot.currentFolder.isEmpty()) "/" else "/${editorSnapshot.currentFolder}"
        val branch = editorSnapshot.branchName ?: "HEAD"

        _uiState.update { state ->
            val nextHistory = if (state.history.lastOrNull() == commandLine) {
                state.history
            } else {
                (state.history + commandLine).takeLast(100)
            }
            state.copy(
                input = "",
                history = nextHistory,
                historyCursor = -1,
                isRunning = true,
                lines = state.lines + line("$branch:$promptPath $ $commandLine", CliLineKind.COMMAND),
            )
        }

        viewModelScope.launch {
            try {
                dispatchCommand(
                    commandLine = commandLine,
                    repoEditor = repoEditor,
                    userLogin = userLogin,
                    onBranchSelectedOnMain = onBranchSelectedOnMain,
                    onRefreshMainSnapshot = onRefreshMainSnapshot,
                )
            } catch (e: Exception) {
                append(e.message ?: "Command failed.", CliLineKind.ERROR)
            } finally {
                _uiState.update { it.copy(isRunning = false) }
            }
        }
    }

    private suspend fun dispatchCommand(
        commandLine: String,
        repoEditor: RepoEditorViewModel,
        userLogin: String?,
        onBranchSelectedOnMain: (String) -> Unit,
        onRefreshMainSnapshot: () -> Unit,
    ) {
        // Handle `echo text > file` or `echo text >> file` safely without invoking any shell
        val echoRedir = CliCommandParser.parseEchoRedirection(commandLine)
        if (echoRedir != null) {
            handleEchoRedirection(echoRedir, repoEditor)
            return
        }

        val tokens = CliCommandParser.tokenize(commandLine).getOrElse { err ->
            append("parse error: ${err.message}", CliLineKind.ERROR)
            return
        }
        if (tokens.isEmpty()) return

        when (tokens[0]) {
            "help" -> printHelp()
            "clear" -> clearOutput()
            "history" -> printHistory()
            "whoami" -> {
                val ed = repoEditor.uiState.value
                append(
                    "user: @${userLogin ?: "unknown"}  repo: ${ed.repo?.fullName ?: "none"}  branch: ${ed.branchName ?: "none"}",
                    CliLineKind.OUTPUT,
                )
            }
            "pwd" -> {
                val folder = repoEditor.uiState.value.currentFolder
                append(if (folder.isEmpty()) "/" else "/$folder", CliLineKind.OUTPUT)
            }
            "cd" -> handleCd(tokens.drop(1), repoEditor)
            "ls", "dir" -> handleLs(tokens.drop(1), repoEditor)
            "cat" -> handleCat(tokens.drop(1), repoEditor)
            "touch" -> handleTouch(tokens.drop(1), repoEditor)
            "mkdir" -> handleMkdir(tokens.drop(1), repoEditor)
            "mv" -> handleMv(tokens.drop(1), repoEditor)
            "rm" -> handleRm(tokens.drop(1), repoEditor)
            "echo" -> append(tokens.drop(1).joinToString(" "), CliLineKind.OUTPUT)
            "git" -> handleGit(
                args = tokens.drop(1),
                repoEditor = repoEditor,
                onBranchSelectedOnMain = onBranchSelectedOnMain,
                onRefreshMainSnapshot = onRefreshMainSnapshot,
            )
            else -> {
                append(
                    "Unknown command '${tokens[0]}'. Type 'help' for available commands.",
                    CliLineKind.ERROR,
                )
            }
        }
    }

    private suspend fun handleGit(
        args: List<String>,
        repoEditor: RepoEditorViewModel,
        onBranchSelectedOnMain: (String) -> Unit,
        onRefreshMainSnapshot: () -> Unit,
    ) {
        if (args.isEmpty()) {
            printHelp()
            return
        }
        val sub = args[0]
        val rest = args.drop(1)
        when (sub) {
            "status" -> handleGitStatus(repoEditor)
            "diff" -> handleGitDiff(rest, repoEditor)
            "ls-files" -> handleGitLsFiles(rest, repoEditor)
            "rev-parse" -> handleRevParse(rest, repoEditor)
            "branch" -> handleGitBranch(rest, repoEditor)
            "checkout" -> handleGitCheckout(rest, repoEditor, onBranchSelectedOnMain)
            "switch" -> handleGitSwitch(rest, repoEditor, onBranchSelectedOnMain)
            "log" -> handleGitLog(rest, repoEditor)
            "fetch", "pull" -> handleGitFetch(rest, repoEditor, onRefreshMainSnapshot)
            "mv" -> handleMv(rest, repoEditor)
            "rm" -> handleRm(rest, repoEditor)
            "restore" -> handleGitRestore(rest, repoEditor)
            "reset" -> handleGitReset(rest, repoEditor)
            "commit" -> handleGitCommit(rest, repoEditor)
            "push" -> handleGitPush(rest, repoEditor, onRefreshMainSnapshot)
            "clone", "rebase", "stash", "merge", "cherry-pick", "bisect" -> {
                append(
                    "'git $sub' requires a local .git repository. ZipPush operates directly on GitHub via the Git Data API (type 'help').",
                    CliLineKind.WARNING,
                )
            }
            "add" -> {
                append(
                    "Edits, new files, renames, and deletions are auto-staged. Run 'git status' or 'git push'.",
                    CliLineKind.MUTED,
                )
            }
            else -> append("git: '$sub' is not supported in ZipPush CLI. Type 'help'.", CliLineKind.ERROR)
        }
    }

    private fun handleGitStatus(repoEditor: RepoEditorViewModel) {
        val ed = repoEditor.uiState.value
        val repo = ed.repo?.fullName ?: "none"
        val branch = ed.branchName ?: "none"
        val sha = ed.snapshot?.commitSha?.take(7) ?: "empty"
        val out = mutableListOf<CliOutputLine>()
        out.add(line("On branch $branch ($sha) · $repo", CliLineKind.OUTPUT))

        if (ed.pendingChanges.isEmpty()) {
            out.add(line("nothing to commit, tree matches remote HEAD", CliLineKind.MUTED))
        } else {
            out.add(line("Staged changes (${ed.pendingChanges.size}):", CliLineKind.OUTPUT))
            for (item in ed.pendingChanges) {
                val (prefix, kind) = when (item.kind) {
                    RepoChangeKind.ADDED -> "  new file:   ${item.path}" to CliLineKind.SUCCESS
                    RepoChangeKind.MODIFIED -> "  modified:   ${item.path}" to CliLineKind.WARNING
                    RepoChangeKind.RENAMED -> "  renamed:    ${item.previousPath} -> ${item.path}" to CliLineKind.OUTPUT
                    RepoChangeKind.DELETED -> "  deleted:    ${item.path}" to CliLineKind.ERROR
                }
                out.add(line(prefix, kind))
            }
            if (ed.commitMessage.isNotBlank()) {
                out.add(line("commit message: \"${ed.commitMessage}\"", CliLineKind.MUTED))
            }
        }
        if (ed.treeState.emptyFolders.isNotEmpty()) {
            out.add(line("note: empty folders (${ed.treeState.emptyFolders.size}) are not tracked by Git until a file is added.", CliLineKind.MUTED))
        }
        appendLines(out)
    }

    private fun handleGitDiff(args: List<String>, repoEditor: RepoEditorViewModel) {
        val changes = repoEditor.uiState.value.pendingChanges
        if (changes.isEmpty()) {
            append("no changes staged.", CliLineKind.MUTED)
            return
        }
        val statOnly = "--stat" in args
        if (statOnly) {
            val a = changes.count { it.kind == RepoChangeKind.ADDED }
            val m = changes.count { it.kind == RepoChangeKind.MODIFIED }
            val r = changes.count { it.kind == RepoChangeKind.RENAMED }
            val d = changes.count { it.kind == RepoChangeKind.DELETED }
            append("$a added, $m modified, $r renamed, $d deleted (${changes.size} total)", CliLineKind.OUTPUT)
            return
        }
        appendLines(
            changes.map { item ->
                when (item.kind) {
                    RepoChangeKind.ADDED -> line("+ ${item.path} (${PathUtils.formatBytes(item.sizeBytes ?: 0L)})", CliLineKind.SUCCESS)
                    RepoChangeKind.MODIFIED -> line("~ ${item.path} (${PathUtils.formatBytes(item.sizeBytes ?: 0L)})", CliLineKind.WARNING)
                    RepoChangeKind.RENAMED -> {
                        val suffix = if (item.uploadBytes != null) " [edited]" else " [reuses sha]"
                        line("R ${item.previousPath} -> ${item.path}$suffix", CliLineKind.OUTPUT)
                    }
                    RepoChangeKind.DELETED -> line("- ${item.path}", CliLineKind.ERROR)
                }
            }
        )
    }

    private fun handleGitLsFiles(args: List<String>, repoEditor: RepoEditorViewModel) {
        val ed = repoEditor.uiState.value
        val filterPrefix = args.firstOrNull()?.let {
            CliCommandParser.resolveRepoPath(ed.currentFolder, it)
        }.orEmpty()
        val matched = ed.treeState.files.keys
            .filter { filterPrefix.isEmpty() || it.startsWith(filterPrefix) }
            .sorted()
        if (matched.isEmpty()) {
            append("(no matching files)", CliLineKind.MUTED)
            return
        }
        val display = matched.take(150).map { line(it, CliLineKind.OUTPUT) }.toMutableList()
        if (matched.size > 150) {
            display.add(line("… and ${matched.size - 150} more files", CliLineKind.MUTED))
        }
        appendLines(display)
    }

    private fun handleRevParse(args: List<String>, repoEditor: RepoEditorViewModel) {
        val sha = repoEditor.uiState.value.snapshot?.commitSha
        if (sha == null) {
            append("HEAD (unborn — empty repository)", CliLineKind.MUTED)
            return
        }
        val short = "--short" in args
        append(if (short) sha.take(7) else sha, CliLineKind.OUTPUT)
    }

    private suspend fun handleGitBranch(args: List<String>, repoEditor: RepoEditorViewModel) {
        val ed = repoEditor.uiState.value
        val token = tokenStore.getToken() ?: run {
            append("Not authenticated.", CliLineKind.ERROR)
            return
        }
        val repo = ed.repo ?: run {
            append("No repository selected.", CliLineKind.ERROR)
            return
        }
        if (args.isEmpty()) {
            val branches = apiClient.listBranches(token, repo.ownerLogin, repo.name)
            if (branches.isEmpty()) {
                append("(no branches yet — empty repository)", CliLineKind.MUTED)
                return
            }
            appendLines(
                branches.map { br ->
                    val active = br.name == ed.branchName
                    val prefix = if (active) "* " else "  "
                    line("$prefix${br.name}  ${br.commitSha.take(7)}", if (active) CliLineKind.SUCCESS else CliLineKind.OUTPUT)
                }
            )
            return
        }
        val newName = args.first()
        val headSha = ed.snapshot?.commitSha ?: run {
            append("Cannot create branch on an empty repo without commits.", CliLineKind.ERROR)
            return
        }
        val created = apiClient.createBranch(token, repo.ownerLogin, repo.name, newName, headSha)
        append("Created branch '${created.name}' at ${created.commitSha.take(7)}", CliLineKind.SUCCESS)
    }

    private suspend fun handleGitCheckout(
        args: List<String>,
        repoEditor: RepoEditorViewModel,
        onBranchSelectedOnMain: (String) -> Unit,
    ) {
        if (args.isEmpty()) {
            append("usage: git checkout <branch> | -b <new-branch> | -- <path>", CliLineKind.ERROR)
            return
        }
        if (args[0] == "--") {
            handleGitRestore(args.drop(1), repoEditor)
            return
        }
        if (args[0] == "-b") {
            val newBranch = args.getOrNull(1) ?: run {
                append("usage: git checkout -b <new-branch>", CliLineKind.ERROR)
                return
            }
            createAndSwitchBranch(newBranch, repoEditor, onBranchSelectedOnMain)
            return
        }
        switchToBranch(args[0], repoEditor, onBranchSelectedOnMain)
    }

    private suspend fun handleGitSwitch(
        args: List<String>,
        repoEditor: RepoEditorViewModel,
        onBranchSelectedOnMain: (String) -> Unit,
    ) {
        if (args.isEmpty()) {
            append("usage: git switch <branch> | -c <new-branch>", CliLineKind.ERROR)
            return
        }
        if (args[0] == "-c" || args[0] == "--create") {
            val newBranch = args.getOrNull(1) ?: run {
                append("usage: git switch -c <new-branch>", CliLineKind.ERROR)
                return
            }
            createAndSwitchBranch(newBranch, repoEditor, onBranchSelectedOnMain)
            return
        }
        switchToBranch(args[0], repoEditor, onBranchSelectedOnMain)
    }

    private suspend fun createAndSwitchBranch(
        newBranch: String,
        repoEditor: RepoEditorViewModel,
        onBranchSelectedOnMain: (String) -> Unit,
    ) {
        val ed = repoEditor.uiState.value
        val token = tokenStore.getToken() ?: run {
            append("Not authenticated.", CliLineKind.ERROR)
            return
        }
        val repo = ed.repo ?: return
        val headSha = ed.snapshot?.commitSha ?: run {
            append("Repository is empty — push an initial commit first.", CliLineKind.ERROR)
            return
        }
        apiClient.createBranch(token, repo.ownerLogin, repo.name, newBranch, headSha)
        switchToBranch(newBranch, repoEditor, onBranchSelectedOnMain)
        append("Switched to a new branch '$newBranch'", CliLineKind.SUCCESS)
    }

    private suspend fun switchToBranch(
        branchName: String,
        repoEditor: RepoEditorViewModel,
        onBranchSelectedOnMain: (String) -> Unit,
    ) {
        val ed = repoEditor.uiState.value
        if (ed.hasPendingChanges) {
            append("Warning: staged changes exist. Run 'git reset --hard' or 'git push' before switching branches.", CliLineKind.WARNING)
            return
        }
        val token = tokenStore.getToken() ?: run {
            append("Not authenticated.", CliLineKind.ERROR)
            return
        }
        val repo = ed.repo ?: return
        val snapshot = apiClient.fetchBranchSnapshot(token, repo.ownerLogin, repo.name, branchName)
        repoEditor.openOrSyncSession(repo, snapshot)
        onBranchSelectedOnMain(branchName)
        append("Switched to branch '$branchName' (${snapshot.commitSha?.take(7) ?: "empty"})", CliLineKind.SUCCESS)
    }

    private suspend fun handleGitLog(args: List<String>, repoEditor: RepoEditorViewModel) {
        val ed = repoEditor.uiState.value
        val token = tokenStore.getToken() ?: run {
            append("Not authenticated.", CliLineKind.ERROR)
            return
        }
        val repo = ed.repo ?: return
        val branch = ed.branchName ?: return

        var count = 10
        val nIdx = args.indexOf("-n")
        if (nIdx >= 0 && nIdx + 1 < args.size) {
            count = args[nIdx + 1].toIntOrNull()?.coerceIn(1, 50) ?: 10
        } else {
            val inline = args.firstOrNull { it.startsWith("-") && it.length > 1 }?.drop(1)?.toIntOrNull()
            if (inline != null) count = inline.coerceIn(1, 50)
        }

        val commits = apiClient.listCommits(token, repo.ownerLogin, repo.name, branch, count)
        if (commits.isEmpty()) {
            append("No commits yet on '$branch'.", CliLineKind.MUTED)
            return
        }
        appendLines(
            commits.map { c ->
                line("${c.sha.take(7)}  ${c.date}  ${c.message} (${c.author})", CliLineKind.OUTPUT)
            }
        )
    }

    private suspend fun handleGitFetch(
        args: List<String>,
        repoEditor: RepoEditorViewModel,
        onRefreshMainSnapshot: () -> Unit,
    ) {
        val ed = repoEditor.uiState.value
        val force = "--force" in args || "-f" in args
        if (ed.hasPendingChanges && !force) {
            append("Staged edits exist. Use 'git pull --force' to discard them and sync remote HEAD.", CliLineKind.WARNING)
            return
        }
        val token = tokenStore.getToken() ?: run {
            append("Not authenticated.", CliLineKind.ERROR)
            return
        }
        val repo = ed.repo ?: return
        val branch = ed.branchName ?: return
        val fresh = apiClient.fetchBranchSnapshot(token, repo.ownerLogin, repo.name, branch)
        repoEditor.discardAllChanges()
        repoEditor.openOrSyncSession(repo, fresh)
        onRefreshMainSnapshot()
        append("Synced '$branch' at ${fresh.commitSha?.take(7) ?: "empty"} (${fresh.entries.count { it.type == "blob" }} files)", CliLineKind.SUCCESS)
    }

    private fun handleCd(args: List<String>, repoEditor: RepoEditorViewModel) {
        val ed = repoEditor.uiState.value
        val target = args.firstOrNull() ?: ""
        val resolved = CliCommandParser.resolveRepoPath(ed.currentFolder, target)
        if (resolved == null) {
            append("cd: cannot navigate above repo root", CliLineKind.ERROR)
            return
        }
        if (resolved.isNotEmpty() && !ed.treeState.hasFolder(resolved)) {
            append("cd: no such directory: $target", CliLineKind.ERROR)
            return
        }
        repoEditor.navigateToFolder(resolved)
        append(if (resolved.isEmpty()) "/" else "/$resolved", CliLineKind.MUTED)
    }

    private fun handleLs(args: List<String>, repoEditor: RepoEditorViewModel) {
        val ed = repoEditor.uiState.value
        val targetArg = args.firstOrNull { !it.startsWith("-") }
        val targetFolder = if (targetArg == null) {
            ed.currentFolder
        } else {
            CliCommandParser.resolveRepoPath(ed.currentFolder, targetArg) ?: run {
                append("ls: invalid path: $targetArg", CliLineKind.ERROR)
                return
            }
        }
        if (targetFolder.isNotEmpty() && !ed.treeState.hasFolder(targetFolder)) {
            if (targetFolder in ed.treeState.files) {
                append(targetFolder, CliLineKind.OUTPUT)
            } else {
                append("ls: cannot access '$targetArg': No such file or directory", CliLineKind.ERROR)
            }
            return
        }
        val nodes = ed.treeState.listFolder(targetFolder)
        if (nodes.isEmpty()) {
            append("(empty directory)", CliLineKind.MUTED)
            return
        }
        appendLines(
            nodes.map { node ->
                when (node) {
                    is BrowserNode.Folder -> line("${node.name}/  (${node.fileCount} files)", CliLineKind.OUTPUT)
                    is BrowserNode.FileNode -> {
                        val size = node.sizeBytes?.let { "  ${PathUtils.formatBytes(it)}" }.orEmpty()
                        val tag = when {
                            node.isNew -> "  [new]"
                            node.isRenamed -> "  [renamed]"
                            node.isModified -> "  [mod]"
                            else -> ""
                        }
                        line("${node.name}$size$tag", if (node.isModified) CliLineKind.WARNING else CliLineKind.OUTPUT)
                    }
                }
            }
        )
    }

    private suspend fun handleCat(args: List<String>, repoEditor: RepoEditorViewModel) {
        val rawPath = args.firstOrNull() ?: run {
            append("usage: cat <file>", CliLineKind.ERROR)
            return
        }
        val ed = repoEditor.uiState.value
        val resolved = CliCommandParser.resolveRepoPath(ed.currentFolder, rawPath) ?: run {
            append("cat: invalid path: $rawPath", CliLineKind.ERROR)
            return
        }
        val vf = ed.treeState.files[resolved] ?: run {
            append("cat: $rawPath: No such file", CliLineKind.ERROR)
            return
        }
        val bytes = vf.editedBytes ?: run {
            val sha = vf.originSha ?: return@run ByteArray(0)
            val token = tokenStore.getToken() ?: run {
                append("Not authenticated.", CliLineKind.ERROR)
                return
            }
            val repo = ed.repo ?: return
            apiClient.fetchBlobBytes(token, repo.ownerLogin, repo.name, sha)
        }
        if (RepoTreeState.isLikelyBinary(bytes)) {
            append("cat: $resolved: binary file (${PathUtils.formatBytes(bytes.size.toLong())})", CliLineKind.WARNING)
            return
        }
        val text = bytes.toString(Charsets.UTF_8)
        if (text.isEmpty()) {
            append("(empty file)", CliLineKind.MUTED)
            return
        }
        val textLines = text.lines()
        val display = textLines.take(200).map { line(it, CliLineKind.OUTPUT) }.toMutableList()
        if (textLines.size > 200) {
            display.add(line("… truncated (${textLines.size - 200} more lines)", CliLineKind.MUTED))
        }
        appendLines(display)
    }

    private fun handleTouch(args: List<String>, repoEditor: RepoEditorViewModel) {
        val raw = args.firstOrNull() ?: run {
            append("usage: touch <file>", CliLineKind.ERROR)
            return
        }
        val resolved = CliCommandParser.resolveRepoPath(repoEditor.uiState.value.currentFolder, raw) ?: run {
            append("touch: invalid path: $raw", CliLineKind.ERROR)
            return
        }
        if (resolved in repoEditor.uiState.value.treeState.files) {
            append("File already exists: $resolved", CliLineKind.MUTED)
            return
        }
        repoEditor.createFile(resolved) { created ->
            append("staged new file: $created", CliLineKind.SUCCESS)
        }
        val err = repoEditor.uiState.value.actionError
        if (err != null) {
            append(err, CliLineKind.ERROR)
            repoEditor.clearActionError()
        }
    }

    private fun handleMkdir(args: List<String>, repoEditor: RepoEditorViewModel) {
        val raw = args.firstOrNull { it != "-p" } ?: run {
            append("usage: mkdir <folder>", CliLineKind.ERROR)
            return
        }
        val resolved = CliCommandParser.resolveRepoPath(repoEditor.uiState.value.currentFolder, raw) ?: run {
            append("mkdir: invalid path: $raw", CliLineKind.ERROR)
            return
        }
        val res = repoEditor.uiState.value.treeState.createFolder(resolved)
        res.fold(
            onSuccess = {
                repoEditor.createFolder(raw)
                append("created folder: $resolved/ (add a file inside to commit it)", CliLineKind.SUCCESS)
            },
            onFailure = { append("mkdir: ${it.message}", CliLineKind.ERROR) },
        )
    }

    private suspend fun handleEchoRedirection(
        redir: CliCommandParser.RedirectionCommand,
        repoEditor: RepoEditorViewModel,
    ) {
        val ed = repoEditor.uiState.value
        val resolved = CliCommandParser.resolveRepoPath(ed.currentFolder, redir.targetPath) ?: run {
            append("invalid target path: ${redir.targetPath}", CliLineKind.ERROR)
            return
        }
        val existing = ed.treeState.files[resolved]
        val finalText = if (redir.append && existing != null) {
            val prevBytes = existing.editedBytes ?: run {
                val token = tokenStore.getToken() ?: run {
                    append("Not authenticated.", CliLineKind.ERROR)
                    return
                }
                val repo = ed.repo ?: return
                val sha = existing.originSha ?: return
                apiClient.fetchBlobBytes(token, repo.ownerLogin, repo.name, sha)
            }
            if (RepoTreeState.isLikelyBinary(prevBytes)) {
                append("Cannot append text to binary file '$resolved'.", CliLineKind.ERROR)
                return
            }
            prevBytes.toString(Charsets.UTF_8) + redir.content + "\n"
        } else {
            redir.content + "\n"
        }

        val bytes = finalText.toByteArray(Charsets.UTF_8)
        val verb = if (existing != null) "update" else "new file"
        repoEditor.stageFileBytes(resolved, bytes).fold(
            onSuccess = { path -> append("staged $verb: $path (${bytes.size} B)", CliLineKind.SUCCESS) },
            onFailure = { append(it.message ?: "failed to stage file", CliLineKind.ERROR) },
        )
    }

    private fun handleMv(args: List<String>, repoEditor: RepoEditorViewModel) {
        if (args.size < 2) {
            append("usage: mv <old-path> <new-path>", CliLineKind.ERROR)
            return
        }
        val ed = repoEditor.uiState.value
        val src = CliCommandParser.resolveRepoPath(ed.currentFolder, args[0]) ?: run {
            append("mv: invalid source path", CliLineKind.ERROR)
            return
        }
        val dst = CliCommandParser.resolveRepoPath(ed.currentFolder, args[1]) ?: run {
            append("mv: invalid destination path", CliLineKind.ERROR)
            return
        }
        if (src in ed.treeState.files) {
            val renamed = repoEditor.renameFile(src, dst)
            if (renamed != null) {
                append("renamed file: $src -> $renamed", CliLineKind.SUCCESS)
            } else {
                append(repoEditor.uiState.value.actionError ?: "rename failed", CliLineKind.ERROR)
                repoEditor.clearActionError()
            }
        } else if (ed.treeState.hasFolder(src)) {
            val ok = repoEditor.renameFolder(src, dst)
            if (ok) {
                append("renamed folder: $src/ -> $dst/", CliLineKind.SUCCESS)
            } else {
                append(repoEditor.uiState.value.actionError ?: "folder rename failed", CliLineKind.ERROR)
                repoEditor.clearActionError()
            }
        } else {
            append("mv: '$src': No such file or directory", CliLineKind.ERROR)
        }
    }

    private fun handleRm(args: List<String>, repoEditor: RepoEditorViewModel) {
        val recursive = args.any { it == "-r" || it == "-rf" || it == "-fr" }
        val targetArg = args.firstOrNull { !it.startsWith("-") } ?: run {
            append("usage: rm [-r] <path>", CliLineKind.ERROR)
            return
        }
        val ed = repoEditor.uiState.value
        val target = CliCommandParser.resolveRepoPath(ed.currentFolder, targetArg) ?: run {
            append("rm: invalid path: $targetArg", CliLineKind.ERROR)
            return
        }
        if (target in ed.treeState.files) {
            repoEditor.deleteFile(target)
            append("staged delete: $target", CliLineKind.WARNING)
        } else if (ed.treeState.hasFolder(target)) {
            if (!recursive) {
                append("rm: '$target' is a directory (use 'rm -r $target')", CliLineKind.ERROR)
            } else {
                repoEditor.deleteFolder(target)
                append("staged folder delete: $target/", CliLineKind.WARNING)
            }
        } else {
            append("rm: '$target': No such file or directory", CliLineKind.ERROR)
        }
    }

    private fun handleGitRestore(args: List<String>, repoEditor: RepoEditorViewModel) {
        val targetArg = args.firstOrNull() ?: run {
            append("usage: git restore <path>", CliLineKind.ERROR)
            return
        }
        val ed = repoEditor.uiState.value
        val target = CliCommandParser.resolveRepoPath(ed.currentFolder, targetArg) ?: run {
            append("git restore: invalid path", CliLineKind.ERROR)
            return
        }
        val change = ed.pendingChanges.firstOrNull { it.path == target || it.previousPath == target }
        if (change == null) {
            append("no staged change for '$target'", CliLineKind.MUTED)
            return
        }
        repoEditor.revertChange(change)
        append("reverted: $target", CliLineKind.SUCCESS)
    }

    private fun handleGitReset(args: List<String>, repoEditor: RepoEditorViewModel) {
        if ("--hard" !in args) {
            append("usage: git reset --hard  (discards all staged changes)", CliLineKind.ERROR)
            return
        }
        repoEditor.discardAllChanges()
        append("Discarded all staged changes. Tree matches remote HEAD.", CliLineKind.WARNING)
    }

    private fun handleGitCommit(args: List<String>, repoEditor: RepoEditorViewModel) {
        val mIdx = args.indexOf("-m")
        if (mIdx < 0 || mIdx + 1 >= args.size) {
            append("usage: git commit -m \"your commit message\"", CliLineKind.ERROR)
            return
        }
        val message = args[mIdx + 1].trim()
        if (message.isEmpty()) {
            append("Commit message cannot be empty.", CliLineKind.ERROR)
            return
        }
        repoEditor.onCommitMessageChange(message)
        val count = repoEditor.uiState.value.pendingChanges.size
        append("Commit message set (\"$message\"). $count staged change(s) ready — run 'git push'.", CliLineKind.SUCCESS)
    }

    private suspend fun handleGitPush(
        args: List<String>,
        repoEditor: RepoEditorViewModel,
        onRefreshMainSnapshot: () -> Unit,
    ) {
        val mIdx = args.indexOf("-m")
        if (mIdx >= 0 && mIdx + 1 < args.size) {
            repoEditor.onCommitMessageChange(args[mIdx + 1].trim())
        }
        val ed = repoEditor.uiState.value
        val changes = ed.pendingChanges
        if (changes.isEmpty()) {
            append("Everything up-to-date (no staged changes).", CliLineKind.MUTED)
            return
        }
        val token = tokenStore.getToken() ?: run {
            append("Not authenticated.", CliLineKind.ERROR)
            return
        }
        val repo = ed.repo ?: return
        val snapshot = ed.snapshot ?: return
        val message = ed.commitMessage.trim().ifEmpty { ed.treeState.defaultCommitMessage(changes) }

        append("Pushing ${changes.size} change(s) to ${repo.fullName}@${snapshot.branchName}…", CliLineKind.MUTED)
        val result = pushRepository.pushRepoEdits(
            token = token,
            owner = repo.ownerLogin,
            repo = repo.name,
            snapshot = snapshot,
            commitMessage = message,
            changes = changes,
            onProgress = { /* silent compact output */ },
        )
        val fresh = apiClient.fetchBranchSnapshot(token, repo.ownerLogin, repo.name, snapshot.branchName)
        repoEditor.discardAllChanges()
        repoEditor.openOrSyncSession(repo, fresh)
        onRefreshMainSnapshot()
        append("✓ ${result.commitSha.take(7)} pushed to ${result.branchName} (${result.filesUploaded} uploaded, ${result.filesDeleted} deleted)", CliLineKind.SUCCESS)
        append("  ${result.commitUrl}", CliLineKind.MUTED)
    }

    private fun printHistory() {
        val h = _uiState.value.history
        if (h.isEmpty()) {
            append("(no commands in history)", CliLineKind.MUTED)
            return
        }
        appendLines(h.mapIndexed { idx, cmd -> line("${idx + 1}  $cmd", CliLineKind.OUTPUT) })
    }

    private fun printHelp() {
        appendLines(
            listOf(
                line("Navigation & Files:", CliLineKind.OUTPUT),
                line("  ls [path]             list folder contents", CliLineKind.MUTED),
                line("  cd <dir> / pwd        change or print folder", CliLineKind.MUTED),
                line("  cat <file>            print text file from GitHub/stage", CliLineKind.MUTED),
                line("  touch <file>          create empty staged file", CliLineKind.MUTED),
                line("  mkdir <dir>           create staged folder", CliLineKind.MUTED),
                line("  echo \"hi\" > <file>    write/overwrite file (>> append)", CliLineKind.MUTED),
                line("  mv <old> <new>        rename/move file or folder", CliLineKind.MUTED),
                line("  rm [-r] <path>        stage file/folder delete", CliLineKind.MUTED),
                line("Git Commands:", CliLineKind.OUTPUT),
                line("  git status            show branch & staged edits", CliLineKind.MUTED),
                line("  git diff [--stat]     inspect pending changes", CliLineKind.MUTED),
                line("  git ls-files [prefix] list tracked files", CliLineKind.MUTED),
                line("  git log [-n 10]       fetch branch commit history", CliLineKind.MUTED),
                line("  git branch [name]     list or create branch", CliLineKind.MUTED),
                line("  git switch [-c] <br>  switch or create+switch branch", CliLineKind.MUTED),
                line("  git checkout [-b]     switch/create branch or -- path", CliLineKind.MUTED),
                line("  git rev-parse HEAD    show current commit SHA", CliLineKind.MUTED),
                line("  git pull [--force]    sync remote branch HEAD", CliLineKind.MUTED),
                line("  git restore <path>    revert one staged change", CliLineKind.MUTED),
                line("  git reset --hard      discard all staged edits", CliLineKind.MUTED),
                line("  git commit -m \"msg\"   set commit message", CliLineKind.MUTED),
                line("  git push [-m \"msg\"]   push one atomic commit", CliLineKind.MUTED),
                line("Terminal:", CliLineKind.OUTPUT),
                line("  whoami | history | clear | help", CliLineKind.MUTED),
            )
        )
    }

    private fun line(text: String, kind: CliLineKind): CliOutputLine {
        return CliOutputLine(id = lineIdGen.getAndIncrement(), text = text, kind = kind)
    }

    private fun append(text: String, kind: CliLineKind) {
        _uiState.update { it.copy(lines = it.lines + line(text, kind)) }
    }

    private fun appendLines(newLines: List<CliOutputLine>) {
        _uiState.update { it.copy(lines = (it.lines + newLines).takeLast(1200)) }
    }
}
