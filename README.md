# ZipPush

A native Android utility (Kotlin + Jetpack Compose + Material 3) that picks a `.zip` archive or folder—or receives a `.zip` shared from another app—and pushes all changes to a GitHub repository branch in **one atomic commit** via the GitHub Git Data REST API (`blobs → trees → commits → refs`).

## Features
- **Secure Token Storage**: Stores your GitHub Personal Access Token in AndroidX `EncryptedSharedPreferences` backed by Android Keystore. Excluded from cloud backup and device transfer.
- **Repository & Branch Selection**: Searches recent repositories, defaults to `default_branch`, supports switching branches or creating a new branch from the current branch.
- **Safe Source Staging**: Uses Android Storage Access Framework (`OpenDocument` / `OpenDocumentTree`) and `ACTION_SEND` intents. Files are staged internally under UUID filenames (zero Zip Slip risk), auto-ignoring `.git/`, `node_modules/`, `.DS_Store`, and `__MACOSX/`.
- **Root Folder Stripping**: Auto-detects a single wrapping root folder (e.g., `project-main/index.html → index.html`) with a toggle to disable.
- **Client-Side Git Diff**: Streams exact Git blob SHA-1 (`blob <length>\0<bytes>`) and compares against the branch's recursive tree. Supports **Overlay** (add/update only) and **Mirror** (deletes missing remote files with confirmation warning), plus per-file skip checkboxes.
- **Atomic Single-Commit Push**: Uploads only Added/Modified files as base64 blobs (concurrency limit of 5) with live progress (`X / Y files uploaded`), handles empty repositories and non-fast-forward conflicts, and opens the new commit directly on GitHub.

## Build Instructions
1. Open the project in Android Studio (or use Gradle from the command line).
2. Run unit tests:
   ```bash
   ./gradlew :app:testDebugUnitTest
   ```
3. Build a debug APK:
   ```bash
   ./gradlew :app:assembleDebug
   ```

## Generating a GitHub Personal Access Token
1. Go to **GitHub → Settings → Developer settings → Personal access tokens**.
2. **Fine-grained token (recommended)**:
   - Select the repositories you want ZipPush to access.
   - Under **Repository permissions**, set **Contents** to **Read and write**.
3. **Classic token**:
   - Check the `repo` scope.
4. Copy the generated token (`github_pat_…` or `ghp_…`) and paste it into **1. Connect GitHub** inside ZipPush.
