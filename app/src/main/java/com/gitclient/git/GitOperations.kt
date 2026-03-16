package com.gitclient.git

import com.gitclient.data.RepoConnection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.eclipse.jgit.api.Git
import org.eclipse.jgit.lib.ProgressMonitor
import org.eclipse.jgit.transport.UsernamePasswordCredentialsProvider
import java.io.File

/**
 * Wraps JGit operations: clone, pull, and sync (pull + add + commit + push).
 */
class GitOperations(
    private val username: String,
    private val token: String
) {

    private val credentialsProvider = UsernamePasswordCredentialsProvider(username, token)

    /**
     * Clones a remote repository to the local path.
     */
    suspend fun clone(
        repo: RepoConnection,
        onProgress: (String) -> Unit = {}
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val dir = File(repo.localPath)
            if (!dir.exists()) dir.mkdirs()

            Git.cloneRepository()
                .setURI(repo.remoteUrl)
                .setDirectory(dir)
                .setCredentialsProvider(credentialsProvider)
                .setProgressMonitor(object : ProgressMonitor {
                    override fun start(totalTasks: Int) {
                        onProgress("Starting clone...")
                    }
                    override fun beginTask(title: String?, totalWork: Int) {
                        onProgress(title ?: "Working...")
                    }
                    override fun update(completed: Int) {}
                    override fun endTask() {}
                    override fun isCancelled(): Boolean = false
                    override fun showDuration(enabled: Boolean) {}
                })
                .call()
                .close()

            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Pulls latest changes from the remote.
     */
    suspend fun pull(
        repo: RepoConnection,
        onProgress: (String) -> Unit = {}
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val git = Git.open(File(repo.localPath))
            onProgress("Pulling changes...")

            val result = git.pull()
                .setCredentialsProvider(credentialsProvider)
                .setProgressMonitor(object : ProgressMonitor {
                    override fun start(totalTasks: Int) {}
                    override fun beginTask(title: String?, totalWork: Int) {
                        onProgress(title ?: "Pulling...")
                    }
                    override fun update(completed: Int) {}
                    override fun endTask() {}
                    override fun isCancelled(): Boolean = false
                    override fun showDuration(enabled: Boolean) {}
                })
                .call()

            git.close()

            val message = if (result.isSuccessful) {
                "Pull successful"
            } else {
                "Pull completed with merge status: ${result.mergeResult?.mergeStatus}"
            }
            Result.success(message)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Sync = stage all changes, commit, then push to remote.
     * This is a simple "upload my local changes" operation.
     */
    suspend fun sync(
        repo: RepoConnection,
        commitMessage: String = "Sync from GitClient",
        onProgress: (String) -> Unit = {}
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val git = Git.open(File(repo.localPath))

            // Stage all changes
            onProgress("Staging changes...")
            git.add().addFilepattern(".").call()

            // Also stage deletions
            git.add().addFilepattern(".").setUpdate(true).call()

            // Check if there's anything to commit
            val status = git.status().call()
            if (status.isClean) {
                // Nothing to commit locally, just pull
                onProgress("No local changes. Pulling remote changes...")
                val pullResult = git.pull()
                    .setCredentialsProvider(credentialsProvider)
                    .call()
                git.close()
                return@withContext Result.success(
                    if (pullResult.isSuccessful) "Already up to date" else "Pull: ${pullResult.mergeResult?.mergeStatus}"
                )
            }

            // Commit
            onProgress("Committing...")
            git.commit()
                .setMessage(commitMessage)
                .setAuthor(username, "$username@users.noreply.github.com")
                .call()

            // Pull first (rebase to reduce conflicts)
            onProgress("Pulling before push...")
            git.pull()
                .setCredentialsProvider(credentialsProvider)
                .setRebase(true)
                .call()

            // Push
            onProgress("Pushing...")
            git.push()
                .setCredentialsProvider(credentialsProvider)
                .setProgressMonitor(object : ProgressMonitor {
                    override fun start(totalTasks: Int) {}
                    override fun beginTask(title: String?, totalWork: Int) {
                        onProgress(title ?: "Pushing...")
                    }
                    override fun update(completed: Int) {}
                    override fun endTask() {}
                    override fun isCancelled(): Boolean = false
                    override fun showDuration(enabled: Boolean) {}
                })
                .call()

            git.close()
            Result.success("Sync complete: committed and pushed changes")
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Gets a short log of recent commits for display.
     */
    suspend fun getLog(
        repo: RepoConnection,
        maxCount: Int = 10
    ): Result<List<String>> = withContext(Dispatchers.IO) {
        try {
            val git = Git.open(File(repo.localPath))
            val log = git.log().setMaxCount(maxCount).call()
            val entries = log.map { commit ->
                "${commit.shortMessage}  (${commit.authorIdent.name})"
            }
            git.close()
            Result.success(entries)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
