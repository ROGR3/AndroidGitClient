package com.gitclient.ui

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import com.gitclient.ui.theme.GitClientTheme

class MainActivity : ComponentActivity() {

    private val storagePermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { /* permissions handled */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestStoragePermissions()

        setContent {
            GitClientTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    GitClientApp()
                }
            }
        }
    }

    private fun requestStoragePermissions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            if (!Environment.isExternalStorageManager()) {
                try {
                    val intent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION)
                    intent.data = Uri.parse("package:$packageName")
                    startActivity(intent)
                } catch (e: Exception) {
                    val intent = Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
                    startActivity(intent)
                }
            }
        } else {
            storagePermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.READ_EXTERNAL_STORAGE,
                    Manifest.permission.WRITE_EXTERNAL_STORAGE
                )
            )
        }
    }
}

@Composable
fun GitClientApp(viewModel: MainViewModel = viewModel()) {
    val state by viewModel.state.collectAsState()

    // Navigation state
    var currentScreen by remember { mutableStateOf("repo_list") }
    var showAddDialog by remember { mutableStateOf(false) }

    // If no credentials yet, force credentials screen
    if (!state.hasCredentials && currentScreen != "credentials") {
        currentScreen = "credentials"
    }

    when (currentScreen) {
        "credentials" -> {
            CredentialsScreen(
                initialUsername = state.username,
                initialToken = state.token,
                onSave = { username, token ->
                    viewModel.saveCredentials(username, token)
                    currentScreen = "repo_list"
                }
            )
        }

        "repo_list" -> {
            RepoListScreen(
                repos = state.repos,
                onAddRepo = { showAddDialog = true },
                onRepoClick = { repo ->
                    viewModel.selectRepo(repo)
                    currentScreen = "repo_detail"
                },
                onCredentialsClick = {
                    currentScreen = "credentials"
                }
            )

            if (showAddDialog) {
                AddRepoDialog(
                    onDismiss = { showAddDialog = false },
                    onAdd = { name, url, path ->
                        viewModel.addRepo(name, url, path)
                        showAddDialog = false
                    },
                    defaultBasePath = viewModel.defaultBasePath
                )
            }
        }

        "repo_detail" -> {
            val repo = state.selectedRepo
            if (repo != null) {
                RepoDetailScreen(
                    repo = repo,
                    statusMessage = state.statusMessage,
                    isLoading = state.isLoading,
                    logEntries = state.logEntries,
                    onClone = { viewModel.cloneRepo() },
                    onPull = { viewModel.pullRepo() },
                    onSync = { viewModel.syncRepo() },
                    onDelete = {
                        viewModel.deleteRepo(repo)
                        currentScreen = "repo_list"
                    },
                    onBack = {
                        viewModel.selectRepo(null)
                        currentScreen = "repo_list"
                    }
                )
            } else {
                currentScreen = "repo_list"
            }
        }
    }
}
