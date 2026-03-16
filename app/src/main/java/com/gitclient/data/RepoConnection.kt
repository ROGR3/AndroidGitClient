package com.gitclient.data

/**
 * Represents a saved repository connection.
 */
data class RepoConnection(
    val id: String = java.util.UUID.randomUUID().toString(),
    val name: String,
    val remoteUrl: String,
    val localPath: String,
    val isCloned: Boolean = false
)
