package com.gitclient.ui

import android.app.Application
import android.os.Environment
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.gitclient.data.CredentialsStore
import com.gitclient.data.RepoConnection
import com.gitclient.data.RepoStore
import com.gitclient.git.GitOperations
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

data class AppState(
    val repos: List<RepoConnection> = emptyList(),
    val selectedRepo: RepoConnection? = null,
    val statusMessage: String = "",
    val isLoading: Boolean = false,
    val logEntries: List<String> = emptyList(),
    val hasCredentials: Boolean = false,
    val username: String = "",
    val token: String = ""
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val credentialsStore = CredentialsStore(application)
    private val repoStore = RepoStore(application)

    private val _state = MutableStateFlow(AppState())
    val state: StateFlow<AppState> = _state.asStateFlow()

    val defaultBasePath: String = application.getExternalFilesDir(null)?.absolutePath
        ?: (Environment.getExternalStorageDirectory().absolutePath + "/GitClient")

    init {
        loadState()
    }

    private fun loadState() {
        _state.update {
            it.copy(
                repos = repoStore.getRepos(),
                hasCredentials = credentialsStore.hasCredentials(),
                username = credentialsStore.username,
                token = credentialsStore.token
            )
        }
    }

    fun saveCredentials(username: String, token: String) {
        credentialsStore.username = username
        credentialsStore.token = token
        _state.update {
            it.copy(
                hasCredentials = true,
                username = username,
                token = token
            )
        }
    }

    fun addRepo(name: String, url: String, localPath: String) {
        val repo = RepoConnection(
            name = name,
            remoteUrl = url,
            localPath = localPath
        )
        repoStore.saveRepo(repo)
        _state.update { it.copy(repos = repoStore.getRepos()) }
    }

    fun selectRepo(repo: RepoConnection?) {
        _state.update {
            it.copy(
                selectedRepo = repo,
                statusMessage = "",
                logEntries = emptyList()
            )
        }
        // Load log if repo is cloned
        if (repo != null && repo.isCloned) {
            loadLog(repo)
        }
    }

    fun deleteRepo(repo: RepoConnection) {
        repoStore.deleteRepo(repo.id)
        // Optionally delete local files
        try {
            File(repo.localPath).deleteRecursively()
        } catch (_: Exception) {}
        _state.update {
            it.copy(
                repos = repoStore.getRepos(),
                selectedRepo = null
            )
        }
    }

    fun cloneRepo() {
        val repo = _state.value.selectedRepo ?: return
        val ops = createGitOps() ?: return

        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, statusMessage = "Cloning...") }

            val result = ops.clone(repo) { progress ->
                _state.update { it.copy(statusMessage = progress) }
            }

            result.fold(
                onSuccess = {
                    val updated = repo.copy(isCloned = true)
                    repoStore.saveRepo(updated)
                    _state.update {
                        it.copy(
                            isLoading = false,
                            statusMessage = "Clone successful!",
                            selectedRepo = updated,
                            repos = repoStore.getRepos()
                        )
                    }
                    loadLog(updated)
                },
                onFailure = { e ->
                    _state.update {
                        it.copy(
                            isLoading = false,
                            statusMessage = "Clone failed: ${e.message}"
                        )
                    }
                }
            )
        }
    }

    fun pullRepo() {
        val repo = _state.value.selectedRepo ?: return
        val ops = createGitOps() ?: return

        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, statusMessage = "Pulling...") }

            val result = ops.pull(repo) { progress ->
                _state.update { it.copy(statusMessage = progress) }
            }

            result.fold(
                onSuccess = { msg ->
                    _state.update { it.copy(isLoading = false, statusMessage = msg) }
                    loadLog(repo)
                },
                onFailure = { e ->
                    _state.update {
                        it.copy(
                            isLoading = false,
                            statusMessage = "Pull failed: ${e.message}"
                        )
                    }
                }
            )
        }
    }

    fun syncRepo() {
        val repo = _state.value.selectedRepo ?: return
        val ops = createGitOps() ?: return

        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, statusMessage = "Syncing...") }

            val result = ops.sync(repo) { progress ->
                _state.update { it.copy(statusMessage = progress) }
            }

            result.fold(
                onSuccess = { msg ->
                    _state.update { it.copy(isLoading = false, statusMessage = msg) }
                    loadLog(repo)
                },
                onFailure = { e ->
                    _state.update {
                        it.copy(
                            isLoading = false,
                            statusMessage = "Sync failed: ${e.message}"
                        )
                    }
                }
            )
        }
    }

    private fun loadLog(repo: RepoConnection) {
        val ops = createGitOps() ?: return
        viewModelScope.launch {
            ops.getLog(repo).fold(
                onSuccess = { entries ->
                    _state.update { it.copy(logEntries = entries) }
                },
                onFailure = { /* ignore */ }
            )
        }
    }

    private fun createGitOps(): GitOperations? {
        val username = credentialsStore.username
        val token = credentialsStore.token
        if (username.isBlank() || token.isBlank()) {
            _state.update { it.copy(statusMessage = "Please set your credentials first") }
            return null
        }
        return GitOperations(username, token)
    }
}
